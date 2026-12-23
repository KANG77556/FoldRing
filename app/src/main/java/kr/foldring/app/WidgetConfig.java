package kr.foldring.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.appwidget.AppWidgetManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;

/** 위젯 하나만의 설정. 위젯을 놓을 때와, 위젯이나 목록에서 고를 때 열린다. */
public final class WidgetConfig extends Activity {
    private int id;
    private ScrollView shown;
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        id = getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0);
        setResult(RESULT_OK, new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id));
        if (id == 0) { finish(); return; }
        show();
    }
    @Override protected void onRestart() { super.onRestart(); show(); }
    @Override protected void onPause() { Widgets.update(this); super.onPause(); }

    private void show() {
        Design d = Store.design(this);
        Ui ui = new Ui(this, d);
        getWindow().setStatusBarColor(d.bg); getWindow().setNavigationBarColor(d.bg);
        getWindow().getDecorView().setSystemUiVisibility(Ui.on(d.bg) != 0xFFFFFFFF ? 0x2010 : 0);
        LinearLayout v = ui.column();
        v.setPadding(ui.dp(24), ui.dp(28), ui.dp(24), ui.dp(24));
        int kind = Widgets.kind(this, id);
        v.addView(ui.text(kind < 0 ? "위젯" : Widgets.NAMES[kind], 26, d.text, true));
        v.addView(ui.text("이 위젯에만 적용됩니다.", 14, d.sub, false), ui.line(-1, 6));
        if (kind < 0) { finish(); return; }
        int look = Widgets.look(this, id, kind);
        v.addView(ui.text("디자인", 18, d.text, true), ui.line(-1, 24));
        android.util.SizeF size = Widgets.size(this, id, kind);
        int width = Math.min(ui.dp(480), getResources().getDisplayMetrics().widthPixels) - ui.dp(48), first = WidgetArt.first(kind);
        // 가로로 긴 위젯은 한 줄에 하나, 나머지는 둘씩 보여 준다.
        int columns = size.getWidth() > size.getHeight() * 2.4f ? 1 : 2, each = (width - ui.dp(12) * (columns - 1)) / columns;
        LinearLayout row = null;
        for (int i = first; i < WidgetArt.LOOKS.length; i++) {
            int k = i;
            if ((i - first) % columns == 0) { row = new LinearLayout(this); v.addView(row, ui.line(-1, 12)); }
            LinearLayout one = card(ui, Widgets.preview(this, id, kind, i, size.getWidth(), size.getHeight(), each - ui.dp(20)), i == 0 && first == 0 ? "예전 모습" : WidgetArt.LOOKS[i], i == look, () -> { Store.p(this).edit().putInt("w" + id + "_" + Store.WIDGET_LOOK, k).apply(); Widgets.update(this); show(); });
            LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(each, Ui.WRAP);
            if ((i - first) % columns > 0) at.leftMargin = ui.dp(12);
            row.addView(one, at);
        }
        v.addView(ui.text("고치기", 18, d.text, true), ui.line(-1, 26));
        if (look == 0) {
            if (kind == 2) { pick(v, ui, "시계 디자인", Store.WIDGET_STYLE, Widgets.STYLES, 0); pick(v, ui, "시계 크기", Store.WIDGET_SIZE, new String[]{"작게", "보통", "크게"}, 1); }
            pick(v, ui, "글자색", "widgetInk", new String[]{"흰색", "검은색", "링 색"}, 0);
            pick(v, ui, "배경", "widgetBack", new String[]{"어둡게", "밝게", "없음"}, 0);
        }
        if (look == 1) {
            String[] scenes = new String[Vista.NAMES.length + 1];
            scenes[0] = "자동"; System.arraycopy(Vista.NAMES, 0, scenes, 1, Vista.NAMES.length);
            pick(v, ui, "그림", "widgetVista", scenes, 0);
        }
        if (kind == 2) pick(v, ui, "날짜", "widgetDateMode", new String[]{"보이기", "숨기기"}, 0);
        if (kind < 3) {
            if (look < 4) { pick(v, ui, "링 모양", Store.WIDGET_SHAPE, RingPainter.SHAPES, 0); }
            if (look != 4) pick(v, ui, "링 굵기", "widgetThick", new String[]{"가늘게", "보통", "굵게"}, 1);
            if (look > 0) pick(v, ui, look == 4 ? "바탕색" : "링 색", "widgetRing", new String[]{"디자인 색", "카메라 링과 같은 색"}, 0);
            pick(v, ui, "배터리 숫자", "widgetNumber", new String[]{"보이기", "숨기기"}, 0);
        }
        if (kind >= WidgetArt.LESSON || kind == 2 && (look == 3 || look == 5)) ui.row(v, "수업 시간표", Widgets.times(this) == null || Widgets.times(this).isEmpty() ? "입력하기" : "고치기", () -> startActivity(new Intent(this, MainActivity.class).putExtra("page", "lessons")));
        pick(v, ui, "누르면", "widgetTap", new String[]{kind == 3 || kind == 4 ? "달력 열기" : kind >= WidgetArt.LESSON ? "수업 시간표 열기" : "폴드 링 열기", "이 설정 열기", "고른 앱 열기"}, 0);
        v.addView(ui.button("완료", 18, d.accent, d.onAccent, x -> finish()), ui.line(60, 28));
        ScrollView s = new ScrollView(this);
        s.setBackgroundColor(d.bg);
        FrameLayout f = new FrameLayout(this);
        f.addView(v, new FrameLayout.LayoutParams(Math.min(ui.dp(480), getResources().getDisplayMetrics().widthPixels), Ui.WRAP, android.view.Gravity.CENTER_HORIZONTAL));
        s.addView(f);
        int y = shown == null ? 0 : shown.getScrollY();
        shown = s;
        setContentView(s);
        s.post(() -> s.scrollTo(0, y));
    }
    /** 미리 보기 한 장과 이름. 고른 것은 테두리를 두른다. */
    static LinearLayout card(Ui ui, android.view.View picture, String name, boolean on, Runnable r) {
        LinearLayout one = ui.column();
        one.setPadding(ui.dp(10), ui.dp(10), ui.dp(10), ui.dp(10));
        one.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
        android.graphics.drawable.GradientDrawable g = ui.round(ui.d.card, 22);
        if (on) g.setStroke(ui.dp(3), ui.d.accent);
        one.setBackground(g);
        one.addView(picture);
        one.addView(ui.text((on ? "✓ " : "") + name, 15, ui.d.text, on), new LinearLayout.LayoutParams(Ui.WRAP, Ui.WRAP));
        ((LinearLayout.LayoutParams) one.getChildAt(1).getLayoutParams()).topMargin = ui.dp(8);
        one.setContentDescription(name + (on ? ", 선택됨" : ""));
        one.setFocusable(true);
        one.setOnClickListener(x -> r.run());
        return one;
    }
    private void pick(LinearLayout v, Ui ui, String name, String key, String[] items, int def) {
        int now = Math.max(0, Math.min(items.length - 1, Widgets.get(this, id, key, def)));
        SharedPreferences p = Store.p(this);
        ui.row(v, name, items[now], () -> new AlertDialog.Builder(this).setTitle(name).setSingleChoiceItems(items, now, (q, i) -> {
            q.dismiss();
            p.edit().putInt("w" + id + "_" + key, i).apply();
            Widgets.update(this);
            if (key.equals("widgetTap") && i == 2) SettingsUi.chooseApp(this, pkg -> { p.edit().putString("w" + id + "_app", pkg).apply(); Widgets.update(this); });
            show();
        }).setNegativeButton("취소", null).show());
    }
}
