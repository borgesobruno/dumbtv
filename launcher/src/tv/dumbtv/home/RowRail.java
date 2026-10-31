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
 * The column of dots left of the rows, under the tiles: one per row, the row in focus drawn long, sliding to the
 * next as the focus moves. It takes the focus from the first tile of a row, and then sits on a
 * dark capsule; while a row is being moved, arrows show above and below it.
 */
final class RowRail extends View {
    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint capsule = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint chevron = new Paint(Paint.ANTI_ALIAS_FLAG);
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
        chevron.setColor(Ui.TEXT);
        chevron.setStyle(Paint.Style.STROKE);
        chevron.setStrokeCap(Paint.Cap.ROUND);
        chevron.setStrokeJoin(Paint.Join.ROUND);
        pad = Ui.dp(c, 9);
        setFocusable(false);
    }

    /**
     * {@code count} rows, the one at {@code index} current; the long dot slides when it moves.
     * True when the focus went to another row (not on the first show, nor when rows came or went).
     */
    boolean show(int count, int index) {
        if (count == this.count && index == this.index) return false;
        boolean moved = count == this.count && this.count > 0;
        boolean animate = moved && this.index >= 0 && isShown() && getAlpha() > 0f;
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
        return moved;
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
        // A capsule only while it has the focus; passing from row to row shows the dots alone.
        if (isFocused()) {
            capsule.setColor(0xFF2A2B30);
            bar.set(0, arrows, getWidth(), arrows + h + pad * 2);
            canvas.drawRoundRect(bar, getWidth() / 2f, getWidth() / 2f, capsule);
        }
        for (int i = 0; i < count; i++) {
            float grow = i == index ? shift : i == from && shift < 1f ? 1f - shift : 0f;
            float len = d + (tall - d) * grow;
            bar.set(x, y, x + d, y + len);
            dot.setColor(i == index ? Ui.TEXT : grow > 0 ? 0x59FFFFFF : 0x33FFFFFF);
            canvas.drawRoundRect(bar, d / 2, d / 2, dot);
            y += len + gap;
        }
        if (moving) {
            // Open chevrons above and below the capsule, in the room kept for them.
            float cx = getWidth() / 2f, w = Ui.dp(getContext(), 5), hh = Ui.dp(getContext(), 3.5f);
            float top = arrows - Ui.dp(getContext(), 6), bottom = arrows + h + pad * 2 + Ui.dp(getContext(), 6);
            chevron.setStrokeWidth(Ui.dp(getContext(), 1.8f));
            arrow.reset();
            arrow.moveTo(cx - w, top);
            arrow.lineTo(cx, top - hh);
            arrow.lineTo(cx + w, top);
            arrow.moveTo(cx - w, bottom);
            arrow.lineTo(cx, bottom + hh);
            arrow.lineTo(cx + w, bottom);
            canvas.drawPath(arrow, chevron);
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        if (slide != null) slide.cancel();
        super.onDetachedFromWindow();
    }
}
