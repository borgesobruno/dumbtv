package tv.dumbtv.home;

import android.animation.ValueAnimator;
import android.app.ActivityManager;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.TextPaint;
import android.view.View;

/**
 * Options › Memory meter: free memory under the date, as one line of text over a thin bar of
 * what is in use. The numbers come from ActivityManager.getMemoryInfo, which needs no
 * permission. It only shows; nothing is closed or freed.
 */
final class Meter extends View {
    /** Below this share of memory free, the bar turns amber even before Android says "low". */
    static final float LOW_SHARE = 0.15f;
    private static final int LOW_COLOR = 0xFFFFB340;

    private final ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
    private final TextPaint name = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint value = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bar = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int width, barH, gap;
    private boolean alignEnd;
    private String label = "";
    private boolean low;
    private int accent = Ui.TEXT;
    private float shown = -1;
    private ValueAnimator animation;

    Meter(Context c) {
        super(c);
        name.setColor(Ui.FAINT);
        name.setTypeface(Ui.MEDIUM);
        name.setTextSize(Ui.dp(c, 13));
        value.setColor(Ui.MUTED);
        value.setTypeface(Ui.MEDIUM);
        value.setTextSize(Ui.dp(c, 13));
        track.setColor(0x26FFFFFF);
        width = Ui.dp(c, 280);
        barH = Ui.dp(c, 4);
        gap = Ui.dp(c, 7);
    }

    /** "247 MB free of 903 MB". */
    static String label(long avail, long total) {
        return L.f("%s MB free of %s MB", mb(avail), mb(total));
    }

    static long mb(long bytes) {
        return bytes / (1024 * 1024);
    }

    /** Share of memory in use, 0 to 1. */
    static float used(long avail, long total) {
        if (total <= 0) return 0f;
        return Math.max(0f, Math.min(1f, 1f - (float) avail / total));
    }

    static boolean low(boolean systemLow, long avail, long total) {
        return systemLow || total > 0 && avail < total * LOW_SHARE;
    }

    void setAccent(int color) {
        accent = color;
        invalidate();
    }

    /** Reads memory now; the bar eases to the new level, except the first time. */
    void update(ActivityManager am) {
        if (am == null) return;
        am.getMemoryInfo(info);
        low = low(info.lowMemory, info.availMem, info.totalMem);
        label = label(info.availMem, info.totalMem) + (low ? L.t(" · running low") : "");
        float target = used(info.availMem, info.totalMem);
        if (animation != null) animation.cancel();
        if (shown < 0) {
            shown = target;
        } else if (Math.abs(target - shown) > 0.001f) {
            animation = ValueAnimator.ofFloat(shown, target);
            animation.setDuration(300);
            animation.addUpdateListener(a -> {
                shown = (Float) a.getAnimatedValue();
                invalidate();
            });
            animation.start();
        }
        setContentDescription(L.t("Memory") + " " + label);
        invalidate();
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int text = (int) Math.ceil(value.descent() - value.ascent());
        setMeasuredDimension(width, text + gap + barH);
    }

    /** Sets the text against the right edge, above the bar, as under a right-aligned clock. */
    void setAlignEnd(boolean on) {
        alignEnd = on;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float baseline = -value.ascent();
        String title = L.t("Memory") + "  ";
        float titleW = name.measureText(title);
        float x = alignEnd ? width - titleW - value.measureText(label) : 0;
        canvas.drawText(title, x, baseline, name);
        value.setColor(low ? LOW_COLOR : Ui.MUTED);
        canvas.drawText(label, x + titleW, baseline, value);
        float top = getHeight() - barH, r = barH / 2f;
        canvas.drawRoundRect(0, top, width, top + barH, r, r, track);
        bar.setColor(low ? LOW_COLOR : accent);
        canvas.drawRoundRect(0, top, Math.max(barH, width * Math.max(0f, shown)), top + barH, r, r, bar);
    }
}
