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
            BLINK = "torchBlink", RINGTONE = "ringtone", LAST_MIN = "lastMinutes", WIDGET_BG = "widgetBg", COLOR_B = "colorBattery", COLOR_T = "colorTimer";
    static final class Preset {
        final String name; final int minutes;
        Preset(String name, int minutes) { this.name = name; this.minutes = minutes; }
    }
    private static final List<String> OFF_AT_FIRST = java.util.Arrays.asList(FORCE, CLASS, NOTIFY, MUSIC, WITH_BATTERY,
            OUTLINE, SIDE_BG, EV_NOTI, EV_MUSIC, EV_USE, MUSIC_KEEP, HIDE_LOCK, HIDE_GAME, HIDE_VIDEO, NIGHT, BLINK);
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
        return p(c).getBoolean(key, !OFF_AT_FIRST.contains(key));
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
