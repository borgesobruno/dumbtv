package tv.dumbtv.home.watch;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.View;
import java.util.ArrayList;
import java.util.List;

/**
 * The preview: the title's picture, in front of its trailer ({@link #trailer}). The picture has a
 * second, then fades away over the video that already runs behind it. Without a trailer the
 * pictures follow one another.
 */
@SuppressLint("ViewConstructor")
final class Stage extends View {
    interface Listener {
        /** The colour the picture throws on the room. */
        void lit(int color);

        void playing(boolean yes);
    }

    private static final long FADE_MS = 700, HOLD_MS = 3600, TRAILER_AFTER_MS = 200;
    /** The picture stays this long before the trailer; it goes, and comes back, over these. */
    private static final long PICTURE_MS = 1000, UNCOVER_MS = 900, COVER_MS = 450;
    /** Left alone, the pictures go round this many times, then rest: the TV has nothing to draw. */
    private static final int ROUNDS = 3;
    final Trailer trailer;
    private final Listener listener;
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private List<String> stills = new ArrayList<>();
    private Title title;
    private List<Title> next = new ArrayList<>(); // the likelier first
    private Bitmap front, back;
    private long since, shown; // when front came up; when this title's first picture did
    private int at, turns;
    private boolean running, clear, playing; // the trailer: behind the picture, fit to be seen, seen
    private boolean still; // hold the picture, nothing moves or plays
    private boolean leaving; // the last title's trailer is still there while the new picture covers it
    private boolean hurry; // asked for: no waiting
    private final Runnable turn = this::turn, start = this::start, uncover = this::uncover, left = this::left;

    Stage(Context c, Listener listener) {
        super(c);
        this.listener = listener;
        trailer = new Trailer(c, new Trailer.Listener() {
            @Override
            public void started() {
                running = true;
                removeCallbacks(turn); // the picture that is there is the one that makes way
                preload(); // only now: the current one had the connection to itself
            }

            @Override
            public void clear() {
                clear = true;
                uncover();
            }

            @Override
            public void over() {
                covered();
                if (!still) postDelayed(turn, HOLD_MS);
            }
        });
    }

    private void uncover() {
        removeCallbacks(uncover);
        if (!clear || playing || still) return;
        long wait = hurry ? 0 : shown + PICTURE_MS - SystemClock.uptimeMillis();
        if (wait > 0) {
            postDelayed(uncover, wait);
            return;
        }
        playing = true;
        trailer.go();
        animate().alpha(0).setDuration(UNCOVER_MS).start();
        listener.playing(true);
    }

    /** The picture is back in front. */
    private void covered() {
        boolean was = playing;
        running = clear = playing = hurry = false;
        removeCallbacks(uncover);
        if (getAlpha() < 1) animate().alpha(1).setDuration(COVER_MS).start();
        invalidate();
        if (was) listener.playing(false);
    }

    private void left() {
        if (!leaving) return;
        leaving = false;
        trailer.stop();
    }

    private void start() {
        removeCallbacks(left);
        leaving = false;
        if (title != null && !still) trailer.play(title.trailers);
    }

    /** At once, with what a search result has: one picture. */
    void show(Title t) {
        removeCallbacks(turn);
        removeCallbacks(start);
        if (playing) {
            // From the video straight to the new title's picture, not by way of the old one's.
            leaving = true;
            trailer.leave();
            front = back = null;
            covered();
            postDelayed(left, COVER_MS + 50);
        } else if (!leaving) {
            trailer.stop();
            covered();
        }
        shown = SystemClock.uptimeMillis();
        title = t;
        next = new ArrayList<>();
        at = turns = 0;
        stills = new ArrayList<>();
        if (t == null) {
            put(null);
            return;
        }
        if (!t.backdrop.isEmpty()) stills.add(t.backdrop);
        picture();
    }

    /** Then, when its details are in: the other pictures, and the trailer. */
    void details(Title t) {
        if (t != title) return;
        for (String s : t.stills) if (!stills.contains(s)) stills.add(s);
        if (front == null) picture();
        else if (stills.size() > 1) Images.still(stills.get(1), () -> { });
        removeCallbacks(turn);
        postDelayed(turn, HOLD_MS);
        play();
    }

    /** The titles that may come after this one, the likelier first. */
    void next(List<Title> titles) {
        next = titles;
        // The two likeliest only: more would push the posters out of memory.
        for (Title t : titles.subList(0, Math.min(2, titles.size()))) if (!t.backdrop.isEmpty()) Images.still(t.backdrop, () -> { });
        if (running || title != null && title.trailers.isEmpty()) preload();
    }

    private void preload() {
        if (next.isEmpty() || still) return;
        List<List<String>> trailers = new ArrayList<>();
        for (Title t : next) trailers.add(t.trailers);
        trailer.preload(trailers);
    }

    void play() {
        removeCallbacks(start);
        if (title != null && !title.trailers.isEmpty() && !still) postDelayed(start, leaving ? COVER_MS + 50 : TRAILER_AFTER_MS);
    }

    /** The trailer was asked for: as soon as it can be seen. */
    void now() {
        hurry = true;
        if (running) uncover();
        else play();
    }

    /** Something covers the preview, or the screen is being left: silence, and nothing moves. */
    void hold(boolean hold) {
        if (still == hold) return;
        still = hold;
        trailer.rest(hold);
        removeCallbacks(turn);
        removeCallbacks(start);
        if (hold) {
            trailer.stop();
        } else {
            postDelayed(turn, HOLD_MS);
            play();
            invalidate();
        }
    }

    boolean playing() {
        return playing;
    }

    private void turn() {
        if (running || still || stills.size() < 2 || turns >= ROUNDS * stills.size()) return;
        turns++;
        at = (at + 1) % stills.size();
        picture();
        postDelayed(turn, HOLD_MS);
    }

    private void picture() {
        if (stills.isEmpty()) {
            put(null);
            return;
        }
        String path = stills.get(at);
        Title of = title;
        Bitmap b = Images.still(path, () -> {
            if (title == of && at < stills.size() && path.equals(stills.get(at))) picture();
        });
        if (b != null) {
            put(b);
            if (stills.size() > 1 && turns < ROUNDS * stills.size()) Images.still(stills.get((at + 1) % stills.size()), () -> { });
        }
    }

    private void put(Bitmap b) {
        if (b == front) return;
        back = front;
        front = b;
        since = SystemClock.uptimeMillis();
        if (at == 0 && turns == 0) shown = since;
        // Coming up over a video, the whole view fades in: the picture itself need not.
        if (back == null && getAlpha() < 1) since -= FADE_MS;
        if (b == null) listener.lit(0xFF30323A);
        else if (at == 0) listener.lit(Images.light(b));
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        c.drawColor(0xFF101216);
        long t = SystemClock.uptimeMillis() - since;
        float in = Math.min(1, t / (float) FADE_MS);
        if (in < 1 && back != null) draw(c, back, 1.05f, front == null ? Math.round(255 * (1 - in)) : 255);
        // A slow push in, so that a still picture does not look like a stuck one.
        if (front != null) draw(c, front, 1 + 0.05f * Math.min(1, t / (float) (HOLD_MS + FADE_MS)), Math.round(255 * in));
        if (in >= 1) back = null;
        boolean moving = in < 1 || front != null && t < HOLD_MS + FADE_MS;
        if (moving && !still) postInvalidateOnAnimation();
    }

    private void draw(Canvas c, Bitmap b, float zoom, int alpha) {
        float k = Math.max((float) getWidth() / b.getWidth(), (float) getHeight() / b.getHeight()) * zoom;
        float w = b.getWidth() * k, h = b.getHeight() * k;
        r.set((getWidth() - w) / 2, (getHeight() - h) / 2, (getWidth() + w) / 2, (getHeight() + h) / 2);
        paint.setAlpha(alpha);
        c.drawBitmap(b, null, r, paint);
    }
}
