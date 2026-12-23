package kr.foldring.app;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.provider.CalendarContract;
import android.util.SizeF;
import android.widget.RemoteViews;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 홈 화면 위젯 세 가지: 배터리 링, 시계와 링, 달력 */
public class Widgets extends AppWidgetProvider {
    public static final class Ring extends Widgets { }
    public static final class Clock extends Widgets { }
    public static final class Month extends Widgets { }
    public static final class RingWide extends Widgets { }
    public static final class Week extends Widgets { }
    public static final class Lesson extends Widgets { }
    public static final class Today extends Widgets { }
    public static final class Table extends Widgets { }
    static final Class<?>[] ALL = {Ring.class, RingWide.class, Clock.class, Month.class, Week.class, Lesson.class, Today.class, Table.class};
    static final String[] STYLES = {"가로", "가운데", "두 줄 숫자", "링 안의 시계", "한 줄", "초까지", "바늘 시계", "명조"};
    private static final int[] LAYOUTS = {R.layout.widget_clock, R.layout.widget_clock_center, R.layout.widget_clock_stack, R.layout.widget_clock_ring, R.layout.widget_clock_line, R.layout.widget_clock_sec, R.layout.widget_clock_hands, R.layout.widget_clock_serif};
    static final String[] NAMES = {"배터리 링", "배터리 링과 정보", "시계와 링", "월간·주간 달력", "주간 달력", "지금 수업", "하루 수업표", "한 주 수업표"};
    /** 크기를 알 수 없을 때와 미리 보기에 쓰는 크기(dp) */
    static final int[][] SIZE = {{160, 160}, {330, 150}, {330, 160}, {330, 330}, {330, 110}, {160, 160}, {330, 360}, {330, 210}};
    private static final String SWITCH = "kr.foldring.app.SWITCH", TICK = "kr.foldring.app.WIDGET_TICK";

    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) { update(c); }
    @Override public void onReceive(Context c, Intent i) {
        super.onReceive(c, i);
        if (SWITCH.equals(i.getAction())) {
            Store.p(c).edit().putBoolean("widgetWeek", !Store.p(c).getBoolean("widgetWeek", false)).apply();
            update(c);
        } else if (TICK.equals(i.getAction())) tick(c);
    }
    @Override public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, android.os.Bundle o) { one(c, m, id, kind(c, id)); }
    static void update(Context c) { update(c, false); }
    /** lessons: 수업이 보이는 위젯만 새로 그린다 */
    private static void update(Context c, boolean lessons) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        if (m == null) return;
        boolean any = false, hot = false;
        for (int k = 0; k < ALL.length; k++) for (int id : m.getAppWidgetIds(new ComponentName(c, ALL[k]))) {
            boolean live = live(c, id, k);
            any = true; hot |= live;
            if (!lessons || live) one(c, m, id, k);
        }
        some = any; timed = hot; said = key(c);
        plan(c);
    }
    private static void one(Context c, AppWidgetManager m, int id, int kind) {
        if (kind < 0) return;
        int look = look(c, id, kind);
        RemoteViews r;
        if (look == 0) r = old(c, id, kind);
        else {
            List<SizeF> sizes = sizes(m.getAppWidgetOptions(id), kind);
            float budget = 2400000f / sizes.size();
            Map<SizeF, RemoteViews> all = new LinkedHashMap<>();
            WidgetArt.Data d = data(c, id);
            for (SizeF s : sizes) all.put(s, art(c, id, kind, look, s.getWidth(), s.getHeight(), (float) Math.min(c.getResources().getDisplayMetrics().density, Math.sqrt(budget / (s.getWidth() * s.getHeight()))), d));
            r = Api.sized(all);
        }
        if (id == flash) { r.setInt(R.id.root, "setBackgroundColor", 0xFFFF8A2A); if (look > 0) r.setInt(R.id.image, "setImageAlpha", 70); }
        try { m.updateAppWidget(id, r); } catch (RuntimeException e) { android.util.Log.w("FoldRing", "widget " + id, e); }
    }

    // ---------- 1분마다 ----------
    private static boolean some, timed;
    private static String said = "";
    /** 수업이 보여서 1분마다 새로 그릴 위젯인지 */
    private static boolean live(Context c, int id, int kind) { return kind >= WidgetArt.LESSON || kind == WidgetArt.CLOCK && (look(c, id, kind) == 3 || look(c, id, kind) == 5); }
    private static String key(Context c) {
        LocalDate day = LocalDate.now();
        return day + "|" + (timed ? Lessons.now(times(c), lessons(c), day.getDayOfWeek().getValue() - 1, second()).toString() : "");
    }
    /** 보여 줄 수업이나 날짜가 바뀌었을 때만 새로 그린다. */
    static void tick(Context c) {
        // 앱이 새로 켜진 뒤에는 무엇이 놓였는지 모르므로 한 번 모두 그린다.
        if (said.isEmpty()) { update(c); return; }
        if (!some) return;
        String now = key(c);
        if (now.equals(said)) { plan(c); return; }
        boolean day = !now.startsWith(said.substring(0, 10));
        update(c, !day);
    }
    /** 링이 켜져 있으면 서비스가 1분마다 부른다. 꺼져 있을 때만 화면을 깨우지 않는 알람을 쓴다. */
    private static void plan(Context c) {
        AlarmManager a = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        PendingIntent p = PendingIntent.getBroadcast(c, 14, new Intent(c, Ring.class).setAction(TICK), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        if (!some || OverlayService.instance != null) { a.cancel(p); return; }
        int now = second(), next = 86400;
        Schedule s = timed ? times(c) : null;
        if (s != null && LocalDate.now().getDayOfWeek().getValue() < 6) {
            if (s.at(now) != null) next = now / 60 * 60 + 60;
            else for (Schedule.Part x : s.all()) if (x.start > now) next = Math.min(next, x.start);
        }
        a.set(AlarmManager.RTC, System.currentTimeMillis() + (next - now) * 1000L, p);
    }
    private static int second() { return java.time.LocalTime.now().toSecondOfDay(); }
    static Schedule times(Context c) { try { return Schedule.parse(Store.p(c).getString(Store.SCHEDULE, "")); } catch (IllegalArgumentException e) { return null; } }
    static Lessons lessons(Context c) { return Lessons.parse(Store.p(c).getString(Store.LESSONS, "")); }

    // ---------- 새 디자인 ----------
    /** 따로 고르지 않은 위젯은 위젯 탭에서 고른 디자인을 쓴다. 0은 예전 모습 */
    static int look(Context c, int id, int kind) { return Math.max(WidgetArt.first(kind), Math.min(WidgetArt.LOOKS.length - 1, get(c, id, Store.WIDGET_LOOK, kind >= WidgetArt.TODAY ? 3 : 1))); }
    /** 새 디자인이 생기기 전에 놓은 위젯은 모습을 그대로 둔다. 업데이트한 뒤 한 번만 한다. */
    static void keepOld(Context c) {
        android.content.SharedPreferences p = Store.p(c);
        if (p.getBoolean("widgetLookReady", false)) return;
        android.content.SharedPreferences.Editor e = p.edit().putBoolean("widgetLookReady", true);
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        if (m != null) for (Class<?> k : ALL) for (int id : m.getAppWidgetIds(new ComponentName(c, k))) e.putInt("w" + id + "_" + Store.WIDGET_LOOK, 0);
        e.apply();
    }
    private static List<SizeF> sizes(android.os.Bundle o, int kind) {
        List<SizeF> out = new ArrayList<>();
        Object given = o == null ? null : o.get("appWidgetSizes");
        if (given instanceof List) for (Object x : (List<?>) given) { if (!(x instanceof SizeF)) continue; SizeF s = (SizeF) x; if (s.getWidth() >= 40 && s.getHeight() >= 30 && out.size() < 4 && !out.contains(s)) out.add(s); }
        if (out.isEmpty() && o != null) {
            int w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH), h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT);
            if (w >= 40 && h >= 30) out.add(new SizeF(w, h));
        }
        if (out.isEmpty()) out.add(new SizeF(SIZE[kind][0], SIZE[kind][1]));
        return out;
    }
    private static WidgetArt.Data data(Context c, int id) {
        WidgetArt.Data d = new WidgetArt.Data();
        Status s = new Status(c);
        d.percent = s.percent(); d.plugged = s.plugged();
        long left = d.plugged ? -1 : s.leftMinutes();
        String full = d.plugged ? s.full() : "";
        d.until = d.plugged ? s.full100() ? "완충" : full.isEmpty() ? "" : "완충까지 " + full
                : left < 0 ? "" : left >= 1440 ? Calc.span(left * 60000) + " 남음" : Status.format("a h:mm", System.currentTimeMillis() + left * 60000) + "까지";
        d.heat = s.temperature(); d.net = s.item("signal").text;
        s.close();
        int low = new int[]{5, 10, 15, 20, 25, 30}[Math.max(0, Math.min(5, Store.p(c).getInt(Store.LOW_AT, 2)))];
        d.low = d.percent <= low && !d.plugged;
        d.color = d.low ? Store.stateColor(c, 0) : d.plugged ? Store.stateColor(c, 7) : get(c, id, "widgetRing", 0) == 1 ? Store.batteryColor(c) : 0;
        if (d.color == 1 || d.color == 2) d.color = 0;
        d.shape = Math.max(0, Math.min(RingPainter.SHAPES.length - 1, get(c, id, Store.WIDGET_SHAPE, 0)));
        d.thick = new float[]{0.65f, 1, 1.4f}[Math.max(0, Math.min(2, get(c, id, "widgetThick", 1)))];
        d.number = get(c, id, "widgetNumber", 0) == 0;
        d.date = get(c, id, "widgetDateMode", Store.on(c, Store.WIDGET_DATE) ? 0 : 1) == 0;
        d.vista = get(c, id, "widgetVista", 0) - 1;
        d.day = LocalDate.now(); d.second = second(); d.times = times(c); d.lessons = lessons(c);
        return d;
    }
    /** 그림 한 장과 그 위에 놓을 시계. scale은 1dp에 쓸 점 수 */
    private static RemoteViews art(Context c, int id, int kind, int look, float w, float h, float scale, WidgetArt.Data d) {
        boolean week = kind == WidgetArt.MONTH && Store.p(c).getBoolean("widgetWeek", false);
        d.tools = kind == WidgetArt.MONTH;
        Bitmap b = Bitmap.createBitmap(Math.max(1, Math.round(w * scale)), Math.max(1, Math.round(h * scale)), Bitmap.Config.ARGB_8888);
        Canvas v = new Canvas(b);
        v.scale(scale, scale);
        WidgetArt a = new WidgetArt();
        a.draw(v, week ? WidgetArt.WEEK : kind, look, w, h, d);
        RemoteViews r = new RemoteViews(c.getPackageName(), a.dial != null ? R.layout.widget_dial : R.layout.widget_art);
        r.setImageViewBitmap(R.id.image, b);
        r.setContentDescription(R.id.image, kind <= WidgetArt.CLOCK ? "배터리 " + d.percent + "%" : kind >= WidgetArt.LESSON ? NAMES[kind] + ", " + d.now().title + " " + d.now().big : NAMES[kind]);
        r.setOnClickPendingIntent(R.id.root, tap(c, id));
        float dp = c.getResources().getDisplayMetrics().density;
        boolean plain = a.time != null && !a.black && !a.stack;
        if (a.dial != null) { pad(r, R.id.h_box, a.dial, w, h, dp); place(r, R.id.t_box, R.id.time, a.time, w, h, dp, "00:00", Typeface.DEFAULT_BOLD, 1, a.timeInk); }
        else {
            place(r, R.id.t_box, R.id.time, plain ? a.time : null, w, h, dp, "00:00", Typeface.DEFAULT_BOLD, 1, a.timeInk);
            Typeface black = Typeface.create("sans-serif-black", Typeface.NORMAL);
            place(r, R.id.b_box, R.id.time_black, a.time != null && a.black && !a.stack ? a.time : null, w, h, dp, "00:00", black, 1, a.timeInk);
            place(r, R.id.s_box, R.id.time_stack, a.stack ? a.time : null, w, h, dp, "00", black, 1.6f, a.timeInk);
        }
        String form = a.brief ? "d일 EEEE" : "M월 d일 EEEE";
        r.setCharSequence(R.id.date, "setFormat12Hour", form); r.setCharSequence(R.id.date, "setFormat24Hour", form);
        place(r, R.id.d_box, R.id.date, a.date, w, h, dp, longest(form), Typeface.DEFAULT_BOLD, 1, a.dateInk);
        if (kind == WidgetArt.MONTH) {
            r.setViewVisibility(R.id.switcher, android.view.View.VISIBLE);
            r.setTextViewText(R.id.switcher, week ? "월 보기" : "주 보기"); r.setTextColor(R.id.switcher, a.switchInk);
            r.setTextViewTextSize(R.id.switcher, android.util.TypedValue.COMPLEX_UNIT_DIP, h < 200 ? 12 : 14);
            r.setViewPadding(R.id.switcher, Math.round(16 * dp), Math.round(Math.max(0, a.switchY - (h < 200 ? 8 : 9.5f)) * dp), Math.round(20 * dp), 0);
            r.setOnClickPendingIntent(R.id.switcher, PendingIntent.getBroadcast(c, 12, new Intent(c, Month.class).setAction(SWITCH), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        }
        if ((kind == WidgetArt.MONTH || kind == WidgetArt.WEEK) && get(c, id, "widgetTap", 0) == 0) r.setOnClickPendingIntent(R.id.root, openCalendar(c));
        return r;
    }
    /** 요일 이름은 휴대폰 언어를 따르므로 이레 가운데 가장 긴 것으로 크기를 잰다. */
    private static String longest(String form) {
        String best = "";
        java.time.format.DateTimeFormatter f = java.time.format.DateTimeFormatter.ofPattern(form);
        Paint p = new Paint();
        for (int i = 20; i < 27; i++) { String s = LocalDate.of(2026, 12, i).format(f); if (p.measureText(s) > p.measureText(best)) best = s; }
        return best;
    }
    private static void pad(RemoteViews r, int box, RectF at, float w, float h, float dp) { r.setViewPadding(box, Math.round(at.left * dp), Math.round(at.top * dp), Math.round((w - at.right) * dp), Math.round((h - at.bottom) * dp)); }
    /** 칸에 꼭 맞는 글자 크기를 재어 놓는다. at이 없으면 숨긴다. */
    private static void place(RemoteViews r, int box, int view, RectF at, float w, float h, float dp, String widest, Typeface face, float lines, int ink) {
        r.setViewVisibility(box, at == null ? android.view.View.GONE : android.view.View.VISIBLE);
        if (at == null) return;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setTypeface(face); p.setTextSize(100);
        Paint.FontMetrics m = p.getFontMetrics();
        float size = Math.min(at.height() * 100 / ((m.descent - m.ascent) * lines), at.width() * 97 / Math.max(1, p.measureText(widest)));
        pad(r, box, at, w, h, dp);
        r.setTextViewTextSize(view, android.util.TypedValue.COMPLEX_UNIT_PX, Math.max(6, size) * dp);
        r.setTextColor(view, ink);
    }
    /** 앱 안에서 보는 실제 위젯. wide(px) 폭에 맞춰 줄인다. */
    static android.view.View preview(Context c, int id, int kind, int look, float w, float h, int wide) {
        float dp = c.getResources().getDisplayMetrics().density, k = wide / (w * dp);
        android.widget.FrameLayout in = new android.widget.FrameLayout(c), out = new android.widget.FrameLayout(c) { @Override public boolean onInterceptTouchEvent(android.view.MotionEvent e) { return true; } };
        RemoteViews r = look == 0 ? old(c, id, kind) : art(c, id, kind, look, w, h, Math.min(dp, dp * k), data(c, id));
        in.addView(r.apply(c.getApplicationContext(), in), new android.widget.FrameLayout.LayoutParams(-1, -1));
        in.setPivotX(0); in.setPivotY(0); in.setScaleX(k); in.setScaleY(k);
        in.setImportantForAccessibility(android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        out.addView(in, new android.widget.FrameLayout.LayoutParams(Math.round(w * dp), Math.round(h * dp)));
        out.setMinimumHeight(Math.round(h * dp * k));
        out.setLayoutParams(new android.widget.LinearLayout.LayoutParams(wide, Math.round(h * dp * k)));
        return out;
    }
    static SizeF size(Context c, int id, int kind) { return sizes(AppWidgetManager.getInstance(c).getAppWidgetOptions(id), kind).get(0); }

    // ---------- 예전 모습 ----------
    private static RemoteViews old(Context c, int id, int k) { return k == 0 ? ring(c, id) : k == 1 ? wide(c, id) : k == 2 ? clock(c, id) : month(c, id, k == 4); }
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
        if (i == null) { i = new Intent(c, MainActivity.class); if (k == 0 && id != 0 && kind(c, id) >= WidgetArt.LESSON) i.putExtra("page", "lessons").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); }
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
        r.setOnClickPendingIntent(R.id.image, get(c, id, "widgetTap", 0) == 0 ? openCalendar(c) : tap(c, id));
        return r;
    }
    private static PendingIntent openCalendar(Context c) {
        Intent open = new Intent(Intent.ACTION_VIEW, CalendarContract.CONTENT_URI.buildUpon().appendPath("time").appendPath(String.valueOf(System.currentTimeMillis())).build());
        return PendingIntent.getActivity(c, 13, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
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
