package kr.foldring.app;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.provider.CalendarContract;
import android.widget.RemoteViews;
import java.time.LocalDate;

/** 홈 화면 위젯 세 가지: 배터리 링, 시계와 링, 달력 */
public class Widgets extends AppWidgetProvider {
    public static final class Ring extends Widgets { }
    public static final class Clock extends Widgets { }
    public static final class Month extends Widgets { }
    public static final class RingWide extends Widgets { }
    public static final class Week extends Widgets { }
    static final Class<?>[] ALL = {Ring.class, RingWide.class, Clock.class, Month.class, Week.class};
    static final String[] STYLES = {"가로", "가운데", "두 줄 숫자", "링 안의 시계", "한 줄", "초까지", "바늘 시계", "명조"};
    private static final int[] LAYOUTS = {R.layout.widget_clock, R.layout.widget_clock_center, R.layout.widget_clock_stack, R.layout.widget_clock_ring, R.layout.widget_clock_line, R.layout.widget_clock_sec, R.layout.widget_clock_hands, R.layout.widget_clock_serif};
    static final String[] NAMES = {"배터리 링", "배터리 링과 정보", "시계와 링", "월간·주간 달력", "주간 달력"};
    private static final String SWITCH = "kr.foldring.app.SWITCH";

    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) { update(c); }
    @Override public void onReceive(Context c, Intent i) {
        super.onReceive(c, i);
        if (SWITCH.equals(i.getAction())) {
            Store.p(c).edit().putBoolean("widgetWeek", !Store.p(c).getBoolean("widgetWeek", false)).apply();
            update(c);
        }
    }
    static void update(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        if (m == null) return;
        for (Class<?> k : ALL) {
            int[] ids = m.getAppWidgetIds(new ComponentName(c, k));
            for (int id : ids) {
                RemoteViews r = k == Ring.class ? ring(c, id) : k == RingWide.class ? wide(c, id) : k == Clock.class ? clock(c, id) : month(c, id, k == Week.class);
                if (id == flash) r.setInt(R.id.root, "setBackgroundColor", 0xFFFF8A2A);
                m.updateAppWidget(id, r);
            }
        }
    }
    /** 찾기를 누른 위젯. 몇 초 동안 색을 바꿔 보여 준다. */
    static int flash;
    /** 이 위젯만의 값이 있으면 그것을, 없으면 모든 위젯의 값을 쓴다. */
    static int get(Context c, int id, String key, int def) { return Store.p(c).getInt("w" + id + "_" + key, Store.p(c).getInt(key, def)); }
    static int kind(Context c, int id) {
        for (int i = 0; i < ALL.length; i++) for (int x : AppWidgetManager.getInstance(c).getAppWidgetIds(new ComponentName(c, ALL[i]))) if (x == id) return i;
        return -1;
    }
    private static boolean bright(Context c, int id) { return get(c, id, "widgetBack", Store.on(c, Store.WIDGET_DARK) ? 1 : 0) == 1; }
    private static int background(Context c, int id) {
        int k = get(c, id, "widgetBack", Store.on(c, Store.WIDGET_DARK) ? 1 : 0);
        return k == 2 ? 0 : Math.round(255 * Store.p(c).getInt(Store.WIDGET_BG, 70) / 100f) << 24 | (k == 1 ? 0xF4F6F9 : 0x101114);
    }
    private static int ink(Context c, int id) {
        int k = get(c, id, "widgetInk", bright(c, id) ? 1 : 0);
        return k == 1 ? 0xFF10151C : k == 2 ? Store.batteryColor(c) : 0xFFFFFFFF;
    }
    private static PendingIntent tap(Context c, int id) {
        int k = get(c, id, "widgetTap", 0);
        Intent i = null;
        if (k == 2) i = c.getPackageManager().getLaunchIntentForPackage(Store.p(c).getString("w" + id + "_app", ""));
        if (k == 1) i = new Intent(c, WidgetConfig.class).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (i == null) i = new Intent(c, MainActivity.class);
        return PendingIntent.getActivity(c, 1000 + id, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
    private static Bitmap battery(Context c, int id, boolean words) {
        Status s = new Status(c);
        int percent = s.percent();
        boolean plugged = s.plugged();
        s.close();
        Bitmap b = Bitmap.createBitmap(360, 360, Bitmap.Config.ARGB_8888);
        Canvas v = new Canvas(b);
        int low = new int[]{5, 10, 15, 20, 25, 30}[Math.max(0, Math.min(5, Store.p(c).getInt(Store.LOW_AT, 2)))];
        int color = percent <= low && !plugged ? Store.stateColor(c, 0) : plugged ? Store.stateColor(c, 7) : Store.batteryColor(c);
        if (color == 1 || color == 2) color = bright(c, id) ? 0xFF10151C : 0xFFFFFFFF;
        int shape = Math.max(0, Math.min(RingPainter.SHAPES.length - 1, get(c, id, Store.WIDGET_SHAPE, 0))), ink = ink(c, id);
        float t = new float[]{0.65f, 1, 1.4f}[Math.max(0, Math.min(2, get(c, id, "widgetThick", 1)))];
        RingPainter painter = new RingPainter();
        if (shape == 0) painter.arc(v, 180, 180, 172 - 17 * t, 34 * t, percent / 100f, color);
        else painter.shape(v, shape, 180, shape == 6 || shape == 7 || shape == 32 ? 200 : 180, shape >= 5 ? 118 : 145, 28 * t, percent / 100f, color);
        if (!words || get(c, id, "widgetNumber", 0) == 1) return b;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setTextAlign(Paint.Align.CENTER); p.setTypeface(Typeface.DEFAULT_BOLD); p.setColor(ink);
        p.setTextSize(percent == 100 ? 92 : 108);
        v.drawText(String.valueOf(percent), 180, 210, p);
        p.setTextSize(34); p.setColor(ink & 0xCCFFFFFF);
        v.drawText(plugged ? "충전 중" : "배터리", 180, 256, p);
        return b;
    }
    private static RemoteViews base(Context c, int id, int layout, int color) {
        RemoteViews r = new RemoteViews(c.getPackageName(), layout);
        r.setInt(R.id.root, "setBackgroundColor", color);
        r.setOnClickPendingIntent(R.id.root, tap(c, id));
        return r;
    }
    private static RemoteViews ring(Context c, int id) {
        RemoteViews r = base(c, id, R.layout.widget_image, Store.p(c).contains("w" + id + "_widgetBack") ? background(c, id) : 0);
        r.setImageViewBitmap(R.id.image, battery(c, id, true));
        return r;
    }
    private static RemoteViews wide(Context c, int id) {
        RemoteViews r = base(c, id, R.layout.widget_ring_wide, background(c, id));
        r.setImageViewBitmap(R.id.image, battery(c, id, true));
        Status s = new Status(c);
        String full = s.plugged() ? s.full() : "";
        r.setTextViewText(R.id.words, s.item("signal").text + "  " + s.temperature() + (full.isEmpty() ? "" : "\n완충까지 " + full));
        s.close();
        r.setTextColor(R.id.words, ink(c, id));
        return r;
    }
    private static RemoteViews clock(Context c, int id) {
        int style = Math.max(0, Math.min(LAYOUTS.length - 1, get(c, id, Store.WIDGET_STYLE, 0)));
        RemoteViews r = base(c, id, LAYOUTS[style], background(c, id));
        r.setTextColor(R.id.time, ink(c, id));
        r.setTextColor(R.id.date, ink(c, id));
        r.setTextViewTextSize(R.id.time, android.util.TypedValue.COMPLEX_UNIT_SP, new int[]{52, 52, 52, 30, 40, 44, 20, 54}[style] * new float[]{0.78f, 1, 1.22f}[Math.max(0, Math.min(2, get(c, id, Store.WIDGET_SIZE, 1)))]);
        r.setViewVisibility(R.id.date, get(c, id, "widgetDateMode", Store.on(c, Store.WIDGET_DATE) ? 0 : 1) == 0 ? android.view.View.VISIBLE : android.view.View.GONE);
        r.setImageViewBitmap(R.id.image, battery(c, id, style != 3));
        return r;
    }
    private static RemoteViews month(Context c, int id, boolean only) {
        boolean week = only || Store.p(c).getBoolean("widgetWeek", false);
        RemoteViews r = base(c, id, R.layout.widget_calendar, background(c, id));
        r.setImageViewBitmap(R.id.image, calendar(LocalDate.now(), week, Store.batteryColor(c), ink(c, id)));
        r.setTextColor(R.id.switcher, ink(c, id));
        r.setTextViewText(R.id.switcher, only ? "" : week ? "월 보기" : "주 보기");
        if (!only) r.setOnClickPendingIntent(R.id.switcher, PendingIntent.getBroadcast(c, 12, new Intent(c, Month.class).setAction(SWITCH), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        Intent open = new Intent(Intent.ACTION_VIEW, CalendarContract.CONTENT_URI.buildUpon().appendPath("time").appendPath(String.valueOf(System.currentTimeMillis())).build());
        r.setOnClickPendingIntent(R.id.image, get(c, id, "widgetTap", 0) == 0 ? PendingIntent.getActivity(c, 13, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE) : tap(c, id));
        return r;
    }
    private static Bitmap calendar(LocalDate today, boolean week, int color, int ink) {
        LocalDate first = week ? today : today.withDayOfMonth(1);
        LocalDate day = first.minusDays(first.getDayOfWeek().getValue() % 7);
        LocalDate last = today.withDayOfMonth(today.lengthOfMonth());
        int rows = week ? 1 : (int) ((last.toEpochDay() - day.toEpochDay()) / 7 + 1), cell = 100, top = 150;
        Bitmap b = Bitmap.createBitmap(7 * cell, top + rows * cell, Bitmap.Config.ARGB_8888);
        Canvas v = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setTypeface(Typeface.DEFAULT_BOLD); p.setColor(ink); p.setTextSize(52);
        v.drawText(today.getYear() + "년 " + today.getMonthValue() + "월", 24, 60, p);
        p.setTextAlign(Paint.Align.CENTER);
        String[] names = {"일", "월", "화", "수", "목", "금", "토"};
        for (int i = 0; i < 7; i++) { p.setTextSize(32); p.setColor(tint(i, false, ink)); v.drawText(names[i], i * cell + 50, 130, p); }
        for (int i = 0; i < rows * 7; i++, day = day.plusDays(1)) {
            float x = i % 7 * cell + 50, y = top + i / 7 * cell + 50;
            boolean now = day.equals(today);
            if (now) { p.setColor(color); v.drawCircle(x, y, 42, p); }
            p.setTextSize(42);
            p.setColor(now ? Ui.on(color) : tint(i % 7, day.getMonthValue() != today.getMonthValue(), ink));
            v.drawText(String.valueOf(day.getDayOfMonth()), x, y + 15, p);
        }
        return b;
    }
    private static int tint(int weekday, boolean other, int ink) {
        int c = weekday == 0 ? (ink == 0xFFFFFFFF ? 0xFFFF6B63 : 0xFFD11A2A) : weekday == 6 ? (ink == 0xFFFFFFFF ? 0xFF6FA8FF : 0xFF0B4FD0) : ink;
        return other ? c & 0x55FFFFFF : c;
    }
}
