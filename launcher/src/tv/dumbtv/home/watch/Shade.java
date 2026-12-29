package tv.dumbtv.home.watch;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.View;

/** Melts the picture into the page, on its left and below, in the page's own colour. */
@SuppressLint("ViewConstructor")
final class Shade extends View {
    // Eased rather than straight, as on dumbtv: the picture melts away instead of ending in a band.
    private static final int[] FADE = {0xFFFFFFFF, 0xE6FFFFFF, 0xA8FFFFFF, 0x52FFFFFF, 0x14FFFFFF, 0x00FFFFFF};
    private static final float[] AT = {0, 0.18f, 0.40f, 0.62f, 0.84f, 1};
    private final Paint side = new Paint(Paint.DITHER_FLAG), foot = new Paint(Paint.DITHER_FLAG),
            head = new Paint(Paint.DITHER_FLAG), corner = new Paint(Paint.DITHER_FLAG), solid = new Paint();
    private final float left, bottom;

    /** The picture runs from {@code left} to the right edge, and from the top to {@code bottom}. */
    Shade(Context c, float left, float bottom, float width) {
        super(c);
        this.left = left;
        this.bottom = bottom;
        side.setShader(new LinearGradient(left, 0, left + (width - left) * 0.56f, 0, FADE, AT, Shader.TileMode.CLAMP));
        foot.setShader(new LinearGradient(0, bottom, 0, bottom * 0.42f, FADE, AT, Shader.TileMode.CLAMP));
        // Behind the clock, for a white sky.
        corner.setShader(new RadialGradient(width, 0, width * 0.26f, new int[] {0xB3FFFFFF, 0x8CFFFFFF, 0x00FFFFFF},
                new float[] {0, 0.45f, 1}, Shader.TileMode.CLAMP));
        head.setShader(new LinearGradient(0, 0, 0, bottom * 0.3f, 0x80FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
    }

    void color(int page) {
        PorterDuffColorFilter f = new PorterDuffColorFilter(page, PorterDuff.Mode.SRC_IN);
        side.setColorFilter(f);
        foot.setColorFilter(f);
        head.setColorFilter(f);
        corner.setColorFilter(f);
        solid.setColor(page);
        invalidate();
    }

    @Override
    public boolean hasOverlappingRendering() {
        return true;
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth();
        c.drawRect(0, 0, left + 1, bottom, solid);
        c.drawRect(0, bottom - 1, w, getHeight(), solid);
        c.drawRect(left, 0, w, bottom, side);
        c.drawRect(left, 0, w, bottom, foot);
        c.drawRect(left, 0, w, bottom * 0.3f, head);
        c.drawRect(w * 0.7f, 0, w, bottom * 0.7f, corner);
    }
}
