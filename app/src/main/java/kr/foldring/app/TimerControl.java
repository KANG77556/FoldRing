package kr.foldring.app;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.Vibrator;

/** 타이머 조작, 종료 예약, 종료음을 한곳에서 처리한다. */
final class TimerControl {
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final AudioAttributes ALARM = new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();
    private static Ringtone ringtone;
    private static Vibrator vibrator;
    private static final Runnable SILENCE = TimerControl::silence;
    private TimerControl() {}

    static void start(Context c, String name, int minutes) {
        TimerState t = new TimerState();
        t.start(name, minutes * 60000L, now());
        Store.p(c).edit().putInt(Store.LAST_MIN, minutes).apply();
        commit(c, t);
    }
    static void toggle(Context c) {
        TimerState t = Store.timer(c);
        if (t.status == TimerState.RUNNING) t.pause(now()); else t.resume(now());
        commit(c, t);
    }
    static void addMinute(Context c) { TimerState t = Store.timer(c); t.add(60000, now()); commit(c, t); }
    static void stop(Context c) { TimerState t = Store.timer(c); t.stop(); commit(c, t); }

    /** 종료 시각이 지났는지 확인한다. 알람과 화면 갱신 양쪽에서 불러도 한 번만 울린다. */
    static void check(Context c) {
        TimerState t = Store.timer(c);
        long n = now();
        if (!t.finishIfDue(n)) return;
        Store.save(c, t);
        if (n - t.endAt < 60000) ring(c);
        changed();
    }
    /** 재부팅 등으로 사라진 예약을 다시 건다. */
    static void restore(Context c) { check(c); schedule(c, Store.timer(c)); }

    private static void commit(Context c, TimerState t) {
        silence();
        Store.save(c, t);
        schedule(c, t);
        changed();
    }
    private static void changed() {
        if (OverlayService.instance != null) OverlayService.instance.refresh();
        if (MainActivity.instance != null) MainActivity.instance.render();
    }
    private static void schedule(Context c, TimerState t) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        PendingIntent pi = PendingIntent.getBroadcast(c, 1, new Intent(c, AlarmReceiver.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        am.cancel(pi);
        if (t.status != TimerState.RUNNING) return;
        try {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t.endAt, pi);
        } catch (SecurityException e) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t.endAt, pi);
        }
    }
    private static void ring(Context context) {
        Context c = context.getApplicationContext();
        silence();
        // 화면이 꺼져 있어도 30초 동안 끊기지 않게 한다.
        ((PowerManager) c.getSystemService(Context.POWER_SERVICE))
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "foldring:alarm").acquire(31000);
        if (Store.on(c, Store.SOUND)) {
            String picked = Store.p(c).getString(Store.RINGTONE, "");
            Uri uri = picked.isEmpty() ? RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM) : Uri.parse(picked);
            if (uri == null) uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
            ringtone = uri == null ? null : RingtoneManager.getRingtone(c, uri);
            if (ringtone != null) { ringtone.setAudioAttributes(ALARM); ringtone.play(); }
        }
        if (Store.on(c, Store.VIBRATE)) {
            vibrator = (Vibrator) c.getSystemService(Context.VIBRATOR_SERVICE);
            if (vibrator != null) vibrator.vibrate(new long[]{0, 600, 500}, 0, ALARM);
        }
        if (Store.on(c, Store.BLINK)) { blinking = c; MAIN.post(BLINK); }
        MAIN.postDelayed(SILENCE, 30000);
    }
    private static Context blinking;
    private static final Runnable BLINK = new Runnable() {
        @Override public void run() {
            if (blinking == null) return;
            Actions.torch(blinking, !Actions.torchOn());
            MAIN.postDelayed(this, 450);
        }
    };
    static void silence() {
        MAIN.removeCallbacks(SILENCE);
        if (blinking != null) { Context c = blinking; blinking = null; Actions.torch(c, false); }
        if (ringtone != null) { ringtone.stop(); ringtone = null; }
        if (vibrator != null) { vibrator.cancel(); vibrator = null; }
    }
    static long now() { return System.currentTimeMillis(); }
}
