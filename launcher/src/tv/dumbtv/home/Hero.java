package tv.dumbtv.home;

import android.animation.ValueAnimator;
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
import android.os.SystemClock;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.KeyEvent;
import android.view.animation.DecelerateInterpolator;
import android.widget.Toast;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * The large banner at the top of the home screen, in the manner of a streaming app's own: the
 * artwork of one suggestion from {@link Picks} fills the right of the screen and fades into
 * whatever background is behind it, with the title, summary and an Open button on the left.
 * The clock and the + button sit on top of it (Home lays them out). Left and right step
 * through the suggestions, OK opens the one shown, and it moves on by itself every few seconds,
 * a little slower while it has the focus.
 *
 * Moving on cross-fades the artwork, slides the text across, and slides the long dot of the
 * suggestion shown to the next one; that dot fills up as its time runs.
 */
final class Hero extends android.view.View {
    /** How far above the bottom edge the dots run; Home lines the clock and + up on it. */
    static final int DOTS_DP = 26;
    /** Where the artwork starts, as a share of the width; it is fully faded in by ART_SOLID. */
    private static final float ART_LEFT = 0.30f, ART_SOLID = 0.62f;
    private static final long TRANSITION_MS = 520;
    /** Extra time on each suggestion while the banner has the focus; it keeps moving all the same. */
    private static final long FOCUSED_EXTRA_MS = 5000;

    /** One suggestion as drawn: its faded artwork and its laid-out text. */
    private final class Slide {
        Picks.Pick pick;
        Bitmap faded;
        Drawable art;
        StaticLayout title, text;
        CharSequence app, button, hold;
        int color;
        float buttonW;
        boolean stale;
    }

    private List<Picks.Pick> picks = Collections.emptyList();
    /** The suggestion each list was on when the banner last left it, by list id. */
    private final Map<String, String> leftAt = new HashMap<>();
    private String listId;
    private int index, from = -1;
    private final int height, left;
    private final RectF pill = new RectF(), bar = new RectF();
    private final Paint mask = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint scrim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint image = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint pillFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint appPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint titlePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint pillPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private Shader fadeLeft, fadeBottom, shade;
    private Slide now = new Slide(), before = new Slide();
    /** 0 to 1 through a change of suggestion; 1 when none is under way. */
    private float shift = 1f;
    private ValueAnimator transition;
    private int accent = 0xFF4C8DFF;
    private long advanceMs = 5000, tickAt;
    private boolean running;
    private Consumer<Drawable> onArt;
    private Drawable announced;
    private final Runnable advance = new Runnable() {
        @Override
        public void run() {
            step(1);
            tickAt = SystemClock.uptimeMillis();
            postDelayed(this, turn());
        }
    };

    Hero(Context c) {
        super(c);
        height = Ui.dp(c, 345);
        left = Ui.dp(c, 56);
        mask.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
        appPaint.setTypeface(Ui.MEDIUM);
        appPaint.setTextSize(sp(12));
        appPaint.setLetterSpacing(0.16f);
        titlePaint.setTypeface(Ui.LIGHT);
        titlePaint.setTextSize(sp(38));
        textPaint.setTypeface(Ui.MEDIUM);
        textPaint.setTextSize(sp(15));
        pillPaint.setTypeface(Ui.MEDIUM);
        pillPaint.setTextSize(sp(14));
        setFocusable(true);
        setClickable(true);
        setOnClickListener(v -> open());
        // Holding OK opens the other of Stremio and the service's app (Prime Video, Disney+…).
        setLongClickable(true);
        setOnLongClickListener(v -> {
            if (picks.isEmpty()) return false;
            Picks.Pick p = picks.get(index);
            if (!Tmdb.holdOpensOther(getContext(), p)) return false;
            Tmdb.openOther(getContext(), p);
            return true;
        });
        setVisibility(GONE);
    }

    void setAccent(int accent) {
        this.accent = accent;
        invalidate();
    }

    /** {@code listener} gets each new artwork shown, for the Ambient background. */
    void setOnArt(Consumer<Drawable> listener) {
        onArt = listener;
    }

    /** The artwork on show now, or null. */
    Drawable art() {
        return now.art;
    }

    /**
     * Shows {@code list}, named {@code id} (an app, or all of them): on the same suggestion when
     * it is still there, otherwise where this list was left last time, otherwise its first.
     */
    void setPicks(List<Picks.Pick> list, String id) {
        Picks.Pick was = picks.isEmpty() ? null : picks.get(index);
        if (was != null && listId != null) leftAt.put(listId, was.key);
        String resume = leftAt.get(id);
        listId = id;
        picks = list;
        index = 0;
        boolean kept = false;
        for (int i = 0; was != null && i < list.size(); i++) {
            if (was.key.equals(list.get(i).key)) {
                index = i;
                kept = true;
            }
        }
        for (int i = 0; !kept && resume != null && i < list.size(); i++) {
            if (resume.equals(list.get(i).key)) index = i;
        }
        // A different suggestion now (the app in focus changed): move to it like a step.
        if (was != null && !list.isEmpty() && list.get(index) != was && now.pick != null) {
            from = -1;
            begin();
        }
        // The Open button's wording may have changed with the options: lay it out again on the
        // next draw. (Clearing it instead let a slide that had just become the outgoing one be
        // drawn with no text, which crashed when tiles were scrolled quickly.)
        now.stale = true;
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
        tickAt = SystemClock.uptimeMillis();
        if (advanceMs > 0) postDelayed(advance, turn());
        invalidate();
    }

    /** Time on one suggestion: the chosen speed, and FOCUSED_EXTRA_MS more while the banner has the focus. */
    private long turn() {
        return advanceMs + (isFocused() ? FOCUSED_EXTRA_MS : 0);
    }

    void stop() {
        running = false;
        removeCallbacks(advance);
    }

    private void step(int by) {
        if (picks.size() < 2) return;
        from = index;
        index = (index + by + picks.size()) % picks.size();
        begin();
    }

    /** Keeps what is on screen as the outgoing slide and animates to the one at {@code index}. */
    private void begin() {
        Slide out = now;
        now = before;
        before = out;
        now.pick = null;
        if (transition != null) transition.cancel();
        if (before.pick == null) {
            shift = 1f;
            invalidate();
            return;
        }
        transition = ValueAnimator.ofFloat(0f, 1f);
        transition.setDuration(TRANSITION_MS);
        transition.setInterpolator(new DecelerateInterpolator(1.6f));
        transition.addUpdateListener(a -> {
            shift = (Float) a.getAnimatedValue();
            invalidate();
        });
        shift = 0f;
        transition.start();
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
            Toast.makeText(getContext(), L.t("Could not open that"), Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public boolean onKeyDown(int code, KeyEvent e) {
        if (picks.size() > 1 && (code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT)) {
            step(code == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1);
            if (running) start(); // a full turn for the one just picked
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
        // Eased rather than straight fades, so the picture melts away instead of ending in a band.
        fadeLeft = new LinearGradient(0, 0, solid, 0,
                new int[] {0x00000000, 0x14000000, 0x52000000, 0xA8000000, 0xE6000000, 0xFF000000},
                new float[] {0f, 0.18f, 0.40f, 0.62f, 0.84f, 1f}, Shader.TileMode.CLAMP);
        fadeBottom = new LinearGradient(0, h * 0.34f, 0, h,
                new int[] {0xFF000000, 0xE6000000, 0xA8000000, 0x52000000, 0x14000000, 0x00000000},
                new float[] {0f, 0.18f, 0.40f, 0.62f, 0.84f, 1f}, Shader.TileMode.CLAMP);
        // Darkens the artwork where the summary runs over it; faded out with the rest.
        shade = new LinearGradient(0, 0, solid + w * 0.08f, 0, 0x99000000, 0x00000000, Shader.TileMode.CLAMP);
        for (Slide s : new Slide[] {now, before}) {
            s.art = null;
            s.title = null;
        }
    }

    @Override
    protected void onFocusChanged(boolean focused, int direction, android.graphics.Rect previous) {
        super.onFocusChanged(focused, direction, previous);
        if (running) start(); // a fresh turn, at the length that now applies
        invalidate();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (transition != null) transition.cancel();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (picks.isEmpty()) return;
        int w = getWidth(), h = getHeight();
        Picks.Pick p = picks.get(index);
        // The backdrop is decoded on demand, and the next one ahead of time.
        Picks.request(getContext(), p);
        if (picks.size() > 1) Picks.request(getContext(), picks.get((index + 1) % picks.size()));
        prepare(now, p, w, h);
        if (now.art != announced && onArt != null) {
            announced = now.art;
            onArt.accept(announced);
        }

        float in = shift, out = 1f - shift;
        boolean blending = in < 1f && before.pick != null && before.title != null && before.button != null;
        float slide = Ui.dp(getContext(), 28);
        if (blending) drawArt(canvas, before, out, w, 1f);
        // The incoming artwork settles from a touch larger, as it fades in.
        drawArt(canvas, now, blending ? in : 1f, w, blending ? 1.035f - 0.035f * in : 1f);

        float dots = h - Ui.dp(getContext(), DOTS_DP);
        float pillBottom = dots - Ui.dp(getContext(), 22);
        float pillTop = pillBottom - Ui.dp(getContext(), 38);
        if (blending) drawText(canvas, before, out, -slide * in, pillTop);
        drawText(canvas, now, blending ? in : 1f, blending ? slide * out : 0, pillTop);

        boolean focused = isFocused();
        float buttonW = blending ? before.buttonW + (now.buttonW - before.buttonW) * in : now.buttonW;
        pill.set(left, pillTop, left + buttonW, pillBottom);
        pillFill.setColor(focused ? accent : 0x33FFFFFF);
        float r = pill.height() / 2;
        canvas.drawRoundRect(pill, r, r, pillFill);
        int ink = focused ? Ui.ink(accent) : Ui.TEXT;
        float base = pill.centerY() - (pillPaint.ascent() + pillPaint.descent()) / 2;
        float inset = Ui.dp(getContext(), 22);
        if (blending) {
            pillPaint.setColor(withAlpha(ink, out));
            canvas.drawText(before.button, 0, before.button.length(), left + inset, base, pillPaint);
        }
        pillPaint.setColor(withAlpha(ink, blending ? in : 1f));
        canvas.drawText(now.button, 0, now.button.length(), left + inset, base, pillPaint);
        if (focused && now.hold != null) {
            textPaint.setColor(withAlpha(0x99FFFFFF, blending ? in : 1f));
            textPaint.clearShadowLayer();
            canvas.drawText(now.hold, 0, now.hold.length(), pill.right + Ui.dp(getContext(), 16), base, textPaint);
        }

        if (picks.size() > 1) drawDots(canvas, dots, focused);
    }

    /**
     * The dots, the one shown drawn long. Through a change the long one slides from the old
     * place to the new; while the banner runs by itself it fills up with the time left.
     */
    private void drawDots(Canvas canvas, float y, boolean focused) {
        float d = Ui.dp(getContext(), 6), wide = Ui.dp(getContext(), 24), gap = Ui.dp(getContext(), 6);
        float x = left;
        boolean timed = running && advanceMs > 0;
        float filled = timed ? Math.min(1f, (SystemClock.uptimeMillis() - tickAt) / (float) turn()) : 1f;
        for (int i = 0; i < picks.size(); i++) {
            float grow = i == index ? shift : i == from && shift < 1f ? 1f - shift : 0f;
            float width = d + (wide - d) * grow;
            bar.set(x, y - d / 2, x + width, y + d / 2);
            dot.setColor(i == index || grow > 0 ? 0x59FFFFFF : 0x33FFFFFF);
            canvas.drawRoundRect(bar, d / 2, d / 2, dot);
            if (i == index) {
                dot.setColor(Ui.TEXT);
                bar.right = x + Math.max(d, width * filled);
                canvas.drawRoundRect(bar, d / 2, d / 2, dot);
            }
            x += width + gap;
        }
        // Keeps the fill moving; only this strip is redrawn.
        if (timed) postInvalidateOnAnimation(left, (int) (y - d), (int) x, (int) (y + d));
    }

    /** Lays out {@code s} for {@code p} and fades its artwork, each only when it changed. */
    private void prepare(Slide s, Picks.Pick p, int w, int h) {
        if (s.pick != p || s.title == null || s.button == null || s.stale) {
            s.pick = p;
            s.stale = false;
            int room = Math.max(1, Math.round(w * 0.40f));
            s.app = p.app.toString().toUpperCase(Locale.ROOT);
            boolean stremio = Tmdb.viaStremio(getContext(), p);
            s.button = L.f("Open in %s", stremio ? "Stremio" : p.app);
            s.hold = Tmdb.holdOpensOther(getContext(), p) ? L.t("Hold") : null;
            s.title = lines(p.title, titlePaint, room, 2);
            s.text = TextUtils.isEmpty(p.text) ? null : lines(p.text, textPaint, room, 3);
            s.color = labelColor(p.color);
            s.buttonW = pillPaint.measureText(s.button, 0, s.button.length()) + Ui.dp(getContext(), 44);
        }
        Drawable art = p.backdrop != null ? p.backdrop : p.image;
        if (art == null || art == s.art) return;
        int artLeft = Math.round(w * ART_LEFT), rw = w - artLeft;
        if (s.faded == null || s.faded.getWidth() != rw || s.faded.getHeight() != h) {
            if (s.faded != null) s.faded.recycle();
            s.faded = Bitmap.createBitmap(rw, h, Bitmap.Config.ARGB_8888);
        }
        // Faded in a bitmap of its own: masking straight onto the screen erased the background
        // under it too.
        s.faded.eraseColor(0);
        Canvas c = new Canvas(s.faded);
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
        s.art = art;
    }

    /** The slide's artwork in the right of the view, at {@code alpha}, scaled about its centre. */
    private void drawArt(Canvas canvas, Slide s, float alpha, int w, float scale) {
        if (s.art == null || s.faded == null || alpha <= 0f) return;
        int artLeft = Math.round(w * ART_LEFT);
        image.setAlpha(Math.round(alpha * 255));
        canvas.save();
        canvas.scale(scale, scale, artLeft + s.faded.getWidth() / 2f, s.faded.getHeight() / 2f);
        canvas.drawBitmap(s.faded, artLeft, 0, image);
        canvas.restore();
    }

    /** Laid out from the bottom up, so a one-line title and a long one end at the same place. */
    private void drawText(Canvas canvas, Slide s, float alpha, float dx, float pillTop) {
        if (s.title == null || alpha <= 0f) return;
        float textTop = pillTop - Ui.dp(getContext(), 18) - (s.text == null ? 0 : s.text.getHeight());
        float titleTop = textTop - Ui.dp(getContext(), 10) - s.title.getHeight();
        float appBase = titleTop - Ui.dp(getContext(), 10);
        int shadow = withAlpha(0x99000000, alpha);
        canvas.save();
        canvas.translate(dx, 0);
        appPaint.setColor(withAlpha(s.color, alpha));
        appPaint.setShadowLayer(Ui.dp(getContext(), 6), 0, 0, shadow);
        canvas.drawText(s.app, 0, s.app.length(), left, appBase, appPaint);
        titlePaint.setColor(withAlpha(Ui.TEXT, alpha));
        titlePaint.setShadowLayer(Ui.dp(getContext(), 10), 0, 0, shadow);
        canvas.save();
        canvas.translate(left, titleTop);
        s.title.draw(canvas);
        canvas.restore();
        if (s.text != null) {
            textPaint.setColor(withAlpha(0xCCFFFFFF, alpha));
            textPaint.setShadowLayer(Ui.dp(getContext(), 6), 0, 0, shadow);
            canvas.save();
            canvas.translate(left, textTop);
            s.text.draw(canvas);
            canvas.restore();
        }
        canvas.restore();
    }

    /** {@code color} with its own alpha scaled by {@code a}. */
    private static int withAlpha(int color, float a) {
        return (Math.round(Color.alpha(color) * a) << 24) | (color & 0x00FFFFFF);
    }

    /** The app's brand colour for its name, unless it is too dark to read on the fade. */
    private static int labelColor(int color) {
        if (color == 0 || Color.alpha(color) < 0xFF || Color.luminance(color) < 0.08f) return Ui.MUTED;
        return color;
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
