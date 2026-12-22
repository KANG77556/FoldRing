package kr.foldring.app;

import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import java.io.PrintWriter;
import java.io.StringWriter;

/** 오류가 나면 기록을 휴대폰 안에 남기고, 짧은 시간에 되풀이되면 기본 링만 켜는 안전 모드로 바꾼다. */
public final class App extends Application {
    static final String LOG = "crashLog", TIMES = "crashTimes", SAFE = "safeMode";
    private static final long WINDOW = 10 * 60000;

    static SharedPreferences p(Context c) { return c.getSharedPreferences("health", Context.MODE_PRIVATE); }
    static boolean safe(Context c) { return p(c).getBoolean(SAFE, false); }

    @Override public void onCreate() {
        super.onCreate();
        PhotoView.load(this);
        Thread.UncaughtExceptionHandler system = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            try { record(e); } catch (RuntimeException ignored) { /* 기록에 실패해도 원래 처리는 이어 간다 */ }
            if (system != null) system.uncaughtException(t, e);
        });
    }
    private static BatteryLog.Point logged;
    static java.io.File log(android.content.Context c) { return new java.io.File(c.getFilesDir(), "battery.csv"); }
    /** 배터리 값이 앞의 기록과 다를 때만 적는다. */
    static void battery(android.content.Context c, int percent, boolean plugged) {
        java.io.File f = log(c);
        if (logged == null) { java.util.List<BatteryLog.Point> l = BatteryLog.read(f); if (!l.isEmpty()) logged = l.get(l.size() - 1); }
        if (logged != null && logged.percent == percent && logged.plugged == plugged) return;
        logged = new BatteryLog.Point(System.currentTimeMillis() / 60000, percent, plugged);
        BatteryLog.add(f, logged);
    }
    static void forgetBattery(android.content.Context c) { logged = null; if (!log(c).delete()) android.util.Log.i("FoldRing", "no log"); }
    private void record(Throwable e) {
        StringWriter w = new StringWriter();
        e.printStackTrace(new PrintWriter(w));
        String text = w.toString();
        long now = System.currentTimeMillis();
        String times = recent(p(this).getString(TIMES, ""), now);
        // 곧 프로세스가 끝나므로 apply가 아니라 commit으로 바로 저장한다.
        p(this).edit().putString(LOG, "폴드 링 " + Updater.self(this).versionName + ", " + Build.MODEL + ", Android " + Build.VERSION.RELEASE + ", "
                + Status.format("M/d HH:mm", now) + "\n" + text.substring(0, Math.min(6000, text.length())))
                .putString(TIMES, times).putBoolean(SAFE, safe(this) || times.split(",").length >= 3).commit();
    }
    /** 최근 10분 안의 시각만 남기고 이번 시각을 더한다. */
    static String recent(String old, long now) {
        StringBuilder b = new StringBuilder();
        for (String s : old.split(",")) if (!s.isEmpty() && now - Long.parseLong(s) < WINDOW) b.append(s).append(',');
        return b.append(now).toString();
    }
}
