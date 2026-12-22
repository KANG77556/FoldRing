package kr.foldring.app;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.List;

/** 배터리가 바뀔 때마다 '분,퍼센트,충전 여부'를 앱 안의 파일에 적는다. 이레치만 남기고 밖으로 보내지 않는다. 계산은 안드로이드 없이 시험할 수 있다. */
public final class BatteryLog {
    public static final class Point {
        public final long minute; public final int percent; public final boolean plugged;
        public Point(long minute, int percent, boolean plugged) { this.minute = minute; this.percent = percent; this.plugged = plugged; }
    }
    static final int KEEP = 7 * 24 * 60;
    private BatteryLog() {}

    public static List<Point> parse(String s) {
        List<Point> out = new ArrayList<>();
        for (String l : s.split("\n")) {
            String[] x = l.split(",");
            if (x.length != 3) continue;
            try {
                Point p = new Point(Long.parseLong(x[0]), Integer.parseInt(x[1]), x[2].equals("1"));
                // 시계를 뒤로 돌린 기록은 그래프를 망가뜨리므로 앞의 것을 버린다.
                while (!out.isEmpty() && out.get(out.size() - 1).minute > p.minute) out.remove(out.size() - 1);
                if (p.percent >= 0 && p.percent <= 100) out.add(p);
            } catch (NumberFormatException e) { continue; }
        }
        return out;
    }
    public static synchronized List<Point> read(File f) {
        if (!f.exists()) return new ArrayList<>();
        try (RandomAccessFile r = new RandomAccessFile(f, "r")) {
            byte[] b = new byte[(int) Math.min(r.length(), 400000)];
            r.seek(r.length() - b.length); r.readFully(b);
            return parse(new String(b, "UTF-8"));
        } catch (IOException e) { return new ArrayList<>(); }
    }
    public static synchronized void add(File f, Point p) {
        List<Point> old = null;
        if (f.length() > 60000) {
            old = read(f);
            old.removeIf(x -> x.minute < p.minute - KEEP);
        }
        StringBuilder b = new StringBuilder();
        if (old != null) for (Point x : old) line(b, x);
        line(b, p);
        try (FileOutputStream o = new FileOutputStream(f, old == null)) { o.write(b.toString().getBytes("UTF-8")); }
        catch (IOException e) { return; }
    }
    private static void line(StringBuilder b, Point p) { b.append(p.minute).append(',').append(p.percent).append(',').append(p.plugged ? 1 : 0).append('\n'); }

    /** 남은 시간(분). 지금 쓰는 속도를 먼저 보고, 모자라면 지난 이레 평균을 쓴다. 알 수 없으면 -1 */
    public static long left(List<Point> all, long now, int percent, boolean plugged) {
        if (plugged) return -1;
        long time = 0; int drop = 0;
        for (int i = all.size() - 1; i > 0 && !all.get(i).plugged && !all.get(i - 1).plugged && all.get(i - 1).percent >= all.get(i).percent && all.get(i - 1).minute >= now - 360; i--) {
            time += all.get(i).minute - all.get(i - 1).minute; drop += all.get(i - 1).percent - all.get(i).percent;
        }
        if (time < 30 || drop < 3) {
            time = 0; drop = 0;
            for (int i = 1; i < all.size(); i++) {
                Point a = all.get(i - 1), b = all.get(i);
                if (a.plugged || b.plugged || b.percent > a.percent || b.minute < now - KEEP) continue;
                time += b.minute - a.minute; drop += a.percent - b.percent;
            }
            if (time < 60 || drop < 3) return -1;
        }
        return Math.min(KEEP, Math.round(percent * (double) time / drop));
    }
    /** since(분) 뒤로 쓴 양(%) */
    public static int used(List<Point> all, long since) {
        int n = 0;
        for (int i = 1; i < all.size(); i++) if (all.get(i).minute >= since) n += Math.max(0, all.get(i - 1).percent - all.get(i).percent);
        return n;
    }
    /** since(분) 뒤로 충전을 시작한 횟수 */
    public static int charges(List<Point> all, long since) {
        int n = 0;
        for (int i = 1; i < all.size(); i++) if (all.get(i).minute >= since && all.get(i).plugged && !all.get(i - 1).plugged) n++;
        return n;
    }
}
