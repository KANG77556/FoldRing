package kr.foldring.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputFilter;
import android.text.InputType;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/** 앱 화면: 홈, 펼친 화면용 큰 타이머, 설정. */
public final class MainActivity extends Activity {
    static MainActivity instance;
    static volatile boolean visible;
    private static boolean settings, timerTab = true;
    private static int dial = 20;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<View> live = new ArrayList<>();
    private Design d;
    private Ui ui;
    private HeroView hero;
    private int scrollY;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            TimerControl.check(MainActivity.this);
            TimerState t = Store.timer(MainActivity.this);
            for (View v : live) {
                if (v instanceof TextView) ((TextView) v).setText(TimerState.format(t.left(TimerControl.now())));
                else v.invalidate();
            }
            handler.postDelayed(this, 200);
        }
    };

    @Override protected void onCreate(Bundle b) { super.onCreate(b); instance = this; }
    @Override protected void onResume() { super.onResume(); instance = this; visible = true; render(); handler.post(tick); Updater.auto(this); }
    @Override protected void onPause() { visible = false; handler.removeCallbacks(tick); super.onPause(); }
    @Override protected void onDestroy() { if (instance == this) instance = null; super.onDestroy(); }
    @Override public void onConfigurationChanged(Configuration c) { super.onConfigurationChanged(c); render(); }
    @Override public void onBackPressed() {
        if (settings) { settings = false; scrollY = 0; render(); } else super.onBackPressed();
    }

    /** 펼친 화면이면서 화면 분할 등으로 창이 너무 작지 않을 때만 큰 타이머를 쓴다. */
    private boolean wide() {
        DisplayMetrics m = new DisplayMetrics();
        getWindowManager().getDefaultDisplay().getRealMetrics(m);
        Configuration c = getResources().getConfiguration();
        return OverlayService.isMain(m) && c.screenWidthDp >= 480 && c.screenHeightDp >= 400;
    }

    void render() {
        if (hero != null) dial = hero.minutes;
        live.clear(); hero = null;
        d = Store.design(this); ui = new Ui(this, d);
        TimerState t = Store.timer(this);
        boolean big = !settings && wide() && t.status != TimerState.IDLE && Store.on(this, Store.BIG);
        int bg = big ? d.accent : d.bg;
        getWindow().setStatusBarColor(bg);
        getWindow().setNavigationBarColor(bg);
        int flags = 0;
        if (Ui.on(bg) != 0xFFFFFFFF) flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | 0x10; // 0x10: 밝은 탐색 막대(Android 8+)
        if (big) flags |= View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY;
        getWindow().getDecorView().setSystemUiVisibility(flags);
        if (big) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (big) { setContentView(bigTimer(t)); return; }

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(bg);
        FrameLayout center = new FrameLayout(this);
        LinearLayout page = ui.column();
        page.setPadding(ui.dp(24), ui.dp(28), ui.dp(24), ui.dp(24));
        int max = ui.dp(480), screen = getResources().getDisplayMetrics().widthPixels;
        center.addView(page, new FrameLayout.LayoutParams(Math.min(max, screen), Ui.MATCH, Gravity.CENTER_HORIZONTAL));
        scroll.addView(center, new ViewGroup.LayoutParams(Ui.MATCH, Ui.WRAP));
        if (settings) settings(page); else home(page, t);
        setContentView(scroll);
        if (settings) {
            scroll.post(() -> scroll.scrollTo(0, scrollY));
            scroll.getViewTreeObserver().addOnScrollChangedListener(() -> { if (settings) scrollY = scroll.getScrollY(); });
        }
    }

    // ---------- 홈 ----------
    private void home(LinearLayout page, TimerState t) {
        page.addView(ui.text(d == Design.TICKS ? "몇 분 잴까요?" : d == Design.CAPSULE ? "내 타이머" : "폴드 링", 28, d.text, true));
        if (OverlayService.instance == null)
            page.addView(ui.button("카메라 링이 꺼져 있어요. 켜기", 16, d.accent, d.onAccent, v -> askEnable()), ui.line(56, 16));
        boolean idle = t.status == TimerState.IDLE;
        String update = Updater.ready(this);
        if (update != null && idle) {
            page.addView(ui.button("새 버전 " + update + " 설치", 16, d.card, d.text, v -> Updater.manual(this)), ui.line(56, 10));
            if (!Updater.message.isEmpty()) page.addView(ui.text(Updater.message, 14, d.sub, false), ui.line(-1, 6));
        }

        if (d == Design.SINGLE) {
            LinearLayout tabs = ui.row();
            tabs.setBackground(ui.round(d.card, 22));
            tabs.setPadding(ui.dp(4), ui.dp(4), ui.dp(4), ui.dp(4));
            tabs.addView(ui.button("타이머", 16, timerTab ? d.bg : d.card, d.text, v -> { timerTab = true; render(); }), ui.cell(48, 1, 0));
            tabs.addView(ui.button("배터리", 16, timerTab ? d.card : d.bg, d.text, v -> { timerTab = false; render(); }), ui.cell(48, 1, 4));
            page.addView(tabs, ui.line(-1, 20));
        }
        if (d == Design.SINGLE || d == Design.DOUBLE || d == Design.TICKS) {
            hero = new HeroView(this, d);
            hero.battery = battery(); hero.timerTab = timerTab; hero.minutes = dial;
            live.add(hero);
            page.addView(hero, ui.line(d == Design.TICKS ? 300 : 236, 24));
        }
        if (d == Design.DOUBLE) {
            LinearLayout r = ui.row();
            r.addView(number("타이머", Store.timerColor(this), TimerState.format(t.left(TimerControl.now())), true), ui.cell(-1, 1, 0));
            r.addView(number("배터리", Store.batteryColor(this), Math.round(battery() * 100) + "%", false), ui.cell(-1, 1, 12));
            page.addView(r, ui.line(-1, 18));
        }
        if (d == Design.UNFOLD || (d == Design.CAPSULE && !idle)) {
            LinearLayout box = ui.column();
            box.setBackground(ui.round(idle ? d.card : d.accent, 24));
            box.setPadding(ui.dp(22), ui.dp(18), ui.dp(22), ui.dp(18));
            int fg = idle ? d.text : d.onAccent;
            if (idle) {
                box.addView(ui.text("배터리", 16, fg, false));
                box.addView(ui.text(Math.round(battery() * 100) + "%", 56, fg, true));
            } else {
                box.addView(ui.text(HeroView.state(t), 16, fg, false));
                TextView clock = ui.text(TimerState.format(t.left(TimerControl.now())), 56, fg, true);
                live.add(clock);
                box.addView(clock);
            }
            page.addView(box, ui.line(-1, 20));
        }

        if (!idle) page.addView(controls(t, d.accent, d.onAccent, d.card, d.text, 60, 18), ui.line(-1, 20));
        if (idle && d == Design.TICKS)
            page.addView(ui.button("시작", 22, d.text, d.accent, v -> TimerControl.start(this, "타이머", hero.minutes)), ui.line(68, 20));

        page.addView(ui.text("바로 시작", 16, d.sub, false), ui.line(-1, 24));
        presets(page);
        page.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1));
        LinearLayout foot = ui.row();
        foot.addView(ui.button("타이머 추가", 16, d.card, d.text, v -> addPreset()), ui.cell(56, 1, 0));
        foot.addView(ui.button("디자인과 설정", 16, d.card, d.text, v -> { settings = true; scrollY = 0; render(); }), ui.cell(56, 1, 10));
        page.addView(foot, ui.line(-1, 24));
    }
    private View number(String name, int color, String value, boolean isLive) {
        LinearLayout l = ui.column();
        l.addView(ui.text(name, 15, color, true));
        TextView t = ui.text(value, 36, d.text, true);
        if (isLive) live.add(t);
        l.addView(t);
        return l;
    }
    private LinearLayout controls(TimerState t, int main, int onMain, int other, int onOther, int h, float sp) {
        LinearLayout r = ui.row();
        boolean ended = t.status == TimerState.ENDED;
        String first = ended ? "끄기" : t.status == TimerState.PAUSED ? "계속" : "일시정지";
        r.addView(ui.button(first, sp, main, onMain, v -> { if (ended) TimerControl.stop(this); else TimerControl.toggle(this); }), ui.cell(h, 1.4f, 0));
        r.addView(ui.button(ended ? "1분 더" : "1분 추가", sp - 1, other, onOther, v -> TimerControl.addMinute(this)), ui.cell(h, 1.1f, 8));
        if (!ended) r.addView(ui.button("종료", sp - 1, other, onOther, v -> TimerControl.stop(this)), ui.cell(h, 0.9f, 8));
        return r;
    }
    private void presets(LinearLayout page) {
        List<Store.Preset> list = Store.presets(this);
        int columns = d == Design.CAPSULE ? 1 : d == Design.UNFOLD ? 2 : 4;
        int height = d == Design.UNFOLD ? 84 : d == Design.CAPSULE ? 72 : 64;
        for (int i = 0; i < list.size(); i += columns) {
            LinearLayout r = ui.row();
            for (int k = 0; k < columns; k++) {
                if (i + k >= list.size()) { r.addView(new View(this), ui.cell(1, 1, k == 0 ? 0 : 8)); continue; }
                final int index = i + k;
                Store.Preset x = list.get(index);
                String s = columns == 4 ? x.minutes + "분" : columns == 2 ? x.minutes + "분\n" + x.name : x.name + "    " + x.minutes + "분";
                Button b = ui.button(s, columns == 4 ? 16 : 18, d.card, d.text, v -> TimerControl.start(this, x.name, x.minutes));
                b.setContentDescription(x.name + " " + x.minutes + "분 시작");
                b.setOnLongClickListener(v -> { removePreset(index); return true; });
                r.addView(b, ui.cell(height, 1, k == 0 ? 0 : 8));
            }
            page.addView(r, ui.line(-1, 8));
        }
    }
    private void addPreset() {
        LinearLayout box = ui.column();
        box.setPadding(ui.dp(24), ui.dp(8), ui.dp(24), 0);
        EditText name = new EditText(this), min = new EditText(this);
        name.setHint("이름 (예: 모둠 활동)");
        name.setSingleLine();
        name.setFilters(new InputFilter[]{new InputFilter.LengthFilter(12)});
        min.setHint("분 (1~300)");
        min.setInputType(InputType.TYPE_CLASS_NUMBER);
        min.setFilters(new InputFilter[]{new InputFilter.LengthFilter(3)});
        box.addView(name); box.addView(min);
        AlertDialog a = new AlertDialog.Builder(this).setTitle("타이머 추가").setView(box)
                .setPositiveButton("저장", null).setNegativeButton("취소", null).create();
        a.show();
        a.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String raw = min.getText().toString();
            int m = raw.isEmpty() ? 0 : Integer.parseInt(raw);
            if (m < 1 || m > 300) { min.setError("1에서 300 사이로 적어 주세요"); return; }
            String n = name.getText().toString().trim();
            List<Store.Preset> list = Store.presets(this);
            list.add(new Store.Preset(n.isEmpty() ? m + "분 타이머" : n, m));
            Store.savePresets(this, list);
            a.dismiss();
            render();
        });
    }
    private void removePreset(int index) {
        List<Store.Preset> list = Store.presets(this);
        if (index >= list.size()) return;
        new AlertDialog.Builder(this).setTitle("'" + list.get(index).name + "' 타이머를 삭제할까요?")
                .setPositiveButton("삭제", (x, y) -> { list.remove(index); Store.savePresets(this, list); render(); })
                .setNegativeButton("취소", null).show();
    }
    private void askEnable() {
        new AlertDialog.Builder(this).setTitle("카메라 링 켜기")
                .setMessage("상태 표시줄 위에 그리려면 접근성 권한이 필요합니다.\n\n1. 접근성 > 설치된 앱 > '폴드 링 표시'를 켭니다.\n2. '제한된 설정'이라고 나오면 앱 정보 > 오른쪽 위 점 3개 > '제한된 설정 허용'을 누른 뒤 다시 켭니다.\n\n화면 내용은 읽지 않고, 인터넷은 업데이트 확인에만 씁니다.")
                .setPositiveButton("접근성 열기", (x, y) -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)))
                .setNeutralButton("앱 정보", (x, y) -> startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))))
                .setNegativeButton("닫기", null).show();
    }
    private float battery() {
        Intent i = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (i == null) return 1;
        return i.getIntExtra(BatteryManager.EXTRA_LEVEL, 100) / (float) Math.max(1, i.getIntExtra(BatteryManager.EXTRA_SCALE, 100));
    }

    // ---------- 펼친 화면 큰 타이머 ----------
    private View bigTimer(TimerState t) {
        FrameLayout f = new FrameLayout(this);
        f.setBackgroundColor(d.accent);
        BigTimerView v = new BigTimerView(this, d, ui.dp(150));
        live.add(v);
        f.addView(v, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
        LinearLayout top = ui.row();
        top.addView(ui.text(t.status == TimerState.RUNNING ? t.label : HeroView.state(t), 26, d.onAccent, true), ui.cell(-1, 1, 0));
        top.addView(ui.button("설정", 17, 0x1A000000, d.onAccent, x -> { settings = true; scrollY = 0; render(); }), new LinearLayout.LayoutParams(ui.dp(84), ui.dp(48)));
        FrameLayout.LayoutParams a = new FrameLayout.LayoutParams(Ui.MATCH, Ui.WRAP, Gravity.TOP);
        a.setMargins(ui.dp(48), ui.dp(42), ui.dp(48), 0);
        f.addView(top, a);
        FrameLayout.LayoutParams b = new FrameLayout.LayoutParams(Ui.MATCH, Ui.WRAP, Gravity.BOTTOM);
        b.setMargins(ui.dp(48), 0, ui.dp(48), ui.dp(48));
        f.addView(controls(t, d.onAccent, d.accent, 0x26000000, d.onAccent, 84, 24), b);
        return f;
    }

    // ---------- 설정 ----------
    private void settings(LinearLayout page) {
        LinearLayout head = ui.row();
        head.addView(ui.text("디자인과 설정", 26, d.text, true), ui.cell(-1, 1, 0));
        head.addView(ui.button("닫기", 16, d.card, d.text, v -> onBackPressed()), new LinearLayout.LayoutParams(ui.dp(76), ui.dp(48)));
        page.addView(head);

        section(page, "디자인");
        for (Design x : Design.values()) page.addView(designCard(x), ui.line(84, 10));

        section(page, "링 색");
        colors(page, "배터리", Store.COLOR_B, d.battery);
        colors(page, "타이머", Store.COLOR_T, d.timer);

        section(page, "링 굵기");
        SeekBar bar = new SeekBar(this);
        bar.setMax(5);
        bar.setProgress(Store.p(this).getInt(Store.THICK, 3) - 1);
        bar.setContentDescription("링 굵기");
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(d.accent));
        bar.setThumbTintList(android.content.res.ColorStateList.valueOf(d.accent));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int v, boolean user) { if (user) put(Store.THICK, v + 1); }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { }
        });
        page.addView(bar, ui.line(48, 4));

        display(page);

        DisplayMetrics m = new DisplayMetrics();
        getWindowManager().getDefaultDisplay().getRealMetrics(m);
        boolean main = OverlayService.isMain(m);
        boolean tall = main && m.heightPixels > m.widthPixels;
        String k = tall ? "p_" : main ? "m_" : "c_";
        section(page, tall ? "링 위치 (펼친 세로 화면)" : main ? "링 위치 (펼친 화면)" : "링 위치 (접은 화면)");
        String hint = OverlayService.instance == null ? "먼저 카메라 링을 켜 주세요."
                : OverlayService.instance.holeFound ? "카메라 위치를 자동으로 찾았습니다. 어긋날 때만 맞추세요. 길게 누르면 10칸씩 움직입니다."
                : "카메라 구멍을 자동으로 찾지 못했습니다. 링이 안 보이면 아래 '카메라를 못 찾아도 표시'를 켜고 위치를 맞추세요.";
        page.addView(ui.text(hint, 14, d.sub, false), ui.line(-1, 4));
        stepper(page, "좌우", k + "x", "왼쪽", "오른쪽");
        stepper(page, "위아래", k + "y", "위", "아래");
        stepper(page, "크기", k + "r", "작게", "크게");
        page.addView(ui.button("위치 되돌리기", 16, d.card, d.text, v -> {
            SharedPreferences.Editor e = Store.p(this).edit().remove(k + "x").remove(k + "y").remove(k + "r");
            // 세로 화면에서 기준 방향까지 지우면 카메라 위치를 계산할 수 없으므로 가로 화면에서만 지운다.
            if (main && !tall) e.remove(Store.UPRIGHT);
            e.apply();
            render();
        }), ui.line(52, 10));

        if (OverlayService.instance != null)
            page.addView(ui.text("진단: " + OverlayService.instance.info, 12, d.sub, false), ui.line(-1, 10));

        section(page, "동작");
        toggle(page, "펼친 화면에서 큰 타이머", Store.BIG);
        toggle(page, "펼치면 큰 타이머 자동으로 열기", Store.AUTO_OPEN);
        toggle(page, "영상 등 전체 화면에서 링 숨기기", Store.HIDE_FULL);
        toggle(page, "접은 가로 화면에서 링 숨기기", Store.HIDE_LAND);
        toggle(page, "카메라를 못 찾아도 표시", Store.FORCE);
        toggle(page, "끝나면 소리", Store.SOUND);
        toggle(page, "끝나면 진동", Store.VIBRATE);
        section(page, "업데이트");
        page.addView(ui.text("지금 버전 " + Updater.self(this).versionName, 15, d.sub, false), ui.line(-1, 4));
        toggle(page, "자동 업데이트", Updater.AUTO);
        page.addView(ui.button("지금 확인", 16, d.card, d.text, v -> Updater.manual(this)), ui.line(52, 6));
        if (!Updater.message.isEmpty()) page.addView(ui.text(Updater.message, 15, d.text, false), ui.line(-1, 8));
        page.addView(ui.text("타이머 버튼을 길게 누르면 삭제할 수 있습니다.", 14, d.sub, false), ui.line(-1, 20));
    }
    // ---------- 설정: 표시 ----------
    private void display(LinearLayout page) {
        section(page, "표시할 내용");
        page.addView(ui.text("겹치면 타이머, 수업, 음악, 배터리 순으로 하나만 보여 줍니다. 알림은 그 위에 잠깐 반짝입니다.", 14, d.sub, false), ui.line(-1, 4));
        toggle(page, "수업 시간", Store.CLASS, () -> { if (Store.p(this).getString(Store.SCHEDULE, "").isEmpty()) editSchedule(); });
        page.addView(ui.button("수업 시간표 입력", 16, d.card, d.text, v -> editSchedule()), ui.line(52, 4));
        toggle(page, "새 알림", Store.NOTIFY, this::askListener);
        toggle(page, "음악 진행", Store.MUSIC, this::askListener);
        if ((Store.on(this, Store.NOTIFY) || Store.on(this, Store.MUSIC)) && !RingListener.allowed(this))
            page.addView(ui.button("알림 접근 권한이 필요해요. 켜기", 16, d.accent, d.onAccent, v -> askListener()), ui.line(56, 6));
        if (d == Design.DOUBLE) toggle(page, "수업·음악에도 배터리 함께 (두 겹)", Store.WITH_BATTERY);

        section(page, "표시 방식");
        String[] names = {"링 옆 숫자: 끄기", "링 옆 숫자: 충전 중에만", "링 옆 숫자: 항상"};
        int n = Math.max(0, Math.min(2, Store.p(this).getInt(Store.NUMBER, 1)));
        page.addView(ui.button(names[n], 16, d.card, d.text, v -> { put(Store.NUMBER, (n + 1) % 3); render(); }), ui.line(52, 8));
        toggle(page, "배터리 잔량에 따라 색 바꾸기", Store.LEVEL);
        toggle(page, "충전 중 움직임", Store.CHARGE);
        toggle(page, "부드러운 움직임", Store.SMOOTH);
        toggle(page, "그라데이션과 빛", Store.GLOW);
        if (OverlayService.instance != null)
            page.addView(ui.button("카메라 링에서 미리보기", 16, d.accent, d.onAccent, v -> OverlayService.instance.preview()), ui.line(56, 8));
    }
    private void editSchedule() {
        EditText box = new EditText(this);
        String saved = Store.p(this).getString(Store.SCHEDULE, "");
        box.setText(saved.isEmpty() ? Store.EXAMPLE : saved);
        box.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        box.setMinLines(8);
        box.setGravity(Gravity.TOP);
        FrameLayout wrap = new FrameLayout(this);
        wrap.setPadding(ui.dp(20), ui.dp(4), ui.dp(20), 0);
        wrap.addView(box);
        AlertDialog a = new AlertDialog.Builder(this).setTitle("수업 시간표 (월~금)")
                .setMessage("예시입니다. 우리 학교 시간에 맞게 고쳐 주세요. 사이 시간은 '쉬는 시간'으로 표시됩니다.")
                .setView(wrap).setPositiveButton("저장", null).setNegativeButton("취소", (x, y) -> render()).create();
        a.show();
        a.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String text = box.getText().toString().trim();
            try {
                boolean empty = Schedule.parse(text).isEmpty();
                Store.p(this).edit().putString(Store.SCHEDULE, text).putBoolean(Store.CLASS, !empty).apply();
                a.dismiss();
                render();
            } catch (IllegalArgumentException e) { box.setError(e.getMessage()); }
        });
    }
    private void askListener() {
        if (RingListener.allowed(this)) return;
        new AlertDialog.Builder(this).setTitle("알림 접근 권한")
                .setMessage("새 알림의 색과 음악 진행률을 표시하는 데 필요합니다. 목록에서 '폴드 링 알림·음악'을 켜 주세요.\n\n이 권한은 알림 내용까지 볼 수 있는 권한이지만, 폴드 링은 제목과 내용을 읽거나 저장하지 않습니다.")
                .setPositiveButton("설정 열기", (x, y) -> startActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")))
                .setNegativeButton("닫기", null).show();
    }
    private void section(LinearLayout page, String s) { page.addView(ui.text(s, 18, d.text, true), ui.line(-1, 28)); }

    private void put(String key, int v) { Store.p(this).edit().putInt(key, v).apply(); }

    private View designCard(Design x) {
        boolean on = x == d;
        LinearLayout r = ui.row();
        r.setPadding(ui.dp(14), 0, ui.dp(16), 0);
        android.graphics.drawable.GradientDrawable g = ui.round(d.card, 20);
        if (on) g.setStroke(ui.dp(3), d == Design.TICKS ? d.text : d.accent);
        r.setBackground(g);
        RingPainter painter = new RingPainter();
        View icon = new View(this) {
            @Override protected void onDraw(Canvas c) {
                float s = getResources().getDisplayMetrics().density, cy = getHeight() / 2f, cx = getWidth() / 2f;
                android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
                p.setColor(0xFF000000);
                if (x == Design.CAPSULE) c.drawRoundRect(0, cy - 17 * s, getWidth(), cy + 17 * s, 17 * s, 17 * s, p);
                else if (x == Design.UNFOLD) {
                    p.setColor(x.accent);
                    c.drawRoundRect(2 * s, cy - 26 * s, getWidth() - 2 * s, cy + 26 * s, 8 * s, 8 * s, p);
                    p.setColor(x.onAccent); p.setTextSize(20 * s); p.setTextAlign(android.graphics.Paint.Align.CENTER);
                    p.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
                    c.drawText("12:40", cx, cy + 7 * s, p);
                    return;
                }
                float hole = x == Design.CAPSULE ? 8 * s : 11 * s;
                p.setColor(x == Design.CAPSULE ? 0xFF2A302D : 0xFF000000);
                c.drawCircle(cx, cy, hole, p);
                painter.draw(c, x, cx, cy, hole, x == Design.CAPSULE ? 3 * s : 4 * s, 2 * s, 0.72f, x == Design.SINGLE ? -1 : 0.63f, x.battery, x.timer, 16);
            }
        };
        r.addView(icon, new LinearLayout.LayoutParams(ui.dp(72), ui.dp(60)));
        LinearLayout words = ui.column();
        words.addView(ui.text(x.title, 17, d.text, true));
        words.addView(ui.text(x.note, 14, d.sub, false));
        r.addView(words, ui.cell(-1, 1, 14));
        if (on) r.addView(ui.text("사용 중", 14, d.text, true));
        r.setClickable(true); r.setFocusable(true);
        r.setContentDescription(x.title + ", " + x.note + (on ? ", 사용 중" : ""));
        r.setOnClickListener(v -> { Store.setDesign(this, x); render(); });
        return r;
    }
    private void colors(LinearLayout page, String name, String key, int standard) {
        int now = Store.p(this).getInt(key, 0);
        int[] all = {0, 0xFF2F7BFF, 0xFF00C26E, 0xFFFFC400, 0xFFFF6A00, 0xFFF0186C, 0xFFFFFFFF};
        String[] names = {"디자인 기본색", "파랑", "초록", "노랑", "주황", "분홍", "흰색"};
        page.addView(ui.text(name, 15, d.sub, false), ui.line(-1, 10));
        LinearLayout r = ui.row();
        for (int i = 0; i < all.length; i++) {
            int value = all[i], shown = value == 0 ? standard : value;
            Button b = ui.button(value == 0 ? "기본" : now == value ? "✓" : "", 12, shown, Ui.on(shown), v -> { put(key, value); render(); });
            android.graphics.drawable.GradientDrawable g = ui.round(shown, 22);
            g.setStroke(ui.dp(now == value ? 4 : 1), now == value ? d.text : 0x66808080);
            b.setBackground(g);
            b.setPadding(0, 0, 0, 0);
            b.setContentDescription(name + " " + names[i] + (now == value ? ", 선택됨" : ""));
            r.addView(b, ui.cell(44, 1, i == 0 ? 0 : 6));
        }
        page.addView(r, ui.line(-1, 6));
    }
    private void stepper(LinearLayout page, String name, String key, String less, String more) {
        LinearLayout r = ui.row();
        TextView value = ui.text(name + " " + Store.p(this).getInt(key, 0), 16, d.text, false);
        r.addView(value, ui.cell(-1, 1, 0));
        String[] s = {less, more};
        for (int i = 0; i < 2; i++) {
            int sign = i == 0 ? -1 : 1;
            Button b = ui.button(s[i], 16, d.card, d.text, v -> step(value, name, key, sign));
            b.setOnLongClickListener(v -> { step(value, name, key, sign * 10); return true; });
            r.addView(b, new LinearLayout.LayoutParams(ui.dp(84), ui.dp(48)));
            if (i == 0) r.addView(new View(this), new LinearLayout.LayoutParams(ui.dp(8), 1));
        }
        page.addView(r, ui.line(-1, 8));
    }
    private void step(TextView value, String name, String key, int by) {
        SharedPreferences p = Store.p(this);
        int v = Math.max(-2000, Math.min(2000, p.getInt(key, 0) + by));
        p.edit().putInt(key, v).apply();
        value.setText(name + " " + v);
    }
    private void toggle(LinearLayout page, String name, String key) { toggle(page, name, key, null); }
    private void toggle(LinearLayout page, String name, String key, Runnable whenOn) {
        Switch s = new Switch(this);
        s.setText(name); s.setTextSize(16); s.setTextColor(d.text);
        s.setChecked(Store.on(this, key));
        int[][] states = {{android.R.attr.state_checked}, {}};
        s.getThumbDrawable().mutate().setTintList(new android.content.res.ColorStateList(states, new int[]{d.accent, 0xFF9AA0A8}));
        s.getTrackDrawable().mutate().setTintList(new android.content.res.ColorStateList(states, new int[]{d.accent, 0xFF9AA0A8}));
        s.setOnCheckedChangeListener((v, on) -> {
            Store.p(this).edit().putBoolean(key, on).apply();
            if (on && whenOn != null) whenOn.run();
        });
        page.addView(s, ui.line(52, 2));
    }
}
