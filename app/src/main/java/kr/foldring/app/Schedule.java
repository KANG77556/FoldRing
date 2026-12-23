package kr.foldring.app;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 수업 시간표. "1교시 08:50-09:40"처럼 한 줄에 하나씩 적은 글을 읽는다. */
public final class Schedule {
    public static final class Part {
        public final String name; public final int start, end; public final boolean rest;
        Part(String name, int start, int end, boolean rest) { this.name = name; this.start = start; this.end = end; this.rest = rest; }
        public float left(int second) { return (end - second) / (float) (end - start); }
        public int minutes(int second) { return (end - second + 59) / 60; }
    }
    private static final Pattern LINE = Pattern.compile("^(.*?)\\s*(\\d{1,2}):(\\d{2})\\s*[-~–]\\s*(\\d{1,2}):(\\d{2})$");
    private static final int MAX_REST = 120 * 60;
    private final List<Part> parts = new ArrayList<>();

    /** 잘못된 줄이 있으면 몇 번째 줄이 왜 틀렸는지 알려 준다. */
    public static Schedule parse(String text) {
        Schedule s = new Schedule();
        int row = 0, last = -1;
        for (String raw : text.split("\n")) {
            row++;
            String line = raw.trim();
            if (line.isEmpty()) continue;
            Matcher m = LINE.matcher(line);
            if (!m.matches()) throw new IllegalArgumentException(row + "번째 줄: '1교시 08:50-09:40'처럼 적어 주세요");
            int a = time(m.group(2), m.group(3), row), b = time(m.group(4), m.group(5), row);
            if (b <= a) throw new IllegalArgumentException(row + "번째 줄: 끝 시각이 시작보다 빨라요");
            if (a < last) throw new IllegalArgumentException(row + "번째 줄: 앞 시간과 겹쳐요");
            if (last >= 0 && a > last && a - last <= MAX_REST) s.parts.add(new Part("쉬는 시간", last, a, true));
            s.parts.add(new Part(m.group(1).isEmpty() ? "수업" : m.group(1), a, b, false));
            last = b;
        }
        return s;
    }
    private static int time(String h, String m, int row) {
        int hour = Integer.parseInt(h), min = Integer.parseInt(m);
        if (hour > 23 || min > 59) throw new IllegalArgumentException(row + "번째 줄: 시각이 올바르지 않아요");
        return (hour * 60 + min) * 60;
    }
    /** second: 자정부터 지난 초. 해당하는 시간이 없으면 null */
    public Part at(int second) {
        for (Part p : parts) if (second >= p.start && second < p.end) return p;
        return null;
    }
    public boolean isEmpty() { return parts.isEmpty(); }
    public List<Part> all() { return parts; }
}
