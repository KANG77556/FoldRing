package kr.foldring.app;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyCallback;
import android.telephony.TelephonyDisplayInfo;
import android.telephony.TelephonyManager;
import java.util.List;
import java.util.concurrent.Executor;

/** 전화 권한을 허용했을 때만 5G/LTE 구분과 둘째 SIM 신호를 읽는다. 번호나 통화 기록은 읽지 않는다. */
final class Net {
    private final Context c;
    private Object callback;
    private volatile String type = "";
    Net(Context c) { this.c = c; }

    static boolean allowed(Context c) { return c.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED; }

    private static final class Listener extends TelephonyCallback implements TelephonyCallback.DisplayInfoListener {
        final Net n;
        Listener(Net n) { this.n = n; }
        @Override public void onDisplayInfoChanged(TelephonyDisplayInfo i) {
            int over = i.getOverrideNetworkType(), net = i.getNetworkType();
            n.type = net == 20 || over >= 3 ? "5G" : net == 13 ? "LTE" : net == 0 ? "" : "3G";
        }
    }
    String type() {
        if (callback == null && Build.VERSION.SDK_INT >= 31 && allowed(c)) {
            Listener l = new Listener(this);
            callback = l;
            call("registerTelephonyCallback", new Class<?>[]{Executor.class, TelephonyCallback.class}, (Executor) Runnable::run, l);
        }
        return type;
    }
    void close() {
        if (callback != null) call("unregisterTelephonyCallback", new Class<?>[]{TelephonyCallback.class}, callback);
        callback = null;
    }
    private void call(String name, Class<?>[] types, Object... args) {
        try { TelephonyManager.class.getMethod(name, types).invoke(c.getSystemService(Context.TELEPHONY_SERVICE), args); }
        catch (ReflectiveOperationException | RuntimeException e) { android.util.Log.w("FoldRing", name, e); }
    }
    /** 둘째 SIM의 신호 0~4. 없으면 -1 */
    int second() {
        if (!allowed(c)) return -1;
        try {
            List<SubscriptionInfo> l = SubscriptionManager.from(c).getActiveSubscriptionInfoList();
            if (l == null || l.size() < 2) return -1;
            Object t = TelephonyManager.class.getMethod("createForSubscriptionId", int.class).invoke(c.getSystemService(Context.TELEPHONY_SERVICE), l.get(1).getSubscriptionId());
            Object s = TelephonyManager.class.getMethod("getSignalStrength").invoke(t);
            return s == null ? -1 : ((android.telephony.SignalStrength) s).getLevel();
        } catch (ReflectiveOperationException | RuntimeException e) { return -1; }
    }
}
