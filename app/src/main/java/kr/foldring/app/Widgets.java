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
    static final Class<?>[] ALL = {Ring.class, Clock.class, Month.class};
    static final String[] STYLES = {"가로", "가운데", "두 줄 숫자", "링 안의 시계", "한 줄"};
    private static final int[] LAYOUTS = {R.layout.widget_clock, R.layout.widget_clock_center, R.layout.widget_clock_stack, R.layout.widget_clock_ring, R.layout.widget_clock_line};
    static final String[] NAMES = {"배터리 링", "시계와 링", "달력"};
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
            if (ids.length > 0) m.updateAppWidget(ids, k == Ring.class ? ring(c) : k == Clock.class ? clock(c) : month(c));
        }
    }
    private static int background(Context c) { return Math.round(255 * Store.p(c).getInt(Store.WIDGET_BG, 70) / 100f) << 24 | (Store.on(c, Store.WIDGET_DARK) ? 0xF4F6F9 : 0x101114); }
    private static int ink(Context c) { return Store.on(c, Store.WIDGET_DARK) ? 0xFF10151C : 0xFFFFFFFF; }
    private static PendingIntent app(Context c) {
        return PendingIntent.getActivity(c, 11, new Intent(c, MainActivity.class), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
    private static Bitmap battery(Context c) { return battery(c, true); }
    private static Bitmap battery(Context c, boolean words) {
        Status s = new Status(c);
        int percent = s.percent();
        boolean plugged = s.plugged();
        s.close();
        Bitmap b = Bitmap.createBitmap(360, 360, Bitmap.Config.ARGB_8888);
        Canvas v = new Canvas(b);
        int color = percent <= 15 ? 0xFFFF3B30 : plugged ? 0xFF2FE07F : Store.batteryColor(c);
        int shape = Store.p(c).getInt(Store.WIDGET_SHAPE, 0), ink = ink(c);
        RingPainter painter = new RingPainter();
        if (shape == 0) painter.arc(v, 180, 180, 150, 34, percent / 100f, color);
        else painter.shape(v, shape, 180, shape == 6 || shape == 7 ? 200 : 180, shape >= 5 ? 122 : 145, 28, percent / 100f, color);
        if (!words) return b;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setTextAlign(Paint.Align.CENTER); p.setTypeface(Typeface.DEFAULT_BOLD); p.setColor(ink);
        p.setTextSize(percent == 100 ? 92 : 108);
        v.drawText(String.valueOf(percent), 180, 210, p);
        p.setTextSize(34); p.setColor(ink & 0xCCFFFFFF);
        v.drawText(plugged ? "충전 중" : "배터리", 180, 256, p);
        return b;
    }
    private static RemoteViews ring(Context c) {
        RemoteViews r = new RemoteViews(c.getPackageName(), R.layout.widget_image);
        r.setImageViewBitmap(R.id.image, battery(c));
        r.setInt(R.id.root, "setBackgroundColor", 0);
        r.setOnClickPendingIntent(R.id.root, app(c));
        return r;
    }
    private static RemoteViews clock(Context c) {
        int style = Math.max(0, Math.min(LAYOUTS.length - 1, Store.p(c).getInt(Store.WIDGET_STYLE, 0)));
        RemoteViews r = new RemoteViews(c.getPackageName(), LAYOUTS[style]);
        r.setTextColor(R.id.time, ink(c));
        r.setTextColor(R.id.date, ink(c));
        r.setTextViewTextSize(R.id.time, android.util.TypedValue.COMPLEX_UNIT_SP, new int[]{52, 52, 52, 30, 40}[style] * new float[]{0.78f, 1, 1.22f}[Math.max(0, Math.min(2, Store.p(c).getInt(Store.WIDGET_SIZE, 1)))]);
        r.setViewVisibility(R.id.date, Store.on(c, Store.WIDGET_DATE) ? android.view.View.VISIBLE : android.view.View.GONE);
        r.setImageViewBitmap(R.id.image, style == 3 ? battery(c, false) : battery(c));
        r.setInt(R.id.root, "setBackgroundColor", background(c));
        r.setOnClickPendingIntent(R.id.root, app(c));
        return r;
    }
    private static RemoteViews month(Context c) {
        boolean week = Store.p(c).getBoolean("widgetWeek", false);
        RemoteViews r = new RemoteViews(c.getPackageName(), R.layout.widget_calendar);
        r.setImageViewBitmap(R.id.image, calendar(LocalDate.now(), week, Store.batteryColor(c), ink(c)));
        r.setTextColor(R.id.switcher, ink(c));
        r.setTextViewText(R.id.switcher, week ? "월 보기" : "주 보기");
        r.setInt(R.id.root, "setBackgroundColor", background(c));
        r.setOnClickPendingIntent(R.id.switcher, PendingIntent.getBroadcast(c, 12, new Intent(c, Month.class).setAction(SWITCH), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        Intent open = new Intent(Intent.ACTION_VIEW, CalendarContract.CONTENT_URI.buildUpon().appendPath("time").appendPath(String.valueOf(System.currentTimeMillis())).build());
        r.setOnClickPendingIntent(R.id.image, PendingIntent.getActivity(c, 13, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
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
