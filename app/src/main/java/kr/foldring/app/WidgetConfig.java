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
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        id = getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0);
        setResult(RESULT_OK, new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id));
        if (id == 0) { finish(); return; }
        show();
    }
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
        if (kind == 2) { pick(v, ui, "시계 디자인", Store.WIDGET_STYLE, Widgets.STYLES, 0); pick(v, ui, "시계 크기", Store.WIDGET_SIZE, new String[]{"작게", "보통", "크게"}, 1); pick(v, ui, "날짜", "widgetDateMode", new String[]{"보이기", "숨기기"}, 0); }
        if (kind < 3) { pick(v, ui, "링 모양", Store.WIDGET_SHAPE, RingPainter.SHAPES, 0); pick(v, ui, "링 굵기", "widgetThick", new String[]{"가늘게", "보통", "굵게"}, 1); pick(v, ui, "배터리 숫자", "widgetNumber", new String[]{"보이기", "숨기기"}, 0); }
        pick(v, ui, "글자색", "widgetInk", new String[]{"흰색", "검은색", "링 색"}, 0);
        pick(v, ui, "배경", "widgetBack", new String[]{"어둡게", "밝게", "없음"}, 0);
        pick(v, ui, "누르면", "widgetTap", new String[]{"폴드 링 열기", "이 설정 열기", "고른 앱 열기"}, 0);
        v.addView(ui.button("완료", 18, d.accent, d.onAccent, x -> finish()), ui.line(60, 28));
        ScrollView s = new ScrollView(this);
        s.setBackgroundColor(d.bg);
        FrameLayout f = new FrameLayout(this);
        f.addView(v, new FrameLayout.LayoutParams(Math.min(ui.dp(480), getResources().getDisplayMetrics().widthPixels), Ui.WRAP, android.view.Gravity.CENTER_HORIZONTAL));
        s.addView(f);
        setContentView(s);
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
