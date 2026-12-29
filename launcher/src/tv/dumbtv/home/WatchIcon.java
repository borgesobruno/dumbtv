package tv.dumbtv.home;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;

/**
 * A clapperboard, for the What to watch button. It keeps to the right end of its bounds, a
 * circle's width, so it stays put while the button opens to the left to show its name.
 */
final class WatchIcon extends PlusIcon {
    private final Path path = new Path();

    WatchIcon(float size, float stroke) {
        super(size, stroke);
    }

    @Override
    void shape(Canvas canvas, Rect b, float half, Paint paint) {
        float cx = b.right - b.height() / 2f, cy = b.exactCenterY() + half * 0.08f, w = half, h = half * 0.86f;
        float bar = cy - h * 0.18f, top = cy - h, slant = half * 0.34f;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeJoin(Paint.Join.ROUND);
        // The slate, then the clapper above it with its two stripes.
        path.rewind();
        path.addRoundRect(cx - w, top, cx + w, cy + h, half * 0.28f, half * 0.28f, Path.Direction.CW);
        path.moveTo(cx - w, bar);
        path.lineTo(cx + w, bar);
        for (int i = 0; i < 2; i++) {
            float x = cx - w * 0.42f + i * w * 0.8f;
            path.moveTo(x + slant / 2, top);
            path.lineTo(x - slant / 2, bar);
        }
        canvas.drawPath(path, paint);
    }
}
