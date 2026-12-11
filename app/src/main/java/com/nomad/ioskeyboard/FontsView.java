package com.nomad.ioskeyboard;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

final class FontsView extends LinearLayout {
    interface Listener {
        void onFontPick(int style);
        void onFontsClose();
    }

    private final float d;
    private Listener listener;
    private int targetHeight;

    FontsView(Context c) {
        super(c);
        d = c.getResources().getDisplayMetrics().density;
        setOrientation(VERTICAL);
    }

    void setListener(Listener l) { listener = l; }

    void setTargetHeight(int h) {
        if (h != targetHeight) { targetHeight = h; requestLayout(); }
    }

    @Override
    protected void onMeasure(int w, int h) {
        super.onMeasure(w, targetHeight > 0 ? MeasureSpec.makeMeasureSpec(targetHeight, MeasureSpec.EXACTLY) : h);
    }

    void show(Theme t, String text, int active) {
        removeAllViews();
        setBackgroundColor(t.bg);
        String sample = text.trim().isEmpty() ? "Texte stylé 123" : text.trim().replaceAll("\\s+", " ");
        if (sample.length() > 40) sample = sample.substring(0, 40) + "…";

        FrameLayout head = new FrameLayout(getContext());
        TextView title = tv("Polices", 16, t.text);
        title.setTypeface(Ui.regular(getContext()), android.graphics.Typeface.BOLD);
        head.addView(title, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        TextView abc = tv("ABC", 15, t.accent);
        abc.setPadding((int) (16 * d), (int) (10 * d), (int) (16 * d), (int) (10 * d));
        abc.setOnClickListener(v -> listener.onFontsClose());
        head.addView(abc, new FrameLayout.LayoutParams(-2, -2, Gravity.START | Gravity.CENTER_VERTICAL));
        if (active >= 0 || !text.trim().isEmpty()) {
            TextView off = tv("Normal", 15, t.accent);
            off.setPadding((int) (16 * d), (int) (10 * d), (int) (16 * d), (int) (10 * d));
            off.setOnClickListener(v -> listener.onFontPick(-1));
            head.addView(off, new FrameLayout.LayoutParams(-2, -2, Gravity.END | Gravity.CENTER_VERTICAL));
        }
        addView(head, new LayoutParams(-1, (int) (46 * d)));

        ScrollView sv = new ScrollView(getContext());
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout list = new LinearLayout(getContext());
        list.setOrientation(VERTICAL);
        list.setPadding((int) (8 * d), 0, (int) (8 * d), (int) (8 * d));
        for (int i = 0; i < Fonts.NAMES.length; i++) {
            final int s = i;
            LinearLayout row = new LinearLayout(getContext());
            row.setOrientation(VERTICAL);
            row.setPadding((int) (14 * d), (int) (8 * d), (int) (14 * d), (int) (9 * d));
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(i == active ? t.highlight : t.key);
            bg.setCornerRadius(10 * d);
            if (i == active) bg.setStroke((int) (2 * d), t.accent);
            row.setBackground(bg);
            TextView name = tv(Fonts.NAMES[i] + (Fonts.live(i) ? "" : "  ·  texte entier"), 11, t.subText);
            row.addView(name);
            TextView prev = tv(Fonts.apply(i, sample), 19, t.text);
            prev.setSingleLine(true);
            prev.setEllipsize(android.text.TextUtils.TruncateAt.END);
            row.addView(prev);
            row.setOnClickListener(v -> listener.onFontPick(s));
            LayoutParams lp = new LayoutParams(-1, -2);
            lp.topMargin = (int) (6 * d);
            list.addView(row, lp);
        }
        sv.addView(list, new ViewGroup.LayoutParams(-1, -2));
        addView(sv, new LayoutParams(-1, 0, 1f));
    }

    private TextView tv(String s, float sp, int color) {
        TextView v = new TextView(getContext());
        v.setText(s);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        v.setTextColor(color);
        return v;
    }
}
