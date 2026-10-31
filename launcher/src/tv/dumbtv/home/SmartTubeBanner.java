package tv.dumbtv.home;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;

/**
 * SmartTube's card, laid out like the YouTube app's own banner: a white field with SmartTube's
 * icon (its red TV with the white S) and the name in dark, bold type beside it, centred. Its own
 * banner sits badly among the other cards.
 */
final class SmartTubeBanner extends Drawable {
    static final String[] PACKAGES = {"org.smarttube.stable", "org.smarttube.beta",
            "com.liskovsoft.smarttubetv", "com.liskovsoft.smarttubetv.beta"};
    private static final int SIZE = 256;
    private static final String NAME = "SmartTube";

    private final Paint field = new Paint();
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private final Paint word = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Bitmap icon;
    private final Rect to = new Rect();

    /** Draws the icon once; call off the UI thread, as Catalog.art is. */
    SmartTubeBanner(Drawable appIcon) {
        icon = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888);
        appIcon.setBounds(0, 0, SIZE, SIZE);
        appIcon.draw(new Canvas(icon));
        field.setColor(0xFFFFFFFF);
        word.setColor(0xFF212121);
        word.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        word.setLetterSpacing(-0.02f);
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
        // The icon's square has a margin round the TV, so it is drawn a little larger than the
        // type; the gap is on top of that margin.
        int side = Math.round(b.height() * 0.42f);
        word.setTextSize(b.height() * 0.19f);
        float text = word.measureText(NAME), gap = b.height() * 0.08f;
        float total = side + gap + text, x = b.exactCenterX() - total / 2;
        int cy = b.centerY();
        to.set(Math.round(x), cy - side / 2, Math.round(x) + side, cy + side / 2);
        canvas.drawBitmap(icon, null, to, paint);
        float base = cy - (word.ascent() + word.descent()) / 2;
        canvas.drawText(NAME, x + side + gap, base, word);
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
        paint.setAlpha(alpha);
        word.setAlpha(alpha);
    }

    @Override
    public void setColorFilter(ColorFilter filter) {
        field.setColorFilter(filter);
        paint.setColorFilter(filter);
        word.setColorFilter(filter);
    }

    @Override
    @SuppressWarnings("deprecation")
    public int getOpacity() {
        return PixelFormat.OPAQUE;
    }
}
