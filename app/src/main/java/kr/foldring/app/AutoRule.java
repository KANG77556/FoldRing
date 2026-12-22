package kr.foldring.app;

import java.util.List;

/** 자동 꾸밈의 '언제'. 요일은 월=0부터 일=6까지의 비트. 안드로이드 없이 시험할 수 있다. */
public final class AutoRule {
    /** 시각으로 정함, 수업 중, 쉬는 시간(점심 포함) */
    public static final int CLOCK = 0, LESSON = 1, REST = 2, DAY = 1440, WEEK = 7 * DAY;
    public final int days, from, to, kind;
    public final boolean on;
    public AutoRule(int days, int from, int to, int kind, boolean on) { this.days = days; this.from = from; this.to = to; this.kind = kind; this.on = on; }

    private boolean day(int d) { return (days >> (d + 7) % 7 & 1) == 1; }
    /** from과 to가 같으면 종일, to가 더 이르면 다음 날까지 이어진다. */
    public boolean has(int day, int minute, Schedule lessons) {
        if (!on) return false;
        if (kind != CLOCK) {
            if (lessons == null || day > 4 || !day(day)) return false;
            Schedule.Part p = lessons.at(minute * 60);
            return p != null && (kind == REST) == rest(p);
        }
        if (from == to) return day(day);
        if (from < to) return day(day) && minute >= from && minute < to;
        return day(day) && minute >= from || day(day - 1) && minute < to;
    }
    /** 시간표에 '점심'처럼 적은 줄도 쉬는 시간으로 본다. */
    static boolean rest(Schedule.Part p) { return p.rest || p.name.contains("점심") || p.name.contains("쉬는") || p.name.contains("휴식") || p.name.contains("식사"); }

    /** 겹치면 앞에 있는 것을 쓴다. 해당하는 것이 없으면 -1 */
    public static int pick(List<AutoRule> all, Schedule lessons, int day, int minute) {
        for (int i = 0; i < all.size(); i++) if (all.get(i).has(day, minute, lessons)) return i;
        return -1;
    }
    /** 지금 것이 바뀔 때까지 남은 분. 한 주 동안 바뀌지 않으면 -1 */
    public static int until(List<AutoRule> all, Schedule lessons, int day, int minute) {
        int now = pick(all, lessons, day, minute), at = day * DAY + minute;
        for (int i = 1; i <= WEEK; i++) { int m = (at + i) % WEEK; if (pick(all, lessons, m / DAY, m % DAY) != now) return i; }
        return -1;
    }
    public static String days(int days) {
        days &= 127;
        if (days == 127) return "매일";
        if (days == 31) return "평일";
        if (days == 96) return "주말";
        if (days == 0) return "요일 없음";
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 7; i++) if ((days >> i & 1) == 1) b.append(b.length() == 0 ? "" : "·").append("월화수목금토일".charAt(i));
        return b.toString();
    }
    public static String clock(int minute) { return String.format(java.util.Locale.ROOT, "%d:%02d", minute / 60 % 24, minute % 60); }
    @Override public String toString() {
        return days(kind == CLOCK ? days : days & 31) + " " + (kind == LESSON ? "수업 중" : kind == REST ? "쉬는 시간" : from == to ? "종일" : clock(from) + "–" + (to < from ? "다음 날 " : "") + clock(to));
    }
}
