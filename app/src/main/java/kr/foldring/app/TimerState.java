package kr.foldring.app;

/** 타이머 계산만 담당한다. 안드로이드에 의존하지 않아 PC에서 테스트할 수 있다. */
public final class TimerState {
    public static final int IDLE = 0, RUNNING = 1, PAUSED = 2, ENDED = 3;
    public int status = IDLE;
    public long total, endAt, remain;
    public String label = "";

    public void start(String name, long millis, long now) {
        label = name; total = millis; remain = millis; endAt = now + millis; status = RUNNING;
    }
    public void pause(long now) {
        if (status == RUNNING) { remain = left(now); status = PAUSED; }
    }
    public void resume(long now) {
        if (status == PAUSED) { endAt = now + remain; status = RUNNING; }
    }
    public void add(long millis, long now) {
        if (status == ENDED) { start(label, millis, now); return; }
        if (status == RUNNING) endAt += millis;
        else if (status == PAUSED) remain += millis;
        else return;
        total = Math.max(total, left(now));
    }
    public void stop() { status = IDLE; remain = 0; }
    /** 시간이 다 됐으면 ENDED로 바꾸고 true. 같은 타이머에서는 한 번만 true가 된다. */
    public boolean finishIfDue(long now) {
        if (status != RUNNING || now < endAt) return false;
        status = ENDED; remain = 0; return true;
    }
    public long left(long now) {
        if (status == RUNNING) return Math.max(0, endAt - now);
        return status == PAUSED ? remain : 0;
    }
    public float fraction(long now) {
        return total <= 0 ? 0 : Math.min(1f, left(now) / (float) total);
    }
    public boolean active() { return status == RUNNING || status == PAUSED; }

    public static String format(long millis) {
        long s = (millis + 999) / 1000;
        long h = s / 3600, m = s / 60 % 60;
        String tail = two(s % 60);
        return h > 0 ? h + ":" + two(m) + ":" + tail : m + ":" + tail;
    }
    private static String two(long v) { return v < 10 ? "0" + v : "" + v; }
}
