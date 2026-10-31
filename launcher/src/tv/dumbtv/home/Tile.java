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
            if (!Catalog.isApps(kind) || item.add) {
                drawLine(canvas, inner, cardW / 2f, cardH / 2f - (inner.ascent() + inner.descent()) / 2);
            }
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
            // A light two-colour gradient on a gentle slant: the main colour of the art's left
            // half to that of its right half, the second drawn halfway back to the first.
            Bitmap small = Bitmap.createScaledBitmap(face, 32, 18, true);
            int[] left = new int[16 * 18], right = new int[16 * 18];
            small.getPixels(left, 0, 16, 0, 0, 16, 18);
            small.getPixels(right, 0, 16, 16, 0, 16, 18);
            small.recycle();
            int a = bright(FocusColor.representative(left));
            int b = mix(a, bright(FocusColor.representative(right)), 0.5f);
            // Art of one colour gave two ends too alike to see: every ring gets a visible,
            // still gentle, second end, a nearby hue a little lighter.
            if (distance(a, b) < 70) b = neighbour(a);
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

    private static int distance(int x, int y) {
        return Math.abs(Color.red(x) - Color.red(y)) + Math.abs(Color.green(x) - Color.green(y))
                + Math.abs(Color.blue(x) - Color.blue(y));
    }

    /** {@code color} turned 28 degrees round the colour wheel and a little lighter; grey stays grey, lighter. */
    private static int neighbour(int color) {
        float[] hsv = new float[3];
        Color.colorToHSV(color, hsv);
        if (hsv[1] < 0.15f) return mix(color, 0xFF9AA4B2, 0.55f);
        hsv[0] = (hsv[0] + 28f) % 360f;
        hsv[1] = Math.max(0f, hsv[1] - 0.12f);
        hsv[2] = 1f;
        return Color.HSVToColor(hsv);
    }

    private static int mix(int from, int to, float t) {
        return Color.rgb(Math.round(Color.red(from) + (Color.red(to) - Color.red(from)) * t),
                Math.round(Color.green(from) + (Color.green(to) - Color.green(from)) * t),
                Math.round(Color.blue(from) + (Color.blue(to) - Color.blue(from)) * t));
    }

    private void drawLine(Canvas canvas, TextPaint paint, float x, float baseline) {
        float room = cardW - Ui.dp(getContext(), 16);
        CharSequence s = TextUtils.ellipsize(title, paint, room, TextUtils.TruncateAt.END);
        canvas.drawText(s, 0, s.length(), x, baseline, paint);
    }

    private void drawArrows(Canvas canvas) {
        float h = cardH / 6f, w = h * 0.7f, mid = cardH / 2f, pad = h * 0.8f;
        inner.setStyle(Paint.Style.FILL);
        arrow.reset();
        arrow.moveTo(pad, mid);
        arrow.lineTo(pad + w, mid - h / 2);
        arrow.lineTo(pad + w, mid + h / 2);
        arrow.close();
        arrow.moveTo(cardW - pad, mid);
        arrow.lineTo(cardW - pad - w, mid - h / 2);
        arrow.lineTo(cardW - pad - w, mid + h / 2);
        arrow.close();
        canvas.drawPath(arrow, inner);
    }
}
