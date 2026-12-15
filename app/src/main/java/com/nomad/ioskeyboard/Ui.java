package com.nomad.ioskeyboard;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;

/** Hand-drawn widgets for the app screen (dark "dashboard" style). */
final class Ui {
    static final int BG = 0xFF000000, CELL = 0xFF1C1C1E, SEP = 0xFF38383A, CARD_TOP = 0xFF1D1D21, CARD_BOTTOM = 0xFF131316, BORDER = 0xFF27272C,
            TILE = 0xFF1F1F23, TILE_ON = 0xFF2E1624, TEXT = 0xFFFFFFFF, SUB = 0xFF8C8C95,
            GOLD_A = 0xFF8E8E93, GOLD_B = 0xFF34C759, GOLD = 0xFF8E8E93, ACCENT = 0xFF0A84FF, GREEN = 0xFF4ADE80, GREEN_BG = 0xFF14301F,
            ORANGE = 0xFFFB923C, ORANGE_BG = 0xFF3A2414, RED = 0xFFFF5A5F, KEY = 0xFF2C2C31, KEY_DARK = 0xFF1A1A1E;

    private static Typeface regular, semibold, heavy;

    private static Typeface load(Context c, String f) {
        try { return Typeface.createFromAsset(c.getAssets(), f); } catch (Exception e) { return Typeface.DEFAULT; }
    }

    static Typeface regular(Context c) { if (regular == null) regular = load(c, "key_font.ttf"); return regular; }
    static Typeface semibold(Context c) { if (semibold == null) semibold = load(c, "inter_600.ttf"); return semibold; }
    static Typeface heavy(Context c) { if (heavy == null) heavy = load(c, "inter_700.ttf"); return heavy; }

    static int blend(int a, int b, float t) {
        t = Math.max(0, Math.min(1, t));
        return Color.argb(255,
                (int) (Color.red(a) + (Color.red(b) - Color.red(a)) * t),
                (int) (Color.green(a) + (Color.green(b) - Color.green(a)) * t),
                (int) (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t));
    }

    static void pressBounce(View v, MotionEvent e) {
        if (e.getAction() == MotionEvent.ACTION_DOWN) v.animate().scaleX(0.96f).scaleY(0.96f).setDuration(90).start();
        else if (e.getAction() == MotionEvent.ACTION_UP || e.getAction() == MotionEvent.ACTION_CANCEL)
            v.animate().scaleX(1).scaleY(1).setDuration(260).setInterpolator(new OvershootInterpolator(3f)).start();
    }

    /** Gold gradient call-to-action with glow. */
    static final class GoldButton extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float d;
        private String label;
        private boolean pressedBtn;

        GoldButton(Context c, String label) {
            super(c);
            this.label = label;
            d = getResources().getDisplayMetrics().density;
            p.setTextAlign(Paint.Align.CENTER);
            p.setTypeface(semibold(c));
            setOnTouchListener((v, e) -> {
                if (e.getAction() == MotionEvent.ACTION_DOWN) { pressedBtn = true; invalidate(); }
                else if (e.getAction() == MotionEvent.ACTION_UP || e.getAction() == MotionEvent.ACTION_CANCEL) { pressedBtn = false; invalidate(); }
                return false;
            });
        }

        void setLabel(String s) { label = s; invalidate(); }

        @Override protected void onMeasure(int w, int h) {
            setMeasuredDimension(MeasureSpec.getSize(w), (int) (52 * d));
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            RectF r = new RectF(0, 0, w, h);
            p.setColor(pressedBtn ? 0xFF0A6FD8 : 0xFF0A84FF);
            c.drawRoundRect(r, h / 2, h / 2, p);
            p.setColor(0xFFFFFFFF);
            p.setTextSize(16.5f * d);
            c.drawText(label, r.centerX(), r.centerY() - (p.descent() + p.ascent()) / 2, p);
        }
    }

    /** Pill selector with sliding highlight (like Jour / Nuit). */
    static final class Pills extends View {
        interface OnSelect { void selected(int i); }
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final String[] labels;
        private final float d;
        private int sel;
        private float pos;
        private OnSelect listener;

        Pills(Context c, String[] labels, int sel) {
            super(c);
            this.labels = labels; this.sel = sel; pos = sel;
            d = getResources().getDisplayMetrics().density;
            p.setTextAlign(Paint.Align.CENTER);
        }

        void setListener(OnSelect l) { listener = l; }

        @Override protected void onMeasure(int w, int h) {
            setMeasuredDimension(MeasureSpec.getSize(w), (int) (36 * d));
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            if (e.getAction() == MotionEvent.ACTION_UP) {
                int i = (int) Math.max(0, Math.min(labels.length - 1, e.getX() / (getWidth() / (float) labels.length)));
                if (i != sel) {
                    sel = i;
                    ValueAnimator a = ValueAnimator.ofFloat(pos, i);
                    a.setDuration(220);
                    a.setInterpolator(new DecelerateInterpolator(1.6f));
                    a.addUpdateListener(v -> { pos = (float) v.getAnimatedValue(); invalidate(); });
                    a.start();
                    performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
                    if (listener != null) listener.selected(i);
                }
            }
            return true;
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), in = 2.5f * d;
            RectF outer = new RectF(0, 0, w, h);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFF2A2A2E);
            c.drawRoundRect(outer, 9 * d, 9 * d, p);
            float sw = (w - 2 * in) / labels.length;
            p.setColor(0xFF3E3E44);
            for (int i = 1; i < labels.length; i++) {
                float t0 = Math.min(Math.abs(pos - i), Math.abs(pos - (i - 1)));
                if (t0 > 0.5f) c.drawRect(in + i * sw - 0.5f * d, h * 0.28f, in + i * sw + 0.5f * d, h * 0.72f, p);
            }
            RectF r = new RectF(in + pos * sw, in, in + (pos + 1) * sw, h - in);
            p.setColor(0xFF636366);
            c.drawRoundRect(r, 7 * d, 7 * d, p);
            for (int i = 0; i < labels.length; i++) {
                float t = 1 - Math.min(1, Math.abs(pos - i));
                p.setTypeface(t > 0.5f ? semibold(getContext()) : regular(getContext()));
                p.setTextSize(13.5f * d);
                p.setColor(TEXT);
                c.drawText(labels[i], in + sw * (i + 0.5f), h / 2 - (p.descent() + p.ascent()) / 2, p);
            }
        }
    }

    /** Toggle tile (label + big state). */
    static final class Tile extends View {
        interface OnChange { void changed(boolean on); }
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final String label;
        private final float d;
        private boolean on;
        private float t;
        private OnChange listener;

        Tile(Context c, String label, boolean on) {
            super(c);
            this.label = label; this.on = on; t = on ? 1 : 0;
            d = getResources().getDisplayMetrics().density;
            setOnTouchListener((v, e) -> { pressBounce(v, e); return false; });
            setOnClickListener(v -> toggle());
        }

        void setListener(OnChange l) { listener = l; }

        private void toggle() {
            on = !on;
            ValueAnimator a = ValueAnimator.ofFloat(t, on ? 1 : 0);
            a.setDuration(260);
            a.setInterpolator(new DecelerateInterpolator());
            a.addUpdateListener(v -> { t = (float) v.getAnimatedValue(); invalidate(); });
            a.start();
            performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
            if (listener != null) listener.changed(on);
        }

        @Override protected void onMeasure(int w, int h) {
            setMeasuredDimension(MeasureSpec.getSize(w), (int) (92 * d));
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            RectF r = new RectF(0, 0, w, h);
            p.setStyle(Paint.Style.FILL);
            p.setColor(blend(TILE, TILE_ON, t));
            c.drawRoundRect(r, 22 * d, 22 * d, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(d);
            p.setColor(blend(0xFF26262A, 0xFF5E2240, t));
            c.drawRoundRect(new RectF(0.5f * d, 0.5f * d, w - 0.5f * d, h - 0.5f * d), 22 * d, 22 * d, p);
            p.setStyle(Paint.Style.FILL);
            p.setTypeface(regular(getContext()));
            p.setTextSize(15 * d);
            p.setColor(blend(SUB, 0xFFF8C6DD, t));
            c.drawText(label, 16 * d, 32 * d, p);
            p.setTypeface(heavy(getContext()));
            p.setTextSize(23 * d);
            p.setColor(blend(0xFF5C5C64, TEXT, t));
            c.drawText(on ? "Activé" : "Désactivé", 16 * d, h - 22 * d, p);
            float cx = w - 22 * d, cy = h - 30 * d;
            p.setColor(blend(0xFF3A3A40, GOLD, t));
            c.drawCircle(cx, cy, 6 * d, p);
            if (t > 0) {
                p.setColor(Color.argb((int) (70 * t), 0xFF, 0x5F, 0xA2));
                c.drawCircle(cx, cy, 6 * d + 6 * d * t, p);
            }
        }
    }

    /** Small rounded "chip" with optional colored dot. */
    static final class Chip extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float d;
        private String text;
        private int fg, bg, dot;

        Chip(Context c, String text, int fg, int bg, int dot) {
            super(c);
            d = getResources().getDisplayMetrics().density;
            p.setTypeface(semibold(c));
            set(text, fg, bg, dot);
        }

        void set(String text, int fg, int bg, int dot) {
            this.text = text; this.fg = fg; this.bg = bg; this.dot = dot;
            requestLayout();
            invalidate();
        }

        @Override protected void onMeasure(int w, int h) {
            p.setTextSize(15 * d);
            float tw = p.measureText(text) + (dot != 0 ? 22 * d : 0) + 32 * d;
            setMeasuredDimension((int) tw, (int) (40 * d));
        }

        @Override protected void onDraw(Canvas c) {
            float h = getHeight();
            p.setColor(bg);
            c.drawRoundRect(new RectF(0, 0, getWidth(), h), h / 2, h / 2, p);
            float x = 16 * d;
            if (dot != 0) {
                p.setColor(dot);
                c.drawCircle(x + 5 * d, h / 2, 5 * d, p);
                x += 22 * d;
            }
            p.setColor(fg);
            p.setTextSize(15 * d);
            c.drawText(text, x, h / 2 - (p.descent() + p.ascent()) / 2, p);
        }
    }

    /** Keyboard logo geometry (relative to a 2:1 box). */
    private static final float[][] LOGO_KEYS = {
            {0.081f, 0.199f, 0.186f, 0.357f}, {0.212f, 0.199f, 0.309f, 0.357f}, {0.333f, 0.199f, 0.428f, 0.357f},
            {0.455f, 0.199f, 0.551f, 0.357f}, {0.577f, 0.199f, 0.672f, 0.357f}, {0.697f, 0.199f, 0.793f, 0.357f},
            {0.819f, 0.199f, 0.920f, 0.357f},
            {0.084f, 0.409f, 0.232f, 0.585f}, {0.260f, 0.409f, 0.399f, 0.585f}, {0.426f, 0.409f, 0.564f, 0.585f},
            {0.599f, 0.409f, 0.740f, 0.585f}, {0.768f, 0.409f, 0.916f, 0.585f},
            {0.084f, 0.643f, 0.209f, 0.813f}, {0.235f, 0.643f, 0.764f, 0.813f}, {0.791f, 0.643f, 0.916f, 0.813f}};
    private static final String[] LOGO_LETTERS = new String[15];

    /** Draws the keyboard logo in box (l,t,w) with w:h = 2:1. progress 0..1 builds it key by key. */
    static void drawLogo(Canvas c, Paint p, float l, float t, float w, float progress, int fg, int bg) {
        float h = w / 2f;
        float outline = Math.min(1f, progress / 0.18f);
        if (outline <= 0) return;
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(fg);
        p.setAlpha((int) (255 * outline));
        float r = w * 0.105f, th = w * 0.04f;
        float sc0 = 0.9f + 0.1f * outline;
        c.save();
        c.scale(sc0, sc0, l + w / 2, t + h / 2);
        c.drawRoundRect(new RectF(l, t, l + w, t + h), r, r, p);
        p.setColor(bg);
        p.setAlpha(255);
        c.drawRoundRect(new RectF(l + th, t + th, l + w - th, t + h - th), r - th, r - th, p);
        c.restore();
        int n = LOGO_KEYS.length;
        for (int i = 0; i < n; i++) {
            float start = 0.2f + i * 0.04f;
            float k = Math.max(0f, Math.min(1f, (progress - start) / 0.16f));
            if (k <= 0) continue;
            k = 1f - (1f - k) * (1f - k);
            float sc = 0.6f + 0.4f * k;
            float[] q = LOGO_KEYS[i];
            float x0 = l + q[0] * w, y0 = t + q[1] * h, x1 = l + q[2] * w, y1 = t + q[3] * h;
            float cx = (x0 + x1) / 2, cy = (y0 + y1) / 2;
            c.save();
            c.scale(sc, sc, cx, cy);
            p.setColor(fg);
            p.setAlpha((int) (255 * k));
            float kr = w * 0.016f;
            c.drawRoundRect(new RectF(x0, y0, x1, y1), kr, kr, p);
            if (LOGO_LETTERS[i] != null) {
                p.setColor(bg);
                p.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD_ITALIC));
                p.setTextAlign(Paint.Align.CENTER);
                p.setTextSize((y1 - y0) * 0.62f);
                c.drawText(LOGO_LETTERS[i], cx, cy - (p.descent() + p.ascent()) / 2, p);
            }
            c.restore();
        }
    }

    /** App logo (static). */
    static final class Logo extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        Logo(Context c) { super(c); }

        @Override protected void onDraw(Canvas c) {
            float w = Math.min(getWidth(), getHeight() * 2f);
            drawLogo(c, p, (getWidth() - w) / 2, (getHeight() - w / 2) / 2, w, 1f, 0xFFFFFFFF, BG);
        }
    }

    /** Launch animation: the keyboard logo builds key by key. */
    static final class LogoBuild extends View {
        interface OnDone { void done(); }
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float progress;
        private OnDone onDone;

        LogoBuild(Context c) { super(c); }

        void start(OnDone d) {
            onDone = d;
            ValueAnimator a = ValueAnimator.ofFloat(0f, 1f);
            a.setDuration(900);
            a.setInterpolator(new android.view.animation.LinearInterpolator());
            a.addUpdateListener(v -> { progress = (float) v.getAnimatedValue(); invalidate(); });
            a.addListener(new android.animation.AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(android.animation.Animator an) { if (onDone != null) onDone.done(); }
            });
            a.start();
        }

        @Override protected void onDraw(Canvas c) {
            float w = Math.min(getWidth() * 0.62f, getHeight() * 2f);
            drawLogo(c, p, (getWidth() - w) / 2, (getHeight() - w / 2) / 2, w, progress, 0xFFFFFFFF, BG);
        }
    }

    /** A little keyboard that types phrases by itself. */
    static final class TypingKeyboard extends View {
        interface OnDone { void done(); }
        private static final String[] ROWS = {"azertyuiop", "qsdfghjklm", "wxcvbn"};
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float d;
        private final String[] phrases;
        private final boolean loop;
        private final boolean showText;
        private int phrase, typed;
        private boolean deleting;
        private char pressed;
        private long pressedAt, nextAt, blinkBase;
        private OnDone onDone;
        private boolean running, finished;
        private float textSize;

        TypingKeyboard(Context c, String[] phrases, boolean loop, boolean showText, float textSizeDp) {
            super(c);
            this.phrases = phrases; this.loop = loop; this.showText = showText;
            d = getResources().getDisplayMetrics().density;
            textSize = textSizeDp * d;
            p.setTextAlign(Paint.Align.CENTER);
        }

        void setOnDone(OnDone o) { onDone = o; }

        void start(long delay) {
            running = true;
            nextAt = SystemClock.uptimeMillis() + delay;
            blinkBase = SystemClock.uptimeMillis();
            postInvalidateOnAnimation();
        }

        String current() { return phrases[phrase].substring(0, typed); }

        private void step(long now) {
            String ph = phrases[phrase];
            if (!deleting) {
                if (typed < ph.length()) {
                    char ch = Character.toLowerCase(ph.charAt(typed));
                    pressed = Dictionary.norm(String.valueOf(ch)).isEmpty() ? ch : Dictionary.norm(String.valueOf(ch)).charAt(0);
                    pressedAt = now;
                    typed++;
                    nextAt = now + 85 + (long) (Math.random() * 70);
                } else if (loop) {
                    deleting = true;
                    nextAt = now + 1500;
                } else if (!finished) {
                    finished = true;
                    nextAt = Long.MAX_VALUE;
                    if (onDone != null) postDelayed(() -> onDone.done(), 650);
                }
            } else {
                if (typed > 0) {
                    typed--;
                    pressed = '\b';
                    pressedAt = now;
                    nextAt = now + 35;
                } else {
                    deleting = false;
                    phrase = (phrase + 1) % phrases.length;
                    nextAt = now + 400;
                }
            }
        }

        @Override protected void onDraw(Canvas c) {
            long now = SystemClock.uptimeMillis();
            if (running && now >= nextAt) step(now);
            float w = getWidth(), h = getHeight();
            float kbTop = showText ? h * 0.36f : 0;
            if (showText) {
                p.setTypeface(heavy(getContext()));
                p.setTextSize(textSize);
                p.setColor(TEXT);
                String s = current();
                float tw = p.measureText(s);
                float base = kbTop * 0.62f;
                c.drawText(s, w / 2, base, p);
                if (((now - blinkBase) / 450) % 2 == 0 || now - pressedAt < 400) {
                    p.setColor(GOLD);
                    float cx = w / 2 + tw / 2 + 4 * d;
                    c.drawRoundRect(new RectF(cx, base - textSize * 0.78f, cx + 3 * d, base + textSize * 0.12f), 2 * d, 2 * d, p);
                }
            }
            float pad = 4 * d, gap = Math.max(3 * d, w * 0.012f);
            float kw = (w - 2 * pad - 9 * gap) / 10;
            float kh = Math.min(kw * 1.3f, (h - kbTop - 4 * gap) / 4f);
            float y = kbTop + gap;
            float rad = kw * 0.18f;
            for (int r = 0; r < 4; r++) {
                if (r < 3) {
                    String row = ROWS[r];
                    float off = r == 2 ? kw * 1.5f + gap : 0;
                    float x = pad + off;
                    if (r == 2) drawKey(c, new RectF(pad, y, pad + kw * 1.3f, y + kh), rad, false, null, now);
                    for (int i = 0; i < row.length(); i++) {
                        char ch = row.charAt(i);
                        drawKey(c, new RectF(x, y, x + kw, y + kh), rad, ch == pressed, String.valueOf(ch), now);
                        x += kw + gap;
                    }
                    if (r == 2) drawKey(c, new RectF(w - pad - kw * 1.3f, y, w - pad, y + kh), rad, pressed == '\b', null, now);
                } else {
                    float sx = pad + 2 * (kw * 1.25f + gap);
                    drawKey(c, new RectF(pad, y, pad + kw * 2.5f + gap, y + kh), rad, false, null, now);
                    drawKey(c, new RectF(sx + gap * 0, y, w - pad - kw * 2.5f - gap, y + kh), rad, pressed == ' ', null, now);
                    drawKey(c, new RectF(w - pad - kw * 2.5f, y, w - pad, y + kh), rad, false, null, now);
                }
                y += kh + gap;
            }
            if (running) postInvalidateOnAnimation();
        }

        private void drawKey(Canvas c, RectF r, float rad, boolean isPressed, String label, long now) {
            float t = isPressed ? Math.max(0, 1 - (now - pressedAt) / 220f) : 0;
            p.setColor(KEY_DARK);
            c.drawRoundRect(new RectF(r.left, r.top + d, r.right, r.bottom + d), rad, rad, p);
            p.setShader(t > 0 ? new LinearGradient(r.left, r.top, r.right, r.bottom, blend(KEY, GOLD_A, t), blend(KEY, GOLD_B, t), Shader.TileMode.CLAMP) : null);
            p.setColor(KEY);
            float sc = 1 - 0.08f * t;
            float cx = r.centerX(), cy = r.centerY();
            RectF rr = new RectF(cx - r.width() / 2 * sc, cy - r.height() / 2 * sc, cx + r.width() / 2 * sc, cy + r.height() / 2 * sc);
            c.drawRoundRect(rr, rad, rad, p);
            p.setShader(null);
            if (label != null && r.height() > 18 * d) {
                p.setTypeface(semibold(getContext()));
                p.setTextSize(r.height() * 0.42f);
                p.setColor(blend(0xFFBDBDC4, 0xFFFFFFFF, t));
                c.drawText(label, cx, cy - (p.descent() + p.ascent()) / 2, p);
            }
        }
    }

    /** Compact list row with label and pink switch. */
    static final class ToggleRow extends View {
        interface OnChange { void changed(boolean on); }
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final String label;
        private final float d;
        private boolean on, pressed;
        private float t;
        private OnChange listener;

        ToggleRow(Context c, String label, boolean on) {
            super(c);
            this.label = label; this.on = on; t = on ? 1 : 0;
            d = getResources().getDisplayMetrics().density;
            setOnClickListener(v -> toggle());
        }

        void setListener(OnChange l) { listener = l; }

        private void toggle() {
            on = !on;
            ValueAnimator a = ValueAnimator.ofFloat(t, on ? 1 : 0);
            a.setDuration(220);
            a.setInterpolator(new DecelerateInterpolator(1.5f));
            a.addUpdateListener(v -> { t = (float) v.getAnimatedValue(); invalidate(); });
            a.start();
            performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
            if (listener != null) listener.changed(on);
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            if (e.getAction() == MotionEvent.ACTION_DOWN) { pressed = true; invalidate(); }
            else if (e.getAction() == MotionEvent.ACTION_UP || e.getAction() == MotionEvent.ACTION_CANCEL) { pressed = false; invalidate(); }
            return super.onTouchEvent(e);
        }

        @Override protected void onMeasure(int w, int h) {
            setMeasuredDimension(MeasureSpec.getSize(w), (int) (48 * d));
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            if (pressed) { p.setColor(0xFF2C2C2E); c.drawRect(0, 0, w, h, p); }
            p.setTypeface(regular(getContext()));
            p.setTextSize(16.5f * d);
            p.setColor(TEXT);
            p.setTextAlign(Paint.Align.LEFT);
            c.drawText(label, 16 * d, h / 2 - (p.descent() + p.ascent()) / 2, p);
            float sw = 51 * d, sh = 31 * d;
            RectF r = new RectF(w - 16 * d - sw, h / 2 - sh / 2, w - 16 * d, h / 2 + sh / 2);
            p.setColor(blend(0xFF39393D, 0xFF34C759, t));
            c.drawRoundRect(r, sh / 2, sh / 2, p);
            float cx = r.left + sh / 2 + (sw - sh) * t, rad = sh / 2 - 2 * d;
            p.setColor(0x33000000);
            c.drawCircle(cx, r.centerY() + 1.2f * d, rad, p);
            p.setColor(0xFFFFFFFF);
            c.drawCircle(cx, r.centerY(), rad, p);
        }
    }

    /** iOS-settings style navigation row: colored icon, label, value, chevron. */
    static final class NavRow extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final String glyph, label;
        private final int color;
        private final float d;
        private boolean pressed;

        NavRow(Context c, int color, String glyph, String label) {
            super(c);
            this.color = color; this.glyph = glyph; this.label = label;
            d = getResources().getDisplayMetrics().density;
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            if (e.getAction() == MotionEvent.ACTION_DOWN) { pressed = true; invalidate(); }
            else if (e.getAction() == MotionEvent.ACTION_UP || e.getAction() == MotionEvent.ACTION_CANCEL) { pressed = false; invalidate(); }
            return super.onTouchEvent(e);
        }

        @Override protected void onMeasure(int w, int h) {
            int hh = MeasureSpec.getMode(h) == MeasureSpec.EXACTLY ? MeasureSpec.getSize(h) : (int) (56 * d);
            setMeasuredDimension(MeasureSpec.getSize(w), hh);
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            if (pressed) { p.setColor(0xFF2C2C2E); c.drawRect(0, 0, w, h, p); }
            float s = 29 * d, x = 16 * d, y = (h - s) / 2;
            p.setColor(color);
            c.drawRoundRect(new RectF(x, y, x + s, y + s), 7 * d, 7 * d, p);
            p.setColor(0xFFFFFFFF);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTypeface(Typeface.DEFAULT_BOLD);
            p.setTextSize(15 * d);
            c.drawText(glyph, x + s / 2, h / 2 - (p.descent() + p.ascent()) / 2, p);
            p.setTextAlign(Paint.Align.LEFT);
            p.setTypeface(regular(getContext()));
            p.setTextSize(16.5f * d);
            p.setColor(TEXT);
            c.drawText(label, x + s + 14 * d, h / 2 - (p.descent() + p.ascent()) / 2, p);
            p.setColor(0xFF5A5A5F);
            p.setStrokeWidth(2f * d);
            p.setStrokeCap(Paint.Cap.ROUND);
            float cx = w - 20 * d, cy = h / 2;
            c.drawLine(cx - 4 * d, cy - 6 * d, cx + 2 * d, cy, p);
            c.drawLine(cx + 2 * d, cy, cx - 4 * d, cy + 6 * d, p);
        }
    }
}
