package kr.foldring.app;

import java.util.ArrayList;
import java.util.List;

/** 요일별 수업. 한 줄이 한 요일(월~금), 탭으로 나눈 칸이 그날의 교시다. 안드로이드 없이 시험할 수 있다. */
public final class Lessons {
    public static final String FREE = "빈 시간";
    private static final String DAYS = "월화수목금토일";
    private final List<List<String>> days = new ArrayList<>();

    /** 하루 표의 한 줄. index가 0보다 작으면 점심처럼 수업이 아닌 시간 */
    public static final class Row {
        public final String name, subject; public final int start, end, index;
        Row(String name, String subject, int start, int end, int index) { this.name = name; this.subject = subject; this.start = start; this.end = end; this.index = index; }
        public boolean free() { return FREE.equals(subject); }
    }
    /** 지금 상태. left는 남은 비율이고 잴 것이 없으면 -1 */
    public static final class Now {
        public final String title, big, sub; public final float left;
        Now(String title, String big, String sub, float left) { this.title = title; this.big = big; this.sub = sub; this.left = left; }
        @Override public String toString() { return title + "|" + big + "|" + sub; }
    }
    public static Lessons parse(String s) {
        Lessons l = new Lessons();
        String[] rows = s.split("\n", -1);
        for (int i = 0; i < 5; i++) {
            List<String> day = new ArrayList<>();
            if (i < rows.length) for (String x : rows[i].split("\t", -1)) day.add(x.trim());
            l.days.add(day);
        }
        return l;
    }
    public String get(int day, int i) { return day < 0 || day > 4 || i < 0 || i >= days.get(day).size() ? "" : days.get(day).get(i); }
    public void set(int day, int i, String text) {
        List<String> d = days.get(day);
        while (d.size() <= i) d.add("");
        d.set(i, text.replaceAll("[\\t\\n]", " ").trim());
    }
    public boolean empty(int day) { for (String x : days.get(day)) if (!x.isEmpty()) return false; return true; }
    public boolean empty() { for (int i = 0; i < 5; i++) if (!empty(i)) return false; return true; }
    /** 하나라도 적은 날의 빈칸은 빈 시간으로 본다. 아무것도 적지 않은 날은 모르는 것으로 둔다. */
    public String subject(int day, int i) { return empty(day) ? "" : get(day, i).isEmpty() ? FREE : get(day, i); }
    @Override public String toString() {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 5; i++) b.append(i == 0 ? "" : "\n").append(String.join("\t", days.get(i)));
        return b.toString();
    }

    /** 그날의 수업과 점심. 저절로 끼워 넣은 쉬는 시간은 뺀다. */
    public static List<Row> rows(Schedule s, Lessons l, int day) {
        List<Row> out = new ArrayList<>();
        int n = 0;
        for (Schedule.Part p : s.all()) {
            if (p.rest) continue;
            boolean lesson = !AutoRule.rest(p);
            out.add(new Row(p.name, lesson ? l.subject(day, n) : "", p.start, p.end, lesson ? n++ : -1));
        }
        return out;
    }
    /** 하루 표에 보여 줄 날이 오늘부터 며칠 뒤인지. 오늘 수업이 끝났거나 주말이면 다음 수업일 */
    public static int ahead(Schedule s, int day, int second) {
        int end = 0;
        for (Schedule.Part p : s.all()) end = Math.max(end, p.end);
        if (day < 5 && second < end) return 0;
        return day < 4 || day == 6 ? 1 : day == 5 ? 2 : 3;
    }
    public static String dayName(int day, int ahead) { return ahead == 0 ? "오늘" : ahead == 1 ? "내일" : DAYS.charAt((day + ahead) % 7) + "요일"; }

    public static Now now(Schedule s, Lessons l, int day, int second) {
        if (s == null || s.isEmpty()) return new Now("시간표", "입력", "눌러서 적기", -1);
        String next = "";
        if (day > 4) return new Now(DAYS.charAt(day) + "요일", "휴일", first(s, l, day, second), -1);
        Schedule.Part p = s.at(second);
        List<Row> rows = rows(s, l, day);
        for (Row r : rows) {
            if (p != null && r.start == p.start && r.index >= 0) return new Now(label(r), p.minutes(second) + "분", "남음", p.left(second));
            if (next.isEmpty() && r.start > second && r.index >= 0) next = "다음 " + (r.subject.isEmpty() ? r.name : r.subject);
        }
        if (p != null) return new Now(p.name, p.minutes(second) + "분", next.isEmpty() ? "남음" : next, p.left(second));
        for (Row r : rows) if (r.start > second && r.index >= 0 && !r.free()) return new Now("다음 " + label(r), AutoRule.clock(r.start / 60), "시작", -1);
        return new Now("오늘 수업", "끝", first(s, l, day, second), -1);
    }
    /** 다음 수업일의 첫 수업 */
    private static String first(Schedule s, Lessons l, int day, int second) {
        int ahead = Math.max(1, ahead(s, day, 86400));
        for (Row r : rows(s, l, (day + ahead) % 7)) if (r.index >= 0 && !r.free()) return dayName(day, ahead) + " " + label(r);
        return "";
    }
    private static String label(Row r) { return r.subject.isEmpty() ? r.name : r.name + " " + r.subject; }
}
