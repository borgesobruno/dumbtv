package tv.dumbtv.home;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/**
 * The column of dots left of the rows: one per row, the row in focus drawn long, sliding to the
 * next as the focus moves, on a dark capsule. It takes the focus from the first tile of a row
 * (the capsule lightens), and while a row is being moved arrows show above and below.
 */
final class RowRail extends View {
    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint capsule = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path arrow = new Path();
    private final RectF bar = new RectF();
    private final float d, tall, gap, pad;
    private int count, index, from = -1;
    private boolean moving;
    private float shift = 1f;
    private ValueAnimator slide;

    RowRail(Context c) {
        super(c);
        d = Ui.dp(c, 6);
        tall = Ui.dp(c, 22);
        gap = Ui.dp(c, 7);
        pad = Ui.dp(c, 9);
        setFocusable(false);
    }

    /** {@code count} rows, the one at {@code index} current; the long dot slides when it moves. */
    void show(int count, int index) {
        if (count == this.count && index == this.index) return;
        boolean animate = count == this.count && this.index >= 0 && isShown();
        from = animate ? this.index : -1;
        boolean resize = count != this.count;
        this.count = count;
        this.index = index;
        if (slide != null) slide.cancel();
        if (animate) {
            slide = ValueAnimator.ofFloat(0f, 1f);
            slide.setDuration(320);
            slide.setInterpolator(new DecelerateInterpolator(1.6f));
            slide.addUpdateListener(a -> {
                shift = (Float) a.getAnimatedValue();
                invalidate();
            });
            shift = 0f;
            slide.start();
        } else {
            shift = 1f;
        }
        setVisibility(count > 1 ? VISIBLE : INVISIBLE);
        if (resize) requestLayout();
        invalidate();
    }

    void setMoving(boolean on) {
        moving = on;
        invalidate();
    }

    @Override
    protected void onFocusChanged(boolean gained, int direction, android.graphics.Rect previous) {
        super.onFocusChanged(gained, direction, previous);
        invalidate();
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        float h = count == 0 ? 0 : (count - 1) * (d + gap) + tall;
        float arrows = Ui.dp(getContext(), 16) * 2;
        setMeasuredDimension(Math.round(d + pad * 2), Math.round(h + pad * 2 + arrows));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (count == 0) return;
        float arrows = Ui.dp(getContext(), 16);
        float x = pad, y = pad + arrows;
        float h = (count - 1) * (d + gap) + tall;
        // Always on a dark capsule, so it reads over a tile that scrolled under it; a lighter one
        // when it has the focus.
        capsule.setColor(isFocused() ? 0xFF2A2B30 : 0x99101113);
        bar.set(0, arrows, getWidth(), arrows + h + pad * 2);
        canvas.drawRoundRect(bar, getWidth() / 2f, getWidth() / 2f, capsule);
        float activeTop = 0, activeBottom = 0;
        for (int i = 0; i < count; i++) {
            float grow = i == index ? shift : i == from && shift < 1f ? 1f - shift : 0f;
            float len = d + (tall - d) * grow;
            bar.set(x, y, x + d, y + len);
            dot.setColor(i == index ? Ui.TEXT : grow > 0 ? 0x59FFFFFF : 0x33FFFFFF);
            canvas.drawRoundRect(bar, d / 2, d / 2, dot);
            if (i == index) {
                activeTop = y;
                activeBottom = y + len;
            }
            y += len + gap;
        }
        if (moving) {
            float cx = x + d / 2, w = Ui.dp(getContext(), 5), hh = Ui.dp(getContext(), 4);
            float g = Ui.dp(getContext(), 6);
            dot.setColor(Ui.TEXT);
            arrow.reset();
            arrow.moveTo(cx, activeTop - g - hh);
            arrow.lineTo(cx - w, activeTop - g);
            arrow.lineTo(cx + w, activeTop - g);
            arrow.close();
            arrow.moveTo(cx, activeBottom + g + hh);
            arrow.lineTo(cx - w, activeBottom + g);
            arrow.lineTo(cx + w, activeBottom + g);
            arrow.close();
            canvas.drawPath(arrow, dot);
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        if (slide != null) slide.cancel();
        super.onDetachedFromWindow();
    }
}
