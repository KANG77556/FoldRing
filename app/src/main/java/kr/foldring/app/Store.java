package kr.foldring.app;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** 설정과 타이머 상태를 휴대폰 안에만 저장한다. */
final class Store {
    static final String THICK = "thick", BIG = "big", AUTO_OPEN = "autoOpen", HIDE_LAND = "hideLand",
            SOUND = "sound", VIBRATE = "vibrate", FORCE = "force", LEVEL = "levelColor", CHARGE = "chargeMotion", CLASS = "classRing", NOTIFY = "notify",
            MUSIC = "music", SMOOTH = "smooth", GLOW = "glow", HIDE_FULL = "hideFull", WITH_BATTERY = "withBattery",
            NUMBER = "number", SCHEDULE = "schedule", UPRIGHT = "upright",
            SHAPE = "shape", MOTION = "motion", OUTLINE = "outline", SIDE_BG = "sideBg", MY_TEXT = "myText", DDAY = "dday", DDAY_NAME = "ddayName",
            DYN = "dyn", EV_MUSIC = "evMusic", EV_NOTI = "evNoti", EV_POWER = "evPower", EV_USE = "evUse", EV_MODE = "evMode", EV_LEVEL = "evLevel",
            MUSIC_KEEP = "musicKeep", ON_COVER = "onCover", ON_MAIN = "onMain", HIDE_LOCK = "hideLock", HIDE_GAME = "hideGame",
            HIDE_VIDEO = "hideVideo", HIDE_APPS = "hideApps", NIGHT = "night", NIGHT_FROM = "nightFrom", NIGHT_TO = "nightTo",
            BLINK = "torchBlink", RINGTONE = "ringtone", LAST_MIN = "lastMinutes", WIDGET_BG = "widgetBg", WIDGET_SHAPE = "widgetShape", WIDGET_DARK = "widgetDark", WIDGET_DATE = "widgetDate", WIDGET_SIZE = "widgetSize", WIDGET_STYLE = "widgetStyle", WIDGET_LOOK = "widgetLook", LESSONS = "lessonGrid",
            SPLIT_SCREEN = "splitScreen", SPLIT_HOME = "splitHome", AUTO_COLOR = "autoColor", SPLIT_TURN = "splitTurn", RING_ON = "ringOn", DOTS = "dots", GAP = "gapNumber", INSIDE = "inside", SIDE_ORDER = "sideOrder",
            TEXT_COLOR = "sideColor", TEXT_WEIGHT = "sideWeight", TEXT_FONT = "sideFont", ICON_STYLE = "sideIcons", SIDE_GAP = "sideGap", SIDE_EDGE = "sideEdge", SIDE_EDGE_R = "sideEdgeRight", CLOCK_FORMAT = "clockFormat", TEMP_UNIT = "tempUnit",
            LOW_AT = "lowAt", LOW_BLINK = "lowBlink", MATCH_BG = "matchBg", BURN = "burnIn", HIDE_BANK = "hideBank", HIDE_HOME = "hideHome", HIDE_TALL = "hideFullTall", TURN180 = "turn180",
            MODE_STYLE = "modeStyle", LEVEL_STYLE = "levelStyle", BAR_LEN = "barLength", BAR_COLOR = "barColor", BAR_SHAPE = "barShape", BAR_TEXT = "barText", BAR_ANIM = "barAnim", MUSIC_ANIM = "musicAnim",
            NOTI_TIME = "notiTime", WIN_TIME = "windowTime", NOTI_OPEN = "notiOpen", NOTI_LINES = "notiLines", LOCK_TEXT = "lockText", NOTI_SKIP = "notiSkip", MUSIC_SKIP = "musicSkip", SEEK_SEC = "seekSeconds", TIMER_BAR = "timerBar", APP_COLORS = "appColors", ALBUM = "album", EV_REC = "evRec", COLOR_B = "colorBattery", COLOR_T = "colorTimer";
    static final class Preset {
        final String name; final int minutes;
        Preset(String name, int minutes) { this.name = name; this.minutes = minutes; }
    }
    private static final List<String> OFF_AT_FIRST = java.util.Arrays.asList(FORCE, CLASS, NOTIFY, MUSIC, WITH_BATTERY,
            OUTLINE, SIDE_BG, EV_NOTI, EV_MUSIC, EV_USE, MUSIC_KEEP, HIDE_LOCK, HIDE_GAME, HIDE_VIDEO, NIGHT, BLINK,
            SPLIT_SCREEN, SPLIT_HOME, AUTO_COLOR, ALBUM, WIDGET_DARK,
            SPLIT_TURN, GAP, LOW_BLINK, MATCH_BG, HIDE_HOME, LOCK_TEXT, TIMER_BAR, "stCamera", "stMic",
            "ic_bt", "ic_lock", "ic_place", "ic_dark", Auto.ON);
    static final String EXAMPLE = "1교시 08:50-09:40\n2교시 09:50-10:40\n3교시 10:50-11:40\n4교시 11:50-12:40\n점심 12:40-13:40\n5교시 13:40-14:30\n6교시 14:40-15:30\n7교시 15:40-16:30";
    private Store() {}

    static SharedPreferences p(Context c) { return c.getSharedPreferences("foldring", Context.MODE_PRIVATE); }

    static Design design(Context c) {
        int i = p(c).getInt("design", Design.UNFOLD.ordinal());
        Design[] all = Design.values();
        return all[Math.max(0, Math.min(all.length - 1, i))];
    }
    static void setDesign(Context c, Design d) {
        p(c).edit().putInt("design", d.ordinal()).putBoolean(AUTO_OPEN, d == Design.UNFOLD).apply();
    }
    static boolean on(Context c, String key) {
        return p(c).getBoolean(key, initial(key));
    }
    static boolean initial(String key) { return !OFF_AT_FIRST.contains(key); }

    // ---------- 카메라 링 전용: 화면(@m 펼침)과 홈(@h)마다 따로 둔 설정이 있으면 그것을 쓴다 ----------
    static String scope = "", front = "";
    static boolean light, home;
    /** 우리 앱 화면의 상태 표시줄 색. 앱 안에서는 짐작하지 않고 이것을 쓴다. */
    static int ownBar = 0xFFFFFFFF;
    static String key(Context c, String key) { return find(p(c), key, scope); }
    static String find(SharedPreferences s, String key, String scope) {
        if (scope.isEmpty()) return key;
        for (String x : Calc.scopes(scope)) if (s.contains(key + x)) return key + x;
        return key;
    }
    static int ri(Context c, String key, int def) { Object o = Auto.value(key); return o instanceof Integer ? (Integer) o : p(c).getInt(key(c, key), def); }
    static boolean ron(Context c, String key) { Object o = Auto.value(key); return o instanceof Boolean ? (Boolean) o : p(c).getBoolean(key(c, key), initial(key)); }
    static Design ringDesign(Context c) {
        Design[] all = Design.values();
        return all[Math.max(0, Math.min(all.length - 1, ri(c, "design", Design.UNFOLD.ordinal())))];
    }
    static JSONObject appColors(Context c) {
        try { return new JSONObject(p(c).getString(APP_COLORS, "{}")); } catch (JSONException e) { return new JSONObject(); }
    }
    /** 상태별 색: 이름, 처음 색. 위에 있을수록 먼저 쓴다. */
    static final String[] STATES = {"stLow", "stHot", "stCold", "stCamera", "stMic", "stFull", "stFast", "stCharge"};
    static final String[] STATE_NAMES = {"배터리 부족", "뜨거울 때 (43°C부터)", "차가울 때 (5°C까지)", "카메라 사용 중", "마이크 사용 중", "완충", "빠른 충전 (10W부터)", "충전 중"};
    static final int[] STATE_COLORS = {0xFFFF3B30, 0xFFFF6A00, 0xFF35B8FF, 0xFF2FE07F, 0xFFFF9500, 0xFF2FE07F, 0xFF35C8FF, 0xFF2FE07F};
    static int stateColor(Context c, int i) { int v = p(c).getInt(STATES[i] + "Color", 0); return v == 0 ? STATE_COLORS[i] : v; }
    /** 링 옆 글자의 색과, 배경이 어떻든 읽히도록 두르는 테두리 색 */
    static int ink(Context c) {
        int k = ri(c, TEXT_COLOR, 0);
        return k == 1 ? light ? 0xFF10151C : 0xFFFFFFFF : k == 2 ? 0xFF10151C : k == 3 ? ringBattery(c) : k == 4 ? ri(c, "sideInk", 0xFFFFFFFF) : 0xFFFFFFFF;
    }
    static int edge(int ink) { return Calc.brightness(ink) > 0.5f ? 0xCC14181E : 0xCCFFFFFF; }
    static int ringBattery(Context c) { int v = ri(c, COLOR_B, 0); return fit(c, v == 0 ? ringDesign(c).battery : v); }
    static int ringTimer(Context c) { int v = ri(c, COLOR_T, 0); return fit(c, v == 0 ? ringDesign(c).timer : v); }
    /** 앱별 색이 있으면 그것을, 없으면 밝은 배경에서 색을 진하게 한다. */
    private static int fit(Context c, int color) {
        int own = front.isEmpty() ? 0 : appColors(c).optInt(front, 0);
        if (own == 0 && (color == 1 || color == 2)) return color == 1 ? (light ? 0xFF000000 : 0xFFFFFFFF) : 0xFF000000;
        return own != 0 ? own : light && on(c, AUTO_COLOR) ? Calc.darken(color) : color;
    }
    static int batteryColor(Context c) { int v = p(c).getInt(COLOR_B, 0); return v == 0 ? design(c).battery : v; }
    static int timerColor(Context c) { int v = p(c).getInt(COLOR_T, 0); return v == 0 ? design(c).timer : v; }

    static TimerState timer(Context c) {
        SharedPreferences s = p(c);
        TimerState t = new TimerState();
        t.status = s.getInt("tStatus", 0); t.total = s.getLong("tTotal", 0); t.endAt = s.getLong("tEnd", 0);
        t.remain = s.getLong("tRemain", 0); t.label = s.getString("tLabel", "");
        return t;
    }
    static void save(Context c, TimerState t) {
        p(c).edit().putInt("tStatus", t.status).putLong("tTotal", t.total).putLong("tEnd", t.endAt)
                .putLong("tRemain", t.remain).putString("tLabel", t.label).apply();
    }

    static List<Preset> presets(Context c) {
        List<Preset> out = new ArrayList<>();
        String raw = p(c).getString("presets", null);
        if (raw != null) {
            try {
                JSONArray a = new JSONArray(raw);
                for (int i = 0; i < a.length(); i++) {
                    JSONObject o = a.getJSONObject(i);
                    out.add(new Preset(o.getString("n"), o.getInt("m")));
                }
                return out;
            } catch (JSONException e) { out.clear(); }
        }
        out.add(new Preset("모둠 발표", 5));
        out.add(new Preset("쉬는 시간", 10));
        out.add(new Preset("수업 활동", 20));
        out.add(new Preset("시험", 50));
        return out;
    }
    static void savePresets(Context c, List<Preset> list) {
        JSONArray a = new JSONArray();
        try {
            for (Preset x : list) a.put(new JSONObject().put("n", x.name).put("m", x.minutes));
        } catch (JSONException e) { return; }
        p(c).edit().putString("presets", a.toString()).apply();
    }
}
