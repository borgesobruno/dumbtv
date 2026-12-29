package tv.dumbtv.home.watch;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;
import java.util.ArrayList;
import java.util.List;

/** The posters the filters leave, changing as they change. */
@SuppressLint("ViewConstructor")
final class Wall extends View {
    private static final int COLUMNS = 3, STAGGER_MS = 35, FADE_MS = 260;
    private final Paint image = new Paint(Paint.FILTER_BITMAP_FLAG), fade = new Paint(Paint.DITHER_FLAG);
    private final RectF r = new RectF();
    private final int page;
    private List<Title> titles = new ArrayList<>();
    private long since;

    Wall(Context c, int page) {
        super(c);
        this.page = page;
    }

    void set(List<Title> t) {
        boolean same = t.size() == titles.size();
        for (int i = 0; same && i < Math.min(9, t.size()); i++) same = t.get(i).key().equals(titles.get(i).key());
        titles = t;
        if (!same) since = SystemClock.uptimeMillis();
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        fade.setShader(new LinearGradient(0, h * 0.55f, 0, h, page & 0x00FFFFFF, page, Shader.TileMode.CLAMP));
    }

    @Override
    protected void onDraw(Canvas c) {
        float gap = U.px(10), w = (getWidth() - gap * (COLUMNS - 1)) / COLUMNS, h = w * 1.5f;
        long t = SystemClock.uptimeMillis() - since;
        int rows = (int) Math.ceil(getHeight() / (h + gap));
        for (int i = 0; i < titles.size() && i < rows * COLUMNS; i++) {
            float in = Math.max(0, Math.min(1, (t - i * STAGGER_MS) / (float) FADE_MS));
            in = 1 - (1 - in) * (1 - in) * (1 - in);
            float x = i % COLUMNS * (w + gap), y = i / COLUMNS * (h + gap) + (1 - in) * U.px(12);
            r.set(x, y, x + w, y + h);
            Bitmap b = Images.poster(titles.get(i).poster, U.px(Rows.WIDE), U.px(Rows.TALL), U.px(Rows.CORNER), this::invalidate);
            if (b == null) continue;
            image.setAlpha(Math.round(255 * in));
            c.drawBitmap(b, null, r, image);
        }
        c.drawRect(0, getHeight() * 0.55f, getWidth(), getHeight(), fade);
        if (t < FADE_MS + 9 * STAGGER_MS) postInvalidateOnAnimation();
    }
}
