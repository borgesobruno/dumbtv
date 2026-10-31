package tv.dumbtv.home;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;

/**
 * SmartTube's card, drawn here because its own banner sits badly among the others: a red field
 * with a small white rounded square in the middle, and a red S in it.
 */
final class SmartTubeBanner extends Drawable {
    static final String[] PACKAGES = {"org.smarttube.stable", "org.smarttube.beta",
            "com.liskovsoft.smarttubetv", "com.liskovsoft.smarttubetv.beta"};
    private static final int RED = 0xFFE3262F;

    private final Paint field = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint badge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint letter = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF square = new RectF();

    SmartTubeBanner() {
        field.setColor(RED);
        badge.setColor(0xFFFFFFFF);
        letter.setColor(RED);
        letter.setTextAlign(Paint.Align.CENTER);
        letter.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
    }

    static boolean covers(String pkg) {
        for (String p : PACKAGES) {
            if (p.equals(pkg)) return true;
        }
        return false;
    }

    @Override
    public void draw(Canvas canvas) {
        Rect b = getBounds();
        canvas.drawRect(b, field);
        float side = b.height() * 0.40f, cx = b.exactCenterX(), cy = b.exactCenterY();
        square.set(cx - side / 2, cy - side / 2, cx + side / 2, cy + side / 2);
        float r = side * 0.24f;
        canvas.drawRoundRect(square, r, r, badge);
        letter.setTextSize(side * 0.72f);
        canvas.drawText("S", cx, cy - (letter.ascent() + letter.descent()) / 2, letter);
    }

    @Override
    public int getIntrinsicWidth() {
        return 320;
    }

    @Override
    public int getIntrinsicHeight() {
        return 180;
    }

    @Override
    public void setAlpha(int alpha) {
        field.setAlpha(alpha);
        badge.setAlpha(alpha);
        letter.setAlpha(alpha);
    }

    @Override
    public void setColorFilter(ColorFilter filter) {
        field.setColorFilter(filter);
        badge.setColorFilter(filter);
        letter.setColorFilter(filter);
    }

    @Override
    @SuppressWarnings("deprecation")
    public int getOpacity() {
        return PixelFormat.OPAQUE;
    }
}
