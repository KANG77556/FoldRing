package kr.foldring.app;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * 하루 두 번까지 새 버전을 확인한다. 앱을 보고 있지 않고 타이머도 없을 때만 조용히 설치하고,
 * 휴대폰이 확인을 요구하면 앱 첫 화면에 설치 버튼을 남긴다.
 * 서명이 다른 APK는 안드로이드가 설치를 거부한다.
 */
public final class Updater extends BroadcastReceiver {
    static final String BASE = "https://raw.githubusercontent.com/KANG77556/FoldRing/main/release/";
    static final String AUTO = "autoUpdate", READY = "updateReady", READY_CODE = "updateReadyCode", LAST = "updateLast";
    private static final long INTERVAL = 12 * 3600000L;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static volatile boolean busy;
    static String message = "";

    static PackageInfo self(Context c) {
        try { return c.getPackageManager().getPackageInfo(c.getPackageName(), 0); }
        catch (PackageManager.NameNotFoundException e) { throw new IllegalStateException(e); }
    }
    /** 설치를 기다리는 새 버전 이름. 없으면 null */
    static String ready(Context c) {
        return Store.p(c).getInt(READY_CODE, 0) > self(c).versionCode ? Store.p(c).getString(READY, null) : null;
    }
    static void auto(Context c) {
        long since = System.currentTimeMillis() - Store.p(c).getLong(LAST, 0);
        if (Store.on(c, AUTO) && (since < 0 || since > INTERVAL)) run(c, false);
    }
    static void manual(Context c) { run(c, true); }

    private static void run(Context context, boolean manual) {
        if (busy) return;
        busy = true;
        Context c = context.getApplicationContext();
        if (manual) say("확인하는 중…");
        new Thread(() -> {
            try {
                UpdateFeed feed = UpdateFeed.fetch(BASE);
                Store.p(c).edit().putLong(LAST, System.currentTimeMillis()).apply();
                if (feed.code <= self(c).versionCode) { if (manual) say("최신 버전입니다."); return; }
                Store.p(c).edit().putInt(READY_CODE, feed.code).putString(READY, feed.name).apply();
                if (blocked(c, manual)) { if (manual) say("타이머가 끝난 뒤 설치해 주세요."); else say(""); return; }
                if (manual) say(feed.name + " 버전을 받는 중…");
                File apk = new File(c.getCacheDir(), "update.apk");
                try {
                    feed.download(BASE, apk);
                    PackageInfo p = c.getPackageManager().getPackageArchiveInfo(apk.getPath(), 0);
                    if (p == null || !p.packageName.equals(c.getPackageName()) || p.versionCode != feed.code)
                        throw new IOException("다른 앱 파일");
                    if (blocked(c, manual)) { say(""); return; }
                    install(c, apk, manual);
                } finally { if (!apk.delete()) Log.w("FoldRing", "cache"); }
            } catch (IOException | RuntimeException e) {
                Log.w("FoldRing", "update", e);
                if (manual) say("업데이트하지 못했습니다: " + e.getMessage());
            } finally { busy = false; }
        }, "update").start();
    }
    /** 설치하면 앱이 잠시 꺼지므로 타이머 중이거나 앱을 보는 중이면 미룬다. */
    private static boolean blocked(Context c, boolean manual) {
        return Store.timer(c).status != TimerState.IDLE || (!manual && MainActivity.visible);
    }
    private static void install(Context c, File apk, boolean manual) throws IOException {
        PackageInstaller pi = c.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams sp = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        sp.setAppPackageName(c.getPackageName());
        Api.withoutUserAction(sp);
        int id = pi.createSession(sp);
        try (PackageInstaller.Session s = pi.openSession(id)) {
            try (InputStream in = new FileInputStream(apk); OutputStream out = s.openWrite("app", 0, apk.length())) {
                byte[] b = new byte[16384];
                for (int n; (n = in.read(b)) > 0; ) out.write(b, 0, n);
                s.fsync(out);
            }
            Intent i = new Intent(c, Updater.class).putExtra("manual", manual);
            // 설치 결과를 시스템이 채워 넣어야 하므로 변경 가능한 PendingIntent가 필요하다(0x02000000 = FLAG_MUTABLE).
            s.commit(PendingIntent.getBroadcast(c, id, i, PendingIntent.FLAG_UPDATE_CURRENT | 0x02000000).getIntentSender());
        } catch (IOException | RuntimeException e) {
            pi.abandonSession(id);
            throw e;
        }
    }
    @Override public void onReceive(Context c, Intent i) {
        int status = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        boolean manual = i.getBooleanExtra("manual", false);
        if (status == PackageInstaller.STATUS_SUCCESS) return;
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent ask = i.getParcelableExtra(Intent.EXTRA_INTENT);
            if (manual && ask != null && MainActivity.visible && MainActivity.instance != null) {
                say("휴대폰의 설치 확인 창에서 '업데이트'를 눌러 주세요.");
                MainActivity.instance.startActivity(ask);
            } else {
                try { c.getPackageManager().getPackageInstaller().abandonSession(i.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, 0)); }
                catch (RuntimeException e) { Log.w("FoldRing", "abandon", e); }
                say("");
            }
            return;
        }
        Log.w("FoldRing", "install " + status + " " + i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE));
        if (manual) say(status == PackageInstaller.STATUS_FAILURE_ABORTED ? "설치를 취소했습니다." : "설치하지 못했습니다 (" + status + ").");
    }
    private static void say(String s) {
        MAIN.post(() -> {
            message = s;
            if (MainActivity.instance != null && MainActivity.visible) MainActivity.instance.render();
        });
    }
}
