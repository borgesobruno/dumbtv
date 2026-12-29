package tv.dumbtv.home.watch;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.widget.TextView;

/** Anything the remote can press: white under the remote, slate once chosen, quiet otherwise. */
@SuppressLint("ViewConstructor")
final class Chip extends TextView {
    static final int NONE = 0, SOUND = 1, MUTED = 2, DICE = 3, CROSS = 4, TUNE = 5;
    /** TAB has no background until it matters; OPTION always has one; BLOCK is a left-aligned line. */
    static final int TAB = 0, OPTION = 1, BLOCK = 2, SOLID = 3;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final int look;
    private boolean on;
    private int icon;
    private Step step;

    interface Step {
        void step(int by);
    }

    Chip(Context c, int look, String text, Runnable click) {
        super(c);
        this.look = look;
        U.style(this, 11.5f, U.INK, U.MEDIUM);
        setText(text);
        setGravity(look == BLOCK ? Gravity.CENTER_VERTICAL | Gravity.LEFT : Gravity.CENTER);
        setMaxLines(look == BLOCK ? 2 : 1);
        setEllipsize(TextUtils.TruncateAt.END);
        setMaxWidth(U.px(look == TAB ? 300 : 230));
        setMinHeight(U.px(30));
        pad();
        setFocusable(true);
        setClickable(true);
        U.plainFocus(this);
        setBackground(null);
        if (click != null) setOnClickListener(v -> click.run());
        colour();
    }

    @Override
    protected void onTextChanged(CharSequence text, int start, int before, int after) {
        super.onTextChanged(text, start, before, after);
        pad();
    }

    private void pad() {
        if (step != null) return;
        boolean bare = getText().length() == 0;
        int side = U.px(look == BLOCK ? 12 : 13);
        setPadding(icon == NONE ? side : U.px(bare ? 30 : 29), 0, bare ? 0 : side, 0);
    }

    Chip icon(int icon) {
        this.icon = icon;
        pad();
        invalidate();
        return this;
    }

    Chip on(boolean on) {
        this.on = on;
        setSelected(on);
        colour();
        return this;
    }

    /** Left and right change its value, as does a touch on either half. */
    @SuppressLint("ClickableViewAccessibility")
    Chip steps(Step step) {
        this.step = step;
        setPadding(U.px(26), 0, U.px(26), 0);
        setMinWidth(U.px(138));
        setOnTouchListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_UP) step.step(e.getX() < getWidth() / 2f ? -1 : 1);
            return true;
        });
        return this;
    }

    private boolean light() {
        return isFocused() || look == SOLID;
    }

    private void colour() {
        setTextColor(light() ? U.DARK : on || look == BLOCK ? U.INK : look == TAB ? 0xB3FFFFFF : 0xE0FFFFFF);
        invalidate();
    }

    @Override
    public boolean onKeyDown(int code, KeyEvent e) {
        if (step != null && (code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT)) {
            int by = e.getRepeatCount() > 12 ? 5 : 1; // held down: faster
            step.step(code == KeyEvent.KEYCODE_DPAD_LEFT ? -by : by);
            return true;
        }
        return super.onKeyDown(code, e);
    }

    @Override
    protected void onFocusChanged(boolean gain, int direction, Rect previous) {
        super.onFocusChanged(gain, direction, previous);
        colour();
        animate().scaleX(gain && look != BLOCK ? 1.06f : 1).scaleY(gain && look != BLOCK ? 1.06f : 1).setDuration(120).start();
    }

    @Override
    protected void onDraw(Canvas c) {
        float in = look == BLOCK ? U.px(1) : U.px(3), w = getWidth(), h = getHeight();
        float r = look == BLOCK ? U.px(8) : (h - 2 * in) / 2;
        int fill = light() ? U.INK : on ? U.SLATE : isPressed() ? 0x40FFFFFF : look == OPTION ? 0x17FFFFFF : 0;
        p.setStyle(Paint.Style.FILL);
        p.setColor(fill);
        if (fill != 0) c.drawRoundRect(in, in, w - in, h - in, r, r, p);
        if (on && isFocused() && look == OPTION) { // white hides the slate: a dot still says it is chosen
            p.setColor(U.SLATE);
            c.drawCircle(U.px(8.5f), h / 2, U.px(2), p);
        }
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(U.px(1.4f));
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setColor(getCurrentTextColor());
        float cy = h / 2, u = U.u;
        if (step != null) {
            arrow(c, 14 * u, cy, -1);
            arrow(c, w - 14 * u, cy, 1);
        }
        if (icon != NONE) icon(c, icon, getText().length() == 0 ? w / 2 : 18 * u, cy, u * 0.86f);
        super.onDraw(c);
    }

    private void arrow(Canvas c, float x, float y, int way) {
        float u = U.u;
        path.reset();
        path.moveTo(x - way * 1.8f * u, y - 3.6f * u);
        path.lineTo(x + way * 1.8f * u, y);
        path.lineTo(x - way * 1.8f * u, y + 3.6f * u);
        c.drawPath(path, p);
    }

    private void icon(Canvas c, int icon, float x, float y, float u) {
        path.reset();
        if (icon == DICE) {
            c.drawRoundRect(x - 6 * u, y - 6 * u, x + 6 * u, y + 6 * u, 2.6f * u, 2.6f * u, p);
            p.setStyle(Paint.Style.FILL);
            for (int i = -1; i <= 1; i++) c.drawCircle(x + i * 3 * u, y + i * 3 * u, 1.15f * u, p);
        } else if (icon == CROSS) {
            c.drawLine(x - 4 * u, y - 4 * u, x + 4 * u, y + 4 * u, p);
            c.drawLine(x + 4 * u, y - 4 * u, x - 4 * u, y + 4 * u, p);
        } else if (icon == TUNE) {
            float[] knob = {2.5f, -2.5f, 1};
            for (int i = 0; i < 3; i++) {
                float line = y + (i - 1) * 4.4f * u, k = x + knob[i] * u;
                c.drawLine(x - 6.5f * u, line, k - 1.9f * u, line, p);
                c.drawLine(k + 1.9f * u, line, x + 6.5f * u, line, p);
                c.drawCircle(k, line, 1.7f * u, p);
            }
        } else {
            path.moveTo(x - 7 * u, y - 2.4f * u);
            path.lineTo(x - 4 * u, y - 2.4f * u);
            path.lineTo(x - 0.6f * u, y - 5.4f * u);
            path.lineTo(x - 0.6f * u, y + 5.4f * u);
            path.lineTo(x - 4 * u, y + 2.4f * u);
            path.lineTo(x - 7 * u, y + 2.4f * u);
            path.close();
            c.drawPath(path, p);
            if (icon == MUTED) {
                c.drawLine(x + 3 * u, y - 2.4f * u, x + 7.4f * u, y + 2.4f * u, p);
                c.drawLine(x + 7.4f * u, y - 2.4f * u, x + 3 * u, y + 2.4f * u, p);
            } else {
                c.drawArc(x - 2.4f * u, y - 3.4f * u, x + 4.4f * u, y + 3.4f * u, -50, 100, false, p);
                c.drawArc(x - 4 * u, y - 6 * u, x + 8 * u, y + 6 * u, -50, 100, false, p);
            }
        }
    }
}
