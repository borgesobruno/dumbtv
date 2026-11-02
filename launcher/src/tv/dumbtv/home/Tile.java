package tv.dumbtv.home;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.media.tv.TvInputManager;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;

/** A card drawn in one pass: banner, or icon plus name, or an input name; focus ring on top. */
final class Tile extends View {
    private static final float FOCUS_SCALE = 1.04f;

    final Item item;
    final String kind;
    private final CharSequence title;
    private final int cardW, cardH, labelH;
    private final boolean labelAlways, labelOnFocus;
    private final float radius, stroke;
    private final RectF card = new RectF();
    /** The card's art, drawn once; see {@link #paintFace}. */
    private Bitmap face;
    private Drawable faceBanner, faceIcon;
    private final Paint facePaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint dim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint chevron = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path arrow = new Path();
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint inner = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint under = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private boolean moving;
    private final AfterglowTile afterglow;

    Tile(Context c, Item item, String kind, CharSequence title, int cardW, int cardH,
            String labels, int accent) {
        super(c);
        this.item = item;
        this.kind = kind;
        this.title = title;
        this.cardW = cardW;
        this.cardH = cardH;
        boolean app = Catalog.isApps(kind) && !item.add;
        boolean glow = "afterglow".equals(Config.get(c).get(Config.TILE_STYLE));
        afterglow = app && glow ? new AfterglowTile(c, item.id, title, accent) : null;
        // The Add card keeps the label space of its row, so a grid line stays even.
        labelH = Catalog.isApps(kind) && !glow ? Ui.dp(c, 26) : 0;
        labelAlways = "always".equals(labels);
        labelOnFocus = "focus".equals(labels);
        radius = Ui.dp(c, Config.get(c).corners());
        stroke = Ui.dp(c, afterglow == null ? 2.5f : 1f);

        fill.setColor(app ? Ui.SURFACE : 0xFF17181B);
        dim.setColor(0x99000000);
        chevron.setColor(Ui.TEXT);
        chevron.setStyle(Paint.Style.STROKE);
        chevron.setStrokeCap(Paint.Cap.ROUND);
        chevron.setStrokeJoin(Paint.Join.ROUND);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(stroke);
        ring.setColor(accent);
        dot.setColor(0xFF34C759);
        inner.setColor(Ui.TEXT);
        inner.setTypeface(Ui.MEDIUM);
        inner.setTextAlign(Paint.Align.CENTER);
        inner.setTextSize(Ui.dp(c, app ? 14 : 17));
        under.setColor(Ui.TEXT);
        under.setTypeface(Ui.MEDIUM);
        under.setTextAlign(Paint.Align.CENTER);
        under.setTextSize(Ui.dp(c, 13));

        setFocusable(true);
        setClickable(true);
        setLongClickable(true);
        setContentDescription(title);
    }

    void setMoving(boolean on) {
        moving = on;
        invalidate();
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        setMeasuredDimension(cardW, cardH + labelH);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        card.set(0, 0, cardW, cardH);
        if (afterglow != null) afterglow.resize(cardW, cardH);
        setPivotX(cardW / 2f);
        setPivotY(cardH / 2f);
    }

    @Override
    protected void onFocusChanged(boolean focused, int direction, Rect previous) {
        super.onFocusChanged(focused, direction, previous);
        animate().cancel();
        if (focused) {
            animate().scaleX(FOCUS_SCALE).scaleY(FOCUS_SCALE).setDuration(110).start();
        } else {
            setScaleX(1f);
            setScaleY(1f);
        }
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        Drawable banner = item.banner, icon = item.icon;
        if (afterglow != null || banner != null || icon != null) {
            // Art is drawn once into a card-sized bitmap and shown through an antialiased
            // rounded rectangle. Clipping to a rounded path is not antialiased on the TV's GPU,
            // which left the corners stepped.
            if (face == null || faceBanner != banner || faceIcon != icon) paintFace(banner, icon);
            canvas.drawRoundRect(card, radius, radius, facePaint);
        } else {
            canvas.drawRoundRect(card, radius, radius, fill);
            if (!Catalog.isApps(kind) || item.add) drawName(canvas);
        }
        if (moving) canvas.drawRoundRect(card, radius, radius, dim);

        if (afterglow != null) afterglow.edge(canvas, cardW, cardH, radius);

        if (item.state == TvInputManager.INPUT_STATE_CONNECTED) {
            float r = Ui.dp(getContext(), 3.5f);
            canvas.drawCircle(cardW - r * 3, r * 3, r, dot);
        }
        if (isFocused() || moving) {
            // Outside the card with a small gap, so no edge of the card shows beyond it.
            float out = Ui.dp(getContext(), 1.5f) + stroke / 2;
            ring.setPathEffect(moving ? new DashPathEffect(new float[] {stroke * 3, stroke * 2}, 0) : null);
            canvas.drawRoundRect(-out, -out, cardW + out, cardH + out, radius + out, radius + out, ring);
        }
        if (moving) drawArrows(canvas);
        boolean label = banner != null && (labelAlways || labelOnFocus && isFocused());
        if (labelH > 0 && label) {
            drawLine(canvas, under, cardW / 2f, cardH + labelH - Ui.dp(getContext(), 6));
        }
    }

    /** Draws the card's art (banner, icon and name, or Afterglow) into {@link #face}. */
    private void paintFace(Drawable banner, Drawable icon) {
        if (face == null) {
            face = Bitmap.createBitmap(cardW, cardH, Bitmap.Config.ARGB_8888);
            facePaint.setShader(new BitmapShader(face, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
        }
        face.eraseColor(0);
        Canvas c = new Canvas(face);
        c.drawRect(0, 0, cardW, cardH, fill);
        if (afterglow != null) {
            afterglow.draw(c, icon, cardW, cardH);
        } else if (banner != null) {
            banner.setBounds(0, 0, cardW, cardH);
            banner.draw(c);
        } else {
            int size = cardH * 46 / 100;
            int left = (cardW - size) / 2, top = cardH * 12 / 100;
            icon.setBounds(left, top, left + size, top + size);
            icon.draw(c);
            drawLine(c, inner, cardW / 2f, cardH - cardH * 13 / 100f);
        }
        faceBanner = banner;
        faceIcon = icon;
        if ("tile".equals(Config.get(getContext()).get(Config.RING))) {
            // A light two-colour gradient on a gentle slant: the art's two main colours when it
            // has two, otherwise its one colour going to a softened (whitened) version of itself.
            Bitmap small = Bitmap.createScaledBitmap(face, 32, 18, true);
            int[] px = new int[32 * 18];
            small.getPixels(px, 0, 32, 0, 0, 32, 18);
            small.recycle();
            int[] two = mainColours(px);
            int a = bright(two[0]);
            int b = two[1] != 0 ? bright(two[1]) : mix(a, 0xFFFFFFFF, 0.45f);
            ring.setShader(new LinearGradient(0, cardH * 0.2f, cardW, cardH * 0.8f, a, b, Shader.TileMode.CLAMP));
        }
    }

    /**
     * {@code color} made bright enough to read as a ring on a dark page: its hue and most of its
     * saturation at a high value; grey becomes near white.
     */
    private static int bright(int color) {
        float[] hsv = new float[3];
        Color.colorToHSV(color, hsv);
        if (hsv[1] < 0.15f) return 0xFFE8E8EA;
        hsv[1] = Math.min(hsv[1], 0.85f);
        hsv[2] = 0.92f;
        return Color.HSVToColor(hsv);
    }

    /**
     * The art's main colour and, when it has one, a second: the two heaviest of twelve hue
     * groups plus one for greys and whites (which count less), saturated pixels counting most.
     * The second must weigh at least a fifth of the first; otherwise it is 0.
     */
    static int[] mainColours(int[] px) {
        float[] w = new float[13], r = new float[13], g = new float[13], bl = new float[13];
        for (int c : px) {
            int alpha = c >>> 24;
            if (alpha < 96) continue;
            float[] hsv = new float[3];
            Color.colorToHSV(c, hsv);
            int bin = hsv[1] < 0.15f || hsv[2] < 0.12f ? 0 : 1 + (int) (hsv[0] / 30f) % 12;
            float weight = (alpha / 255f) * (bin == 0 ? 0.35f : 0.5f + hsv[1] * 1.5f);
            w[bin] += weight;
            r[bin] += Color.red(c) * weight;
            g[bin] += Color.green(c) * weight;
            bl[bin] += Color.blue(c) * weight;
        }
        int first = -1, second = -1;
        for (int i = 0; i < 13; i++) {
            if (w[i] <= 0) continue;
            if (first < 0 || w[i] > w[first]) {
                second = first;
                first = i;
            } else if (second < 0 || w[i] > w[second]) {
                second = i;
            }
        }
        if (first < 0) return new int[] {0xFFE8E8EA, 0};
        int one = Color.rgb(Math.round(r[first] / w[first]), Math.round(g[first] / w[first]), Math.round(bl[first] / w[first]));
        if (second < 0 || w[second] < w[first] * 0.2f) return new int[] {one, 0};
        int other = Color.rgb(Math.round(r[second] / w[second]), Math.round(g[second] / w[second]), Math.round(bl[second] / w[second]));
        return new int[] {one, other};
    }

    private static int mix(int from, int to, float t) {
        return Color.rgb(Math.round(Color.red(from) + (Color.red(to) - Color.red(from)) * t),
                Math.round(Color.green(from) + (Color.green(to) - Color.green(from)) * t),
                Math.round(Color.blue(from) + (Color.blue(to) - Color.blue(from)) * t));
    }

    /**
     * An input's name in the middle of its card, with a wide margin each side; a name too long
     * for one line is split at the space nearest its middle into two centred lines.
     */
    private void drawName(Canvas canvas) {
        float room = cardW - Ui.dp(getContext(), 32), x = cardW / 2f;
        float mid = cardH / 2f - (inner.ascent() + inner.descent()) / 2;
        String t = title.toString();
        int cut = -1;
        if (inner.measureText(t) > room) {
            for (int i = 0; i < t.length(); i++) {
                if (t.charAt(i) == ' ' && (cut < 0 || Math.abs(i - t.length() / 2) < Math.abs(cut - t.length() / 2))) cut = i;
            }
        }
        if (cut < 0) {
            CharSequence s = TextUtils.ellipsize(t, inner, room, TextUtils.TruncateAt.END);
            canvas.drawText(s, 0, s.length(), x, mid, inner);
            return;
        }
        float half = inner.getFontSpacing() / 2;
        CharSequence a = TextUtils.ellipsize(t.substring(0, cut), inner, room, TextUtils.TruncateAt.END);
        CharSequence b = TextUtils.ellipsize(t.substring(cut + 1), inner, room, TextUtils.TruncateAt.END);
        canvas.drawText(a, 0, a.length(), x, mid - half, inner);
        canvas.drawText(b, 0, b.length(), x, mid + half, inner);
    }

    private void drawLine(Canvas canvas, TextPaint paint, float x, float baseline) {
        float room = cardW - Ui.dp(getContext(), 16);
        CharSequence s = TextUtils.ellipsize(title, paint, room, TextUtils.TruncateAt.END);
        canvas.drawText(s, 0, s.length(), x, baseline, paint);
    }

    /**
     * Four open chevrons inside the card while it is being moved: left and right move it along
     * the row, up and down carry it to the next row.
     */
    private void drawArrows(Canvas canvas) {
        float k = Math.min(cardW, cardH) / 9f, pad = k * 0.9f;
        float cx = cardW / 2f, cy = cardH / 2f;
        chevron.setStrokeWidth(Math.max(2f, k * 0.32f));
        arrow.reset();
        arrow.moveTo(pad + k * 0.6f, cy - k);          // ‹
        arrow.lineTo(pad, cy);
        arrow.lineTo(pad + k * 0.6f, cy + k);
        arrow.moveTo(cardW - pad - k * 0.6f, cy - k);  // ›
        arrow.lineTo(cardW - pad, cy);
        arrow.lineTo(cardW - pad - k * 0.6f, cy + k);
        arrow.moveTo(cx - k, pad + k * 0.6f);          // ˄
        arrow.lineTo(cx, pad);
        arrow.lineTo(cx + k, pad + k * 0.6f);
        arrow.moveTo(cx - k, cardH - pad - k * 0.6f);  // ˅
        arrow.lineTo(cx, cardH - pad);
        arrow.lineTo(cx + k, cardH - pad - k * 0.6f);
        canvas.drawPath(arrow, chevron);
    }
}
