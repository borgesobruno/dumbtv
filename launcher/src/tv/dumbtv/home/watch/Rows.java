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
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import java.util.ArrayList;
import java.util.List;

/** The rows of posters. One view draws them all, which keeps a slow TV box smooth. */
@SuppressLint("ViewConstructor")
final class Rows extends View {
    interface Listener {
        void selected(Title t);

        void open(Title t);

        void more(Title t);

        void need(Ideas.Row row);

        /** Up, from the first row. */
        void above();
    }

    private static final float W = 80, H = 120, GAP = 13, HEAD = 25, FOOT = 17, ROOM = 4;
    /** Posters are cut once, at the size of the selected one. */
    static final float WIDE = 88, TALL = 132, CORNER = 7;
    private final Listener listener;
    private Title ringed;
    private float rail, ringX;
    private final int margin;
    private final TextPaint label = new TextPaint(Paint.ANTI_ALIAS_FLAG), small = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint image = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final RectF r = new RectF();
    private final int slop = ViewConfiguration.get(getContext()).getScaledTouchSlop();
    private List<Ideas.Row> rows = new ArrayList<>();
    private int row, way = 1; // way: 1 going right, -1 going left
    private boolean down;
    private float y, toY;
    private long frame;
    private Title last;
    private String message = "";

    // Touch
    private float downX, downY, startX, startY;
    private int touched = -1;
    private boolean dragX, dragY, held;
    private VelocityTracker speed;
    private final Runnable hold = this::held;

    Rows(Context c, int margin, Listener listener) {
        super(c);
        this.margin = margin;
        this.listener = listener;
        setFocusable(true);
        setFocusableInTouchMode(true);
        U.plainFocus(this);
        label.setTextSize(U.px(12.5f));
        label.setTypeface(U.MEDIUM);
        small.setTextSize(U.px(10));
        small.setTypeface(U.MEDIUM);
        small.setColor(U.SOFT);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(U.px(2.2f));
    }

    private void held() {
        Title t = hit(downX, downY);
        if (t == null) return;
        held = true;
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        select(touched, rows.get(touched).items.indexOf(t), false);
        listener.more(t);
    }

    int at() {
        return row;
    }

    void set(List<Ideas.Row> rows, int at) {
        this.rows = new ArrayList<>(rows);
        row = at;
        y = toY = at * rowHeight();
        last = null;
        message = "";
        changed();
    }

    void message(String m) {
        message = m;
        invalidate();
    }

    List<Ideas.Row> rows() {
        return rows;
    }

    /** Puts a row where the eye is, and goes to it. */
    void insert(Ideas.Row r) {
        int at = rows.isEmpty() ? 0 : row + 1;
        rows.add(at, r);
        row = at;
        settle();
        changed();
    }

    Title current() {
        if (row >= rows.size()) return null;
        Ideas.Row r = rows.get(row);
        return r.items.isEmpty() ? null : r.items.get(Math.min(r.focus, r.items.size() - 1));
    }

    /**
     * The titles that may come next, the likelier first: two further the way the person is going,
     * then one for each other way they may turn, the one they come from included.
     */
    List<Title> after() {
        List<Title> after = new ArrayList<>();
        int i = row < rows.size() ? rows.get(row).focus : 0;
        if (down) {
            add(after, row + 1, -1);
            add(after, row, i + way);
            add(after, row + 2, -1);
            add(after, row - 1, -1);
            add(after, row, i + 2 * way);
        } else {
            add(after, row, i + way);
            add(after, row, i + 2 * way);
            add(after, row + 1, -1);
            add(after, row, i - way);
            add(after, row, i + 3 * way);
        }
        return after;
    }

    /** The title at that place, if there is one; -1 is where that row was left. */
    private void add(List<Title> to, int row, int item) {
        if (row < 0 || row >= rows.size()) return;
        Ideas.Row r = rows.get(row);
        int i = item == -1 && row != this.row ? r.focus : item;
        if (i >= 0 && i < r.items.size() && !to.contains(r.items.get(i))) to.add(r.items.get(i));
    }

    void remove(Title t) {
        for (Ideas.Row r : rows) {
            int i = r.items.indexOf(t);
            if (i < 0) continue;
            r.items.remove(i);
            if (r.focus >= r.items.size()) r.focus = Math.max(0, r.items.size() - 1);
        }
        changed();
    }

    /** Titles arrived or left: drops rows that turned out empty, asks for more, tells what is selected. */
    void changed() {
        for (int i = rows.size() - 1; i >= 0; i--) {
            Ideas.Row r = rows.get(i);
            if (!r.done || !r.items.isEmpty()) continue;
            rows.remove(i);
            if (i < row) row--;
        }
        if (row >= rows.size()) row = Math.max(0, rows.size() - 1);
        settle();
        tell();
        ask();
        invalidate();
    }

    private void ask() {
        for (int i = 0; i < rows.size(); i++) {
            Ideas.Row r = rows.get(i);
            boolean near = i <= row + 2;
            boolean end = r.started && Math.max(r.focus, (int) (r.x / step())) > r.items.size() - 14 && i == row;
            if (near && !r.started || end && !r.loading && !r.done) listener.need(r);
        }
    }

    private void tell() {
        Title t = current();
        if (t == last) return;
        last = t;
        listener.selected(t);
        if (t != null) setContentDescription(t.name);
    }

    private float step() {
        return U.px(W + GAP);
    }

    private float rowHeight() {
        return U.px(HEAD + H + FOOT);
    }

    private void settle() {
        toY = row * rowHeight();
        if (row >= rows.size()) return;
        Ideas.Row r = rows.get(row);
        // The selected poster stays among the first ones: what comes next is always in sight.
        r.to = Math.max(0, Math.min((r.focus - 2) * step(), end(r)));
        if (r.focus < 3) r.to = 0;
    }

    private float end(Ideas.Row r) {
        return Math.max(0, r.items.size() * step() - U.px(GAP) - (getWidth() - margin * 2f));
    }

    private void select(int row, int item, boolean scroll) {
        down = row == this.row + 1;
        if (row == this.row && item != rows.get(row).focus) way = item > rows.get(row).focus ? 1 : -1;
        this.row = row;
        Ideas.Row r = rows.get(row);
        r.focus = Math.max(0, Math.min(item, r.items.size() - 1));
        float keep = r.to;
        settle();
        if (!scroll) r.to = keep;
        tell();
        ask();
        invalidate();
    }

    // ---- Remote ----

    @Override
    public boolean onKeyDown(int code, KeyEvent e) {
        if (rows.isEmpty()) {
            if (code == KeyEvent.KEYCODE_DPAD_UP) listener.above();
            return super.onKeyDown(code, e);
        }
        Ideas.Row r = rows.get(row);
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_LEFT:
                if (r.focus > 0) select(row, r.focus - 1, true);
                return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                if (r.focus < r.items.size() - 1) select(row, r.focus + 1, true);
                return true;
            case KeyEvent.KEYCODE_DPAD_UP:
                if (row > 0) select(row - 1, rows.get(row - 1).focus, true);
                else if (e.getRepeatCount() == 0) listener.above();
                return true;
            case KeyEvent.KEYCODE_DPAD_DOWN:
                if (row < rows.size() - 1) select(row + 1, rows.get(row + 1).focus, true);
                return true;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
                e.startTracking();
                return true;
            case KeyEvent.KEYCODE_MENU:
                if (current() != null) listener.more(current());
                return true;
            default:
                return super.onKeyDown(code, e);
        }
    }

    @Override
    public boolean onKeyLongPress(int code, KeyEvent e) {
        if (current() == null) return false;
        listener.more(current());
        return true;
    }

    @Override
    public boolean onKeyUp(int code, KeyEvent e) {
        if ((code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER) && e.isTracking() && !e.isCanceled()) {
            if (current() != null) listener.open(current());
            return true;
        }
        return super.onKeyUp(code, e);
    }

    // ---- Finger ----

    private int rowAt(float py) {
        int i = (int) ((py - U.px(ROOM) + y) / rowHeight());
        return i >= 0 && i < rows.size() ? i : -1;
    }

    private Title hit(float px, float py) {
        int i = rowAt(py);
        if (i < 0) return null;
        float in = (py - U.px(ROOM) + y) % rowHeight();
        Ideas.Row r = rows.get(i);
        float along = px - margin + r.x;
        int n = (int) (along / step());
        return in < U.px(HEAD) || along < 0 || n >= r.items.size() || along % step() > U.px(W) ? null : r.items.get(n);
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (speed == null) speed = VelocityTracker.obtain();
        speed.addMovement(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX();
                downY = e.getY();
                touched = rowAt(downY);
                startX = touched < 0 ? 0 : rows.get(touched).x;
                startY = y;
                dragX = dragY = held = false;
                postDelayed(hold, ViewConfiguration.getLongPressTimeout());
                return true;
            case MotionEvent.ACTION_MOVE:
                float dx = downX - e.getX(), dy = downY - e.getY();
                if (!dragX && !dragY && !held && Math.max(Math.abs(dx), Math.abs(dy)) > slop) {
                    removeCallbacks(hold);
                    if (Math.abs(dx) > Math.abs(dy)) dragX = touched >= 0;
                    else dragY = true;
                }
                if (dragX) {
                    Ideas.Row r = rows.get(touched);
                    r.x = r.to = Math.max(0, Math.min(startX + dx, end(r)));
                    invalidate();
                } else if (dragY) {
                    y = toY = Math.max(-U.px(20), Math.min(startY + dy, Math.max(0, rows.size() - 1) * rowHeight() + U.px(20)));
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP:
                removeCallbacks(hold);
                speed.computeCurrentVelocity(1000);
                if (dragX && touched < rows.size()) {
                    Ideas.Row r = rows.get(touched);
                    r.to = Math.max(0, Math.min(r.x - speed.getXVelocity() * 0.28f, end(r)));
                    if (r.to > end(r) - step() * 8 && !r.loading && !r.done) listener.need(r);
                } else if (dragY && !rows.isEmpty()) {
                    int i = Math.round((y - speed.getYVelocity() * 0.12f) / rowHeight());
                    i = Math.max(0, Math.min(i, rows.size() - 1));
                    i = Math.max(row - 1, Math.min(row + 1, i));
                    select(i, rows.get(i).focus, false);
                } else if (!held) {
                    performClick();
                }
                invalidate();
                speed.recycle();
                speed = null;
                return true;
            case MotionEvent.ACTION_CANCEL:
                removeCallbacks(hold);
                speed.recycle();
                speed = null;
                return true;
            default:
                return true;
        }
    }

    @Override
    public boolean performClick() {
        super.performClick();
        Title t = hit(downX, downY);
        if (t == null || touched < 0) return true;
        if (t == current() && touched == row) listener.open(t);
        else select(touched, rows.get(touched).items.indexOf(t), false);
        return true;
    }

    // ---- Drawing ----

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        settle();
    }

    @Override
    protected void onFocusChanged(boolean gain, int direction, android.graphics.Rect previous) {
        super.onFocusChanged(gain, direction, previous);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        long now = SystemClock.uptimeMillis();
        float k = 1 - (float) Math.exp(-Math.min(48, now - frame) / 75f);
        frame = now;
        boolean moving = false;
        if (Math.abs(toY - y) > 0.5f) {
            y += (toY - y) * k;
            moving = true;
        } else {
            y = toY;
        }
        if (!message.isEmpty() && rows.isEmpty()) {
            label.setColor(U.SOFT);
            c.drawText(message, margin, U.px(60), label);
        }
        for (int i = 0; i < rows.size(); i++) {
            Ideas.Row row = rows.get(i);
            if (Math.abs(row.to - row.x) > 0.5f) {
                row.x += (row.to - row.x) * k;
                moving = true;
            } else {
                row.x = row.to;
            }
            float top = U.px(ROOM) + i * rowHeight() - y;
            if (top > getHeight() || top + rowHeight() < 0) continue;
            row(c, row, i, top);
        }
        moving |= rail(c, k);
        if (moving) postInvalidateOnAnimation();
    }

    /** In the poster's own two colours, on a gentle slant. */
    private void ring(Title t, int alpha) {
        int[] two = Images.rings(t.poster);
        if (t != ringed || r.left != ringX) {
            ringX = r.left;
            int a = two == null ? U.INK : two[0], b = two == null ? U.INK : two[1];
            float h = U.px(ROOM + HEAD);
            ring.setShader(new LinearGradient(r.left, h, r.right, h + r.height(), a, b, Shader.TileMode.CLAMP));
            ringed = two == null ? null : t;
        }
        ring.setAlpha(alpha);
    }

    /** Which row this is, in the margin: a dot each, the current one drawn out. */
    private boolean rail(Canvas c, float k) {
        int n = rows.size();
        if (n < 2) return false;
        rail += (row - rail) * k;
        float x = margin * 0.46f, gap = U.px(8), middle = U.px(ROOM + HEAD + H / 2);
        float first = middle - (n - 1) * gap / 2;
        for (int i = 0; i < n; i++) {
            float near = Math.max(0, 1 - Math.abs(i - rail)), half = U.px(1.5f) + near * U.px(3.5f);
            fill.setColor(U.mix(0x33FFFFFF, 0xE6FFFFFF, near));
            float y = first + i * gap + (i - rail > 0.5f ? U.px(3) : i - rail < -0.5f ? -U.px(3) : 0);
            c.drawRoundRect(x - U.px(1.5f), y - half, x + U.px(1.5f), y + half, U.px(1.5f), U.px(1.5f), fill);
        }
        return Math.abs(row - rail) > 0.01f;
    }

    private void row(Canvas c, Ideas.Row row, int index, float top) {
        boolean here = index == this.row;
        // Rows above the current one fade as they leave, so that their posters do not run into the preview.
        int alpha = top < 0 ? Math.max(0, Math.round(255 * (1 + top / (rowHeight() * 0.35f)))) : 255;
        label.setColor(here ? U.INK : U.SOFT);
        label.setAlpha(label.getAlpha() * alpha / 255);
        c.drawText(TextUtils.ellipsize(row.label, label, getWidth() - margin * 2f, TextUtils.TruncateAt.END).toString(),
                margin, top + U.px(12), label);
        float w = U.px(W), h = U.px(H), y = top + U.px(HEAD);
        int n = row.items.isEmpty() ? (int) (getWidth() / step()) + 1 : row.items.size();
        for (int pass = 0; pass < 2; pass++) { // the selected one last: it is larger than its place
            for (int i = 0; i < n; i++) {
                boolean on = here && i == row.focus && !row.items.isEmpty();
                if (on != (pass == 1)) continue;
                float x = margin + i * step() - row.x;
                if (x > getWidth() || x + w < 0) continue;
                // Gone before it reaches the margin, where the dots are.
                float shown = Math.min(1, 1 - (margin - x) / (w * 0.7f));
                if (shown <= 0) continue;
                int dim = Math.round(alpha * shown);
                r.set(x, y, x + w, y + h);
                Title t = row.items.isEmpty() ? null : row.items.get(i);
                if (on && (hasFocus() || isInTouchMode())) {
                    r.inset(-U.px(4), -U.px(6));
                    poster(c, t, alpha);
                    r.inset(-U.px(2.8f), -U.px(2.8f));
                    ring(t, alpha);
                    c.drawRoundRect(r, U.px(9), U.px(9), ring);
                } else {
                    poster(c, t, dim);
                }
            }
        }
    }

    private void poster(Canvas c, Title t, int alpha) {
        Bitmap b = t == null ? null : Images.poster(t.poster, U.px(WIDE), U.px(TALL), U.px(CORNER), this::invalidate);
        if (b != null) {
            image.setAlpha(alpha);
            c.drawBitmap(b, null, r, image);
            return;
        }
        fill.setColor(0x14FFFFFF);
        fill.setAlpha(0x14 * alpha / 255);
        c.drawRoundRect(r, U.px(6), U.px(6), fill);
        if (t == null) return;
        c.save();
        c.clipRect(r);
        small.setAlpha(alpha);
        c.drawText(TextUtils.ellipsize(t.name, small, r.width() - U.px(12), TextUtils.TruncateAt.END).toString(),
                r.left + U.px(6), r.bottom - U.px(10), small);
        c.restore();
    }
}
