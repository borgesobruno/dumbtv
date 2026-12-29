package tv.dumbtv.home;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Rect;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.TransitionDrawable;
import android.media.tv.TvInputManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.format.DateFormat;
import android.text.style.RelativeSizeSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import tv.dumbtv.home.watch.Watch;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public final class Home extends Activity {
    /** How long Menu is held to open Options while the child lock is on. */
    static final long UNLOCK_MS = 3000;
    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final ExecutorService colorIo = Executors.newSingleThreadExecutor();
    private final List<TextView> chips = new ArrayList<>();
    private Config cfg;
    private TvInputManager tv;
    private int applied = -1, appsGeneration;
    private boolean resumed, landed, unlockOpened;
    private String lastFocusedKind;
    /** The tile focused last in each row, by kind, so coming back to a row lands on it. */
    private final Map<String, String> lastIds = new HashMap<>();
    private FrameLayout root;
    private ImageView wall;
    private View shade;
    private View tint;
    private TextView clock, date;
    private Meter meter;
    private Hero hero;
    private Row apps, inputs;
    /** Every row top to bottom: Apps, the owner's rows, then Inputs. */
    private final List<Row> rows = new ArrayList<>();
    private LinearLayout column;
    private FrameLayout top, fixedSlot;
    private ScrollView scroll;
    private RowRail rail;
    /** The row picked on the rail while it has the focus, or null. */
    private Row railRow;
    private LinearLayout head;
    private PlusIcon plusIcon, watchIcon;
    private TextView plus, watch;
    /** The owner's rows as last built, to rebuild them only when Options changed them. */
    private String rowsBuilt;
    /** The app whose tile had the focus last; the banner shows its own suggestions if it posts any. */
    private String heroApp;
    private Runnable followApp = () -> { };
    private Map<String, Long> recent = new HashMap<>();
    private Tile moving;
    /** The row being moved up or down from its title, or null. */
    private Row movingRow;
    private String wallKey;
    private String backgroundMode;
    private ValueAnimator colorAnimation;
    private int displayedColor, targetColor;
    private boolean tintWallpaper;

    private final BroadcastReceiver packages = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            Uri data = i.getData();
            loadApps(data == null ? null : data.getSchemeSpecificPart());
        }
    };

    private final BroadcastReceiver time = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            tick();
        }
    };

    private final TvInputManager.TvInputCallback inputWatch = new TvInputManager.TvInputCallback() {
        @Override
        public void onInputStateChanged(String id, int state) {
            loadInputs();
        }

        @Override
        public void onInputAdded(String id) {
            loadInputs();
        }

        @Override
        public void onInputRemoved(String id) {
            loadInputs();
        }

        @Override
        public void onInputUpdated(String id) {
            loadInputs();
        }
    };

    private final class Row {
        final String kind;
        final TextView title;
        final HorizontalScrollView scroll;
        final LinearLayout strip;
        final Grid grid;
        List<Item> all = new ArrayList<>();

        /** Adds the row's views to {@code parent} at child index {@code at}, or at its end when -1. */
        Row(String kind, String name, LinearLayout parent, int at) {
            this.kind = kind;
            int edge = dp(56), bleed = dp(14);
            title = Ui.text(Home.this, 12, Ui.FAINT, Ui.MEDIUM);
            title.setText(name.toUpperCase(Locale.ROOT));
            title.setLetterSpacing(0.14f);
            title.setPadding(dp(16), dp(7), dp(16), dp(7));
            strip = new LinearLayout(Home.this);
            strip.setClipChildren(false);
            strip.setClipToPadding(false);
            // TILE_TOP above the tiles: with the title's own padding, about half the old gap.
            strip.setPadding(bleed, dp(TILE_TOP), bleed, dp(4));
            scroll = new HorizontalScrollView(Home.this) {
                /** Keeps the focused tile centered, except near either end of the row. */
                @Override
                protected int computeScrollDeltaToGetChildRectOnScreen(Rect r) {
                    if (getChildCount() == 0) return 0;
                    int range = Math.max(0, getChildAt(0).getWidth() - (getWidth() - getPaddingLeft() - getPaddingRight()));
                    int target = Math.max(0, Math.min(range, r.centerX() - getWidth() / 2));
                    return target - getScrollX();
                }
            };
            scroll.setFocusable(false);
            scroll.setHorizontalScrollBarEnabled(false);
            scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
            scroll.setClipChildren(false);
            scroll.setClipToPadding(false);
            scroll.setPadding(edge - bleed, 0, edge - bleed, 0);
            scroll.addView(strip, new FrameLayout.LayoutParams(WRAP, WRAP));
            grid = new Grid(Home.this);
            grid.setPadding(edge, dp(TILE_TOP), edge, dp(4));
            attach(parent, at);
        }

        void attach(LinearLayout parent, int at) {
            int i = at < 0 ? parent.getChildCount() : at;
            LinearLayout.LayoutParams head = new LinearLayout.LayoutParams(WRAP, WRAP);
            head.leftMargin = dp(56 - 16);
            head.topMargin = dp(13);
            parent.addView(title, i, head);
            parent.addView(scroll, i + 1, new LinearLayout.LayoutParams(MATCH, WRAP));
            parent.addView(grid, i + 2, new LinearLayout.LayoutParams(MATCH, WRAP));
        }

        void detach() {
            ViewGroup parent = (ViewGroup) title.getParent();
            parent.removeView(title);
            parent.removeView(scroll);
            parent.removeView(grid);
        }

        /** Whichever container currently holds the tiles, following Options › Layout. */
        ViewGroup tiles() {
            return "grid".equals(cfg.get(Config.LAYOUT)) ? grid : strip;
        }

        void setVisible(boolean on) {
            boolean gridMode = "grid".equals(cfg.get(Config.LAYOUT));
            title.setVisibility(on ? View.VISIBLE : View.GONE);
            scroll.setVisibility(on && !gridMode ? View.VISIBLE : View.GONE);
            grid.setVisibility(on && gridMode ? View.VISIBLE : View.GONE);
        }
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Future<List<Item>> catalog = io.submit(() -> Catalog.apps(this));
        cfg = Config.get(this);
        shownLang = L.lang();
        Future<Map<String, Long>> times = recentFor(Catalog.APPS) == null ? null
                : io.submit(() -> Recent.times(this));
        tv = (TvInputManager) getSystemService(Context.TV_INPUT_SERVICE);
        setContentView(build());

        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_PACKAGE_ADDED);
        f.addAction(Intent.ACTION_PACKAGE_REMOVED);
        f.addAction(Intent.ACTION_PACKAGE_CHANGED);
        f.addDataScheme("package");
        registerReceiver(packages, f);
        Keeper.start(this);
        Picks.watch(this::showPicks);
        if (tv != null) tv.registerCallback(inputWatch, ui);
        firstApps(catalog, times);
        loadInputs();
    }

    /**
     * Waits for the app list and loads the art of the tiles that fit on screen, so the first
     * frame is complete. After a cold start that frame is what people see first: loading in the
     * background drew the Inputs row alone, focused HDMI 1 for ~0.3 s, then popped the apps and
     * their banners in.
     */
    private void firstApps(Future<List<Item>> catalog, Future<Map<String, Long>> times) {
        try {
            apps.all = catalog.get();
            if (times != null) recent = times.get();
        } catch (ExecutionException e) {
            loadApps(null);
            return;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            loadApps(null);
            return;
        }
        int fit = getResources().getDisplayMetrics().widthPixels / (cardSize()[0] + dp(15)) + 1;
        for (Item it : Catalog.visible(cfg, Catalog.APPS, apps.all, recentFor(Catalog.APPS))) {
            if (fit-- <= 0) break;
            Catalog.art(getPackageManager(), it, "afterglow".equals(cfg.get(Config.TILE_STYLE)));
            it.artRequested = true;
        }
    }

    /** The language the screen was built in. */
    private String shownLang;

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        Guard.arrived(this);
        cfg.refresh();
        if (!L.lang().equals(shownLang)) {
            recreate(); // Options › Language changed: row titles and labels are set when built
            return;
        }
        cfg.visited();
        if (cfg.version() != applied) apply();
        else background();
        refreshRecent();
        showPicks();
        Tmdb.refresh(this, cfg, this::showPicks);
        Update.daily(this);
        hero.start();
        IntentFilter f = new IntentFilter(Intent.ACTION_TIME_TICK);
        f.addAction(Intent.ACTION_TIME_CHANGED);
        f.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        registerReceiver(time, f);
        tick();
    }

    @Override
    public void onEnterAnimationComplete() {
        Guard.shown();
    }

    @Override
    protected void onPause() {
        super.onPause();
        resumed = false;
        stopColorAnimation();
        targetColor = 0;
        hero.stop();
        unregisterReceiver(time);
        if (moving != null) stopMoving();
    }

    @Override
    protected void onDestroy() {
        unregisterReceiver(packages);
        Picks.watch(null);
        if (tv != null) tv.unregisterCallback(inputWatch);
        io.shutdownNow();
        colorIo.shutdownNow();
        super.onDestroy();
    }

    /**
     * Android 9 keeps a hidden window's GPU context (about 35 MB on this TV) unless memory is
     * critical. Dropping it while an app plays costs one context rebuild on the way back.
     */
    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (level < TRIM_MEMORY_UI_HIDDEN || level >= TRIM_MEMORY_COMPLETE) return;
        try {
            Class<?> wmg = Class.forName("android.view.WindowManagerGlobal");
            Object global = wmg.getMethod("getInstance").invoke(null);
            wmg.getMethod("trimMemory", int.class).invoke(global, TRIM_MEMORY_COMPLETE);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // not reachable on this build: the context simply stays
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (moving != null) stopMoving();
        // HOME lands on the top row, also when coming back from an app (not yet resumed then),
        // rather than on the tile, maybe far down, that had the focus when it was left.
        if (resumed) focusFirst();
        else ui.post(this::focusFirst);
    }

    @Override
    public void onBackPressed() {
        // Back goes to the start of the row in focus first; pressed there, to the top row.
        View f = getCurrentFocus();
        Row row = f instanceof Tile ? rowFor(((Tile) f).kind) : null;
        View start = row == null ? null : row.tiles().getChildAt(0);
        if (start != null && start != f) {
            row.scroll.smoothScrollTo(0, 0);
            start.requestFocus();
        } else {
            focusFirst();
        }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (moving == null) return super.dispatchKeyEvent(e);
        if (e.getAction() == KeyEvent.ACTION_DOWN) {
            switch (e.getKeyCode()) {
                case KeyEvent.KEYCODE_DPAD_LEFT:
                    shift(-1);
                    break;
                case KeyEvent.KEYCODE_DPAD_RIGHT:
                    shift(1);
                    break;
                case KeyEvent.KEYCODE_DPAD_UP:
                case KeyEvent.KEYCODE_DPAD_DOWN: {
                    // In a grid, up and down move the tile a whole line; past the first or last
                    // line, or in a strip, they carry an app into the next app row.
                    boolean up = e.getKeyCode() == KeyEvent.KEYCODE_DPAD_UP;
                    ViewGroup parent = (ViewGroup) moving.getParent();
                    if (parent instanceof Grid && (up ? aboveInGrid(parent, moving) : belowInGrid(parent, moving))) {
                        int cols = ((Grid) parent).columns();
                        shift(up ? -cols : cols);
                    } else {
                        carry(up ? -1 : 1);
                    }
                    break;
                }
                default:
                    stopMoving();
            }
        }
        return true;
    }

    @Override
    public boolean onKeyDown(int code, KeyEvent e) {
        if (code == KeyEvent.KEYCODE_MENU && locked()) {
            // Repeats keep arriving while the button is held; the first one past the hold opens it.
            if (e.getRepeatCount() == 0) {
                unlockOpened = false;
            } else if (!unlockOpened && e.getEventTime() - e.getDownTime() >= UNLOCK_MS) {
                unlockOpened = true;
                startActivity(new Intent(this, Options.class));
            }
            return true;
        }
        if (code == KeyEvent.KEYCODE_MENU) {
            View f = getCurrentFocus();
            if (f instanceof Tile) menu((Tile) f);
            else startActivity(new Intent(this, Options.class));
            return true;
        }
        return super.onKeyDown(code, e);
    }

    /**
     * The scroll position for a focused rect {@code r}: the earliest of the top, the apps row or
     * the inputs row that still shows the row holding {@code r} whole.
     */
    private int rowTarget(ScrollView page, Rect r) {
        View content = page.getChildAt(0);
        List<int[]> rows = rowBlocks(content);
        int[] at = null;
        for (int[] b : rows) {
            if (r.centerY() >= b[0]) at = b;
        }
        if (at == null) return 0;
        int range = Math.max(0, content.getHeight() - page.getHeight());
        return Math.max(0, Math.min(range, stopFor(at, rows, page.getHeight())));
    }

    /**
     * Title top and strip bottom of each visible row, in {@code content}'s coordinates. In grid
     * mode every line of tiles is its own block (the first one starting at the row title), so
     * a grid taller than the screen still scrolls a whole line at a time.
     */
    private List<int[]> rowBlocks(View content) {
        List<int[]> rows = new ArrayList<>();
        for (Row row : this.rows) {
            if (row.scroll.getVisibility() == View.VISIBLE) {
                rows.add(new int[] {topIn(row.title, content), topIn(row.scroll, content) + row.scroll.getHeight()});
            } else if (row.grid.getVisibility() == View.VISIBLE) {
                int gridTop = topIn(row.grid, content), lastTop = Integer.MIN_VALUE;
                for (int i = 0; i < row.grid.getChildCount(); i++) {
                    View t = row.grid.getChildAt(i);
                    if (t.getTop() == lastTop) continue;
                    int start = lastTop == Integer.MIN_VALUE ? topIn(row.title, content) : gridTop + t.getTop() - dp(TILE_TOP);
                    lastTop = t.getTop();
                    rows.add(new int[] {start, gridTop + t.getBottom() + dp(4)});
                }
            }
        }
        // With the banner fixed, every row stops where the first one sits, not with its title
        // against the top edge: the space above the first title is kept for each of them.
        if ("fixed".equals(cfg.get(Config.HEADER)) && !rows.isEmpty()) {
            int lead = rows.get(0)[0];
            for (int[] b : rows) b[0] = Math.max(0, b[0] - lead);
        }
        return rows;
    }

    /** The earliest of the top or a row title that shows the whole of {@code at}. */
    private static int stopFor(int[] at, List<int[]> rows, int height) {
        if (height >= at[1]) return 0;
        for (int[] b : rows) {
            if (b[0] <= at[0] && b[0] + height >= at[1]) return b[0];
        }
        return at[0];
    }

    /**
     * When the page is taller than the screen, pads its bottom just enough that every row's stop
     * is reachable. Otherwise the last stop is clamped and the clock above it shows half cut.
     */
    private void fitBottom(ScrollView page) {
        View content = page.getChildAt(0);
        if (content == null || page.getHeight() == 0) return;
        int base = dp(32), height = page.getHeight();
        int natural = content.getHeight() - content.getPaddingBottom() + base;
        int want = base;
        if (natural > height) {
            int last = 0;
            List<int[]> rows = rowBlocks(content);
            for (int[] b : rows) last = Math.max(last, stopFor(b, rows, height));
            want = base + Math.max(0, last + height - natural);
        }
        if (content.getPaddingBottom() != want) {
            content.setPadding(content.getPaddingLeft(), content.getPaddingTop(), content.getPaddingRight(), want);
        }
    }

    /** {@code v}'s top edge in {@code content}'s coordinates. */
    private static int topIn(View v, View content) {
        int y = 0;
        while (v != null && v != content) {
            y += v.getTop();
            v = (View) v.getParent();
        }
        return y;
    }

    private View build() {
        root = new FrameLayout(this);
        wall = new ImageView(this);
        wall.setScaleType(ImageView.ScaleType.CENTER_CROP);
        root.addView(wall, new FrameLayout.LayoutParams(MATCH, MATCH));
        shade = new View(this);
        root.addView(shade, new FrameLayout.LayoutParams(MATCH, MATCH));
        tint = new View(this);
        root.addView(tint, new FrameLayout.LayoutParams(MATCH, MATCH));

        ScrollView scroll = new ScrollView(this) {
            /** Scrolls in whole rows: the focused row shows complete, and a row starts at the top edge. */
            @Override
            protected int computeScrollDeltaToGetChildRectOnScreen(Rect r) {
                return rowTarget(this, r) - getScrollY();
            }

            @Override
            protected void onLayout(boolean changed, int l, int t, int r, int b) {
                super.onLayout(changed, l, t, r, b);
                fitBottom(this);
            }

            /**
             * Up and down only move the focus; scrolling follows it. Left to ScrollView, a press
             * with nothing focusable that way scrolls half a screen and leaves rows cut.
             */
            @Override
            public boolean executeKeyEvent(KeyEvent e) {
                switch (e.getKeyCode()) {
                    case KeyEvent.KEYCODE_DPAD_UP:
                    case KeyEvent.KEYCODE_DPAD_DOWN:
                    case KeyEvent.KEYCODE_PAGE_UP:
                    case KeyEvent.KEYCODE_PAGE_DOWN:
                    case KeyEvent.KEYCODE_SPACE:
                        return false;
                    default:
                        return super.executeKeyEvent(e);
                }
            }
        };
        scroll.setFocusable(false);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.setClipChildren(false);
        // The page: a slot for the top when Options › Banner keeps it fixed, then the rows.
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        // Clips the rows to their own area, so that with the banner fixed they scroll under it
        // rather than over it.
        page.setClipChildren(true);
        fixedSlot = new FrameLayout(this);
        fixedSlot.setClipChildren(false);
        page.addView(fixedSlot, new LinearLayout.LayoutParams(MATCH, WRAP));
        FrameLayout rowsArea = new FrameLayout(this);
        // The rail first, so tiles scrolled to the left edge pass over it.
        rail = new RowRail(this);
        rail.setAlpha(0f);
        FrameLayout.LayoutParams side = new FrameLayout.LayoutParams(WRAP, WRAP, Gravity.START | Gravity.CENTER_VERTICAL);
        side.leftMargin = dp(16);
        rowsArea.addView(rail, side);
        rowsArea.addView(scroll, new FrameLayout.LayoutParams(MATCH, MATCH));
        rail.setOnFocusChangeListener((v, has) -> {
            if (!has) {
                rail.setFocusable(false);
                stopRowMove();
                Row was = railRow;
                railRow = null;
                if (was != null) styleTitle(was);
            } else if (railRow != null) {
                styleTitle(railRow);
                focusBackground(null);
            }
            updateRail();
            flashRail();
        });
        rail.setOnKeyListener((v, code, e) -> railKey(code, e));
        page.addView(rowsArea, new LinearLayout.LayoutParams(MATCH, 0, 1f));
        this.scroll = scroll;
        root.addView(page, new FrameLayout.LayoutParams(MATCH, MATCH));

        column = new LinearLayout(this) {
            @Override
            public View focusSearch(View focused, int direction) {
                if (focused instanceof Tile
                        && focused.getParent() instanceof ViewGroup) {
                    Tile tile = (Tile) focused;
                    ViewGroup parent = (ViewGroup) tile.getParent();
                    int idx = parent.indexOfChild(tile);
                    int count = parent.getChildCount();
                    boolean grid = parent instanceof Grid;
                    int cols = grid ? ((Grid) parent).columns() : 1;

                    // Left and right stop at the edge of a row instead of jumping away
                    // from it: no tile of another row takes the focus.
                    if (direction == View.FOCUS_LEFT) {
                        boolean edge = grid ? idx % cols == 0 : idx == 0;
                        if (edge) {
                            Row row = rowFor(tile.kind);
                            if (row == null || locked() || rail.getVisibility() != View.VISIBLE) return focused;
                            railRow = row;
                            rail.setFocusable(true);
                            return rail;
                        }
                    }
                    if (direction == View.FOCUS_RIGHT) {
                        boolean edge = grid
                                ? (idx + 1) % cols == 0 || idx == count - 1
                                : idx == count - 1;
                        if (edge) return focused;
                    }

                    // Down from the last line of a row, or up from its first, lands on the
                    // tile focused last in the next row that way, not on whichever one happens
                    // to be closest. Up from the first row goes on to the banner.
                    boolean down = direction == View.FOCUS_DOWN, up = direction == View.FOCUS_UP;
                    if (down && !(grid && belowInGrid(parent, tile))
                            || up && !(grid && aboveInGrid(parent, tile))) {
                        Row next = neighbour(tile.kind, down ? 1 : -1);
                        if (next != null) {
                            View remembered = rememberedTile(next.kind);
                            if (remembered != null) return remembered;
                            View near = nearest(next.tiles(), focused);
                            if (near != null) return near;
                        }
                    }
                }
                return super.focusSearch(focused, direction);
            }
        };
        column.setOrientation(LinearLayout.VERTICAL);
        column.setClipChildren(false);
        column.setClipToPadding(false);
        column.setPadding(0, 0, 0, dp(32));
        scroll.addView(column, new FrameLayout.LayoutParams(MATCH, WRAP));

        // The top of the page: the suggestions banner edge to edge, with the date, the clock and
        // the + button on one line in its bottom right corner, level with the banner's dots.
        // Without suggestions that line moves to the top right of the page.
        top = new FrameLayout(this) {
            /** The banner and the + button, wherever the top sits (in the page or fixed above it). */
            @Override
            public View focusSearch(View focused, int direction) {
                if (direction == View.FOCUS_DOWN && chips.contains(focused)
                        && hero.getVisibility() == View.VISIBLE) {
                    return hero;
                }
                // The buttons lie over the banner rather than above it, so they are named here.
                if (direction == View.FOCUS_UP && focused == hero) {
                    if (watch.getVisibility() == View.VISIBLE) return watch;
                    if (plus.getVisibility() == View.VISIBLE) return plus;
                }
                if (direction == View.FOCUS_LEFT && focused == plus && watch.getVisibility() == View.VISIBLE) return watch;
                if (direction == View.FOCUS_RIGHT && focused == watch) return plus;
                if (direction == View.FOCUS_LEFT && focused == watch) return watch;
                // Down from the banner goes to the top row (the tile left there last), not back to
                // whichever row had the focus before.
                if (direction == View.FOCUS_DOWN && (chips.contains(focused) || focused == hero)) {
                    Row first = neighbour(null, 1);
                    if (first != null) {
                        View remembered = rememberedTile(first.kind);
                        if (remembered != null) return remembered;
                        View below = nearest(first.tiles(), focused);
                        if (below != null) return below;
                    }
                }
                return super.focusSearch(focused, direction);
            }
        };
        top.setClipChildren(false);
        top.setClipToPadding(false);
        hero = new Hero(this);
        hero.setOnFocusChangeListener((view, has) -> {
            if (has) focusBackground(null);
        });
        // Posted: the banner reports a new artwork from inside its own drawing.
        hero.setOnArt(art -> ui.post(() -> ambient(art)));
        top.addView(hero, new FrameLayout.LayoutParams(MATCH, WRAP));

        // The clock with the date under it, right-aligned; placeHead() puts it in the corner.
        head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setGravity(Gravity.END);
        clock = Ui.text(this, 30, Ui.TEXT, Ui.MEDIUM);
        clock.setShadowLayer(dp(8), 0, 0, 0x99000000);
        // Each line is as wide as the column, so the text itself is set to the right edge.
        clock.setGravity(Gravity.END);
        head.addView(clock);
        // The size of the app names under the tiles, softened as it was.
        date = Ui.text(this, 13, Ui.MUTED, Ui.MEDIUM);
        date.setShadowLayer(dp(6), 0, 0, 0x99000000);
        date.setPadding(0, dp(4), 0, 0);
        date.setGravity(Gravity.END);
        head.addView(date);
        // The memory meter under the date, its text set to the right like the clock's.
        meter = new Meter(this);
        meter.setVisibility(View.GONE);
        meter.setAlignEnd(true);
        LinearLayout.LayoutParams under = new LinearLayout.LayoutParams(WRAP, WRAP);
        under.topMargin = dp(10);
        head.addView(meter, under);
        top.addView(head, new FrameLayout.LayoutParams(WRAP, WRAP));

        // The + button on its own in the top right corner. A drawn + rather than a text one,
        // so it sits exactly in the middle of its circle.
        plus = chip("", v -> startActivity(new Intent(this, AllApps.class)));
        plusIcon = new PlusIcon(dp(10), dp(2));
        plus.setForeground(plusIcon);
        plus.setPadding(0, 0, 0, 0);
        plus.setContentDescription(L.t("All apps"));
        FrameLayout.LayoutParams corner = new FrameLayout.LayoutParams(dp(PLUS), dp(PLUS),
                Gravity.TOP | Gravity.END);
        corner.topMargin = dp(32);
        corner.rightMargin = dp(56);
        plus.setLayoutParams(corner);
        top.addView(plus);

        // What to watch, left of the +: a clapperboard, which opens to its name under the remote.
        watch = chip("", v -> startActivity(watchIntent()));
        watchIcon = new WatchIcon(dp(15), dp(1.6f));
        watch.setForeground(watchIcon);
        watch.setContentDescription(L.t("What to watch"));
        watch.setMinWidth(dp(PLUS));
        watch.setPadding(0, 0, 0, 0);
        View.OnFocusChangeListener grow = watch.getOnFocusChangeListener();
        watch.setOnFocusChangeListener((view, has) -> {
            grow.onFocusChange(view, has);
            // Without a banner the clock is right beside it: no room for the name there.
            boolean named = has && hero.getVisibility() == View.VISIBLE;
            watch.setText(named ? L.t("What to watch") : "");
            watch.setPadding(named ? dp(17) : 0, 0, named ? dp(PLUS - 2) : 0, 0);
        });
        FrameLayout.LayoutParams beside = new FrameLayout.LayoutParams(WRAP, dp(PLUS), Gravity.TOP | Gravity.END);
        beside.topMargin = dp(32);
        beside.rightMargin = dp(56 + PLUS + BESIDE);
        watch.setLayoutParams(beside);
        top.addView(watch);
        column.addView(top, new LinearLayout.LayoutParams(MATCH, WRAP));

        apps = new Row(Catalog.APPS, "Apps", column, -1);
        inputs = new Row(Catalog.INPUTS, "Inputs", column, -1);
        rows.add(apps);
        rows.add(inputs);
        return root;
    }

    /** Space between a row's title and its tiles, in dp. */
    private static final int TILE_TOP = 3;
    /**
     * Puts the banner, clock and + button at the top of the scrolling page, or, with
     * Options › Banner set to stay, above it, so only the rows move.
     */
    private void placeTop() {
        boolean fixed = "fixed".equals(cfg.get(Config.HEADER));
        ViewGroup want = fixed ? fixedSlot : column;
        if (top.getParent() == want) return;
        View focused = getCurrentFocus();
        ((ViewGroup) top.getParent()).removeView(top);
        if (fixed) fixedSlot.addView(top, new FrameLayout.LayoutParams(MATCH, WRAP));
        else column.addView(top, 0, new LinearLayout.LayoutParams(MATCH, WRAP));
        column.setPadding(0, 0, 0, column.getPaddingBottom());
        scroll.scrollTo(0, 0);
        if (focused != null && focused.isAttachedToWindow()) focused.requestFocus();
    }

    /** Diameter of the + and What to watch buttons, and the space between them, in dp. */
    private static final int PLUS = 38, BESIDE = 10;

    /**
     * What to watch runs in its own process, so it is handed what it needs from home.conf rather
     * than reading the file itself.
     */
    private Intent watchIntent() {
        String clock = cfg.get(Config.CLOCK);
        return new Intent(this, Watch.class)
                .putExtra(Watch.KEY, cfg.get(Tmdb.KEY, "").trim())
                .putExtra(Watch.LANGUAGE, L.lang())
                .putExtra(Watch.H24, "24h".equals(clock) || "auto".equals(clock) && DateFormat.is24HourFormat(this))
                .putExtra(Watch.STREMIO, "stremio".equals(cfg.get(Config.OPEN_IN)));
    }
    /** Id of the "+ Add apps" card at the end of each app row. */
    private static final String ADD = "+add";

    /**
     * Puts the clock and date in the banner's bottom right corner, the date level with the
     * banner's dots ({@link Hero#DOTS_DP} above its bottom edge). Without a banner they go to the
     * top right, beside the + button.
     */
    private void placeHead() {
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) head.getLayoutParams();
        lp.rightMargin = dp(56);
        if (hero.getVisibility() == View.VISIBLE) {
            lp.gravity = Gravity.BOTTOM | Gravity.END;
            lp.topMargin = 0;
            lp.bottomMargin = Math.max(0, dp(Hero.DOTS_DP) - date.getLineHeight() / 2);
        } else {
            lp.gravity = Gravity.TOP | Gravity.END;
            lp.topMargin = dp(32);
            lp.bottomMargin = dp(12);
            lp.rightMargin += dp(PLUS + 20 + (watch.getVisibility() == View.VISIBLE ? PLUS + BESIDE : 0));
        }
        head.setLayoutParams(lp);
    }

    /**
     * Makes the rows the owner added in Options match home.conf: the views between Apps and
     * Inputs are rebuilt only when the list, a name or the order changed.
     */
    private void syncRows() {
        List<String> order = Rows.order(cfg);
        StringBuilder key = new StringBuilder();
        for (String kind : order) key.append(kind).append('=').append(Rows.title(cfg, kind)).append(';');
        if (key.toString().equals(rowsBuilt)) return;
        rowsBuilt = key.toString();
        View focused = getCurrentFocus();
        List<Row> next = new ArrayList<>();
        for (String kind : order) {
            Row r = rowFor(kind);
            if (r == null) {
                r = new Row(kind, Rows.title(cfg, kind), column, -1);
                r.all = apps.all;
            }
            next.add(r);
        }
        // Rows that are gone, then every row in its new place: detached and added back in order.
        for (Row r : rows) {
            if (!next.contains(r) && moving != null && moving.kind.equals(r.kind)) stopMoving();
        }
        for (Row r : rows) r.detach();
        for (Row r : next) {
            if (r.title.getParent() != null) r.detach();
            r.attach(column, -1);
        }
        rows.clear();
        rows.addAll(next);
        if (focused != null && focused.isAttachedToWindow()) focused.requestFocus();
    }

    /** The visible row {@code by} steps from the row of {@code kind}; from the top when kind is null. */
    private Row neighbour(String kind, int by) {
        List<Row> shown = new ArrayList<>();
        for (Row r : rows) {
            if (r.title.getVisibility() == View.VISIBLE && r.tiles().getChildCount() > 0) shown.add(r);
        }
        if (kind == null) return shown.isEmpty() ? null : shown.get(0);
        for (int i = 0; i < shown.size(); i++) {
            if (shown.get(i).kind.equals(kind)) {
                int j = i + by;
                return j >= 0 && j < shown.size() ? shown.get(j) : null;
            }
        }
        return null;
    }

    /** A row's title, in the row's current name. The rail shows which row is picked or moving. */
    private void styleTitle(Row r) {
        r.title.setText(Rows.title(cfg, r.kind).toUpperCase(Locale.ROOT));
        r.title.setTextColor(Ui.FAINT);
        r.title.setBackground(null);
    }

    private void rowMenu(Row r) {
        if (locked()) return;
        List<String> actions = new ArrayList<>();
        actions.add("Move row");
        actions.add("Rename row…");
        actions.add("Row options…");
        new AlertDialog.Builder(this, Ui.DIALOG)
                .setTitle(Rows.title(cfg, r.kind))
                .setItems(L.all(actions), (d, which) -> {
                    switch (actions.get(which)) {
                        case "Move row":
                            movingRow = r;
                            rail.setMoving(true);
                            styleTitle(r);
                            Toast.makeText(this, L.t("Up and down move the row. Any other key drops it."),
                                    Toast.LENGTH_SHORT).show();
                            break;
                        case "Rename row…":
                            Rows.askName(this, L.t("Rename row"), Rows.title(cfg, r.kind), name -> {
                                Rows.retitle(cfg, r.kind, name);
                                apply();
                            });
                            break;
                        default:
                            Rows.manage(this, cfg, r.kind, this::apply);
                    }
                })
                .show();
    }

    private void stopRowMove() {
        Row r = movingRow;
        movingRow = null;
        rail.setMoving(false);
        if (r != null) styleTitle(r);
    }

    /**
     * Keys on the rail: up and down pick the row above or below (or carry it, while it is being
     * moved), OK opens the row's menu (or drops a moving row), right and back return to the row.
     */
    private boolean railKey(int code, KeyEvent e) {
        boolean ours = code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN
                || code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER
                || code == KeyEvent.KEYCODE_DPAD_RIGHT || code == KeyEvent.KEYCODE_BACK
                || code == KeyEvent.KEYCODE_DPAD_LEFT;
        if (!ours || railRow == null) return false;
        if (e.getAction() != KeyEvent.ACTION_DOWN) return true;
        Row r = railRow;
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_DPAD_DOWN: {
                int by = code == KeyEvent.KEYCODE_DPAD_UP ? -1 : 1;
                if (movingRow == r) {
                    Rows.move(cfg, r.kind, by);
                    syncRows();
                    applied = cfg.version();
                    rail.requestFocus();
                } else {
                    Row next = neighbour(r.kind, by);
                    if (next == null) break;
                    railRow = next;
                    styleTitle(r);
                    styleTitle(next);
                }
                // After the next layout: a row just moved is not in its new place yet.
                Row show = railRow;
                scroll.post(() -> showRow(show));
                updateRail();
                break;
            }
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
                if (movingRow != null) stopRowMove();
                else rowMenu(r);
                break;
            case KeyEvent.KEYCODE_DPAD_LEFT:
                break;
            default: {
                if (movingRow != null) stopRowMove();
                View back = rememberedTile(r.kind);
                if (back == null) back = r.tiles().getChildAt(0);
                if (back != null) back.requestFocus();
            }
        }
        return true;
    }

    /** Scrolls the page so {@code r} shows as it would with one of its tiles in focus. */
    private void showRow(Row r) {
        View content = scroll.getChildAt(0);
        int top = topIn(r.tiles(), content);
        Rect area = new Rect(0, top, 1, top + r.tiles().getHeight());
        scroll.smoothScrollTo(0, rowTarget(scroll, area));
    }

    /** The rail's dots: one per row on show, the current one the row in focus or picked. */
    private void updateRail() {
        if (rail == null) return;
        List<Row> shown = new ArrayList<>();
        for (Row r : rows) {
            if (r.title.getVisibility() == View.VISIBLE && r.tiles().getChildCount() > 0) shown.add(r);
        }
        Row at = railRow != null ? railRow : rowFor(lastFocusedKind);
        if (rail.show(locked() ? 0 : shown.size(), Math.max(0, shown.indexOf(at)))) flashRail();
    }

    private final Runnable hideRail = () -> {
        if (!rail.isFocused()) rail.animate().alpha(0f).setDuration(450).start();
    };

    /**
     * Shows the rail for a moment, as the focus goes to another row, then fades it out. It
     * stays while it has the focus.
     */
    private void flashRail() {
        rail.animate().cancel();
        rail.animate().alpha(1f).setDuration(150).start();
        ui.removeCallbacks(hideRail);
        if (!rail.isFocused()) ui.postDelayed(hideRail, 1100);
    }

    /**
     * Carries the app being moved into the next app row {@code by} (-1 up, 1 down), at the place
     * nearest below or above it: out of a row the owner made, or hidden from Apps; then into the
     * other row, or shown in Apps again. It stays picked up there, so it can go on moving.
     */
    private void carry(int by) {
        Tile t = moving;
        Row from = rowFor(t.kind);
        Row to = from;
        do {
            to = neighbour(to.kind, by);
        } while (to != null && !Catalog.isApps(to.kind));
        if (from == null || to == null || !Catalog.isApps(t.kind) || t.item.add) return;
        int at = 0;
        float best = Float.MAX_VALUE, x = centerX(t);
        ViewGroup target = to.tiles();
        for (int i = 0; i < target.getChildCount(); i++) {
            Tile c = (Tile) target.getChildAt(i);
            if (c.item.add) continue;
            float dx = Math.abs(centerX(c) - x);
            if (dx < best) {
                best = dx;
                at = i;
            }
        }
        stopMoving();
        Item it = t.item;
        if (Rows.custom(from.kind)) Rows.remove(cfg, from.kind, it.id);
        else Catalog.setShown(cfg, Catalog.APPS, it, false);
        if (Rows.custom(to.kind)) {
            Rows.insert(cfg, to.kind, it.id, at);
        } else {
            Catalog.setShown(cfg, Catalog.APPS, it, true);
            List<String> ids = new ArrayList<>();
            for (Item shown : Catalog.visible(cfg, Catalog.APPS, apps.all)) {
                if (!shown.id.equals(it.id)) ids.add(shown.id);
            }
            ids.add(Math.min(at, ids.size()), it.id);
            Catalog.saveOrder(cfg, Catalog.APPS, ids);
        }
        applied = cfg.version();
        render(from);
        render(to);
        View placed = findTile(to.kind, it.id);
        if (placed instanceof Tile) {
            moving = (Tile) placed;
            moving.setMoving(true);
            moving.requestFocus();
        }
    }

    private static float centerX(View v) {
        int[] at = new int[2];
        v.getLocationOnScreen(at);
        return at[0] + v.getWidth() / 2f;
    }

    private Row rowFor(String kind) {
        for (Row r : rows) {
            if (r.kind.equals(kind)) return r;
        }
        return null;
    }

    /** True when the grid has another line below {@code tile}. */
    private static boolean belowInGrid(ViewGroup parent, Tile tile) {
        int cols = ((Grid) parent).columns();
        return parent.indexOfChild(tile) + cols < parent.getChildCount();
    }

    /** True when the grid has another line above {@code tile}. */
    private static boolean aboveInGrid(ViewGroup parent, Tile tile) {
        int cols = ((Grid) parent).columns();
        return parent.indexOfChild(tile) - cols >= 0;
    }

    /**
     * The child of {@code strip} horizontally closest to {@code from}, restricted to its top
     * visual row so a wrapped grid does not match a tile several rows further down.
     */
    private static View nearest(ViewGroup strip, View from) {
        int n = strip.getChildCount();
        if (n == 0) return null;
        int[] at = new int[2];
        from.getLocationOnScreen(at);
        int x = at[0] + from.getWidth() / 2;
        int[] ys = new int[n];
        int topY = Integer.MAX_VALUE;
        for (int i = 0; i < n; i++) {
            strip.getChildAt(i).getLocationOnScreen(at);
            ys[i] = at[1];
            topY = Math.min(topY, at[1]);
        }
        View best = null;
        int bestGap = Integer.MAX_VALUE;
        for (int i = 0; i < n; i++) {
            if (ys[i] != topY) continue;
            View c = strip.getChildAt(i);
            c.getLocationOnScreen(at);
            int gap = Math.abs(at[0] + c.getWidth() / 2 - x);
            if (gap < bestGap) {
                bestGap = gap;
                best = c;
            }
        }
        return best;
    }

    private boolean locked() {
        return "on".equals(cfg.get(Config.LOCK));
    }

    private TextView chip(String label, View.OnClickListener click) {
        TextView v = Ui.text(this, 14, Ui.TEXT, Ui.MEDIUM);
        v.setText(label);
        v.setGravity(Gravity.CENTER);
        v.setPadding(dp(18), dp(9), dp(18), dp(9));
        v.setFocusable(true);
        v.setClickable(true);
        v.setOnClickListener(click);
        v.setOnFocusChangeListener((view, has) -> {
            view.animate().scaleX(has ? 1.06f : 1f).scaleY(has ? 1.06f : 1f).setDuration(110).start();
            if (has) focusBackground(null);
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(WRAP, WRAP);
        lp.leftMargin = dp(10);
        lp.topMargin = dp(6);
        v.setLayoutParams(lp);
        chips.add(v);
        return v;
    }

    private void apply() {
        applied = cfg.version();
        int accent = cfg.accent();
        for (TextView c : chips) {
            // A dark glass circle: it reads on black and on bright artwork alike.
            Ui.focusStyle(c, accent, 0x8C2A2B2F, dp(PLUS / 2f));
            c.setVisibility(locked() ? View.GONE : View.VISIBLE);
        }
        if (cfg.get(Tmdb.KEY, "").trim().isEmpty() || !"on".equals(cfg.get(Config.WATCH))) watch.setVisibility(View.GONE);
        meter.setVisibility("on".equals(cfg.get(Config.MEMORY)) ? View.VISIBLE : View.GONE);
        meter.setAccent(accent);
        hero.setAccent(accent);
        String speed = cfg.get(Config.PICKS_SPEED);
        hero.setInterval("off".equals(speed) ? 0 : Long.parseLong(speed) * 1000);
        plusIcon.setAccent(accent);
        watchIcon.setAccent(accent);
        showPicks();
        placeTop();
        syncRows();
        for (Row r : rows) {
            styleTitle(r);
            render(r);
        }
        updateRail();
        background();
        tick();
    }

    /** wallKey while the wall shows the Ambient background. */
    private static final String AMBIENT = "ambient";
    /** The banner artwork the Ambient background was last made from. */
    private Drawable ambientArt;

    /**
     * Background › Ambient: the banner's artwork, blurred, a little more saturated and dimmed,
     * fills the screen and cross-fades as the banner moves on. The artwork is drawn into a 64 by
     * 36 bitmap, blurred there, and stretched to the screen, which smooths it into soft colour.
     */
    private void ambient(Drawable art) {
        if (art == null || art == ambientArt || !AMBIENT.equals(cfg.get(Config.BACKGROUND))) return;
        ambientArt = art;
        Bitmap small = Bitmap.createBitmap(64, 36, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(small);
        int iw = Math.max(1, art.getIntrinsicWidth()), ih = Math.max(1, art.getIntrinsicHeight());
        float scale = Math.max(64f / iw, 36f / ih);
        int dw = Math.round(iw * scale), dh = Math.round(ih * scale);
        android.graphics.Rect was = art.copyBounds();
        art.setBounds((64 - dw) / 2, (36 - dh) / 2, (64 + dw) / 2, (36 + dh) / 2);
        ColorMatrix vivid = new ColorMatrix();
        vivid.setSaturation(1.35f);
        art.setColorFilter(new ColorMatrixColorFilter(vivid));
        art.draw(c);
        art.setColorFilter(null);
        art.setBounds(was);
        io.execute(() -> {
            Ui.blur(small, 3, 3);
            ui.post(() -> {
                if (isDestroyed() || art != ambientArt) return;
                BitmapDrawable next = new BitmapDrawable(getResources(), small);
                next.setFilterBitmap(true);
                Drawable current = wall.getDrawable();
                if (current instanceof TransitionDrawable) {
                    TransitionDrawable t = (TransitionDrawable) current;
                    current = t.getDrawable(t.getNumberOfLayers() - 1);
                }
                TransitionDrawable fade = new TransitionDrawable(new Drawable[] {
                        current != null ? current : new ColorDrawable(Color.BLACK), next});
                fade.setCrossFadeEnabled(true);
                wall.setImageDrawable(fade);
                fade.startTransition(700);
            });
        });
    }

    /** The suggestions banner, unless Options › Suggestions banner hides it. */
    private void showPicks() {
        List<Picks.Pick> shown = "off".equals(cfg.get(Config.PICKS))
                ? Collections.<Picks.Pick>emptyList()
                : heroApp == null ? Picks.current() : Picks.from(heroApp);
        int max = Integer.parseInt(cfg.get(Config.PICKS_MAX));
        // The list's name, so the banner comes back to where it was in it: the app's own, or all.
        String id = !shown.isEmpty() && shown.get(0).pkg.equals(heroApp) ? heroApp : "all";
        hero.setPicks(shown.size() > max ? shown.subList(0, max) : shown, id);
        placeHead();
    }

    /** Rebuilds the app list, keeping loaded art for every package except {@code changed}. */
    private void loadApps(String changed) {
        int generation = ++appsGeneration;
        io.execute(() -> {
            List<Item> list = Catalog.apps(this);
            ui.post(() -> {
                if (generation != appsGeneration || isDestroyed()) return;
                for (Item fresh : list) {
                    for (Item old : apps.all) {
                        if (old.id.equals(fresh.id) && !old.id.equals(changed) && old.artRequested) {
                            fresh.banner = old.banner;
                            fresh.icon = old.icon;
                            fresh.artRequested = true;
                            fresh.backgroundColor = old.backgroundColor;
                        }
                    }
                }
                for (Row r : rows) {
                    if (!Catalog.isApps(r.kind)) continue;
                    r.all = list;
                    render(r);
                }
            });
        });
    }

    private void loadInputs() {
        inputs.all = Catalog.inputs(this, tv);
        render(inputs);
    }

    /** The last-used times to sort {@code kind} by, or null when it keeps the user's order. */
    private Map<String, Long> recentFor(String kind) {
        return Catalog.APPS.equals(kind) && "recent".equals(cfg.get(Config.ORDER)) ? recent : null;
    }

    /** With App order › Recently used, re-sorts the apps row on the way back home. */
    private void refreshRecent() {
        if (recentFor(Catalog.APPS) == null) return;
        io.execute(() -> {
            Map<String, Long> times = Recent.times(this);
            ui.post(() -> {
                if (isDestroyed() || recentFor(Catalog.APPS) == null) return;
                List<Item> before = Catalog.visible(cfg, Catalog.APPS, apps.all, recent);
                recent = times;
                if (!before.equals(Catalog.visible(cfg, Catalog.APPS, apps.all, recent))) render(apps);
            });
        });
    }

    private void render(Row row) {
        if (moving != null && moving.kind.equals(row.kind)) stopMoving();
        View focused = getCurrentFocus();
        String keep = focused instanceof Tile && ((Tile) focused).kind.equals(row.kind)
                ? ((Tile) focused).item.id : null;
        boolean gridMode = "grid".equals(cfg.get(Config.LAYOUT));
        ViewGroup target = gridMode ? row.grid : row.strip;
        row.strip.removeAllViews();
        row.grid.removeAllViews();

        boolean enabled = Rows.shown(cfg, row.kind);
        List<Item> shown = enabled ? Catalog.visible(cfg, row.kind, row.all, recentFor(row.kind))
                : new ArrayList<>();
        boolean appRow = Catalog.isApps(row.kind);
        // Every app row ends with a card that adds apps to it, unless the child lock is on.
        boolean addCard = appRow && enabled && !locked();
        if (addCard) {
            Item add = new Item(ADD, L.t("+  Add apps"), null);
            add.add = true;
            shown = new ArrayList<>(shown);
            shown.add(add);
        }
        int[] size = cardSize();
        int w = size[0], h = size[1];
        String labels = cfg.get(Config.LABELS);
        int accent = cfg.accent();
        int index = 0, restore = -1;
        for (Item it : shown) {
            Tile t = new Tile(this, it, row.kind, it.add ? it.label : Catalog.label(cfg, it), w, h, labels, accent);
            t.setOnClickListener(v -> open((Tile) v));
            t.setOnFocusChangeListener((v, has) -> {
                if (has) {
                    Tile tile = (Tile) v;
                    lastFocusedKind = tile.kind;
                    lastIds.put(tile.kind, tile.item.id);
                    updateRail();
                    focusBackground(tile.item.add ? null : tile.item);
                    if (Catalog.isApps(tile.kind) && !tile.item.add && !tile.item.id.equals(heroApp)) {
                        // Once the focus rests a moment: scrolling quickly through tiles
                        // otherwise rebuilt the banner for each one on the way.
                        String app = tile.item.id;
                        ui.removeCallbacks(followApp);
                        followApp = () -> {
                            heroApp = app;
                            showPicks();
                        };
                        ui.postDelayed(followApp, 350);
                    }
                }
            });
            t.setOnLongClickListener(v -> {
                if (!locked()) menu((Tile) v);
                return true;
            });
            if (gridMode) {
                target.addView(t, new ViewGroup.LayoutParams(WRAP, WRAP));
            } else {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(WRAP, WRAP);
                lp.rightMargin = dp(15);
                target.addView(t, lp);
            }
            if (it.id.equals(keep)) restore = index;
            index++;
            if (appRow && !it.add && (!it.artRequested
                    || "afterglow".equals(cfg.get(Config.TILE_STYLE)) && it.icon == null)) loadArt(it);
        }
        row.setVisible(!shown.isEmpty());
        // Nothing is left to come back to: forget the tile that used to be here.
        if (shown.isEmpty()) lastIds.remove(row.kind);
        if (restore >= 0) {
            target.getChildAt(restore).requestFocus();
        } else if (keep != null && target.getChildCount() > 0) {
            target.getChildAt(0).requestFocus();
        } else if (getCurrentFocus() == null || !landed) {
            focusFirst();
        }
    }

    private void loadArt(Item it) {
        it.artRequested = true;
        boolean cornerIcon = "afterglow".equals(cfg.get(Config.TILE_STYLE));
        io.execute(() -> {
            Catalog.art(getPackageManager(), it, cornerIcon);
            ui.post(() -> {
                // Every app row, not only Apps: an app in a row the owner made otherwise showed
                // its art only once something redrew its tile, such as the focus passing over.
                for (Row r : rows) {
                    if (!Catalog.isApps(r.kind)) continue;
                    ViewGroup tiles = r.tiles();
                    for (int i = 0; i < tiles.getChildCount(); i++) tiles.getChildAt(i).invalidate();
                }
                if (focusedItem() == it) focusBackground(it);
            });
        });
    }

    private Item focusedItem() {
        View focused = getCurrentFocus();
        return focused instanceof Tile ? ((Tile) focused).item : null;
    }

    private void focusBackground(Item it) {
        String mode = cfg.get(Config.BACKGROUND);
        if (!resumed || !"adaptive".equals(mode) && !"adaptive-tint".equals(mode)) return;
        if ("adaptive-tint".equals(mode) && !tintWallpaper) return;
        if (it != null && it.info != null && it.backgroundColor == 0 && !it.colorRequested
                && (it.banner != null || it.icon != null)) {
            it.colorRequested = true;
            colorIo.execute(() -> {
                int color = FocusColor.from(it.banner != null ? it.banner : it.icon);
                ui.post(() -> {
                    it.backgroundColor = color;
                    if (focusedItem() == it) focusBackground(it);
                });
            });
        }
        int color = it == null || it.backgroundColor == 0 ? FocusColor.FALLBACK : it.backgroundColor;
        if ("adaptive-tint".equals(mode)) color = FocusColor.tint(color);
        if (color == targetColor) return;
        targetColor = color;
        stopColorAnimation();
        if (Settings.Global.getFloat(getContentResolver(), "animator_duration_scale", 1f) == 0f) {
            setAdaptiveColor(color);
            return;
        }
        colorAnimation = ValueAnimator.ofArgb(displayedColor, color);
        colorAnimation.setDuration(250);
        colorAnimation.addUpdateListener(a -> setAdaptiveColor((Integer) a.getAnimatedValue()));
        colorAnimation.start();
    }

    private void setAdaptiveColor(int color) {
        displayedColor = color;
        if ("adaptive-tint".equals(backgroundMode)) tint.setBackgroundColor(color);
        else root.setBackgroundColor(color);
    }

    private void stopColorAnimation() {
        if (colorAnimation != null) {
            colorAnimation.cancel();
            colorAnimation = null;
        }
    }

    private int[] cardSize() {
        switch (cfg.get(Config.TILES)) {
            case "xsmall":
                return new int[] {dp(120), dp(68)};
            case "small":
                return new int[] {dp(144), dp(81)};
            case "large":
                return new int[] {dp(224), dp(126)};
            case "xlarge":
                return new int[] {dp(264), dp(149)};
            default:
                return new int[] {dp(180), dp(101)};
        }
    }

    /**
     * The tile of {@code kind} that was focused last, or null when there is none left.
     */
    private View rememberedTile(String kind) {
        if (kind == null) return null;
        String id = lastIds.get(kind);
        if (id == null) return null;
        View v = findTile(kind, id);
        // The tile is gone: the row was rebuilt without it.
        if (v == null) lastIds.remove(kind);
        return v;
    }

    /** The tile with this id in the row of {@code kind}, or null when there is none. */
    private View findTile(String kind, String id) {
        if (kind == null || id == null) return null;
        Row row = rowFor(kind);
        if (row == null) return null;
        ViewGroup tiles = row.tiles();
        for (int i = 0; i < tiles.getChildCount(); i++) {
            View v = tiles.getChildAt(i);
            if (v instanceof Tile
                    && ((Tile) v).kind.equals(kind)
                    && ((Tile) v).item.id.equals(id)) {
                return v;
            }
        }
        return null;
    }

    /** Back, HOME and arriving land on the first tile of the top row, whichever row that is. */
    private void focusFirst() {
        for (Row r : rows) r.scroll.scrollTo(0, 0);
        Row top = neighbour(null, 1);
        View first = top == null ? null : top.tiles().getChildAt(0);
        landed = first != null;
        if (first == null) first = chips.get(0);
        first.requestFocus();
    }

    private void tick() {
        String mode = cfg.get(Config.CLOCK);
        boolean h24 = "24h".equals(mode) || "auto".equals(mode) && DateFormat.is24HourFormat(this);
        Date now = new Date();
        if (h24) {
            clock.setText(DateFormat.format("HH:mm", now));
        } else {
            SpannableString half = new SpannableString(" " + DateFormat.format("a", now));
            half.setSpan(new RelativeSizeSpan(0.36f), 0, half.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            clock.setText(DateFormat.format("h:mm", now));
            clock.append(half);
        }
        Locale locale = L.locale();
        date.setText(DateFormat.format(DateFormat.getBestDateTimePattern(locale, "EEEEdMMMM"), now));
        if (meter.getVisibility() == View.VISIBLE) {
            meter.update((android.app.ActivityManager) getSystemService(Context.ACTIVITY_SERVICE));
        }
        // hourly and time-of-day rotations change while the screen stays open; a no-op otherwise
        background();
    }

    private void background() {
        String mode = cfg.get(Config.BACKGROUND);
        if ("ambient".equals(mode)) {
            stopColorAnimation();
            targetColor = 0;
            backgroundMode = mode;
            tint.setBackgroundColor(Color.TRANSPARENT);
            root.setBackgroundColor(Color.BLACK);
            int dim = Integer.parseInt(cfg.get(Config.DIM));
            shade.setBackgroundColor(Color.argb(dim * 255 / 100, 0, 0, 0));
            if (!AMBIENT.equals(wallKey)) {
                wallKey = AMBIENT;
                ambientArt = null;
                wall.setImageDrawable(null);
            }
            ambient(hero.art());
            return;
        }
        boolean image = "image".equals(mode) || "adaptive-tint".equals(mode);
        File file = image ? cfg.wallpaper() : null;
        tintWallpaper = "adaptive-tint".equals(mode) && file != null;
        if ("adaptive".equals(mode)) {
            if (!mode.equals(backgroundMode)) {
                stopColorAnimation();
                targetColor = 0;
                root.setBackgroundColor(FocusColor.FALLBACK);
                displayedColor = FocusColor.FALLBACK;
                tint.setBackgroundColor(Color.TRANSPARENT);
            }
            backgroundMode = mode;
            focusBackground(focusedItem());
        } else if ("adaptive-tint".equals(mode)) {
            root.setBackgroundColor(file == null ? cfg.background() : Color.BLACK);
            if (!mode.equals(backgroundMode) || file == null) {
                stopColorAnimation();
                targetColor = 0;
                tint.setBackgroundColor(Color.TRANSPARENT);
                displayedColor = Color.TRANSPARENT;
            }
            backgroundMode = mode;
            if (tintWallpaper) focusBackground(focusedItem());
        } else {
            stopColorAnimation();
            targetColor = 0;
            backgroundMode = mode;
            tint.setBackgroundColor(Color.TRANSPARENT);
            root.setBackgroundColor(cfg.background());
        }
        int dim = Integer.parseInt(cfg.get(Config.DIM));
        shade.setBackgroundColor(file == null ? Color.TRANSPARENT : Color.argb(dim * 255 / 100, 0, 0, 0));
        String key = file == null ? null : file.getPath() + ":" + file.lastModified();
        if (key == null ? wallKey == null : key.equals(wallKey)) return;
        wallKey = key;
        if (file == null) {
            wall.setImageDrawable(null);
            return;
        }
        io.execute(() -> {
            Bitmap b = decode(file, getResources().getDisplayMetrics().widthPixels,
                    getResources().getDisplayMetrics().heightPixels);
            ui.post(() -> {
                if (key.equals(wallKey)) wall.setImageBitmap(b);
            });
        });
    }

    private static Bitmap decode(File f, int w, int h) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getPath(), o);
        o.inSampleSize = 1;
        while (o.outWidth / (o.inSampleSize * 2) >= w && o.outHeight / (o.inSampleSize * 2) >= h) {
            o.inSampleSize *= 2;
        }
        o.inJustDecodeBounds = false;
        return BitmapFactory.decodeFile(f.getPath(), o);
    }

    /**
     * Fire OS answers the generic settings action with a stub that reopens Amazon's home, which
     * Guard then replaces with ours. The TV settings entry point opens the real settings screen.
     */
    static Intent settings(Context c) {
        Intent tvSettings = new Intent(Intent.ACTION_MAIN)
                .addCategory("android.intent.category.LEANBACK_SETTINGS");
        boolean found = tvSettings.resolveActivity(c.getPackageManager()) != null;
        return (found ? tvSettings : new Intent(Settings.ACTION_SETTINGS))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
    }

    private void open(Tile t) {
        if (t.item.add) {
            Rows.pickApps(this, cfg, t.kind, apps.all, this::apply);
            return;
        }
        if (Catalog.isApps(t.kind)) {
            launch(new Intent(t.item.intent), t.item.id);
            return;
        }
        Intent own = Input.intent(this, cfg, t.item, Catalog.label(cfg, t.item));
        // The built-in screen goes on top of this one in the same task, so BACK returns here and
        // the HOME takeover's singleTask relaunch clears it. NEW_TASK | RESET_TASK_IF_NEEDED on an
        // activity of the task that is already in front only brings that task forward and starts
        // nothing (ActivityStarter.complyActivityFlags), so it is started plainly.
        if (own != null) startActivity(own);
        else launch(new Intent(t.item.intent), null);
    }

    private void launch(Intent i, String pkg) {
        if (Guard.isStock(pkg)) Guard.pause();
        try {
            startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED));
            if (pkg != null) Recent.opened(this, pkg);
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, L.t("Could not open that"), Toast.LENGTH_SHORT).show();
        }
    }

    private void menu(Tile t) {
        if (t.item.add) {
            open(t);
            return;
        }
        boolean app = Catalog.isApps(t.kind), mine = Rows.custom(t.kind);
        List<String> actions = new ArrayList<>();
        actions.add("Move");
        if (app) actions.add("Add to row…");
        actions.add("Rename");
        actions.add(mine ? "Remove from row" : "Hide");
        actions.add("Rename row…");
        actions.add("Row options…");
        if (app) actions.add("App info");
        new AlertDialog.Builder(this, Ui.DIALOG)
                .setTitle(Catalog.label(cfg, t.item))
                .setItems(L.all(actions), (d, which) -> {
                    switch (actions.get(which)) {
                        case "Move":
                            if (t.getParent() == null) break;
                            if (app && recentFor(t.kind) != null) {
                                Toast.makeText(this, L.t("App order is Recently used. Pick Your order "
                                        + "in Options to move tiles."), Toast.LENGTH_LONG).show();
                                break;
                            }
                            moving = t;
                            t.setMoving(true);
                            break;
                        case "Add to row…":
                            Rows.addTo(this, cfg, t.item, this::apply);
                            break;
                        case "Rename":
                            rename(t);
                            break;
                        case "Remove from row":
                            Rows.remove(cfg, t.kind, t.item.id);
                            render(rowFor(t.kind));
                            break;
                        case "Rename row…":
                            Rows.askName(this, L.t("Rename row"), Rows.title(cfg, t.kind), name -> {
                                Rows.retitle(cfg, t.kind, name);
                                apply();
                            });
                            break;
                        case "Row options…":
                            Rows.manage(this, cfg, t.kind, this::apply);
                            break;
                        case "Hide":
                            Catalog.setShown(cfg, t.kind, t.item, false);
                            render(rowFor(t.kind));
                            Toast.makeText(this, L.t("Hidden. Bring it back from Options."), Toast.LENGTH_SHORT).show();
                            break;
                        default:
                            launch(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.fromParts("package", t.item.id, null)), null);
                    }
                })
                .show();
    }

    private void rename(Tile t) {
        EditText field = new EditText(this);
        field.setSingleLine();
        field.setText(Catalog.label(cfg, t.item));
        field.setSelectAllOnFocus(true);
        FrameLayout box = new FrameLayout(this);
        box.setPadding(dp(24), dp(8), dp(24), 0);
        box.addView(field);
        String key = "name." + t.item.id;
        AlertDialog d = new AlertDialog.Builder(this, Ui.DIALOG)
                .setTitle(L.t("Rename"))
                .setView(box)
                .setPositiveButton(L.t("Save"), (dialog, w) -> {
                    String name = field.getText().toString().trim();
                    cfg.set(key, name.equals(t.item.label.toString()) ? null : name);
                    apply();
                })
                .setNeutralButton(L.t("Original"), (dialog, w) -> {
                    cfg.set(key, null);
                    apply();
                })
                .setNegativeButton(L.t("Cancel"), null)
                .create();
        d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        d.show();
    }

    private void shift(int by) {
        ViewGroup strip = (ViewGroup) moving.getParent();
        int from = strip.indexOfChild(moving), to = from + by;
        // The Add card stays last.
        int end = strip.getChildCount();
        if (end > 0 && ((Tile) strip.getChildAt(end - 1)).item.add) end--;
        if (to < 0 || to >= end) return;
        ViewGroup.LayoutParams lp = moving.getLayoutParams();
        strip.removeViewAt(from);
        strip.addView(moving, to, lp);
        moving.requestFocus();
    }

    private void stopMoving() {
        Tile t = moving;
        moving = null;
        t.setMoving(false);
        ViewGroup strip = (ViewGroup) t.getParent();
        if (strip == null) return;
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < strip.getChildCount(); i++) {
            Item it = ((Tile) strip.getChildAt(i)).item;
            if (!it.add) ids.add(it.id);
        }
        Catalog.saveOrder(cfg, t.kind, ids);
        applied = cfg.version();
    }

    private int dp(float v) {
        return Ui.dp(this, v);
    }
}
