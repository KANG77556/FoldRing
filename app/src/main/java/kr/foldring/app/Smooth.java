package kr.foldring.app;

/** 값이 크게 바뀔 때만 짧게 이어 주는 움직임. 작은 변화는 바로 반영해 배터리를 아낀다. */
public final class Smooth {
    static final int TIME = 500;
    private float from, to = -1;
    private long start;

    public void set(float v, long now, boolean animate) {
        if (v == to) return;
        boolean big = to >= 0 && Math.abs(v - at(now)) > 0.02f;
        from = animate && big ? at(now) : v;
        to = v;
        start = now;
    }
    public float at(long now) {
        float p = Math.max(0, Math.min(1, (now - start) / (float) TIME));
        p = 1 - (1 - p) * (1 - p) * (1 - p);
        return from + (to - from) * p;
    }
    public boolean moving(long now) { return from != to && now - start < TIME; }
}
