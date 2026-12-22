package kr.foldring.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.MotionEvent;
import android.view.View;

/** 카메라 둘레에 실제로 떠 있는 그림. 링 또는 캡슐 모양이다. */
final class OverlayView extends View {
    interface Actions { void tap(int button); }
    static final int OPEN = -1, OUTSIDE = -2;
    private static final int PULSE = 3000, SWEEP = 1300;

    Hole hole = new Hole(0, 0, 1);
    boolean pill, expanded, hidden, motion = true, still;
    /** 지금 보여 줄 값과 색. inner가 0 이상이면 안쪽에 배터리 링을 함께 그린다. */
    float value = 1, inner = -1;
    int color, innerColor;
    String label, inside;
    float barHeight, half;
    /** 신호 점 개수(-1이면 안 그림)와 색, 위쪽 틈에 넣을 숫자, 배터리 부족 때 깜박일지 */
    int bars = -1, bars2 = -1, dotColor = 0xFFFFFFFF;
    String gap;
    boolean blink;
    int planX, planY;
    private long pulseAt = -PULSE, sweepAt = -SWEEP;
    private int pulseColor;
    private final Smooth smooth = new Smooth();
    private final Actions actions;
    private final RingPainter ring = new RingPainter();
    private final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final int[] at = new int[2];

    OverlayView(Context c, Actions a) { super(c); actions = a; setContentDescription("폴드 링"); }

    float dp(float v) { return v * getResources().getDisplayMetrics().density; }

    /** 부족하거나 뜨거울 때 재질 링 대신 경고 색을 보여 준다. */
    boolean warn;
    void pulse(int c) { pulseColor = c; pulseAt = SystemClock.uptimeMillis(); invalidate(); }
    void sweep() { sweepAt = SystemClock.uptimeMillis(); invalidate(); }

    @Override protected void onDraw(Canvas c) {
        if (hidden) return;
        Context x = getContext();
        getLocationOnScreen(at);
        float cx = Hole.drawAt(hole.x, at[0], planX, dp(12)), cy = Hole.drawAt(hole.y, at[1], planY, dp(12));
        float w = dp(Store.ri(x, Store.THICK, 3));
        if (pill) capsule(c, x, cx, cy, w); else ring(c, x, cx, cy, w);
    }
    private void ring(Canvas c, Context x, float cx, float cy, float w) {
        long now = SystemClock.uptimeMillis();
        Design d = Store.ringDesign(x);
        boolean fancy = Store.ron(x, Store.GLOW);
        smooth.set(value, now, motion && Store.ron(x, Store.SMOOTH));
        float v = smooth.at(now), space = dp(1), r = hole.r + space + w / 2;
        boolean again = smooth.moving(now);
        if (inner >= 0) {
            ring.arc(c, cx, cy, r, w, inner, innerColor);
            r += w + space;
        }
        int shape = Store.ri(x, Store.SHAPE, 0), kind = motion && !still ? Store.ri(x, Store.MOTION, 0) : 0;
        if (Store.ron(x, Store.OUTLINE)) ring.outline(c, cx, cy, r, w, dp(0.8f));
        ring.time = kind > 0 ? now : 0;
        ring.more.warn = warn;
        if (gap != null && shape == 0 && d != Design.TICKS && inner < 0) ring.gap(c, cx, cy, r, w, v, color, gap);
        else if (shape > 0) ring.shape(c, shape, cx, cy, r, w, v, color);
        else if (d == Design.TICKS) ring.ticks(c, cx, cy, hole.r + space + w * 0.7f, w * 1.4f, v, color, RingPainter.TRACK, 24);
        else if (fancy) ring.glow(c, cx, cy, r, w, v, color);
        else ring.arc(c, cx, cy, r, w, v, color);

        if (kind > 0) { ring.motion(c, kind, cx, cy, r, w, v, now); if (!again) postInvalidateDelayed(66); }

        if (blink && motion) { ring.flash(c, cx, cy, r, w, color, 0.55f * (float) Math.pow(Math.sin(now % 2000 / 2000f * Math.PI), 2)); postInvalidateDelayed(66); }
        if (bars >= 0) {
            ring.more.dots(c, cx, cy, r + w / 2, dp(1.6f), bars, dotColor, 0);
            if (bars2 >= 0) ring.more.dots(c, cx, cy, r + w / 2, dp(1.6f), bars2, dotColor, 1);
        }

        float s = (now - sweepAt) / (float) SWEEP;
        if (s < 1) { ring.shine(c, cx, cy, r, w, v, s); if (!again) postInvalidateDelayed(40); }
        float p = (now - pulseAt) / (float) PULSE;
        if (p < 1) {
            // 세 번 밝아졌다 어두워진다. 움직임을 끈 휴대폰에서는 잠시 켜져 있기만 한다.
            float a = motion ? (float) Math.pow(Math.sin(p * 3 * Math.PI), 2) : 1;
            ring.flash(c, cx, cy, r, w, pulseColor, a);
            if (motion) { if (!again) postInvalidateDelayed(33); } else postInvalidateDelayed(PULSE - (now - pulseAt) + 20);
        }
        if (inside != null) {
            text.setTypeface(Typeface.DEFAULT_BOLD);
            text.setTextSize(hole.r * (inside.length() > 2 ? 0.95f : 1.2f));
            text.setColor(0xFFFFFFFF);
            text.setShadowLayer(dp(2), 0, 0, 0xCC000000);
            label(c, inside, cx - text.measureText(inside) / 2, cy);
            text.clearShadowLayer();
        }
        if (label != null) {
            text.setTypeface(Typeface.DEFAULT_BOLD);
            text.setTextSize(dp(13));
            int ink = Store.ink(x);
            boolean right = planX + getWidth() / 2f >= hole.x;
            float from = right ? cx + half : cx - half - text.measureText(label);
            if (Store.home) { if (Calc.brightness(ink) > 0.5f) text.setShadowLayer(dp(2), 0, 0, 0xCC000000); }
            else {
                text.setStyle(Paint.Style.STROKE); text.setStrokeJoin(Paint.Join.ROUND); text.setStrokeWidth(dp(2.4f)); text.setColor(Store.edge(ink));
                label(c, label, from, cy);
                text.setStyle(Paint.Style.FILL);
            }
            text.setColor(ink);
            label(c, label, from, cy);
            text.clearShadowLayer();
        }
        if (again) postInvalidateOnAnimation();
    }
    private void capsule(Canvas c, Context x, float cx, float cy, float w) {
        long now = TimerControl.now();
        TimerState t = Store.timer(x);
        int tc = Store.ringTimer(x);
        boolean ended = t.status == TimerState.ENDED;
        float radius = expanded ? dp(24) : barHeight / 2;
        fill.setColor(0xFF000000);
        rect.set(0, 0, getWidth(), getHeight());
        c.drawRoundRect(rect, radius, radius, fill);
        ring.arc(c, cx, cy, hole.r + dp(1) + w / 2, w, ended ? 1 : t.fraction(now), tc);

        float edge = hole.r + w + dp(8), pad = dp(14), mid = cy;
        String time = ended ? "0:00" : TimerState.format(t.left(now));
        String name = ended ? "시간 끝" : t.status == TimerState.PAUSED ? "일시정지" : t.label;
        text.setTypeface(Typeface.DEFAULT_BOLD);
        text.setTextSize(dp(16));
        float leftRoom = cx - edge - pad, rightRoom = getWidth() - cx - edge - pad, tw = text.measureText(time);
        boolean timeRight = rightRoom >= tw || rightRoom >= leftRoom;
        text.setColor(tc);
        label(c, time, timeRight ? getWidth() - pad - tw : pad, mid);
        float room = (timeRight ? leftRoom : leftRoom - tw - dp(10));
        if (room > dp(24)) {
            text.setTextSize(dp(14));
            text.setTypeface(Typeface.DEFAULT);
            text.setColor(0xFFFFFFFF);
            CharSequence s = TextUtils.ellipsize(name, text, room, TextUtils.TruncateAt.END);
            label(c, s.toString(), timeRight ? pad : pad + tw + dp(10), mid);
        }
        if (!expanded) return;
        String[] names = buttons(t);
        text.setTypeface(Typeface.DEFAULT_BOLD);
        text.setTextSize(dp(15));
        for (int i = 0; i < names.length; i++) {
            button(i, names.length);
            fill.setColor(i == 0 ? tc : 0xFF2A302D);
            c.drawRoundRect(rect, rect.height() / 2, rect.height() / 2, fill);
            text.setColor(i == 0 ? Ui.on(tc) : 0xFFFFFFFF);
            label(c, names[i], rect.centerX() - text.measureText(names[i]) / 2, rect.centerY());
        }
    }
    static String[] buttons(TimerState t) {
        if (t.status == TimerState.ENDED) return new String[]{"끄기", "1분 더"};
        return new String[]{t.status == TimerState.PAUSED ? "계속" : "멈춤", "1분 추가", "종료"};
    }
    private void button(int i, int n) {
        float pad = dp(12), gap = dp(8), w = (getWidth() - pad * 2 - gap * (n - 1)) / n, l = pad + i * (w + gap);
        rect.set(l, getHeight() - pad - dp(48), l + w, getHeight() - pad);
    }
    private void label(Canvas c, String s, float x, float mid) {
        c.drawText(s, x, mid - (text.ascent() + text.descent()) / 2, text);
    }
    @Override public boolean onTouchEvent(MotionEvent e) {
        if (e.getAction() == MotionEvent.ACTION_OUTSIDE) { actions.tap(OUTSIDE); return true; }
        if (!pill) return false;
        if (e.getAction() == MotionEvent.ACTION_UP) {
            if (!expanded) { performClick(); actions.tap(OPEN); return true; }
            int n = buttons(Store.timer(getContext())).length;
            for (int i = 0; i < n; i++) {
                button(i, n);
                if (rect.contains(e.getX(), e.getY())) { performClick(); actions.tap(i); return true; }
            }
            actions.tap(OUTSIDE);
        }
        return true;
    }
    @Override public boolean performClick() { return super.performClick(); }
}
