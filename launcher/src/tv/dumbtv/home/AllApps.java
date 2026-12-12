package tv.dumbtv.home;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Every launchable app in one grid, including the ones hidden from the home screen and the phone
 * apps that are not shown there by default, sorted A to Z, by use, or in the owner's own order.
 * OK opens an app, Menu (or holding OK) moves it or adds it to a row, BACK returns home.
 */
public final class AllApps extends Activity {
    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    /** home.conf keys: the sort, "az", "used" or "custom", and the custom order. */
    private static final String SORT = "allapps.sort", ORDER = "allapps.order";
    private static final String[] SORTS = {"az", "used", "custom"};

    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final List<Tile> tiles = new ArrayList<>();
    private Map<String, Integer> uses = Collections.emptyMap();
    private Config cfg;
    private Grid grid;
    private TextView sort;
    /** The tile being moved with the arrows, or null. */
    private Tile moving;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        cfg = Config.get(this);

        ScrollView scroll = new ScrollView(this);
        scroll.setFocusable(false);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setBackgroundColor(0xFF0C0C0E);
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setClipChildren(false);
        column.setClipToPadding(false);
        column.setPadding(0, dp(40), 0, dp(40));
        scroll.addView(column, new FrameLayout.LayoutParams(MATCH, WRAP));

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(56), 0, dp(56), dp(8));
        TextView title = Ui.text(this, 30, Ui.TEXT, Ui.LIGHT);
        title.setText(L.t("All apps"));
        head.addView(title, new LinearLayout.LayoutParams(0, WRAP, 1f));
        sort = chip(sortLabel(), v -> {
            int i = Arrays.asList(SORTS).indexOf(sortMode());
            cfg.set(SORT, SORTS[(i + 1) % SORTS.length]);
            arrange();
        });
        head.addView(sort);
        // Options and the TV's settings live here rather than on the home screen. The child
        // lock hides them, as it did there.
        if (!"on".equals(cfg.get(Config.LOCK))) {
            head.addView(chip(L.t("Options"), v -> startActivity(new Intent(this, Options.class))));
            head.addView(chip("TV", v -> {
                try {
                    startActivity(Home.settings(this));
                } catch (ActivityNotFoundException | SecurityException e) {
                    Toast.makeText(this, L.t("Could not open that"), Toast.LENGTH_SHORT).show();
                }
            }));
        }
        column.addView(head, new LinearLayout.LayoutParams(MATCH, WRAP));

        grid = new Grid(this);
        grid.setPadding(dp(56), dp(12), dp(56), dp(8));
        column.addView(grid, new LinearLayout.LayoutParams(MATCH, WRAP));

        setContentView(scroll);
        io.submit(() -> {
            List<Item> all = Catalog.apps(this);
            Map<String, Integer> counts = Recent.uses(this);
            runOnUiThread(() -> show(all, counts));
        });
    }

    private TextView chip(String label, View.OnClickListener click) {
        TextView v = Ui.text(this, 14, Ui.TEXT, Ui.MEDIUM);
        v.setText(label);
        v.setPadding(dp(18), dp(9), dp(18), dp(9));
        v.setFocusable(true);
        v.setClickable(true);
        v.setOnClickListener(click);
        Ui.focusStyle(v, cfg.accent(), 0x14FFFFFF, dp(18));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(WRAP, WRAP);
        lp.leftMargin = dp(10);
        v.setLayoutParams(lp);
        return v;
    }

    private String sortMode() {
        String v = cfg.get(SORT, "az");
        return Arrays.asList(SORTS).contains(v) ? v : "az";
    }

    private String sortLabel() {
        switch (sortMode()) {
            case "used":
                return L.t("Sort: Most used");
            case "custom":
                return L.t("Sort: My order");
            default:
                return L.t("Sort: A–Z");
        }
    }

    /**
     * Puts the tiles in the chosen order. Most used ranks by open count, My order by where the
     * owner moved them; in both, apps with no count or place keep their A to Z place after the
     * rest, since the sorts are stable.
     */
    private void arrange() {
        sort.setText(sortLabel());
        List<Tile> order = new ArrayList<>(tiles);
        if ("used".equals(sortMode())) {
            Collections.sort(order, (a, b) -> Integer.compare(count(b), count(a)));
        } else if ("custom".equals(sortMode())) {
            List<String> mine = cfg.list(ORDER);
            Collections.sort(order, (a, b) -> Integer.compare(rank(mine, a), rank(mine, b)));
        }
        View focused = getCurrentFocus();
        grid.removeAllViews();
        for (Tile t : order) grid.addView(t, new ViewGroup.LayoutParams(WRAP, WRAP));
        if (focused instanceof Tile) focused.requestFocus();
    }

    private static int rank(List<String> order, Tile t) {
        int i = order.indexOf(t.item.id);
        return i < 0 ? Integer.MAX_VALUE : i;
    }

    /** Move (switching to My order first, from the order on screen), add to a row, or app info. */
    private void menu(Tile t) {
        String[] actions = {"Move", "Add to row…", "App info"};
        new AlertDialog.Builder(this, Ui.DIALOG)
                .setTitle(Catalog.label(cfg, t.item))
                .setItems(L.all(actions), (d, which) -> {
                    switch (which) {
                        case 0:
                            if (!"custom".equals(sortMode())) {
                                saveOrder();
                                cfg.set(SORT, "custom");
                                arrange();
                            }
                            moving = t;
                            t.setMoving(true);
                            t.requestFocus();
                            break;
                        case 1:
                            Rows.addTo(this, cfg, t.item, () -> Toast.makeText(this,
                                    L.t("Added. It shows on the home screen."), Toast.LENGTH_SHORT).show());
                            break;
                        default:
                            try {
                                startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        Uri.fromParts("package", t.item.id, null))
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                            } catch (ActivityNotFoundException | SecurityException e) {
                                Toast.makeText(this, L.t("Could not open that"), Toast.LENGTH_SHORT).show();
                            }
                    }
                })
                .show();
    }

    /** While a tile is moving, the arrows move it a place or a line and any other key drops it. */
    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (moving == null) return super.dispatchKeyEvent(e);
        if (e.getAction() == KeyEvent.ACTION_DOWN) {
            int cols = grid.columns();
            switch (e.getKeyCode()) {
                case KeyEvent.KEYCODE_DPAD_LEFT:
                    shift(-1);
                    break;
                case KeyEvent.KEYCODE_DPAD_RIGHT:
                    shift(1);
                    break;
                case KeyEvent.KEYCODE_DPAD_UP:
                    shift(-cols);
                    break;
                case KeyEvent.KEYCODE_DPAD_DOWN:
                    shift(cols);
                    break;
                default:
                    moving.setMoving(false);
                    moving = null;
                    saveOrder();
            }
        }
        return true;
    }

    @Override
    public boolean onKeyDown(int code, KeyEvent e) {
        if (code == KeyEvent.KEYCODE_MENU && getCurrentFocus() instanceof Tile) {
            menu((Tile) getCurrentFocus());
            return true;
        }
        return super.onKeyDown(code, e);
    }

    private void shift(int by) {
        int from = grid.indexOfChild(moving), to = from + by;
        if (to < 0 || to >= grid.getChildCount()) return;
        grid.removeViewAt(from);
        grid.addView(moving, to, new ViewGroup.LayoutParams(WRAP, WRAP));
        moving.requestFocus();
    }

    /** Saves the grid as it stands as My order. */
    private void saveOrder() {
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < grid.getChildCount(); i++) ids.add(((Tile) grid.getChildAt(i)).item.id);
        cfg.setList(ORDER, ids);
    }

    private int count(Tile t) {
        Integer n = uses.get(t.item.id);
        return n == null ? 0 : n;
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (moving != null) {
            moving.setMoving(false);
            moving = null;
            saveOrder();
        }
    }

    @Override
    protected void onDestroy() {
        io.shutdownNow();
        super.onDestroy();
    }

    private void show(List<Item> all, Map<String, Integer> counts) {
        if (isDestroyed()) return;
        uses = counts;
        int[] size = cardSize();
        int accent = cfg.accent();
        for (Item it : all) {
            Tile t = new Tile(this, it, Catalog.APPS, Catalog.label(cfg, it), size[0], size[1],
                    "always", accent);
            t.setOnClickListener(v -> open(it));
            t.setOnLongClickListener(v -> {
                menu((Tile) v);
                return true;
            });
            tiles.add(t);
        }
        arrange();
        if (grid.getChildCount() > 0) grid.getChildAt(0).requestFocus();
        boolean afterglow = "afterglow".equals(cfg.get(Config.TILE_STYLE));
        // Art is slow to load, so the names come first and each card fills in as it arrives.
        for (Tile t : tiles) {
            io.submit(() -> {
                Catalog.art(getPackageManager(), t.item, afterglow);
                t.item.artRequested = true;
                t.postInvalidate();
            });
        }
    }

    private void open(Item it) {
        if (Guard.isStock(it.id)) Guard.pause();
        try {
            startActivity(new Intent(it.intent).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED));
            Recent.opened(this, it.id);
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, L.t("Could not open that"), Toast.LENGTH_SHORT).show();
        }
    }

    /**
     * As many columns as Options › Tile size fits across the screen, then each tile widened so
     * the grid runs the full width instead of leaving a gap on the right. Cards stay 16:9.
     */
    private int[] cardSize() {
        int base;
        switch (cfg.get(Config.TILES)) {
            case "xsmall":
                base = dp(120);
                break;
            case "small":
                base = dp(144);
                break;
            case "large":
                base = dp(224);
                break;
            case "xlarge":
                base = dp(264);
                break;
            default:
                base = dp(180);
        }
        int gap = dp(15);
        int avail = getResources().getDisplayMetrics().widthPixels - grid.getPaddingLeft() - grid.getPaddingRight();
        int cols = Math.max(1, (avail + gap) / (base + gap));
        int w = (avail - (cols - 1) * gap) / cols;
        return new int[] {w, w * 9 / 16};
    }

    private int dp(float v) {
        return Ui.dp(this, v);
    }
}
