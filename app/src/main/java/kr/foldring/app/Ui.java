package kr.foldring.app;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 화면을 만드는 작은 도구 모음. */
final class Ui {
    static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT, WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;
    final Context c; final Design d;
    Ui(Context c, Design d) { this.c = c; this.d = d; }

    int dp(float v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }

    static int on(int color) {
        double l = 0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color);
        return l > 125 ? 0xFF10151C : 0xFFFFFFFF;
    }
    GradientDrawable round(int color, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color); g.setCornerRadius(dp(radius));
        return g;
    }
    TextView text(String s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s); t.setTextSize(sp); t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }
    Button button(String s, float sp, int bg, int fg, View.OnClickListener l) {
        Button b = new Button(c);
        b.setText(s); b.setAllCaps(false); b.setTextSize(sp); b.setTextColor(fg); b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setStateListAnimator(null); b.setMinWidth(0); b.setMinimumWidth(0); b.setPadding(dp(8), 0, dp(8), 0);
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33808080), round(bg, 20), round(0xFFFFFFFF, 20)));
        b.setOnClickListener(l);
        return b;
    }
    LinearLayout row() {
        LinearLayout l = new LinearLayout(c);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }
    LinearLayout column() {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }
    /** 세로 배치용: 전체 폭, 높이 h dp(음수면 내용만큼), 위 여백 top dp */
    LinearLayout.LayoutParams line(int h, int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(MATCH, h < 0 ? WRAP : dp(h));
        p.topMargin = dp(top);
        return p;
    }
    /** 가로 배치용: 남는 폭을 weight 비율로 나눈다. */
    LinearLayout.LayoutParams cell(int h, float weight, int left) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, h < 0 ? WRAP : dp(h), weight);
        p.leftMargin = dp(left);
        return p;
    }
    /** 왼쪽에 이름, 오른쪽에 지금 값을 보여 주는 줄. 누르면 고른다. r이 없으면 보여 주기만 한다. */
    void row(LinearLayout v, String name, String value, Runnable r) {
        LinearLayout l = row();
        l.setPadding(dp(18), dp(8), dp(18), dp(8));
        l.setMinimumHeight(dp(54));
        l.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33808080), round(d.card, 18), null));
        l.addView(text(name, 16, d.text, false), cell(-1, 1.2f, 0));
        TextView t = text(value + (r == null ? "" : "  ›"), 16, d.sub, true);
        t.setGravity(Gravity.END);
        l.addView(t, cell(-1, 1, 10));
        l.setContentDescription(name + ", " + value);
        l.setFocusable(true);
        if (r != null) l.setOnClickListener(x -> r.run());
        v.addView(l, line(-1, 8));
    }
}
