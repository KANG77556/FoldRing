package kr.foldring.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.MotionEvent;
import android.view.View;

/** 카메라 둘레에 실제로 떠 있는 그림. 링 또는 캡슐 모양이다. */
final class OverlayView extends View {
    interface Actions { void tap(int button); }
    static final int OPEN = -1, OUTSIDE = -2;

    Hole hole = new Hole(0, 0, 1);
    boolean pill, expanded;
    float battery = 1;
    float barHeight;
    int planX, planY;
    private final Actions actions;
    private final RingPainter ring = new RingPainter();
    private final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final int[] at = new int[2];

    OverlayView(Context c, Actions a) { super(c); actions = a; setContentDescription("폴드 링"); }

    float dp(float v) { return v * getResources().getDisplayMetrics().density; }

    @Override protected void onDraw(Canvas c) {
        Context x = getContext();
        long now = TimerControl.now();
        TimerState t = Store.timer(x);
        Design d = Store.design(x);
        // 시스템이 창을 조금 옮겨 놓아도 실제 구멍 위치에 맞춰 그린다.
        getLocationOnScreen(at);
        float cx = Hole.drawAt(hole.x, at[0], planX, dp(12)), cy = Hole.drawAt(hole.y, at[1], planY, dp(12));
        float w = dp(Store.p(x).getInt(Store.THICK, 3));
        int tc = Store.timerColor(x), bc = battery <= 0.15f ? 0xFFFF3B30 : Store.batteryColor(x);
        float frac = t.active() ? t.fraction(now) : -1;
        if (!pill) {
            ring.draw(c, d, cx, cy, hole.r, w, dp(1), battery, frac, bc, tc, 24);
            return;
        }
        boolean ended = t.status == TimerState.ENDED;
        float radius = expanded ? dp(24) : barHeight / 2;
        fill.setColor(0xFF000000);
        rect.set(0, 0, getWidth(), getHeight());
        c.drawRoundRect(rect, radius, radius, fill);
        ring.arc(c, cx, cy, hole.r + dp(1) + w / 2, w, ended ? 1 : Math.max(0, frac), tc);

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
