package kr.foldring.app;

import android.Manifest;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.RingtoneManager;
import android.net.Uri;
import android.provider.Settings;
import android.text.InputType;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** 설정 화면. 첫 화면에서 묶음을 고르면 그 묶음만 보여 준다. */
final class SettingsUi {
    static String page = "", scope = "";
    private final MainActivity a;
    private final Ui ui;
    private final Design d;
    private final SharedPreferences p;

    SettingsUi(MainActivity a, Ui ui, Design d) { this.a = a; this.ui = ui; this.d = d; p = Store.p(a); }

    /** 첫 화면에 바로 보이는 묶음. 나머지는 '고급' 안에 있다. */
    private static boolean basic(String key) { return java.util.Arrays.asList("look", "show", "timer", "pos").contains(key); }
    /** 뒤로 갈 때 돌아갈 화면 */
    static String parent() { return page.equals("more") || basic(page) ? "" : "more"; }

    void show(LinearLayout v) {
        String[][] menu = {{"look", "디자인과 색", "디자인 5종, 링 모양 11종, 움직임, 색, 굵기"}, {"show", "표시할 내용", "수업, 알림, 음악, 배터리"},
            {"side", "링 옆 정보", "시각, 날짜, 신호, 온도, D-day 등 18가지"}, {"touch", "누르기 동작", "누르기, 길게 누르기, 밀기"},
            {"dyn", "동적 링", "음악, 알림, 충전, 볼륨을 펼쳐서 알림"}, {"pos", "링 위치", "카메라에 맞추기"}, {"hide", "숨기기와 밤", "화면별, 앱별, 전체 화면, 밤에 어둡게"},
            {"timer", "타이머", "큰 타이머, 소리, 진동, 손전등"}, {"widget", "홈 화면 위젯", "배터리 링, 시계, 달력"},
            {"icons", "휴대폰 아이콘 숨기기", "상태 표시줄의 기본 아이콘"}, {"data", "백업과 업데이트", "버전 " + Updater.self(a).versionName}};
        String title = page.equals("more") ? "고급" : "설정";
        String update = Updater.ready(a);
        for (String[] m : menu) if (m[0].equals(page)) title = m[1];
        LinearLayout head = ui.row();
        head.addView(ui.text(title, 26, d.text, true), ui.cell(-1, 1, 0));
        head.addView(ui.button(page.isEmpty() ? "닫기" : "뒤로", 16, d.card, d.text, x -> a.onBackPressed()), new LinearLayout.LayoutParams(ui.dp(76), ui.dp(48)));
        v.addView(head);
        switch (page) {
            case "look": look(v); break;
            case "show": contents(v); break;
            case "side": side(v); break;
            case "touch": touch(v); break;
            case "dyn": dynamic(v); break;
            case "pos": position(v); break;
            case "hide": hide(v); break;
            case "timer": timer(v); break;
            case "widget": widget(v); break;
            case "icons": icons(v); break;
            case "data": data(v); break;
            default:
                boolean more = page.equals("more");
                List<String[]> rows = new java.util.ArrayList<>();
                for (String k : more ? new String[]{"side", "dyn", "touch", "hide", "widget", "icons", "data"} : new String[]{"look", "show", "timer", "pos"})
                    for (String[] m : menu) if (m[0].equals(k)) rows.add(m);
                if (!more) rows.add(new String[]{"more", "고급", update == null ? "옆 정보, 동적 링, 동작, 숨기기, 위젯, 백업, 업데이트" : "새 버전 " + update + "이 있습니다"});
                for (String[] m : rows) {
                    LinearLayout r = ui.column();
                    r.setGravity(Gravity.CENTER_VERTICAL);
                    r.setBackground(ui.round(d.card, 20));
                    r.setPadding(ui.dp(18), 0, ui.dp(18), 0);
                    r.addView(ui.text(m[1], 17, d.text, true));
                    r.addView(ui.text(m[2], 14, d.sub, false));
                    r.setClickable(true); r.setFocusable(true);
                    r.setContentDescription(m[1] + ", " + m[2]);
                    r.setOnClickListener(x -> { page = m[0]; a.top(); });
                    v.addView(r, ui.line(74, m == rows.get(0) ? 22 : 10));
                }
        }
    }

    // ---------- 화면마다 다르게 ----------
    private static boolean look(String key) {
        return key.startsWith("side") || java.util.Arrays.asList("design", Store.THICK, Store.SHAPE, Store.MOTION, Store.GLOW, Store.SMOOTH, Store.OUTLINE, Store.COLOR_B, Store.COLOR_T).contains(key);
    }
    /** 저장할 이름과 읽을 이름. 고치는 화면에 따로 둔 값이 없으면 기본값을 보여 준다. */
    private String wk(String key) { return look(key) ? key + scope : key; }
    private String rk(String key) { return p.contains(wk(key)) ? wk(key) : key; }
    private Design current() { return Design.values()[Math.max(0, Math.min(4, p.getInt(rk("design"), Design.UNFOLD.ordinal())))]; }

    private void scopes(LinearLayout v) {
        boolean screen = Store.on(a, Store.SPLIT_SCREEN), home = Store.on(a, Store.SPLIT_HOME);
        toggle(v, "접은 화면과 펼친 화면을 다르게", Store.SPLIT_SCREEN, null);
        toggle(v, "홈 화면과 앱을 다르게", Store.SPLIT_HOME, null);
        java.util.LinkedHashMap<String, String> m = new java.util.LinkedHashMap<>();
        m.put("", !screen && !home ? "모든 화면" : (screen ? "접은 화면" : "") + (screen && home ? ", " : "") + (home ? "앱" : ""));
        if (screen) m.put("@m", home ? "펼친 화면, 앱" : "펼친 화면");
        if (home) m.put("@h", screen ? "접은 화면, 홈" : "홈 화면");
        if (screen && home) m.put("@m@h", "펼친 화면, 홈");
        if (!m.containsKey(scope)) scope = "";
        if (m.size() == 1) return;
        String[] keys = m.keySet().toArray(new String[0]), names = m.values().toArray(new String[0]);
        int now = java.util.Arrays.asList(keys).indexOf(scope);
        v.addView(ui.button("지금 고치는 화면: " + names[now], 16, d.accent, d.onAccent, x -> new AlertDialog.Builder(a).setTitle("고칠 화면").setSingleChoiceItems(names, now, (q, i) -> { q.dismiss(); scope = keys[i]; a.render(); }).setNegativeButton("취소", null).show()), ui.line(56, 8));
        if (!scope.isEmpty()) button(v, "이 화면만의 설정 지우기", () -> {
            SharedPreferences.Editor e = p.edit();
            for (String k : p.getAll().keySet()) if (k.endsWith(scope) && look(k.substring(0, k.length() - scope.length()))) e.remove(k);
            e.apply();
            a.render();
        });
    }

    // ---------- 묶음 ----------
    private void look(LinearLayout v) {
        v.addView(new PreviewView(a, new PreviewView.Look() {
            @Override public int number(String key, int def) { return p.getInt(rk(key), def); }
            @Override public boolean on(String key) { return p.getBoolean(rk(key), Store.initial(key)); }
            @Override public Design design() { return current(); }
        }), ui.line(150, 18));
        preview(v);
        scopes(v);
        section(v, "디자인");
        for (Design x : Design.values()) v.addView(card(x), ui.line(84, 10));
        section(v, "링 모양과 움직임");
        pick(v, "링 모양", Store.SHAPE, RingPainter.SHAPES, 0);
        pick(v, "움직이는 링", Store.MOTION, RingPainter.MOTIONS, 0);
        note(v, "움직이는 링은 화면이 켜져 있는 동안 배터리를 조금 더 씁니다. 절전 모드와 밤에는 멈춥니다.");
        toggle(v, "그라데이션과 빛 (기본 모양)", Store.GLOW);
        toggle(v, "부드러운 움직임", Store.SMOOTH);
        toggle(v, "링에 테두리", Store.OUTLINE);
        section(v, "링 굵기");
        seek(v, "링 굵기", Store.THICK, 1, 6, 3);
        section(v, "링 색");
        colors(v, "배터리", Store.COLOR_B, current().battery);
        colors(v, "타이머", Store.COLOR_T, current().timer);
        toggle(v, "밝은 배경에서 색을 진하게", Store.AUTO_COLOR);
        note(v, "홈에서는 배경 화면의 색, 앱에서는 다크 모드 여부로 판단합니다. 화면을 캡처해서 확인하지는 않으므로 앱에 따라 맞지 않을 수 있습니다. 그런 앱은 아래에서 색을 정하세요.");
        button(v, "앱별 색 추가", this::addAppColor);
        JSONObject own = Store.appColors(a);
        for (java.util.Iterator<String> i = own.keys(); i.hasNext(); ) {
            String pkg = i.next();
            v.addView(ui.button(appName(pkg) + " (눌러서 삭제)", 16, own.optInt(pkg), Ui.on(own.optInt(pkg)), x -> { own.remove(pkg); p.edit().putString(Store.APP_COLORS, own.toString()).apply(); a.render(); }), ui.line(52, 8));
        }
    }
    private void contents(LinearLayout v) {
        note(v, "겹치면 타이머, 수업, 음악, 배터리 순으로 하나만 보여 줍니다. 알림은 그 위에 잠깐 반짝입니다.");
        preview(v);
        section(v, "링에 표시");
        toggle(v, "수업 시간", Store.CLASS, () -> { if (p.getString(Store.SCHEDULE, "").isEmpty()) editSchedule(); });
        button(v, "수업 시간표 입력", this::editSchedule);
        toggle(v, "새 알림 반짝임", Store.NOTIFY, this::askListener);
        toggle(v, "음악 진행", Store.MUSIC, this::askListener);
        needListener(v, Store.NOTIFY, Store.MUSIC);
        if (d == Design.DOUBLE) toggle(v, "수업·음악에도 배터리 함께 (두 겹)", Store.WITH_BATTERY);
        section(v, "배터리");
        pick(v, "링 옆 숫자", Store.NUMBER, new String[]{"끄기", "충전 중에만", "항상"}, 1);
        toggle(v, "잔량에 따라 색 바꾸기", Store.LEVEL);
        toggle(v, "충전 중 움직임", Store.CHARGE);
    }
    private void side(LinearLayout v) {
        note(v, "고른 정보를 링의 왼쪽이나 오른쪽에 적습니다. 자리가 모자라면 뒤쪽 항목부터 빠집니다. 휴대폰 아이콘과 겹치면 '휴대폰 아이콘 숨기기'를 쓰세요.");
        scopes(v);
        section(v, "정보");
        for (int i = 0; i < Status.KEYS.length; i++) {
            String key = Status.KEYS[i];
            pick(v, Status.NAMES[i], "side_" + key, new String[]{"안 보임", "왼쪽", "오른쪽"}, 0, () -> {
                if (p.getInt(rk("side_" + key), 0) == 0) return;
                if (key.equals("rec")) askListener();
                if (key.equals("sim2")) askPhone();
                if (key.equals("event") && !Status.calendarAllowed(a)) a.requestPermissions(new String[]{Manifest.permission.READ_CALENDAR}, MainActivity.CALENDAR);
                if (key.equals("noti")) askListener();
                if (key.equals("text") && p.getString(Store.MY_TEXT, "").isEmpty()) ask("내가 쓴 글", Store.MY_TEXT, "예: 3학년 2반", false);
                if (key.equals("dday") && p.getString(Store.DDAY, "").isEmpty()) dday();
                if (key.equals("lesson") && p.getString(Store.SCHEDULE, "").isEmpty()) editSchedule();
            });
        }
        section(v, "꾸미기");
        button(v, "내가 쓴 글 바꾸기", () -> ask("내가 쓴 글", Store.MY_TEXT, "예: 3학년 2반", false));
        button(v, "D-day 바꾸기", this::dday);
        v.addView(ui.text("글자 크기", 15, d.sub, false), ui.line(-1, 12));
        seek(v, "글자 크기", "sideSize", 9, 20, 13);
        toggle(v, "글자 뒤에 검은 배경", Store.SIDE_BG);
        toggle(v, "재생 중 앨범 표지", Store.ALBUM, this::askListener);
        if (!Net.allowed(a)) button(v, "모바일 신호에 5G·LTE 표시 (전화 권한)", this::askPhone);
    }
    private void askPhone() { if (!Net.allowed(a)) a.requestPermissions(new String[]{Manifest.permission.READ_PHONE_STATE}, MainActivity.CALENDAR); }
    private void addAppColor() {
        Map<String, String> all = apps();
        String[] ids = all.keySet().toArray(new String[0]);
        new AlertDialog.Builder(a).setTitle("색을 정할 앱").setItems(all.values().toArray(new String[0]), (x, i) -> chooseColor(all.get(ids[i]), Store.batteryColor(a), c -> {
            try { p.edit().putString(Store.APP_COLORS, Store.appColors(a).put(ids[i], c).toString()).apply(); } catch (JSONException e) { say("저장하지 못했습니다."); }
        })).setNegativeButton("취소", null).show();
    }
    private void touch(LinearLayout v) {
        note(v, "링 자리를 만졌을 때 할 일을 고릅니다. 모두 '없음'이면 링이 손길을 받지 않습니다. 아래로 밀기는 알림 창 열기가 기본입니다.");
        for (int i = 0; i < Actions.GESTURES.length; i++) {
            String g = Actions.GESTURES[i];
            int now = Actions.get(a, g);
            String name = Actions.GESTURE_NAMES[i], label = Actions.NAMES[now];
            if (now == Actions.APP) label = appName(p.getString("app_" + g, ""));
            row(v, name, label, () -> new AlertDialog.Builder(a).setTitle(name).setSingleChoiceItems(Actions.NAMES, now, (x, w) -> {
                x.dismiss();
                p.edit().putInt("act_" + g, w).apply();
                if (w == Actions.APP) pickApp(g); else a.render();
            }).setNegativeButton("취소", null).show());
        }
    }
    private void dynamic(LinearLayout v) {
        note(v, "소식이 있을 때 링이 옆으로 펼쳐져 잠깐 알려 줍니다. 누르면 열리고, 옆으로 밀면 접힙니다.");
        toggle(v, "동적 링 사용", Store.DYN);
        section(v, "알릴 내용");
        toggle(v, "음악이 바뀔 때", Store.EV_MUSIC, this::askListener);
        toggle(v, "재생하는 동안 계속 펼치기", Store.MUSIC_KEEP);
        toggle(v, "새 알림의 제목과 내용", Store.EV_NOTI, this::askListener);
        note(v, "켜면 알림의 제목과 내용을 읽어 화면에 잠깐 띄웁니다. 저장하거나 보내지 않으며, 잠긴 화면에서는 앱 이름만 나옵니다. 수업 중 화면을 보여 줄 때는 꺼 두세요.");
        needListener(v, Store.EV_MUSIC, Store.EV_NOTI);
        toggle(v, "충전 시작·완료, 배터리 부족", Store.EV_POWER);
        toggle(v, "카메라·마이크 사용", Store.EV_USE);
        toggle(v, "화면 녹화 시작 (알림 접근 필요)", Store.EV_REC);
        toggle(v, "진동·방해금지·절전 바뀜", Store.EV_MODE);
        toggle(v, "소리·밝기 조절", Store.EV_LEVEL);
        if (OverlayService.instance != null)
            button(v, "동적 링 미리보기", () -> OverlayService.instance.extras.event("동적 링", "이렇게 보여요", d.accent, 0.7f, null, 4000));
    }
    private void position(LinearLayout v) {
        DisplayMetrics m = new DisplayMetrics();
        a.getWindowManager().getDefaultDisplay().getRealMetrics(m);
        boolean main = OverlayService.isMain(m), tall = main && m.heightPixels > m.widthPixels;
        String where = main ? "place_m" : "place_c";
        boolean camera = p.getInt(where, 0) == 0;
        String k = !camera ? main ? "sm_" : "sc_" : tall ? "p_" : main ? "m_" : "c_";
        section(v, tall ? "펼친 세로 화면" : main ? "펼친 화면" : "접은 화면");
        note(v, OverlayService.instance == null ? "먼저 카메라 링을 켜 주세요."
                : OverlayService.instance.holeFound ? "카메라 위치를 자동으로 찾았습니다. 어긋날 때만 맞추세요. 길게 누르면 10칸씩 움직입니다."
                : "카메라 구멍을 자동으로 찾지 못했습니다. 링이 안 보이면 아래 '카메라를 못 찾아도 표시'를 켜고 위치를 맞추세요.");
        pick(v, "링 자리", where, new String[]{"카메라 둘레", "상태 표시줄 왼쪽", "상태 표시줄 가운데", "상태 표시줄 오른쪽"}, 0);
        if (OverlayService.instance != null)
            v.addView(ui.button("손가락으로 끌어 맞추기", 16, d.accent, d.onAccent, x -> OverlayService.instance.extras.startAdjust()), ui.line(56, 8));
        stepper(v, "좌우", k + "x", "왼쪽", "오른쪽");
        stepper(v, "위아래", k + "y", "위", "아래");
        stepper(v, "크기", k + "r", "작게", "크게");
        button(v, "위치 되돌리기", () -> {
            SharedPreferences.Editor e = p.edit().remove(k + "x").remove(k + "y").remove(k + "r");
            // 세로 화면에서 기준 방향까지 지우면 카메라 위치를 계산할 수 없으므로 가로 화면에서만 지운다.
            if (main && !tall && camera) e.remove(Store.UPRIGHT);
            e.apply();
            a.render();
        });
        toggle(v, "카메라를 못 찾아도 표시", Store.FORCE);
        if (OverlayService.instance != null) v.addView(ui.text("진단: " + OverlayService.instance.info, 12, d.sub, false), ui.line(-1, 14));
    }
    private void hide(LinearLayout v) {
        section(v, "화면별");
        toggle(v, "접은 화면에서 링 표시", Store.ON_COVER);
        toggle(v, "펼친 화면에서 링 표시", Store.ON_MAIN);
        toggle(v, "접은 가로 화면에서 숨기기", Store.HIDE_LAND);
        toggle(v, "잠금 화면에서 숨기기", Store.HIDE_LOCK);
        section(v, "앱별");
        toggle(v, "영상 등 전체 화면에서 숨기기", Store.HIDE_FULL);
        if (Store.on(a, Store.HIDE_FULL) && !Settings.canDrawOverlays(a)) {
            note(v, "전체 화면인지 알아내려면 '다른 앱 위에 표시' 권한이 필요합니다. 허용하기 전에는 이 기능이 작동하지 않습니다.");
            v.addView(ui.button("권한 허용하기", 16, d.accent, d.onAccent, x -> Actions.open(a, new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + a.getPackageName())))), ui.line(56, 8));
        }
        toggle(v, "게임에서 숨기기", Store.HIDE_GAME);
        toggle(v, "영상 앱에서 숨기기", Store.HIDE_VIDEO);
        Set<String> now = p.getStringSet(Store.HIDE_APPS, Collections.emptySet());
        button(v, "숨길 앱 고르기" + (now.isEmpty() ? "" : " (" + now.size() + "개)"), this::pickHidden);
        note(v, "은행·결제 앱은 다른 창이 떠 있으면 막히는 경우가 있으니 여기에서 골라 두세요.");
        section(v, "밤에 어둡게");
        toggle(v, "밤에 링을 흐리게", Store.NIGHT);
        hour(v, "시작", Store.NIGHT_FROM, 22);
        hour(v, "끝", Store.NIGHT_TO, 7);
    }
    private void timer(LinearLayout v) {
        section(v, "큰 타이머");
        toggle(v, "펼친 화면에서 큰 타이머", Store.BIG);
        toggle(v, "펼치면 큰 타이머 자동으로 열기", Store.AUTO_OPEN);
        section(v, "끝날 때");
        toggle(v, "소리", Store.SOUND);
        button(v, "알람 소리 고르기", () -> {
            String s = p.getString(Store.RINGTONE, "");
            try {
                a.startActivityForResult(new Intent(RingtoneManager.ACTION_RINGTONE_PICKER).putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                        .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false).putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, s.isEmpty() ? null : Uri.parse(s)), MainActivity.PICK_SOUND);
            } catch (RuntimeException e) { say("소리를 고르는 화면을 열 수 없습니다."); }
        });
        toggle(v, "진동", Store.VIBRATE);
        toggle(v, "손전등 깜박임", Store.BLINK);
        note(v, "타이머 버튼을 길게 누르면 삭제할 수 있습니다. 앱 아이콘을 길게 누르거나 빠른 설정에 '폴드 링 타이머'를 추가해도 시작할 수 있습니다.");
    }
    private void widget(LinearLayout v) {
        note(v, "추가할 위젯을 고르세요. 홈 화면 빈 곳을 길게 눌러 '위젯'에서 추가할 수도 있습니다.");
        for (int i = 0; i < Widgets.ALL.length; i++) {
            Class<?> k = Widgets.ALL[i];
            button(v, Widgets.NAMES[i] + " 추가", () -> { if (!Api.pinWidget(a, k)) say("홈 화면의 '위젯'에서 폴드 링을 골라 추가해 주세요."); });
        }
        section(v, "배경 진하기");
        seek(v, "배경 진하기", Store.WIDGET_BG, 0, 100, 70);
        pick(v, "링 모양", Store.WIDGET_SHAPE, RingPainter.SHAPES, 0);
        pick(v, "시계 디자인", Store.WIDGET_STYLE, Widgets.STYLES, 0);
        pick(v, "시계 크기", Store.WIDGET_SIZE, new String[]{"작게", "보통", "크게"}, 1);
        toggle(v, "시계에 날짜 표시", Store.WIDGET_DATE);
        toggle(v, "밝은 배경과 검은 글자", Store.WIDGET_DARK);
        button(v, "위젯에 적용", () -> { Widgets.update(a); say("적용했습니다."); });
    }

    private static final String[][] ICONS = {{"battery", "배터리"}, {"wifi", "Wi-Fi"}, {"mobile", "모바일 신호"}, {"volume", "소리·진동"}, {"bluetooth", "블루투스"},
            {"alarm_clock", "알람"}, {"zen", "방해금지"}, {"nfc", "NFC"}, {"rotate", "화면 회전"}, {"location", "위치"}, {"vpn", "VPN"}, {"airplane", "비행기 모드"}, {"hotspot", "핫스팟"}, {"clock", "시계"}};
    private void icons(LinearLayout v) {
        if (a.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) != PackageManager.PERMISSION_GRANTED) {
            String command = "adb shell pm grant " + a.getPackageName() + " android.permission.WRITE_SECURE_SETTINGS";
            note(v, "이 기능은 PC에서 한 번 허용해야 합니다. 휴대폰의 개발자 옵션에서 'USB 디버깅'을 켜고 PC에 연결한 뒤, PowerShell에서 아래 명령을 실행하세요.");
            TextView t = ui.text(command, 14, d.text, false);
            t.setTextIsSelectable(true);
            t.setTypeface(Typeface.MONOSPACE);
            v.addView(t, ui.line(-1, 12));
            button(v, "명령 복사", () -> {
                ((android.content.ClipboardManager) a.getSystemService(android.content.Context.CLIPBOARD_SERVICE)).setPrimaryClip(android.content.ClipData.newPlainText("adb", command));
                say("복사했습니다.");
            });
            note(v, "PC 없이 하려면 삼성 Good Lock의 QuickStar에서 아이콘을 숨길 수 있습니다.");
            return;
        }
        note(v, "켜면 휴대폰의 그 아이콘을 숨깁니다. 기종에 따라 숨겨지지 않는 아이콘도 있습니다. 앱을 지우기 전에 '모두 다시 보이기'를 눌러 주세요.");
        String raw = Settings.Secure.getString(a.getContentResolver(), "icon_blacklist");
        Set<String> now = new TreeSet<>();
        if (raw != null) for (String s : raw.split(",")) if (!s.trim().isEmpty()) now.add(s.trim());
        for (String[] i : ICONS) {
            Switch s = plain(i[1] + " 숨기기", now.contains(i[0]));
            s.setOnCheckedChangeListener((x, on) -> { if (on) now.add(i[0]); else now.remove(i[0]); saveIcons(now); });
            v.addView(s, ui.line(52, 2));
        }
        button(v, "모두 다시 보이기", () -> { for (String[] i : ICONS) now.remove(i[0]); saveIcons(now); a.render(); });
    }
    private void saveIcons(Set<String> s) {
        try { Settings.Secure.putString(a.getContentResolver(), "icon_blacklist", s.isEmpty() ? null : String.join(",", s)); }
        catch (SecurityException e) { say("바꾸지 못했습니다. PC에서 허용했는지 확인해 주세요."); }
    }
    private void data(LinearLayout v) {
        section(v, "백업");
        note(v, "디자인, 위치, 시간표, 타이머 목록을 파일로 저장하고 불러옵니다.");
        button(v, "설정을 파일로 저장", () -> file(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/json").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE, "FoldRing-settings.json"), MainActivity.SAVE));
        button(v, "파일에서 불러오기", () -> file(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE), MainActivity.LOAD));
        section(v, "업데이트");
        note(v, "지금 버전 " + Updater.self(a).versionName);
        toggle(v, "자동 업데이트", Updater.AUTO);
        button(v, "지금 확인", () -> Updater.manual(a));
        if (!Updater.message.isEmpty()) v.addView(ui.text(Updater.message, 15, d.text, false), ui.line(-1, 8));
        section(v, "링이 멈추거나 사라질 때");
        String log = App.p(a).getString(App.LOG, "");
        if (!log.isEmpty()) {
            note(v, "마지막 오류: " + log.split("\n")[0]);
            button(v, "오류 기록 복사", () -> {
                ((android.content.ClipboardManager) a.getSystemService(android.content.Context.CLIPBOARD_SERVICE)).setPrimaryClip(android.content.ClipData.newPlainText("FoldRing", log));
                say("복사했습니다. 개발 대화에 붙여 넣어 주세요.");
            });
        }
        button(v, "링 다시 그리기", () -> { if (OverlayService.instance != null) OverlayService.instance.refresh(); else say("접근성에서 '폴드 링 표시'를 켜 주세요."); });
        button(v, "배터리 제한 풀기 (앱 정보)", () -> Actions.open(a, new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + a.getPackageName()))));
        note(v, "앱 정보 > 배터리에서 '제한 없음'을 고르면 휴대폰이 앱을 재우지 않습니다.");
    }
    private void file(Intent i, int code) {
        try { a.startActivityForResult(i, code); } catch (RuntimeException e) { say("파일을 고르는 화면을 열 수 없습니다."); }
    }

    // ---------- 결과 ----------
    void result(int code, Intent data) {
        if (code == MainActivity.PICK_SOUND) {
            Uri u = data.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI);
            if (u != null) p.edit().putString(Store.RINGTONE, u.toString()).apply();
            return;
        }
        if (data.getData() == null) return;
        try {
            if (code == MainActivity.SAVE) {
                try (OutputStream out = a.getContentResolver().openOutputStream(data.getData(), "wt")) { out.write(export().getBytes("UTF-8")); }
                say("저장했습니다.");
            } else if (code == MainActivity.LOAD) {
                ByteArrayOutputStream b = new ByteArrayOutputStream();
                try (InputStream in = a.getContentResolver().openInputStream(data.getData())) {
                    byte[] x = new byte[8192];
                    for (int n; (n = in.read(x)) > 0 && b.size() < 1000000; ) b.write(x, 0, n);
                }
                load(new JSONObject(b.toString("UTF-8")));
                say("불러왔습니다.");
            }
        } catch (IOException | JSONException | RuntimeException e) { say("폴드 링 설정 파일이 아니거나 읽을 수 없습니다. 바뀐 것은 없습니다."); }
    }
    /** 진행 중인 타이머와 업데이트 기록은 백업하지 않는다. */
    private static boolean skip(String key) { return key.matches("t[A-Z].*|update.*"); }
    private String export() throws JSONException {
        JSONObject o = new JSONObject();
        for (Map.Entry<String, ?> e : p.getAll().entrySet()) {
            if (skip(e.getKey())) continue;
            Object x = e.getValue();
            o.put(e.getKey(), x instanceof Set ? new JSONArray((Set<?>) x) : x);
        }
        return new JSONObject().put("app", "FoldRing").put("version", 1).put("settings", o).toString(2);
    }
    /** 값의 종류가 지금 설정과 맞는 것만 받아들인다. */
    private void load(JSONObject file) throws JSONException {
        if (!"FoldRing".equals(file.optString("app"))) throw new JSONException("app");
        JSONObject o = file.getJSONObject("settings");
        Map<String, ?> now = p.getAll();
        SharedPreferences.Editor e = p.edit();
        for (java.util.Iterator<String> i = o.keys(); i.hasNext(); ) {
            String k = i.next();
            Object x = o.get(k), old = now.get(k);
            if (skip(k)) continue;
            if (x instanceof JSONArray) {
                Set<String> s = new HashSet<>();
                for (int n = 0; n < ((JSONArray) x).length(); n++) s.add(((JSONArray) x).getString(n));
                if (k.equals(Store.HIDE_APPS)) e.putStringSet(k, s);
            } else if (old != null && old.getClass() != x.getClass()) continue;
            else if (x instanceof Boolean) e.putBoolean(k, (Boolean) x);
            else if (x instanceof Integer) e.putInt(k, (Integer) x);
            else if (x instanceof String) e.putString(k, (String) x);
        }
        e.apply();
    }

    // ---------- 대화 상자 ----------
    private void say(String s) { android.widget.Toast.makeText(a, s, android.widget.Toast.LENGTH_LONG).show(); }

    private void ask(String title, String key, String hint, boolean date) {
        EditText box = new EditText(a);
        box.setText(p.getString(key, ""));
        box.setHint(hint);
        box.setSingleLine();
        FrameLayout w = new FrameLayout(a);
        w.setPadding(ui.dp(20), ui.dp(4), ui.dp(20), 0);
        w.addView(box);
        AlertDialog x = new AlertDialog.Builder(a).setTitle(title).setView(w).setPositiveButton("저장", null).setNegativeButton("취소", null).create();
        x.show();
        x.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String s = box.getText().toString().trim();
            if (date && !s.isEmpty()) {
                try { java.time.LocalDate.parse(s); } catch (RuntimeException e) { box.setError("2027-03-02처럼 적어 주세요"); return; }
            }
            p.edit().putString(key, s).apply();
            x.dismiss();
            if (date) ask("D-day 이름", Store.DDAY_NAME, "예: 개학 (비워도 됩니다)", false); else a.render();
        });
    }
    private void dday() { ask("D-day 날짜", Store.DDAY, "2027-03-02", true); }

    private Map<String, String> apps() {
        PackageManager m = a.getPackageManager();
        Map<String, String> out = new LinkedHashMap<>();
        List<ResolveInfo> list = m.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0);
        Collections.sort(list, new ResolveInfo.DisplayNameComparator(m));
        for (ResolveInfo r : list) out.put(r.activityInfo.packageName, r.loadLabel(m).toString());
        out.remove(a.getPackageName());
        return out;
    }
    private String appName(String pkg) {
        try { return a.getPackageManager().getApplicationLabel(a.getPackageManager().getApplicationInfo(pkg, 0)).toString(); }
        catch (PackageManager.NameNotFoundException e) { return "앱을 골라 주세요"; }
    }
    private void pickApp(String gesture) {
        Map<String, String> all = apps();
        String[] ids = all.keySet().toArray(new String[0]);
        new AlertDialog.Builder(a).setTitle("열 앱").setItems(all.values().toArray(new String[0]), (x, i) -> { p.edit().putString("app_" + gesture, ids[i]).apply(); a.render(); })
                .setOnCancelListener(x -> a.render()).show();
    }
    private void pickHidden() {
        Map<String, String> all = apps();
        String[] ids = all.keySet().toArray(new String[0]);
        Set<String> now = new HashSet<>(p.getStringSet(Store.HIDE_APPS, Collections.emptySet()));
        boolean[] on = new boolean[ids.length];
        for (int i = 0; i < ids.length; i++) on[i] = now.contains(ids[i]);
        new AlertDialog.Builder(a).setTitle("링을 숨길 앱").setMultiChoiceItems(all.values().toArray(new String[0]), on, (x, i, c) -> { if (c) now.add(ids[i]); else now.remove(ids[i]); })
                .setPositiveButton("저장", (x, y) -> { p.edit().putStringSet(Store.HIDE_APPS, now).apply(); a.render(); }).setNegativeButton("취소", null).show();
    }
    private void editSchedule() {
        EditText box = new EditText(a);
        String saved = p.getString(Store.SCHEDULE, "");
        box.setText(saved.isEmpty() ? Store.EXAMPLE : saved);
        box.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        box.setMinLines(8);
        box.setGravity(Gravity.TOP);
        FrameLayout wrap = new FrameLayout(a);
        wrap.setPadding(ui.dp(20), ui.dp(4), ui.dp(20), 0);
        wrap.addView(box);
        AlertDialog x = new AlertDialog.Builder(a).setTitle("수업 시간표 (월~금)")
                .setMessage("예시입니다. 우리 학교 시간에 맞게 고쳐 주세요. 사이 시간은 '쉬는 시간'으로 표시됩니다.")
                .setView(wrap).setPositiveButton("저장", null).setNegativeButton("취소", (q, y) -> a.render()).create();
        x.show();
        x.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String text = box.getText().toString().trim();
            try {
                boolean empty = Schedule.parse(text).isEmpty();
                p.edit().putString(Store.SCHEDULE, text).putBoolean(Store.CLASS, !empty).apply();
                x.dismiss();
                a.render();
            } catch (IllegalArgumentException e) { box.setError(e.getMessage()); }
        });
    }
    private void needListener(LinearLayout v, String... keys) {
        boolean need = false;
        for (String k : keys) need |= Store.on(a, k);
        if (need && !RingListener.allowed(a)) v.addView(ui.button("알림 접근 권한이 필요해요. 켜기", 16, d.accent, d.onAccent, x -> askListener()), ui.line(56, 6));
    }
    private void askListener() {
        if (RingListener.allowed(a)) return;
        new AlertDialog.Builder(a).setTitle("알림 접근 권한")
                .setMessage("새 알림과 음악을 표시하는 데 필요합니다. 목록에서 '폴드 링 알림·음악'을 켜 주세요.\n\n알림의 제목과 내용은 동적 링에서 '새 알림의 제목과 내용'을 켰을 때만 읽어 화면에 띄우고, 저장하거나 보내지 않습니다.")
                .setPositiveButton("설정 열기", (x, y) -> a.startActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")))
                .setNegativeButton("닫기", null).show();
    }

    // ---------- 부품 ----------
    private void section(LinearLayout v, String s) { v.addView(ui.text(s, 18, d.text, true), ui.line(-1, 28)); }
    private void note(LinearLayout v, String s) { v.addView(ui.text(s, 14, d.sub, false), ui.line(-1, 10)); }
    private void button(LinearLayout v, String s, Runnable r) { v.addView(ui.button(s, 16, d.card, d.text, x -> r.run()), ui.line(52, 8)); }
    /** 왼쪽에 이름, 오른쪽에 지금 값을 보여 주는 줄. 누르면 고른다. */
    private void row(LinearLayout v, String name, String value, Runnable r) {
        LinearLayout l = ui.row();
        l.setPadding(ui.dp(18), ui.dp(8), ui.dp(18), ui.dp(8));
        l.setMinimumHeight(ui.dp(54));
        l.setBackground(new android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(0x33808080), ui.round(d.card, 18), null));
        l.addView(ui.text(name, 16, d.text, false), ui.cell(-1, 1.3f, 0));
        TextView t = ui.text(value + "  ›", 16, d.sub, true);
        t.setGravity(Gravity.END);
        l.addView(t, ui.cell(-1, 1, 10));
        l.setClickable(true); l.setFocusable(true);
        l.setContentDescription(name + ", " + value);
        l.setOnClickListener(x -> r.run());
        v.addView(l, ui.line(-1, 8));
    }
    private void preview(LinearLayout v) {
        if (OverlayService.instance != null)
            v.addView(ui.button("카메라 링에서 미리보기", 16, d.accent, d.onAccent, x -> OverlayService.instance.preview()), ui.line(56, 14));
    }
    private void pick(LinearLayout v, String name, String key, String[] items, int def) { pick(v, name, key, items, def, null); }
    private void pick(LinearLayout v, String name, String key, String[] items, int def, Runnable after) {
        int now = Math.max(0, Math.min(items.length - 1, p.getInt(rk(key), def)));
        row(v, name, items[now], () -> new AlertDialog.Builder(a).setTitle(name).setSingleChoiceItems(items, now, (x, i) -> {
            x.dismiss();
            p.edit().putInt(wk(key), i).apply();
            a.render();
            if (after != null) after.run();
        }).setNegativeButton("취소", null).show());
    }
    private void hour(LinearLayout v, String name, String key, int def) {
        String[] h = new String[24];
        for (int i = 0; i < 24; i++) h[i] = i + "시";
        pick(v, name, key, h, def);
    }
    private void seek(LinearLayout v, String name, String key, int min, int max, int def) {
        SeekBar b = new SeekBar(a);
        b.setMax(max - min);
        b.setProgress(p.getInt(rk(key), def) - min);
        b.setContentDescription(name);
        b.setProgressTintList(ColorStateList.valueOf(d.accent));
        b.setThumbTintList(ColorStateList.valueOf(d.accent));
        b.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int n, boolean user) { if (user) p.edit().putInt(wk(key), n + min).apply(); }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { }
        });
        v.addView(b, ui.line(48, 4));
    }
    private View card(Design x) {
        boolean on = x == current();
        LinearLayout r = ui.row();
        r.setPadding(ui.dp(14), 0, ui.dp(16), 0);
        GradientDrawable g = ui.round(d.card, 20);
        if (on) g.setStroke(ui.dp(3), d == Design.TICKS ? d.text : d.accent);
        r.setBackground(g);
        RingPainter painter = new RingPainter();
        View icon = new View(a) {
            @Override protected void onDraw(Canvas c) {
                float s = getResources().getDisplayMetrics().density, cy = getHeight() / 2f, cx = getWidth() / 2f;
                Paint q = new Paint(Paint.ANTI_ALIAS_FLAG);
                q.setColor(0xFF000000);
                if (x == Design.CAPSULE) c.drawRoundRect(0, cy - 17 * s, getWidth(), cy + 17 * s, 17 * s, 17 * s, q);
                else if (x == Design.UNFOLD) {
                    q.setColor(x.accent);
                    c.drawRoundRect(2 * s, cy - 26 * s, getWidth() - 2 * s, cy + 26 * s, 8 * s, 8 * s, q);
                    q.setColor(x.onAccent); q.setTextSize(20 * s); q.setTextAlign(Paint.Align.CENTER); q.setTypeface(Typeface.DEFAULT_BOLD);
                    c.drawText("12:40", cx, cy + 7 * s, q);
                    return;
                }
                float hole = x == Design.CAPSULE ? 8 * s : 11 * s;
                q.setColor(x == Design.CAPSULE ? 0xFF2A302D : 0xFF000000);
                c.drawCircle(cx, cy, hole, q);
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
        r.setOnClickListener(v -> { if (scope.isEmpty()) Store.setDesign(a, x); else p.edit().putInt("design" + scope, x.ordinal()).apply(); a.render(); });
        return r;
    }
    private void colors(LinearLayout v, String name, String key, int standard) {
        int now = p.getInt(rk(key), 0);
        int[] all = {0, 0xFF2F7BFF, 0xFF00C26E, 0xFFFFC400, 0xFFFF6A00, 0xFFF0186C, 0xFFFFFFFF};
        String[] names = {"디자인 기본색", "파랑", "초록", "노랑", "주황", "분홍", "흰색"};
        v.addView(ui.text(name, 15, d.sub, false), ui.line(-1, 10));
        LinearLayout r = ui.row();
        for (int i = 0; i < all.length; i++) {
            int value = all[i], shown = value == 0 ? standard : value;
            Button b = ui.button(value == 0 ? "기본" : now == value ? "✓" : "", 12, shown, Ui.on(shown), x -> { p.edit().putInt(wk(key), value).apply(); a.render(); });
            GradientDrawable g = ui.round(shown, 22);
            g.setStroke(ui.dp(now == value ? 4 : 1), now == value ? d.text : 0x66808080);
            b.setBackground(g);
            b.setPadding(0, 0, 0, 0);
            b.setContentDescription(name + " " + names[i] + (now == value ? ", 선택됨" : ""));
            r.addView(b, ui.cell(44, 1, i == 0 ? 0 : 6));
        }
        v.addView(r, ui.line(-1, 6));
        boolean own = now != 0;
        for (int c : all) own &= c != now;
        button(v, "색 직접 정하기" + (own ? String.format(": #%06X", now & 0xFFFFFF) : ""), () -> chooseColor(name, now == 0 ? standard : now, c -> p.edit().putInt(wk(key), c).apply()));
    }
    private interface Chosen { void color(int c); }
    private void chooseColor(String name, int start, Chosen done) {
        int[] rgb = {start >> 16 & 255, start >> 8 & 255, start & 255};
        LinearLayout box = ui.column();
        box.setPadding(ui.dp(20), ui.dp(8), ui.dp(20), 0);
        View sample = new View(a);
        sample.setBackgroundColor(start);
        box.addView(sample, ui.line(56, 0));
        String[] n = {"빨강", "초록", "파랑"};
        for (int i = 0; i < 3; i++) {
            int k = i;
            TextView t = new TextView(a);
            t.setText(n[i]);
            box.addView(t, ui.line(-1, 10));
            SeekBar s = new SeekBar(a);
            s.setMax(255); s.setProgress(rgb[i]); s.setContentDescription(n[i]);
            s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar b, int x, boolean user) { rgb[k] = x; sample.setBackgroundColor(android.graphics.Color.rgb(rgb[0], rgb[1], rgb[2])); }
                @Override public void onStartTrackingTouch(SeekBar b) { }
                @Override public void onStopTrackingTouch(SeekBar b) { }
            });
            box.addView(s, ui.line(40, 0));
        }
        new AlertDialog.Builder(a).setTitle(name + " 색").setView(box).setPositiveButton("저장", (x, y) -> {
            done.color(android.graphics.Color.rgb(rgb[0], rgb[1], rgb[2]));
            a.render();
        }).setNegativeButton("취소", null).show();
    }
    private void stepper(LinearLayout v, String name, String key, String less, String more) {
        LinearLayout r = ui.row();
        TextView value = ui.text(name + " " + p.getInt(key, 0), 16, d.text, false);
        r.addView(value, ui.cell(-1, 1, 0));
        String[] s = {less, more};
        for (int i = 0; i < 2; i++) {
            int sign = i == 0 ? -1 : 1;
            Button b = ui.button(s[i], 16, d.card, d.text, x -> step(value, name, key, sign));
            b.setOnLongClickListener(x -> { step(value, name, key, sign * 10); return true; });
            r.addView(b, new LinearLayout.LayoutParams(ui.dp(84), ui.dp(48)));
            if (i == 0) r.addView(new View(a), new LinearLayout.LayoutParams(ui.dp(8), 1));
        }
        v.addView(r, ui.line(-1, 8));
    }
    private void step(TextView value, String name, String key, int by) {
        int n = Math.max(-2000, Math.min(2000, p.getInt(key, 0) + by));
        p.edit().putInt(key, n).apply();
        value.setText(name + " " + n);
    }
    private Switch plain(String name, boolean on) {
        Switch s = new Switch(a);
        s.setText(name); s.setTextSize(16); s.setTextColor(d.text);
        s.setChecked(on);
        int[][] states = {{android.R.attr.state_checked}, {}};
        ColorStateList c = new ColorStateList(states, new int[]{d.accent, 0xFF9AA0A8});
        s.getThumbDrawable().mutate().setTintList(c);
        s.getTrackDrawable().mutate().setTintList(c);
        return s;
    }
    private void toggle(LinearLayout v, String name, String key) { toggle(v, name, key, null); }
    private void toggle(LinearLayout v, String name, String key, Runnable whenOn) {
        Switch s = plain(name, p.getBoolean(rk(key), Store.initial(key)));
        s.setOnCheckedChangeListener((x, on) -> {
            p.edit().putBoolean(wk(key), on).apply();
            if (key.startsWith("split")) a.render();
            if (on && whenOn != null) whenOn.run();
        });
        v.addView(s, ui.line(52, 2));
    }
}
