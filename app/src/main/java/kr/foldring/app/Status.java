package kr.foldring.app;

import android.Manifest;
import android.app.ActivityManager;
import android.app.AlarmManager;
import android.app.NotificationManager;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.database.Cursor;
import android.location.LocationManager;
import android.media.AudioManager;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.net.TrafficStats;
import android.net.Uri;
import android.net.wifi.WifiManager;
import android.os.BatteryManager;
import android.os.Environment;
import android.os.PowerManager;
import android.os.StatFs;
import android.os.SystemClock;
import android.provider.CalendarContract;
import android.provider.Settings;
import android.telephony.PhoneStateListener;
import android.telephony.SignalStrength;
import android.telephony.TelephonyManager;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** 링 옆과 정보 창에 쓰는 휴대폰 상태. 모두 기기 안에서만 읽는다. */
final class Status {
    static final String[] KEYS = {"battery", "watt", "full", "temp", "clock", "date", "signal", "speed", "sound", "state", "alarm", "event", "dday", "text", "noti", "lesson", "rec", "sim2", "timer", "weekday", "volt", "music", "left", "buds", "watch"};
    static final String[] NAMES = {"배터리 %", "충전 전력", "완충까지 시간", "배터리 온도", "시각", "날짜와 요일", "Wi-Fi·모바일 신호", "인터넷 속도", "진동·무음", "켜진 상태(방해금지·절전 등)", "다음 알람", "다음 일정", "D-day", "내가 쓴 글", "알림 개수", "지금 수업", "화면 녹화 시간", "둘째 SIM 신호", "타이머 남은 시간", "요일", "전압", "재생 중인 곡", "배터리 남은 시간", "이어폰 잔량", "워치 잔량"};
    static final class Item { String key = "", text = ""; int bars = -1; List<String> icons; }
    private final Context c;
    private int mobile = -1;
    private final Net net;
    private long bytes, bytesAt, eventAt;
    private String speed = "0K", event = "";
    private final PhoneStateListener listener = new PhoneStateListener() {
        @Override public void onSignalStrengthsChanged(SignalStrength s) { mobile = s == null ? -1 : s.getLevel(); }
    };

    Status(Context c) { this.c = c; net = new Net(c); listen(PhoneStateListener.LISTEN_SIGNAL_STRENGTHS); }
    void close() { net.close(); listen(PhoneStateListener.LISTEN_NONE); }
    private void listen(int what) {
        try { ((TelephonyManager) c.getSystemService(Context.TELEPHONY_SERVICE)).listen(listener, what); }
        catch (RuntimeException e) { mobile = -1; }
    }
    private Intent power() {
        Intent i = c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        return i == null ? new Intent() : i;
    }
    boolean plugged() { return power().getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0; }
    int percent() { Intent i = power(); return i.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / Math.max(1, i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)); }
    float heat() { return power().getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 250) / 10f; }
    boolean full100() { return power().getIntExtra(BatteryManager.EXTRA_STATUS, 0) == BatteryManager.BATTERY_STATUS_FULL || percent() >= 100; }
    float power(boolean unused) {
        long a = ((BatteryManager) c.getSystemService(Context.BATTERY_SERVICE)).getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
        return a == Long.MIN_VALUE ? 0 : Calc.watts(a, power().getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0));
    }
    private long leftAt = -1, left = -1;
    /** 배터리 기록으로 짐작한 남은 시간(분). 1분에 한 번만 계산한다. 모르면 -1 */
    long leftMinutes() {
        long now = System.currentTimeMillis() / 60000;
        if (now != leftAt) { leftAt = now; left = BatteryLog.left(BatteryLog.read(App.log(c)), now, percent(), plugged()); }
        return plugged() ? -1 : left;
    }
    String left() { long m = leftMinutes(); return m < 0 ? "" : Calc.span(m * 60000); }
    /** "72%, 밤 11:20까지"처럼 첫 화면에 쓰는 한 줄 */
    String summary() {
        long m = leftMinutes();
        if (plugged()) { String f = full100() ? "완충" : full().isEmpty() ? "충전 중" : "완충까지 " + full(); return percent() + "%, " + f; }
        return percent() + "%" + (m < 0 ? "" : m >= 1440 ? ", " + Calc.span(m * 60000) + " 남음" : format(", a h:mm", System.currentTimeMillis() + m * 60000) + "까지");
    }
    String temperature() {
        int unit = Store.p(c).getInt(Store.TEMP_UNIT, 0);
        return unit == 1 ? Calc.one(heat() * 1.8 + 32) + "°F" : Calc.one(heat()) + "°C";
    }
    String watts() {
        BatteryManager b = (BatteryManager) c.getSystemService(Context.BATTERY_SERVICE);
        return Calc.one(Calc.watts(b.getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) == Long.MIN_VALUE ? 0
                : b.getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW), power().getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0))) + "W";
    }
    /** 휴대폰이 예상 시간을 알려 주지 않으면 빈 글 */
    String full() {
        try {
            long t = (Long) BatteryManager.class.getMethod("computeChargeTimeRemaining").invoke(c.getSystemService(Context.BATTERY_SERVICE));
            return t > 0 ? Calc.span(t) : "";
        } catch (ReflectiveOperationException | RuntimeException e) { return ""; }
    }
    NetworkCapabilities network() {
        try {
            ConnectivityManager m = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            return m.getNetworkCapabilities(m.getActiveNetwork());
        } catch (RuntimeException e) { return null; }
    }
    @SuppressWarnings("deprecation") Item signal() {
        Item i = new Item();
        NetworkCapabilities n = network();
        if (n == null) { i.text = "연결 없음"; return i; }
        if (n.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
            i.text = "Wi-Fi";
            i.bars = WifiManager.calculateSignalLevel(((WifiManager) c.getApplicationContext().getSystemService(Context.WIFI_SERVICE)).getConnectionInfo().getRssi(), 5);
        } else { String t = net.type(); i.text = t.isEmpty() ? "모바일" : t; i.bars = mobile; }
        return i;
    }
    String sound() {
        int m = ((AudioManager) c.getSystemService(Context.AUDIO_SERVICE)).getRingerMode();
        return m == AudioManager.RINGER_MODE_SILENT ? "무음" : m == AudioManager.RINGER_MODE_VIBRATE ? "진동" : "";
    }
    boolean quiet() {
        int f = ((NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE)).getCurrentInterruptionFilter();
        return f > NotificationManager.INTERRUPTION_FILTER_ALL;
    }
    boolean airplane() { return Settings.Global.getInt(c.getContentResolver(), Settings.Global.AIRPLANE_MODE_ON, 0) != 0; }
    boolean saving() { return ((PowerManager) c.getSystemService(Context.POWER_SERVICE)).isPowerSaveMode(); }
    List<String> icons() {
        List<String> l = new ArrayList<>();
        String sound = sound();
        if (sound.equals("무음")) l.add("mute"); else if (sound.equals("진동")) l.add("vibrate");
        if (airplane()) l.add("plane");
        if (quiet()) l.add("quiet");
        if (saving()) l.add("save");
        NetworkCapabilities n = network();
        if (n != null && n.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) l.add("vpn");
        if (Settings.Global.getInt(c.getContentResolver(), "bluetooth_on", 0) == 1) l.add("bt");
        if (Settings.System.getInt(c.getContentResolver(), Settings.System.ACCELEROMETER_ROTATION, 1) == 0) l.add("lock");
        if (((LocationManager) c.getSystemService(Context.LOCATION_SERVICE)).isProviderEnabled(LocationManager.GPS_PROVIDER)) l.add("place");
        if (dark()) l.add("dark");
        if (!alarm().isEmpty()) l.add("alarm");
        return l;
    }
    boolean dark() { return (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES; }
    String states() {
        StringBuilder b = new StringBuilder();
        String keys = "plane,quiet,save,vpn,bt,lock,place,dark";
        String[] names = {"비행기", "방해금지", "절전", "VPN", "블루투스", "회전잠금", "위치", "다크"};
        for (String k : icons()) { int i = java.util.Arrays.asList(keys.split(",")).indexOf(k); if (i >= 0) b.append(names[i]).append(' '); }
        return b.toString().trim();
    }
    /** 링 아래 점과 링 안에 쓰는 신호 */
    String networkName() { Item i = signal(); return i.text.equals("모바일") ? "LTE" : i.text; }
    int second() { return net.second(); }
    String alarm() {
        AlarmManager.AlarmClockInfo a = ((AlarmManager) c.getSystemService(Context.ALARM_SERVICE)).getNextAlarmClock();
        return a == null ? "" : format(a.getTriggerTime() - System.currentTimeMillis() < 86400000L ? "HH:mm" : "E HH:mm", a.getTriggerTime());
    }
    static String format(String f, long t) { return new SimpleDateFormat(f, Locale.KOREAN).format(new Date(t)); }

    static boolean calendarAllowed(Context c) { return c.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED; }
    String event() {
        long now = System.currentTimeMillis();
        if (now - eventAt < 60000 || !calendarAllowed(c)) return event;
        eventAt = now;
        event = "";
        Uri.Builder u = CalendarContract.Instances.CONTENT_URI.buildUpon();
        ContentUris.appendId(u, now); ContentUris.appendId(u, now + 86400000L);
        try (Cursor q = c.getContentResolver().query(u.build(), new String[]{CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN},
                CalendarContract.Instances.ALL_DAY + "=0 AND " + CalendarContract.Instances.BEGIN + ">" + now, null, CalendarContract.Instances.BEGIN + " ASC")) {
            if (q != null && q.moveToFirst()) event = format("HH:mm ", q.getLong(1)) + q.getString(0);
        } catch (RuntimeException e) { event = ""; }
        return event;
    }
    String dday() {
        String s = Store.p(c).getString(Store.DDAY, "");
        try {
            long day = java.time.LocalDate.parse(s).toEpochDay() - java.time.LocalDate.now().toEpochDay();
            return (Store.p(c).getString(Store.DDAY_NAME, "") + " " + Calc.dday(day)).trim();
        } catch (RuntimeException e) { return ""; }
    }
    private String speed() {
        long now = SystemClock.elapsedRealtime(), b = TrafficStats.getTotalRxBytes() + TrafficStats.getTotalTxBytes();
        if (now - bytesAt >= 900) {
            if (bytesAt > 0) speed = Calc.speed(b - bytes, now - bytesAt);
            bytes = b; bytesAt = now;
        }
        return speed;
    }
    /** 한 항목을 읽다 실패해도 링 전체가 멈추지 않게 한다. */
    Item item(String key) {
        try { return read(key); } catch (RuntimeException e) { android.util.Log.w("FoldRing", key, e); return new Item(); }
    }
    private Item read(String key) {
        Item i = new Item();
        switch (key) {
            case "battery": i.text = percent() + "%"; break;
            case "watt": if (plugged()) i.text = watts(); break;
            case "full": if (plugged()) i.text = full(); break;
            case "temp": i.text = temperature(); break;
            case "clock":
                String[] f = {android.text.format.DateFormat.is24HourFormat(c) ? "H:mm" : "h:mm", "H:mm", "h:mm", "a h:mm", "H:mm:ss"};
                i.text = format(f[Math.max(0, Math.min(4, Store.p(c).getInt(Store.CLOCK_FORMAT, 0)))], System.currentTimeMillis()); break;
            case "weekday": i.text = format("EEEE", System.currentTimeMillis()); break;
            case "volt": i.text = Calc.one(power().getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) / 1000.0) + "V"; break;
            case "timer": TimerState t = Store.timer(c); if (t.active()) i.text = TimerState.format(t.left(TimerControl.now())); break;
            case "music": i.text = RingListener.playing() == null ? "" : Extras.song(RingListener.playing()); break;
            case "date": i.text = format("M/d E", System.currentTimeMillis()); break;
            case "signal": return signal();
            case "speed": i.text = speed(); break;
            case "sound": i.icons = new ArrayList<>(); if (!sound().isEmpty()) i.icons.add(sound().equals("무음") ? "mute" : "vibrate"); break;
            case "state": i.icons = icons(); i.icons.removeIf(k -> !Store.on(c, "ic_" + k)); break;
            case "alarm": i.text = alarm().isEmpty() ? "" : "알람 " + alarm(); break;
            case "event": i.text = event(); break;
            case "dday": i.text = dday(); break;
            case "text": i.text = Store.p(c).getString(Store.MY_TEXT, ""); break;
            case "noti": int n = RingListener.count(); if (n > 0) i.text = "알림 " + n; break;
            case "lesson": OverlayService o = OverlayService.instance; if (o != null) i.text = o.lessonText(); break;
            case "rec": long r = RingListener.recording(); if (r > 0) i.text = "녹화 " + TimerState.format(System.currentTimeMillis() - r); break;
            case "left": i.text = left(); break;
            case "buds": int b = Devices.percent(c, false); if (b >= 0) i.text = "이어폰 " + b + "%"; break;
            case "watch": int w = Devices.percent(c, true); if (w >= 0) i.text = "워치 " + w + "%"; break;
            case "sim2": i.bars = net.second(); if (i.bars >= 0) i.text = "SIM2"; break;
            default: break;
        }
        return i;
    }
    /** 정보 창에 적을 줄들 */
    String[] lines() {
        try { return readLines(); } catch (RuntimeException e) { android.util.Log.w("FoldRing", "lines", e); return new String[]{"배터리  " + percent() + "%"}; }
    }
    private String[] readLines() {
        ActivityManager.MemoryInfo m = new ActivityManager.MemoryInfo();
        ((ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE)).getMemoryInfo(m);
        StatFs f = new StatFs(Environment.getDataDirectory().getPath());
        String left = plugged() && !full().isEmpty() ? ", 완충까지 " + full() : "";
        Item s = signal();
        String st = states(), al = alarm();
        return new String[]{
            "배터리  " + percent() + "%  " + temperature() + "  " + watts() + (plugged() ? " 충전" : " 사용") + left,
            "메모리  " + Calc.size(m.totalMem - m.availMem) + " / " + Calc.size(m.totalMem),
            "저장공간  " + Calc.size(f.getAvailableBytes()) + " 남음 / " + Calc.size(f.getTotalBytes()),
            "연결  " + s.text + (s.bars >= 0 ? " " + s.bars + "/4" : "") + (st.isEmpty() ? "" : "  " + st),
            (al.isEmpty() ? "" : "다음 알람  " + al + "   ") + "켜진 시간  " + Calc.span(SystemClock.elapsedRealtime())};
    }
}
