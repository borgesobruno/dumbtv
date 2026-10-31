package tv.dumbtv.home;

import android.app.PendingIntent;
import android.content.Context;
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
    private static final long ADVANCE_MS = 8000;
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
    private StaticLayout titleLayout, textLayout;
    private CharSequence appLine, pillLine, holdLine;
    private int laidOutFor = -1, accent = 0xFF4C8DFF;
    private final Runnable advance = new Runnable() {
        @Override
        public void run() {
            if (!isFocused()) step(1);
            postDelayed(this, ADVANCE_MS);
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

    void start() {
        removeCallbacks(advance);
        postDelayed(advance, ADVANCE_MS);
    }

    void stop() {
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
        float from = w * ART_LEFT, to = w * ART_SOLID;
        fadeLeft = new LinearGradient(from, 0, to, 0, 0x00000000, 0xFF000000, Shader.TileMode.CLAMP);
        fadeBottom = new LinearGradient(0, h * 0.5f, 0, h, 0xFF000000, 0x00000000, Shader.TileMode.CLAMP);
        // Darkens the faded edge of the artwork where the summary runs over it.
        shade = new LinearGradient(from, 0, to + w * 0.08f, 0, 0x99000000, 0x00000000, Shader.TileMode.CLAMP);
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
        scrim.setShader(shade);
        canvas.drawRect(w * ART_LEFT, 0, w * ART_SOLID + w * 0.08f, h, scrim);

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
     * Center-crops {@code art} into the right of the view, then masks its left and bottom edges
     * to transparent, so it blends into black, a colour or a wallpaper alike.
     */
    private void drawArt(Canvas canvas, Drawable art, int w, int h) {
        float artLeft = w * ART_LEFT, rw = w - artLeft;
        int iw = Math.max(1, art.getIntrinsicWidth()), ih = Math.max(1, art.getIntrinsicHeight());
        float scale = Math.max(rw / iw, (float) h / ih);
        float dw = iw * scale, dh = ih * scale;
        int dl = Math.round(artLeft + (rw - dw) / 2), dt = Math.round((h - dh) / 2);
        int layer = canvas.saveLayer(artLeft, 0, w, h, null);
        canvas.clipRect(artLeft, 0, w, h);
        art.setBounds(dl, dt, dl + Math.round(dw), dt + Math.round(dh));
        art.draw(canvas);
        mask.setShader(fadeLeft);
        canvas.drawRect(artLeft, 0, w, h, mask);
        mask.setShader(fadeBottom);
        canvas.drawRect(artLeft, 0, w, h, mask);
        canvas.restoreToCount(layer);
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
        holdLine = stremio ? "Hold OK: " + p.app : null;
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
