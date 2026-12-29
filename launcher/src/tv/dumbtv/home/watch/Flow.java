package tv.dumbtv.home.watch;

import android.annotation.SuppressLint;
import android.content.Context;
import android.view.View;
import android.view.ViewGroup;

/** Children side by side, on as many lines as it takes. */
@SuppressLint("ViewConstructor")
final class Flow extends ViewGroup {
    Flow(Context c) {
        super(c);
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int w = MeasureSpec.getSize(widthSpec);
        for (int i = 0; i < getChildCount(); i++) {
            getChildAt(i).measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.AT_MOST), MeasureSpec.UNSPECIFIED);
        }
        setMeasuredDimension(w, place(w, false));
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        place(r - l, true);
    }

    private int place(int width, boolean lay) {
        int x = 0, y = 0, line = 0;
        for (int i = 0; i < getChildCount(); i++) {
            View v = getChildAt(i);
            int w = v.getMeasuredWidth(), h = v.getMeasuredHeight();
            if (x > 0 && x + w > width) {
                x = 0;
                y += line + U.px(2);
                line = 0;
            }
            if (lay) v.layout(x, y, x + w, y + h);
            x += w + U.px(1);
            line = Math.max(line, h);
        }
        return y + line;
    }
}
