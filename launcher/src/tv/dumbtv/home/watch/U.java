package tv.dumbtv.home.watch;

import android.graphics.Typeface;
import android.os.Build;
import android.util.TypedValue;
import android.view.View;
import android.widget.TextView;

/** Sizes: one unit is 1/540 of the screen's height, whatever the TV's density. */
final class U {
    static float u = 2;
    static final int INK = 0xFFF2F2F3, SOFT = 0x99FFFFFF, DARK = 0xFF0D0E11, SLATE = 0xFF536278;
    static final Typeface LIGHT = Typeface.create("sans-serif-light", Typeface.NORMAL);
    static final Typeface REGULAR = Typeface.create("sans-serif", Typeface.NORMAL);
    static final Typeface MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);

    private U() {}

    static int px(float units) {
        return Math.round(units * u);
    }

    static TextView style(TextView t, float size, int color, Typeface face) {
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * u);
        t.setTextColor(color);
        t.setTypeface(face);
        t.setIncludeFontPadding(false);
        return t;
    }

    /** Without Android 8's own grey over what has the focus: these views draw theirs. */
    static void plainFocus(View v) {
        if (Build.VERSION.SDK_INT < 26) return;
        try {
            View.class.getMethod("setDefaultFocusHighlightEnabled", boolean.class).invoke(v, false); // not in 7.1's API
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // the grey stays
        }
    }

    static int mix(int a, int b, float t) {
        int r = 0;
        for (int s = 0; s <= 24; s += 8) {
            int x = a >>> s & 255, y = b >>> s & 255;
            r |= Math.round(x + (y - x) * t) << s;
        }
        return r;
    }
}
