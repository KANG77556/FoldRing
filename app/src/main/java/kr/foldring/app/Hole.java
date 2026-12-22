package kr.foldring.app;

/** 카메라 구멍의 중심과 반지름(px). 영역이 화면 가장자리까지 늘어나 보고되는 경우를 보정한다. */
public final class Hole {
    public final float x, y, r;
    public Hole(float x, float y, float r) { this.x = x; this.y = y; this.r = r; }

    /**
     * 펼친 화면인지 판정한다. 폭(dp)만 보면 화면 배율을 키웠을 때 놓칠 수 있으므로 가로세로 비율도 본다.
     * 접은 화면 비율은 폴드8이 0.63, 이전 폴드가 0.43 안팎이고 펼친 화면은 0.75 이상이다.
     */
    public static boolean unfolded(int w, int h, float density) {
        float min = Math.min(w, h), max = Math.max(w, h);
        return min / density >= 600 || min / max >= 0.7f;
    }

    /**
     * 시스템이 구멍 위치를 알려 주지 않을 때 쓰는 폴드8 펼친 화면의 대략적인 위치. 다른 화면이면 null
     * turn: 바로 세운 가로 화면에서 시계 반대 방향으로 90도씩 돌린 횟수(0~3)
     */
    public static Hole known(int w, int h, int turn) {
        boolean side = turn % 2 == 1;
        int lw = side ? h : w, lh = side ? w : h;
        if (lh <= 0 || Math.abs(lw / (float) lh - 2448f / 1848f) > 0.005f) return null;
        float s = lw / 2448f;
        float[] p = turn(1836 * s, 60 * s, lw, lh, turn);
        return new Hole(p[0], p[1], 28 * s);
    }
    /** w x h 화면의 점을 기기를 시계 반대 방향으로 turn번 돌렸을 때의 좌표로 바꾼다. w=h=0이면 방향만 돌린다. */
    public static float[] turn(float x, float y, float w, float h, int turn) {
        switch (turn & 3) {
            case 1: return new float[]{y, w - x};
            case 2: return new float[]{w - x, h - y};
            case 3: return new float[]{h - y, x};
            default: return new float[]{x, y};
        }
    }

    /** 창 안에서 그릴 중심. 접고 펼친 직후 시스템이 준 창 위치가 옛 값이면 계획한 위치를 쓴다. */
    public static float drawAt(float target, float reported, float planned, float tolerance) {
        return target - (Math.abs(reported - planned) <= tolerance ? reported : planned);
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
