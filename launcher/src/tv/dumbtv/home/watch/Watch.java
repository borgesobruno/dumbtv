package tv.dumbtv.home.watch;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Point;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Process;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.format.DateFormat;
import android.text.style.ForegroundColorSpan;
import android.util.Log;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * What to watch: a catalogue of films and series, from TMDB, opened from the icon beside the
 * home screen's +. The title's picture, then its trailer in the same place, melts into the page,
 * with what it is and the posters below. Left alone, the trailer takes the whole screen; any key
 * brings the rest back.
 *
 * This is far heavier than a home screen (pictures, and a browser engine for the trailers), so
 * it runs in a process of its own ({@code :watch}) that lives no longer than it is looked at:
 * leaving it, for a film, another app, HOME or standby, silences it at once and ends the process
 * {@link #LINGER_MS} later. Coming back finds the same titles where they were: they are kept in
 * a file, and Android starts this again by itself.
 */
public final class Watch extends Activity implements Rows.Listener, Stage.Listener {
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT, MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    /** What the home screen opens this with: its TMDB key, language, 24-hour clock, and where OK goes. */
    public static final String KEY = "key", LANGUAGE = "language", H24 = "h24", STREMIO = "stremio";
    private static final float REST = 0.74f; // the picture's share of the screen while browsing
    private static final int ROWS_TOP = 353, INFO_BOTTOM = 339, LIST = 3;
    /** The trailer is enlarged about its middle while browsing: a scope film's black bands fall outside. */
    private static final float ZOOM = 1.34f;
    /** Time for a quick there and back, before everything is given back to the TV. */
    private static final long LINGER_MS = 3000;
    private static int inSight; // more than one while a new one opens over the last one's leaving
    private static final Runnable end = () -> {
        if (inSight == 0) Process.killProcess(Process.myPid());
    };
    private static final long ALONE_MS = 9000;
    private final Filters filters = new Filters();
    private final Ideas ideas = new Ideas();
    private int margin, width, height, stageW;
    private int page = 0xFF0D0E12;
    private int tab; // 0 all, 1 films, 2 series, 3 my list
    private FrameLayout root, front;
    private Stage stage;
    private Shade shade;
    private Rows rows;
    private Column menu;
    private LinearLayout bar, info;
    private ImageView logo;
    private TextView name, meta, overview, people, where, clock, date;
    private Chip open, filter, clear, sound;
    private final Chip[] tabs = new Chip[4];
    private Sheet sheet;
    private float cinema; // 0 browsing, 1 trailer alone
    private boolean alone, swallow;
    private boolean wanted; // full screen, as soon as the trailer is in sight
    private ValueAnimator scene, tint;
    private Title current;
    private final Runnable details = this::details, basics = this::basics, tick = this::tick,
            idle = () -> {
                if (stage.playing() && sheet == null && menu.getVisibility() != View.VISIBLE && Prefs.trailers() == Prefs.FULL) cinema(true);
            };

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        Tmdb.main.removeCallbacks(end);
        Prefs.init(this, getIntent());
        Tmdb.init(this);
        Images.init(this);
        Point p = new Point();
        getWindowManager().getDefaultDisplay().getRealSize(p);
        width = Math.max(p.x, p.y);
        height = Math.min(p.x, p.y);
        U.u = Math.min(height / 540f, width / 960f);
        // Wider than a TV means a phone: keep clear of its camera and round corners.
        margin = U.px((float) width / height > 1.85f ? 62 : 52);
        stageW = Math.round(height * 16 / 9f);
        build();
        if (saved == null || !back()) fresh(false);
        rows.requestFocus();
        root.postDelayed(stage.trailer::warm, 500);
    }

    // ---- Layout ----

    private void build() {
        root = new FrameLayout(this);
        root.setBackgroundColor(page);
        stage = new Stage(this, this);
        // The trailer runs behind the picture, which fades away over it. Laid out at two thirds of
        // the screen and scaled from there: YouTube then sends 720p, which a small box decodes
        // easily. What is outside the picture's place, the shade covers.
        root.addView(stage.trailer, new FrameLayout.LayoutParams(stageW * 2 / 3, height * 2 / 3, Gravity.TOP | Gravity.LEFT));
        stage.trailer.setOnClickListener(v -> {
            if (stage.playing()) cinema(true);
        });
        root.addView(stage, new FrameLayout.LayoutParams(Math.round(stageW * REST), Math.round(height * REST), Gravity.TOP | Gravity.RIGHT));
        // In front of both, so that they melt into the page the same way.
        shade = new Shade(this, width - stageW * REST, height * REST, width);
        shade.color(page);
        root.addView(shade);
        front = new FrameLayout(this);
        root.addView(front);

        info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        FrameLayout heading = new FrameLayout(this);
        logo = new ImageView(this);
        logo.setScaleType(ImageView.ScaleType.FIT_XY);
        name = text(30, U.INK, U.LIGHT, 2);
        heading.addView(logo, new FrameLayout.LayoutParams(0, 0, Gravity.BOTTOM));
        heading.addView(name, new FrameLayout.LayoutParams(U.px(380), WRAP, Gravity.BOTTOM));
        info.addView(heading);
        meta = text(11.5f, U.INK, U.MEDIUM, 1);
        overview = text(12, 0xCCFFFFFF, U.REGULAR, 3);
        overview.setLineSpacing(U.px(3.5f), 1);
        people = text(10.5f, U.SOFT, U.REGULAR, 1);
        under(meta, 13, 450);
        under(overview, 7, 340);
        under(people, 7, 340);
        LinearLayout action = new LinearLayout(this);
        action.setGravity(Gravity.CENTER_VERTICAL);
        open = new Chip(this, Chip.SOLID, "", () -> open(current));
        open.setFocusable(false); // OK on the poster does it; this is for a finger, and to say where OK goes
        where = text(10.5f, U.SOFT, U.MEDIUM, 1);
        where.setPadding(U.px(10), U.px(9), U.px(10), U.px(9));
        where.setOnClickListener(v -> more(current));
        where.setFocusable(false);
        action.addView(open);
        action.addView(where);
        LinearLayout.LayoutParams la = new LinearLayout.LayoutParams(MATCH, U.px(30));
        la.topMargin = U.px(11);
        la.leftMargin = -U.px(3);
        info.addView(action, la);
        front.addView(info, above(U.px(460)));

        menu = new Column(this, null);
        menu.setVisibility(View.GONE);
        FrameLayout.LayoutParams lm = above(U.px(236));
        lm.leftMargin -= U.px(12); // the words line up, not their buttons
        front.addView(menu, lm);

        rows = new Rows(this, margin, this);
        FrameLayout.LayoutParams lr = new FrameLayout.LayoutParams(MATCH, height - U.px(ROWS_TOP));
        lr.topMargin = U.px(ROWS_TOP);
        front.addView(rows, lr);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        clock = text(20, U.INK, U.MEDIUM, 1);
        clock.setGravity(Gravity.RIGHT);
        clock.setShadowLayer(U.px(8), 0, 0, 0x99000000);
        date = text(10.5f, 0xB3FFFFFF, U.MEDIUM, 1);
        date.setGravity(Gravity.RIGHT);
        date.setShadowLayer(U.px(6), 0, 0, 0x99000000);
        date.setPadding(0, U.px(3), 0, 0);
        head.addView(clock, new LinearLayout.LayoutParams(MATCH, WRAP));
        head.addView(date, new LinearLayout.LayoutParams(MATCH, WRAP));
        FrameLayout.LayoutParams lh = new FrameLayout.LayoutParams(U.px(200), WRAP, Gravity.TOP | Gravity.RIGHT);
        lh.topMargin = U.px(28);
        lh.rightMargin = margin;
        front.addView(head, lh);
        buildBar();
        setContentView(root);
        scene(0);
    }

    /** In the place of the text about the title: just above the posters. */
    private FrameLayout.LayoutParams above(int w) {
        FrameLayout.LayoutParams l = new FrameLayout.LayoutParams(w, WRAP, Gravity.BOTTOM | Gravity.LEFT);
        l.leftMargin = margin;
        l.bottomMargin = height - U.px(INFO_BOTTOM);
        return l;
    }

    private TextView text(float size, int color, Typeface face, int lines) {
        TextView t = U.style(new TextView(this), size, color, face);
        t.setMaxLines(lines);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    private void under(View v, int gap, int w) {
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(U.px(w), WRAP);
        l.topMargin = U.px(gap);
        info.addView(v, l);
    }

    private void buildBar() {
        bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        String[] names = {"All", "Films", "Series", "My list"};
        for (int i = 0; i < tabs.length; i++) {
            int n = i;
            tabs[i] = new Chip(this, Chip.TAB, Words.t(names[i]), () -> tab(n));
            bar.addView(tabs[i]);
        }
        View space = new View(this);
        bar.addView(space, new LinearLayout.LayoutParams(U.px(14), 1));
        filter = new Chip(this, Chip.TAB, "", this::filters).icon(Chip.TUNE);
        clear = new Chip(this, Chip.TAB, "", () -> {
            filters.clear();
            fresh(false);
            filter.requestFocus();
        }).icon(Chip.CROSS);
        clear.setContentDescription(Words.t("Clear every filter"));
        Chip dice = new Chip(this, Chip.TAB, Words.t("Surprise me"), () -> {
            if (tab == LIST) tab = filters.kind = 0;
            fresh(true);
        }).icon(Chip.DICE);
        sound = new Chip(this, Chip.TAB, "", () -> {
            Prefs.muted(!Prefs.muted());
            stage.trailer.sound();
            chips();
        });
        for (Chip c : new Chip[] {filter, clear, dice, sound}) bar.addView(c);
        FrameLayout.LayoutParams l = new FrameLayout.LayoutParams(WRAP, U.px(34), Gravity.TOP | Gravity.LEFT);
        l.topMargin = U.px(24);
        l.leftMargin = margin - U.px(13); // so that the words, not their buttons, line up with the rest
        front.addView(bar, l);
    }

    private void chips() {
        for (int i = 0; i < tabs.length; i++) tabs[i].on(i == tab);
        String asked = filters.summary();
        filter.setText(asked.isEmpty() ? Words.t("Filters") : asked);
        filter.on(!asked.isEmpty());
        clear.setVisibility(asked.isEmpty() ? View.GONE : View.VISIBLE);
        sound.icon(Prefs.muted() ? Chip.MUTED : Chip.SOUND);
        sound.setContentDescription(Words.t(Prefs.muted() ? "Turn the trailers' sound on" : "Turn the trailers' sound off"));
    }

    private void tick() {
        Date now = new Date();
        Locale l = Words.locale();
        clock.setText(new SimpleDateFormat(getIntent().getBooleanExtra(H24, true) ? "HH:mm" : "h:mm a", l).format(now));
        date.setText(new SimpleDateFormat(DateFormat.getBestDateTimePattern(l, "EEEEdMMMM"), l).format(now));
        clock.removeCallbacks(tick);
        clock.postDelayed(tick, 60000 - System.currentTimeMillis() % 60000 + 50);
    }

    // ---- The scene: browsing, or the trailer alone ----

    @Override
    public void lit(int color) {
        int from = page, to = U.mix(0xFF08090B, color, 0.24f);
        if (tint != null) tint.cancel();
        tint = ValueAnimator.ofFloat(0, 1).setDuration(650);
        tint.addUpdateListener(a -> {
            page = U.mix(from, to, (float) a.getAnimatedValue());
            shade.color(page);
            root.setBackgroundColor(U.mix(page, 0xFF000000, cinema));
        });
        tint.start();
    }

    @Override
    public void playing(boolean yes) {
        if (yes && wanted) cinema(true);
        else if (yes) idleIn(ALONE_MS);
        else if (alone) cinema(false);
    }

    private void idleIn(long ms) {
        root.removeCallbacks(idle);
        root.postDelayed(idle, ms);
    }

    private void cinema(boolean on) {
        wanted = false;
        alone = on;
        if (scene != null) scene.cancel();
        scene = ValueAnimator.ofFloat(cinema, on ? 1 : 0).setDuration(on ? 900 : 380);
        scene.setInterpolator(new PathInterpolator(0.2f, 0, 0, 1));
        scene.addUpdateListener(a -> scene((float) a.getAnimatedValue()));
        scene.start();
        if (!on) idleIn(ALONE_MS);
    }

    private void scene(float to) {
        cinema = to;
        float share = REST + (1 - REST) * to, zoom = ZOOM + (1 - ZOOM) * to, w = stageW * share, h = height * share;
        stage.trailer.setScaleX(1.5f * share * zoom);
        stage.trailer.setScaleY(1.5f * share * zoom);
        stage.trailer.setTranslationX(width - w - to * (width - stageW) / 2f - (zoom - 1) * w / 2);
        stage.trailer.setTranslationY(-(zoom - 1) * h / 2);
        shade.setAlpha(1 - to);
        front.setAlpha(Math.max(0, 1 - to * 1.8f));
        rows.setTranslationY(to * U.px(70));
        info.setTranslationY(to * U.px(24));
        bar.setTranslationY(-to * U.px(24));
        root.setBackgroundColor(U.mix(page, 0xFF000000, to));
    }

    // ---- Suggestions ----

    private void tab(int n) {
        tab = n;
        filters.kind = n == LIST ? 0 : n;
        fresh(false);
    }

    /** New rows; {@code go}: and straight to the first title. */
    private void fresh(boolean go) {
        chips();
        List<Ideas.Row> list = tab == LIST ? ideas.mine() : ideas.rows(this, filters);
        rows.set(list, 0);
        if (list.isEmpty()) nothing();
        if (go) rows.requestFocus();
    }

    @Override
    public void need(Ideas.Row row) {
        ideas.load(row, () -> {
            if (!rows.rows().contains(row)) return; // from before the last change of filters
            boolean failed = row.failed;
            rows.changed();
            if (!rows.rows().isEmpty()) return;
            if (failed) rows.message(Words.t("TMDB does not answer. Check the Wi-Fi, then pick Surprise me to try again."));
            else nothing();
        });
    }

    private void nothing() {
        rows.message(Words.t(tab == LIST ? "Nothing here yet. Hold OK on a title to add it."
                : "Nothing matches all of that at once. Take a filter off."));
        selected(null);
    }

    @Override
    public void selected(Title t) {
        current = t;
        wanted = false;
        stage.removeCallbacks(details);
        stage.removeCallbacks(basics);
        stage.show(t);
        if (t == null) {
            info.animate().cancel();
            info.setAlpha(0);
        } else if (t.detailed) {
            describe(t);
            appear();
            stage.postDelayed(details, 100);
        } else {
            info.animate().alpha(0).setDuration(90).start();
            stage.postDelayed(basics, 520); // the details usually come first, with the title's own lettering
            stage.postDelayed(details, 240); // passing by does not count
        }
    }

    private void appear() {
        info.animate().cancel();
        info.setAlpha(0);
        info.animate().alpha(1).setDuration(240).start();
    }

    private void basics() {
        if (current == null) return;
        describe(current);
        appear();
    }

    private void details() {
        Title t = current;
        if (t == null) return;
        boolean had = t.detailed;
        Tmdb.details(t, got -> {
            if (got == null || t != current) return;
            stage.removeCallbacks(basics);
            describe(t);
            if (!had) appear();
            stage.details(t);
            Title next = rows.after();
            if (next == null) return;
            Tmdb.details(next, n -> {
                if (n == null || t != current) return;
                if (n.logo != null && !n.logo.isEmpty()) Images.logo(n.logo, () -> { });
                stage.next(n);
            });
        });
    }

    private void describe(Title t) {
        name.setText(t.name);
        boolean lettering = t.logo != null && !t.logo.isEmpty();
        Bitmap b = !lettering ? null : Images.logo(t.logo, () -> {
            if (t == current) describe(t);
        });
        logo.setImageBitmap(b);
        FrameLayout.LayoutParams l = (FrameLayout.LayoutParams) logo.getLayoutParams();
        l.width = l.height = 0;
        if (b != null) {
            // Same presence for all: a wide one is kept low, a square one is kept small.
            float bw = b.getWidth(), bh = b.getHeight();
            float k = Math.min(Math.min(U.px(270) / bw, U.px(78) / bh), (float) Math.sqrt(U.px(120) * (float) U.px(92) / (bw * bh)));
            l.width = Math.round(bw * k);
            l.height = Math.round(bh * k);
        }
        logo.setLayoutParams(l);
        name.setVisibility(b == null ? View.VISIBLE : View.GONE);
        List<String> m = new ArrayList<>();
        if (t.year > 0) m.add("" + t.year);
        if (t.series()) m.add(t.seasons == 0 ? Words.t("A series") : t.seasons == 1 ? Words.t("1 season") : Words.f("%d seasons", t.seasons));
        else if (t.runtime > 0) m.add(t.runtime < 60 ? t.runtime + " min" : t.runtime / 60 + " h " + String.format(Locale.ROOT, "%02d", t.runtime % 60));
        if (t.vote > 0) m.add(String.format(Words.locale(), "%.1f/10", t.vote));
        if (!t.genres.isEmpty()) m.add(Tmdb.join(t.genres.subList(0, Math.min(3, t.genres.size())), ", "));
        meta.setText(Tmdb.join(m, "    "));
        overview.setText(t.fullOverview.isEmpty() && t.detailed ? Words.t("No summary for this one.") : t.fullOverview);
        people.setText(t.people);
        people.setVisibility(t.people.isEmpty() ? View.GONE : View.VISIBLE);
        Open.Service s = Open.first(this, t);
        open.setText(Words.f("Open in %s", s == null ? "Stremio" : s.name));
        where.setText(where(t));
    }

    /** Where it streams, each service in its colour. */
    private CharSequence where(Title t) {
        SpannableStringBuilder b = new SpannableStringBuilder();
        int n = 0;
        for (Open.Service s : Open.SERVICES) {
            if (!s.has(t) || n == 3) continue;
            b.append(n++ == 0 ? "" : "  ");
            int from = b.length();
            b.append(s.name);
            b.setSpan(new ForegroundColorSpan(s.color), from, b.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return b.append(n == 0 ? "" : "     ").append(Words.t(rows.isInTouchMode() ? "More options" : "Hold: options"));
    }

    @Override
    public void open(Title t) {
        if (t == null) return;
        Tmdb.details(t, got -> {
            if (got == null) Open.stremio(this, t); // offline: at least its name
            else Open.go(this, t);
        });
    }

    @Override
    public void above() {
        tabs[tab].requestFocus();
    }

    // ---- Filters ----

    private void filters() {
        if (sheet != null) return;
        String before = filters.summary() + Prefs.region();
        stage.hold(true);
        sheet = new Sheet(this, filters, margin, width, page, this::onBackPressed);
        sheet.setTag(before);
        root.addView(sheet, new FrameLayout.LayoutParams(MATCH, MATCH));
        sheet.begin();
        front.setVisibility(View.INVISIBLE);
        sheet.setAlpha(0);
        sheet.animate().alpha(1).setDuration(200).start();
    }

    private void closeFilters() {
        Sheet s = sheet;
        sheet = null;
        front.setVisibility(View.VISIBLE);
        boolean changed = !s.getTag().equals(filters.summary() + Prefs.region());
        if (changed && tab == LIST) tab = 0;
        rows.requestFocus();
        s.animate().alpha(0).setDuration(160).withEndAction(() -> root.removeView(s)).start();
        stage.hold(false);
        if (changed) fresh(true);
        else if (current != null) describe(current);
    }

    // ---- Holding OK: what else can be done with a title ----

    @Override
    public void more(Title t) {
        if (t == null || menu.getVisibility() == View.VISIBLE) return;
        Tmdb.details(t, got -> {
            if (t != current || sheet != null || menu.getVisibility() == View.VISIBLE) return;
            menu.removeAllViews();
            TextView head = text(17, U.INK, U.LIGHT, 2);
            head.setText(t.name);
            head.setPadding(U.px(12), 0, 0, U.px(8));
            menu.addView(head);
            for (Open.Service o : Open.on(this, t)) act(Words.f("Open in %s", o.name), () -> Open.service(this, o, t));
            act(Words.f("Open in %s", "Stremio"), () -> Open.stremio(this, t));
            if (!t.trailers.isEmpty() && Prefs.trailers() != Prefs.NONE) {
                act(Words.t("Trailer, full screen"), () -> {
                    if (stage.playing()) {
                        cinema(true);
                        return;
                    }
                    wanted = true;
                    stage.now();
                });
            }
            act(Words.t("More like this"), () -> rows.insert(ideas.like(t)));
            act(Words.t(Prefs.listed(t) ? "Remove from my list" : "Add to my list"), () -> {
                Prefs.toggleListed(t);
                if (tab == LIST) rows.remove(t);
            });
            act(Words.t("Seen it"), () -> hide(t));
            act(Words.t("Not for me"), () -> hide(t));
            info.setVisibility(View.INVISIBLE);
            menu.setVisibility(View.VISIBLE);
            menu.setAlpha(0);
            menu.animate().alpha(1).setDuration(160).start();
            menu.getChildAt(1).requestFocus();
            bar.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            rows.animate().alpha(0.3f).setDuration(160).start();
        });
    }

    private void act(String label, Runnable what) {
        Chip c = new Chip(this, Chip.BLOCK, label, () -> {
            closeMenu();
            what.run();
        });
        menu.addView(c, new LinearLayout.LayoutParams(MATCH, U.px(29)));
    }

    private void closeMenu() {
        bar.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        rows.requestFocus();
        menu.setVisibility(View.GONE);
        info.setVisibility(View.VISIBLE);
        rows.animate().alpha(1).setDuration(160).start();
        idleIn(ALONE_MS);
    }

    private void hide(Title t) {
        Prefs.hide(t);
        ideas.hide(t);
        rows.remove(t);
        if (rows.rows().isEmpty()) nothing();
    }

    // ---- Keys, touches, life ----

    @Override
    public void onUserInteraction() {
        super.onUserInteraction();
        if (!alone) idleIn(ALONE_MS);
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        int k = e.getKeyCode();
        boolean volume = k == KeyEvent.KEYCODE_VOLUME_UP || k == KeyEvent.KEYCODE_VOLUME_DOWN || k == KeyEvent.KEYCODE_VOLUME_MUTE;
        // The key that brings the screen back does only that.
        if (alone && !volume && e.getAction() == KeyEvent.ACTION_DOWN) {
            cinema(false);
            swallow = true;
        }
        if (swallow && !volume) {
            if (e.getAction() == KeyEvent.ACTION_UP) swallow = false;
            return true;
        }
        if (k == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE && sheet == null && stage.playing()) {
            if (e.getAction() == KeyEvent.ACTION_UP) cinema(true);
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent e) {
        boolean down = e.getActionMasked() == MotionEvent.ACTION_DOWN;
        if (down && alone) {
            cinema(false);
            swallow = true;
        } else if (down && menu.getVisibility() == View.VISIBLE && !in(menu, e)) {
            closeMenu();
            swallow = true;
        } else if (down) {
            swallow = false;
        }
        if (swallow) {
            if (e.getActionMasked() == MotionEvent.ACTION_UP || e.getActionMasked() == MotionEvent.ACTION_CANCEL) swallow = false;
            return true;
        }
        return super.dispatchTouchEvent(e);
    }

    private static boolean in(View v, MotionEvent e) {
        int[] at = new int[2];
        v.getLocationOnScreen(at);
        return e.getRawX() >= at[0] && e.getRawX() < at[0] + v.getWidth() && e.getRawY() >= at[1] && e.getRawY() < at[1] + v.getHeight();
    }

    @Override
    public void onBackPressed() {
        if (alone) cinema(false);
        else if (sheet != null) closeFilters();
        else if (menu.getVisibility() == View.VISIBLE) closeMenu();
        else if (!upTheBar()) super.onBackPressed();
    }

    /** Back, step by step: from the posters to the tab they are in, then to All; false once there. */
    private boolean upTheBar() {
        boolean onTab = false;
        for (Chip t : tabs) onTab |= t.hasFocus();
        // Under a finger nothing takes the focus: then only the tab itself counts.
        if (!onTab && tabs[tab].requestFocus()) return true;
        if (tab == 0 && (!onTab || tabs[0].hasFocus())) return false;
        tabs[0].requestFocus();
        if (tab != 0) tab(0);
        return true;
    }

    @Override
    protected void onStart() {
        super.onStart();
        inSight++;
        Tmdb.main.removeCallbacks(end);
    }

    @Override
    protected void onResume() {
        super.onResume();
        tick();
        stage.hold(sheet != null);
    }

    /** Silence, before anything else: what comes next may be a film. */
    @Override
    protected void onPause() {
        clock.removeCallbacks(tick);
        root.removeCallbacks(idle);
        if (alone) cinema(false);
        stage.hold(true);
        if (isFinishing()) stage.trailer.release();
        super.onPause();
    }

    /** Out of sight: the player and the pictures go now, and shortly the whole process with them. */
    @Override
    protected void onStop() {
        super.onStop();
        inSight--;
        stage.trailer.release();
        Images.trim(true);
        if (!isFinishing()) keep();
        Tmdb.main.postDelayed(end, isFinishing() ? 0 : LINGER_MS);
    }

    @Override
    protected void onDestroy() {
        stage.trailer.release();
        super.onDestroy();
    }

    /** The TV runs short while this is in front: first what was fetched ahead goes, then the trailers. */
    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (level == TRIM_MEMORY_RUNNING_LOW) {
            Images.trim(false);
            stage.trailer.lone();
        }
        if (level == TRIM_MEMORY_RUNNING_CRITICAL) {
            Images.trim(false);
            stage.trailer.forgo();
        }
    }

    // ---- Where it was, for when it is started again ----

    private File kept() {
        return new File(getCacheDir(), "watch/kept.json");
    }

    private void keep() {
        try (FileOutputStream out = new FileOutputStream(kept())) {
            JSONArray all = new JSONArray();
            for (Ideas.Row r : rows.rows()) all.put(r.save());
            out.write(new JSONObject().put("tab", tab).put("row", rows.at()).put("filters", filters.save())
                    .put("rows", all).toString().getBytes("UTF-8"));
        } catch (IOException | JSONException e) {
            Log.w("dumbtv", "what to watch, keeping: " + e);
        }
    }

    private boolean back() {
        try (FileInputStream in = new FileInputStream(kept())) {
            JSONObject o = new JSONObject(new String(Tmdb.read(in), "UTF-8"));
            List<Ideas.Row> list = ideas.back(o.getJSONArray("rows"));
            if (list.isEmpty()) return false;
            tab = o.optInt("tab");
            filters.back(o.getJSONObject("filters"));
            chips();
            rows.set(list, Math.max(0, Math.min(o.optInt("row"), list.size() - 1)));
            return true;
        } catch (IOException | JSONException e) {
            Log.w("dumbtv", "what to watch, coming back: " + e);
            return false;
        }
    }

    @Override
    public void onWindowFocusChanged(boolean has) {
        super.onWindowFocusChanged(has);
        if (!has) return;
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }
}
