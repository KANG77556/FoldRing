package kr.foldring.app;

/** 카메라 구멍의 중심과 반지름(px). 영역이 화면 가장자리까지 늘어나 보고되는 경우를 보정한다. */
public final class Hole {
    public final float x, y, r;
    public Hole(float x, float y, float r) { this.x = x; this.y = y; this.r = r; }

    /**
     * 펼친 화면인지 판정한다. 폭(dp)만 보면 화면 배율이 큰 폴드8(1848x2448, 약 528dp)을 놓치므로 가로세로 비율도 본다.
     * 접은 화면 비율은 폴드8이 0.63, 이전 폴드가 0.43 이하이고 펼친 화면은 0.75 이상이다.
     */
    public static boolean unfolded(int w, int h, float density) {
        float min = Math.min(w, h), max = Math.max(w, h);
        return min / density >= 600 || min / max >= 0.7f;
    }

    public static Hole fromBounds(float l, float t, float r, float b, int screenW, int screenH) {
        float w = r - l, h = b - t, d = Math.min(w, h);
        if (d <= 0) return null;
        float cx = (l + r) / 2, cy = (t + b) / 2;
        if (h > w * 1.1f) {
            if (t <= 1) cy = b - d / 2; else if (b >= screenH - 1) cy = t + d / 2;
        } else if (w > h * 1.1f) {
            if (l <= 1) cx = r - d / 2; else if (r >= screenW - 1) cx = l + d / 2;
        }
        return new Hole(cx, cy, d / 2);
    }
}
