package kr.foldring.app;

import android.Manifest;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Binder;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Parcel;
import android.os.RemoteException;
import android.util.Log;
import moe.shizuku.api.BinderContainer;

/**
 * Shizuku에 '보안 설정 바꾸기' 권한 하나만 부탁한다. PC 없이 휴대폰 아이콘 숨기기를 쓰기 위한 것.
 * 외부 라이브러리 대신 공개된 Shizuku-API(MIT)의 통신 규약에서 필요한 네 가지 호출만 쓴다.
 * 이 제공자는 매니페스트에서 셸만 가진 권한으로 막아 두어 다른 앱은 부를 수 없다.
 */
public class ShizukuLink extends ContentProvider {
    static final String APP = "moe.shizuku.privileged.api";
    private static final String TAG = "FoldRing", SERVICE = "moe.shizuku.server.IShizukuService", PROCESS = "moe.shizuku.server.IRemoteProcess", CLIENT = "moe.shizuku.server.IShizukuApplication";
    private static final int NEW_PROCESS = 8, REQUEST = 15, CHECK = 16, ATTACH = 18, WAIT_FOR = 4;
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static volatile IBinder server;
    private static volatile boolean busy;
    /** 마지막 결과를 화면에 보여 준다. */
    static volatile String message = "";

    static boolean installed(Context c) {
        try { c.getPackageManager().getPackageInfo(APP, 0); return true; } catch (PackageManager.NameNotFoundException e) { return false; }
    }
    static boolean running() { IBinder b = server; return b != null && b.pingBinder(); }
    static boolean granted(Context c) { return c.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED; }

    // ---------- Shizuku가 부르는 쪽 ----------
    @Override public Bundle call(String method, String arg, Bundle extras) {
        if (!"sendBinder".equals(method) || extras == null) return null;
        if (!running()) {
            extras.setClassLoader(BinderContainer.class.getClassLoader());
            BinderContainer box = extras.getParcelable("moe.shizuku.privileged.api.intent.extra.BINDER");
            if (box != null && box.binder != null) attach(box.binder);
        }
        return new Bundle();
    }
    private void attach(IBinder b) {
        try {
            b.linkToDeath(() -> { if (server == b) { server = null; redraw(); } }, 0);
            Bundle args = new Bundle();
            args.putInt("shizuku:attach-api-version", 13);
            args.putString("shizuku:attach-package-name", getContext().getPackageName());
            server = b;
            ask(b, SERVICE, ATTACH, p -> { p.writeStrongBinder(client); p.writeInt(1); args.writeToParcel(p, 0); }).recycle();
            Log.i(TAG, "shizuku connected");
            redraw();
        } catch (RemoteException | RuntimeException e) { server = null; Log.w(TAG, "shizuku attach", e); }
    }
    /** 허용 창의 결과가 여기로 온다. */
    private final Binder client = new Binder() {
        @Override protected boolean onTransact(int code, Parcel in, Parcel out, int flags) throws RemoteException {
            if (code == INTERFACE_TRANSACTION) { if (out != null) out.writeString(CLIENT); return true; }
            if (code == 2) return true;
            if (code != 3) return super.onTransact(code, in, out, flags);
            in.enforceInterface(CLIENT);
            in.readInt();
            Bundle b = in.readInt() == 0 ? new Bundle() : Bundle.CREATOR.createFromParcel(in);
            boolean yes = b.getBoolean("shizuku:request-permission-reply-allowed", false);
            Context c = getContext().getApplicationContext();
            if (yes) new Thread(() -> grant(c)).start();
            else done("Shizuku에서 허용하지 않았습니다. 창이 뜨지 않으면 Shizuku 앱의 '승인된 앱'에서 폴드 링을 켠 뒤 다시 눌러 주세요.");
            return true;
        }
    };

    // ---------- 앱에서 부르는 쪽 ----------
    static void start(Context context) {
        if (busy) return;
        Context c = context.getApplicationContext();
        busy = true;
        message = "허용을 기다리는 중입니다.";
        new Thread(() -> {
            IBinder b = server;
            if (b == null) { done("Shizuku가 멈춰 있습니다. Shizuku를 열어 시작한 뒤 다시 눌러 주세요."); return; }
            try {
                Parcel r = ask(b, SERVICE, CHECK, p -> { });
                boolean allowed = r.readInt() != 0;
                r.recycle();
                if (allowed) { grant(c); return; }
                // 허용 창을 답 없이 닫으면 결과가 오지 않으므로 다시 누를 수 있게 풀어 둔다.
                busy = false;
                ask(b, SERVICE, REQUEST, p -> p.writeInt(1)).recycle();
            } catch (RemoteException | RuntimeException e) { fail(e); }
        }).start();
    }
    private static void grant(Context c) {
        try {
            String[] command = {"pm", "grant", c.getPackageName(), Manifest.permission.WRITE_SECURE_SETTINGS};
            Parcel r = ask(server, SERVICE, NEW_PROCESS, p -> { p.writeStringArray(command); p.writeStringArray(null); p.writeString(null); });
            IBinder process = r.readStrongBinder();
            r.recycle();
            Parcel w = ask(process, PROCESS, WAIT_FOR, p -> { });
            int exit = w.readInt();
            w.recycle();
            Log.i(TAG, "shizuku grant exit " + exit + " " + granted(c));
            done(granted(c) ? "허용했습니다. 이제 Shizuku는 꺼도 됩니다." : "휴대폰이 허용을 막았습니다(" + exit + "). 아래 PC 방법을 써 주세요.");
        } catch (RemoteException | RuntimeException e) { fail(e); }
    }
    private static void fail(Exception e) {
        Log.w(TAG, "shizuku", e);
        done("Shizuku와 통신하지 못했습니다(" + e.getClass().getSimpleName() + "). Shizuku를 다시 시작하거나 아래 PC 방법을 써 주세요.");
    }
    private static void done(String m) { busy = false; message = m; redraw(); }
    private static void redraw() {
        main.post(() -> { MainActivity a = MainActivity.instance; if (MainActivity.visible && a != null) a.render(); });
    }
    private interface Fill { void to(Parcel p); }
    private static Parcel ask(IBinder b, String name, int code, Fill fill) throws RemoteException {
        if (b == null) throw new RemoteException("no binder");
        Parcel in = Parcel.obtain(), out = Parcel.obtain();
        try {
            in.writeInterfaceToken(name);
            fill.to(in);
            if (!b.transact(code, in, out, 0)) throw new RemoteException("unknown call " + code);
            out.readException();
            return out;
        } catch (RemoteException | RuntimeException e) { out.recycle(); throw e; }
        finally { in.recycle(); }
    }

    // ---------- 자료 제공은 하지 않는다 ----------
    @Override public boolean onCreate() { return true; }
    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) { return null; }
    @Override public String getType(Uri u) { return null; }
    @Override public Uri insert(Uri u, ContentValues v) { return null; }
    @Override public int delete(Uri u, String s, String[] a) { return 0; }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
}
