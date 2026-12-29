package tv.dumbtv.home.watch;

import android.annotation.SuppressLint;
import android.content.Context;
import android.view.FocusFinder;
import android.view.View;
import android.widget.LinearLayout;

/** A group the remote stays in, unless {@link Out} says where a direction leads. */
@SuppressLint("ViewConstructor")
final class Column extends LinearLayout {
    interface Out {
        View out(int direction);
    }

    private final Out out;

    Column(Context c, Out out) {
        super(c);
        this.out = out;
        setOrientation(VERTICAL);
    }

    @Override
    public View focusSearch(View from, int direction) {
        View v = FocusFinder.getInstance().findNextFocus(this, from, direction);
        if (v == null && out != null) v = out.out(direction);
        return v == null ? from : v;
    }
}
