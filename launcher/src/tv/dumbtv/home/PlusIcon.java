package tv.dumbtv.home;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

/**
 * A + drawn from two strokes about the exact centre of its bounds, used as the foreground of
 * the round All apps button. A text "+" sits on the font's baseline and looks off centre.
 * {@link WatchIcon} draws another shape the same way.
 */
class PlusIcon extends Drawable {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float half;
    private int accent = 0xFF4C8DFF;
    private boolean focused;

    PlusIcon(float size, float stroke) {
        half = size / 2;
        paint.setStrokeWidth(stroke);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(Ui.TEXT);
    }

    void setAccent(int accent) {
        this.accent = accent;
        paint.setColor(focused ? Ui.ink(accent) : Ui.TEXT);
        invalidateSelf();
    }

    @Override
    public void draw(Canvas canvas) {
        Rect b = getBounds();
        shape(canvas, b, half, paint);
    }

    void shape(Canvas canvas, Rect b, float half, Paint paint) {
        float cx = b.exactCenterX(), cy = b.exactCenterY();
        canvas.drawLine(cx - half, cy, cx + half, cy, paint);
        canvas.drawLine(cx, cy - half, cx, cy + half, paint);
    }

    @Override
    public boolean isStateful() {
        return true;
    }

    /** Takes the ink colour of the accent fill while the button has the focus. */
    @Override
    protected boolean onStateChange(int[] state) {
        boolean now = false;
        for (int s : state) {
            if (s == android.R.attr.state_focused) now = true;
        }
        if (now == focused) return false;
        focused = now;
        paint.setColor(focused ? Ui.ink(accent) : Ui.TEXT);
        return true;
    }

    @Override
    public void setAlpha(int alpha) {
        paint.setAlpha(alpha);
    }

    @Override
    public void setColorFilter(ColorFilter filter) {
        paint.setColorFilter(filter);
    }

    @Override
    @SuppressWarnings("deprecation")
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
