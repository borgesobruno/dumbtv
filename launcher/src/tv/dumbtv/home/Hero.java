package tv.dumbtv.home;

import android.app.PendingIntent;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.KeyEvent;
import android.widget.Toast;

import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * The large banner at the top of the home screen, in the manner of a streaming app's own: the
 * artwork of one suggestion from {@link Picks} fills the right of the screen and fades into
 * whatever background is behind it, with the title, summary and an Open button on the left.
 * The clock and the + button sit on top of it (Home lays them out). Left and right step
 * through the suggestions, OK opens the one shown, and it moves on by itself every few seconds
 * while it does not have the focus.
 */
final class Hero extends android.view.View {
    /** How far above the bottom edge the dots run; Home lines the clock and + up on it. */
    static final int DOTS_DP = 26;
    /** Where the artwork starts, as a share of the width; it is fully faded in by ART_SOLID. */
    private static final float ART_LEFT = 0.30f, ART_SOLID = 0.62f;

    private List<Picks.Pick> picks = Collections.emptyList();
    private int index;
    private final int height, left;
    private final RectF pill = new RectF();
    private final Paint mask = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint scrim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pillFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint appPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint titlePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint pillPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private Shader fadeLeft, fadeBottom, shade;
    /** The current artwork with its edges faded out, and the picture it was made from. */
    private Bitmap faded;
    private Drawable fadedArt;
    private StaticLayout titleLayout, textLayout;
    private CharSequence appLine, pillLine, holdLine;
    private int laidOutFor = -1, accent = 0xFF4C8DFF;
    private long advanceMs = 5000;
    private boolean running;
    private final Runnable advance = new Runnable() {
        @Override
        public void run() {
            if (!isFocused()) step(1);
            postDelayed(this, advanceMs);
        }
    };

    Hero(Context c) {
        super(c);
        height = Ui.dp(c, 330);
        left = Ui.dp(c, 56);
        mask.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
        int shadow = 0x99000000;
        appPaint.setTypeface(Ui.MEDIUM);
        appPaint.setTextSize(sp(12));
        appPaint.setLetterSpacing(0.16f);
        appPaint.setShadowLayer(Ui.dp(c, 6), 0, 0, shadow);
        titlePaint.setColor(Ui.TEXT);
        titlePaint.setTypeface(Ui.LIGHT);
        titlePaint.setTextSize(sp(38));
        titlePaint.setShadowLayer(Ui.dp(c, 10), 0, 0, shadow);
        textPaint.setColor(0xCCFFFFFF);
        textPaint.setTypeface(Ui.MEDIUM);
        textPaint.setTextSize(sp(15));
        textPaint.setShadowLayer(Ui.dp(c, 6), 0, 0, shadow);
        pillPaint.setTypeface(Ui.MEDIUM);
        pillPaint.setTextSize(sp(14));
        setFocusable(true);
        setClickable(true);
        setOnClickListener(v -> open());
        // Holding OK skips Stremio and opens the service itself (Prime Video, Disney+…).
        setLongClickable(true);
        setOnLongClickListener(v -> {
            if (picks.isEmpty()) return false;
            Picks.Pick p = picks.get(index);
            if (!Tmdb.viaStremio(getContext(), p)) return false;
            Tmdb.openApp(getContext(), p);
            return true;
        });
        setVisibility(GONE);
    }

    void setAccent(int accent) {
        this.accent = accent;
        invalidate();
    }

    /** Shows {@code list}, staying on the same suggestion when it is still there. */
    void setPicks(List<Picks.Pick> list) {
        String key = picks.isEmpty() ? null : picks.get(index).key;
        picks = list;
        index = 0;
        for (int i = 0; key != null && i < list.size(); i++) {
            if (key.equals(list.get(i).key)) index = i;
        }
        laidOutFor = -1;
        setVisibility(list.isEmpty() ? GONE : VISIBLE);
        invalidate();
    }

    /** How long each suggestion stays, or 0 to stay on one until left or right is pressed. */
    void setInterval(long ms) {
        if (ms == advanceMs) return;
        advanceMs = ms;
        if (isAttachedToWindow() && running) start();
    }

    void start() {
        running = true;
        removeCallbacks(advance);
        if (advanceMs > 0) postDelayed(advance, advanceMs);
    }

    void stop() {
        running = false;
        removeCallbacks(advance);
    }

    private void step(int by) {
        if (picks.size() < 2) return;
        index = (index + by + picks.size()) % picks.size();
        laidOutFor = -1;
        invalidate();
    }

    private void open() {
        if (picks.isEmpty()) return;
        Picks.Pick p = picks.get(index);
        if (p.open == null) {
            Tmdb.open(getContext(), p);
            return;
        }
        try {
            p.open.send();
        } catch (PendingIntent.CanceledException e) {
            Toast.makeText(getContext(), "Could not open that", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public boolean onKeyDown(int code, KeyEvent e) {
        if (picks.size() > 1 && code == KeyEvent.KEYCODE_DPAD_LEFT) {
            step(-1);
            return true;
        }
        if (picks.size() > 1 && code == KeyEvent.KEYCODE_DPAD_RIGHT) {
            step(1);
            return true;
        }
        return super.onKeyDown(code, e);
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        setMeasuredDimension(MeasureSpec.getSize(widthSpec), height);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        // In the artwork's own coordinates: it starts at ART_LEFT of the width.
        float solid = w * (ART_SOLID - ART_LEFT);
        fadeLeft = new LinearGradient(0, 0, solid, 0, 0x00000000, 0xFF000000, Shader.TileMode.CLAMP);
        fadeBottom = new LinearGradient(0, h * 0.5f, 0, h, 0xFF000000, 0x00000000, Shader.TileMode.CLAMP);
        // Darkens the artwork where the summary runs over it; faded out with the rest.
        shade = new LinearGradient(0, 0, solid + w * 0.08f, 0, 0x99000000, 0x00000000, Shader.TileMode.CLAMP);
        faded = null;
        laidOutFor = -1;
    }

    @Override
    protected void onFocusChanged(boolean focused, int direction, android.graphics.Rect previous) {
        super.onFocusChanged(focused, direction, previous);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (picks.isEmpty()) return;
        int w = getWidth(), h = getHeight();
        Picks.Pick p = picks.get(index);
        if (laidOutFor != index) layoutText(p, w);

        // The backdrop is decoded on demand, and the next one ahead of time.
        Picks.request(getContext(), p);
        if (picks.size() > 1) Picks.request(getContext(), picks.get((index + 1) % picks.size()));
        Drawable art = p.backdrop != null ? p.backdrop : p.image;
        if (art != null) drawArt(canvas, art, w, h);

        // Laid out from the bottom up, so a one-line title and a long one end at the same place.
        float dots = h - Ui.dp(getContext(), DOTS_DP);
        float pillBottom = dots - Ui.dp(getContext(), 22);
        float pillTop = pillBottom - Ui.dp(getContext(), 38);
        float textTop = pillTop - Ui.dp(getContext(), 18) - (textLayout == null ? 0 : textLayout.getHeight());
        float titleTop = textTop - Ui.dp(getContext(), 10) - titleLayout.getHeight();
        float appBase = titleTop - Ui.dp(getContext(), 10);

        appPaint.setColor(labelColor(p.color));
        canvas.drawText(appLine, 0, appLine.length(), left, appBase, appPaint);
        canvas.save();
        canvas.translate(left, titleTop);
        titleLayout.draw(canvas);
        canvas.restore();
        if (textLayout != null) {
            canvas.save();
            canvas.translate(left, textTop);
            textLayout.draw(canvas);
            canvas.restore();
        }

        boolean focused = isFocused();
        float pillW = pillPaint.measureText(pillLine, 0, pillLine.length()) + Ui.dp(getContext(), 44);
        pill.set(left, pillTop, left + pillW, pillBottom);
        pillFill.setColor(focused ? accent : 0x33FFFFFF);
        float r = pill.height() / 2;
        canvas.drawRoundRect(pill, r, r, pillFill);
        pillPaint.setColor(focused ? Ui.ink(accent) : Ui.TEXT);
        float base = pill.centerY() - (pillPaint.ascent() + pillPaint.descent()) / 2;
        canvas.drawText(pillLine, 0, pillLine.length(), left + Ui.dp(getContext(), 22), base, pillPaint);
        if (focused && holdLine != null) {
            textPaint.setAlpha(0x99);
            canvas.drawText(holdLine, 0, holdLine.length(), pill.right + Ui.dp(getContext(), 16), base, textPaint);
            textPaint.setAlpha(0xFF);
        }

        if (picks.size() > 1) {
            float dr = Ui.dp(getContext(), 3), gap = Ui.dp(getContext(), 12);
            for (int i = 0; i < picks.size(); i++) {
                dot.setColor(i == index ? Ui.TEXT : 0x40FFFFFF);
                canvas.drawCircle(left + dr + i * gap, dots, dr, dot);
            }
        }
    }

    /**
     * Draws {@code art} in the right of the view with its left and bottom edges faded out, so it
     * blends into black, a colour or a wallpaper alike. The fade is made once per picture, in a
     * bitmap of its own: masking straight onto the screen erased the background under it too.
     */
    private void drawArt(Canvas canvas, Drawable art, int w, int h) {
        int artLeft = Math.round(w * ART_LEFT), rw = w - artLeft;
        if (faded == null || faded.getWidth() != rw || faded.getHeight() != h) {
            if (faded != null) faded.recycle();
            faded = Bitmap.createBitmap(rw, h, Bitmap.Config.ARGB_8888);
            fadedArt = null;
        }
        if (fadedArt != art) {
            faded.eraseColor(0);
            Canvas c = new Canvas(faded);
            int iw = Math.max(1, art.getIntrinsicWidth()), ih = Math.max(1, art.getIntrinsicHeight());
            float scale = Math.max((float) rw / iw, (float) h / ih);
            int dw = Math.round(iw * scale), dh = Math.round(ih * scale);
            int dl = (rw - dw) / 2, dt = (h - dh) / 2;
            art.setBounds(dl, dt, dl + dw, dt + dh);
            art.draw(c);
            scrim.setShader(shade);
            c.drawRect(0, 0, rw, h, scrim);
            mask.setShader(fadeLeft);
            c.drawRect(0, 0, rw, h, mask);
            mask.setShader(fadeBottom);
            c.drawRect(0, 0, rw, h, mask);
            fadedArt = art;
        }
        canvas.drawBitmap(faded, artLeft, 0, null);
    }

    /** The app's brand colour for its name, unless it is too dark to read on the fade. */
    private static int labelColor(int color) {
        if (color == 0 || Color.alpha(color) < 0xFF || Color.luminance(color) < 0.08f) return Ui.MUTED;
        return color;
    }

    private void layoutText(Picks.Pick p, int w) {
        int room = Math.max(1, Math.round(w * 0.40f));
        appLine = p.app.toString().toUpperCase(Locale.ROOT);
        boolean stremio = Tmdb.viaStremio(getContext(), p);
        pillLine = "Open in " + (stremio ? "Stremio" : p.app);
        holdLine = stremio ? "Hold" : null;
        titleLayout = lines(p.title, titlePaint, room, 2);
        textLayout = TextUtils.isEmpty(p.text) ? null : lines(p.text, textPaint, room, 3);
        laidOutFor = index;
    }

    private static StaticLayout lines(CharSequence s, TextPaint paint, int width, int max) {
        return StaticLayout.Builder.obtain(s, 0, s.length(), paint, width)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setMaxLines(max)
                .setEllipsize(TextUtils.TruncateAt.END)
                .build();
    }

    private float sp(float v) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, getResources().getDisplayMetrics());
    }
}
