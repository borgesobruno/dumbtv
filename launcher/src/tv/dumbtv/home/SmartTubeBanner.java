package tv.dumbtv.home;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;

/**
 * SmartTube's card, laid out like Prime Video's: a diagonal gradient of SmartTube's red, darker
 * at the bottom left, with the logo all in white: its own icon with the colours swapped (a white
 * TV with the S in red) and the name in bold white type beside it. Its own banner sits badly
 * among the other cards.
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
    private final int red;
    private final Rect to = new Rect();
    private Rect shaded;

    /** Slow (draws and walks the icon's pixels): call off the UI thread, as Catalog.art is. */
    SmartTubeBanner(Drawable appIcon) {
        icon = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888);
        appIcon.setBounds(0, 0, SIZE, SIZE);
        appIcon.draw(new Canvas(icon));
        int[] px = new int[SIZE * SIZE];
        icon.getPixels(px, 0, SIZE, 0, 0, SIZE, SIZE);
        red = brand(px);
        // c' = red + white - c on each channel: the red TV turns white and the white S red, the
        // antialiased edges landing in between. Alpha is kept.
        int rr = Color.red(red) + 255, rg = Color.green(red) + 255, rb = Color.blue(red) + 255;
        for (int i = 0; i < px.length; i++) {
            int c = px[i], a = c >>> 24;
            if (a == 0) continue;
            px[i] = a << 24 | clamp(rr - Color.red(c)) << 16 | clamp(rg - Color.green(c)) << 8 | clamp(rb - Color.blue(c));
        }
        icon.setPixels(px, 0, SIZE, 0, 0, SIZE, SIZE);
        word.setColor(0xFFFFFFFF);
        word.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        word.setLetterSpacing(-0.01f);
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

    /** {@code color} with each channel scaled by {@code f} (below 1 darker, above 1 lighter). */
    private static int scale(int color, float f) {
        return Color.rgb(clamp(Math.round(Color.red(color) * f)), clamp(Math.round(Color.green(color) * f)),
                clamp(Math.round(Color.blue(color) * f)));
    }

    @Override
    public void draw(Canvas canvas) {
        Rect b = getBounds();
        if (!b.equals(shaded)) {
            // Bottom left a deeper red, top right a brighter one, as Prime Video's blue runs.
            field.setShader(new LinearGradient(b.left, b.bottom, b.right, b.top,
                    scale(red, 0.72f), scale(red, 1.12f), Shader.TileMode.CLAMP));
            shaded = new Rect(b);
        }
        canvas.drawRect(b, field);
        int side = Math.round(b.height() * 0.44f);
        word.setTextSize(b.height() * 0.22f);
        float text = word.measureText(NAME), gap = b.height() * 0.06f;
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
