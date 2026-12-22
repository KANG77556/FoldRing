package kr.foldring.app;

/** 표시용 계산. 안드로이드에 의존하지 않는다. */
public final class Calc {
    private Calc() {}
    /** 기종에 따라 전류가 마이크로암페어 또는 밀리암페어로 온다. */
    public static float watts(long current, int milliVolt) {
        double a = Math.abs((double) current);
        double amp = a > 20000 ? a / 1e6 : a / 1000;
        return (float) (amp * milliVolt / 1000);
    }
    public static String speed(long bytes, long millis) {
        if (millis <= 0 || bytes < 0) return "0K";
        double k = bytes / 1024.0 * 1000 / millis;
        return k < 100 ? one(k) + "K" : k < 1000 ? Math.round(k) + "K" : one(k / 1024) + "M";
    }
    public static String size(long bytes) { return one(bytes / 1073741824.0) + "GB"; }
    public static String span(long millis) {
        long m = Math.max(0, millis) / 60000, h = m / 60;
        return h >= 24 ? h / 24 + "일 " + h % 24 + "시간" : h > 0 ? h + "시간 " + m % 60 + "분" : m + "분";
    }
    /** 자정을 넘기는 범위도 처리한다. 시작과 끝이 같으면 꺼진 것으로 본다. */
    public static boolean night(int hour, int from, int to) {
        return from < to ? hour >= from && hour < to : from > to && (hour >= from || hour < to);
    }
    public static String dday(long days) { return days == 0 ? "D-DAY" : days > 0 ? "D-" + days : "D+" + -days; }
    public static int darken(int c) {
        return 0xFF000000 | (c >> 16 & 255) * 55 / 100 << 16 | (c >> 8 & 255) * 55 / 100 << 8 | (c & 255) * 55 / 100;
    }
    /** 0~1. 0.5를 넘으면 밝은 색으로 본다. */
    public static float brightness(int c) { return (0.299f * (c >> 16 & 255) + 0.587f * (c >> 8 & 255) + 0.114f * (c & 255)) / 255; }
    static String one(double v) { return String.valueOf(Math.round(v * 10) / 10.0); }
}
