package tv.dumbtv.home;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

/**
 * SmartTube's card, made from SmartTube's own icon (a red TV with a white S) with its colours
 * swapped: a white TV with a red S, on a field of the icon's red. Its own banner sits badly among
 * the other cards.
 */
final class SmartTubeBanner extends Drawable {
    static final String[] PACKAGES = {"org.smarttube.stable", "org.smarttube.beta",
            "com.liskovsoft.smarttubetv", "com.liskovsoft.smarttubetv.beta"};
    private static final int SIZE = 256;

    private final Paint field = new Paint();
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private final Bitmap swapped;
    private final Rect to = new Rect();

    /** Slow (draws and walks the icon's pixels): call off the UI thread, as Catalog.art is. */
    SmartTubeBanner(Drawable icon) {
        swapped = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888);
        icon.setBounds(0, 0, SIZE, SIZE);
        icon.draw(new Canvas(swapped));
        int[] px = new int[SIZE * SIZE];
        swapped.getPixels(px, 0, SIZE, 0, 0, SIZE, SIZE);
        int red = brand(px);
        // c' = red + white - c on each channel: the red becomes white, the white becomes red, and
        // the antialiased edges between them land in between. Alpha is kept.
        int rr = Color.red(red) + 255, rg = Color.green(red) + 255, rb = Color.blue(red) + 255;
        for (int i = 0; i < px.length; i++) {
            int c = px[i], a = c >>> 24;
            if (a == 0) continue;
            px[i] = a << 24 | clamp(rr - Color.red(c)) << 16 | clamp(rg - Color.green(c)) << 8 | clamp(rb - Color.blue(c));
        }
        swapped.setPixels(px, 0, SIZE, 0, 0, SIZE, SIZE);
        field.setColor(red);
    }

    static boolean covers(String pkg) {
        for (String p : PACKAGES) {
            if (p.equals(pkg)) return true;
        }
        return false;
    }

    /** The icon's red: the average of its opaque, strongly coloured pixels. */
    private static int brand(int[] px) {
        long r = 0, g = 0, b = 0, n = 0;
        for (int c : px) {
            if (c >>> 24 < 250) continue;
            int cr = Color.red(c), cg = Color.green(c), cb = Color.blue(c);
            int max = Math.max(cr, Math.max(cg, cb)), min = Math.min(cr, Math.min(cg, cb));
            if (max == 0 || (max - min) / (float) max < 0.5f) continue;
            r += cr;
            g += cg;
            b += cb;
            n++;
        }
        return n == 0 ? 0xFFE52D27 : Color.rgb((int) (r / n), (int) (g / n), (int) (b / n));
    }

    private static int clamp(int v) {
        return Math.max(0, Math.min(255, v));
    }

    @Override
    public void draw(Canvas canvas) {
        Rect b = getBounds();
        canvas.drawRect(b, field);
        int side = Math.round(b.height() * 0.62f);
        int cx = b.centerX(), cy = b.centerY();
        to.set(cx - side / 2, cy - side / 2, cx + side / 2, cy + side / 2);
        canvas.drawBitmap(swapped, null, to, paint);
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
    }

    @Override
    public void setColorFilter(ColorFilter filter) {
        field.setColorFilter(filter);
        paint.setColorFilter(filter);
    }

    @Override
    @SuppressWarnings("deprecation")
    public int getOpacity() {
        return PixelFormat.OPAQUE;
    }
}
