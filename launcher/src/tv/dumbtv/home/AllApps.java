package tv.dumbtv.home;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Every launchable app in one grid, A to Z, including the ones hidden from the home screen and
 * the phone apps that are not shown there by default. OK opens an app; BACK returns home.
 */
public final class AllApps extends Activity {
    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    /** home.conf key: "az" or "used". */
    private static final String SORT = "allapps.sort";

    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final List<Tile> tiles = new ArrayList<>();
    private Map<String, Integer> uses = Collections.emptyMap();
    private Config cfg;
    private Grid grid;
    private TextView sort;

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
        title.setText("All apps");
        head.addView(title, new LinearLayout.LayoutParams(0, WRAP, 1f));
        sort = chip(sortLabel(), v -> {
            cfg.set(SORT, byUse() ? "az" : "used");
            arrange();
        });
        head.addView(sort);
        // Options and the TV's settings live here rather than on the home screen. The child
        // lock hides them, as it did there.
        if (!"on".equals(cfg.get(Config.LOCK))) {
            head.addView(chip("Options", v -> startActivity(new Intent(this, Options.class))));
            head.addView(chip("TV", v -> {
                try {
                    startActivity(Home.settings(this));
                } catch (ActivityNotFoundException | SecurityException e) {
                    Toast.makeText(this, "Could not open that", Toast.LENGTH_SHORT).show();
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

    private boolean byUse() {
        return "used".equals(cfg.get(SORT, "az"));
    }

    private String sortLabel() {
        return byUse() ? "Sort: Most used" : "Sort: A–Z";
    }

    /**
     * Puts the tiles in the chosen order. Most used ranks by open count, then A to Z, so apps
     * never opened from here keep their alphabetical place below the rest.
     */
    private void arrange() {
        sort.setText(sortLabel());
        List<Tile> order = new ArrayList<>(tiles);
        if (byUse()) {
            Collections.sort(order, (a, b) -> Integer.compare(count(b), count(a)));
        }
        grid.removeAllViews();
        for (Tile t : order) grid.addView(t, new ViewGroup.LayoutParams(WRAP, WRAP));
    }

    private int count(Tile t) {
        Integer n = uses.get(t.item.id);
        return n == null ? 0 : n;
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
        if (Guard.AMAZON.equals(it.id)) Guard.pause();
        try {
            startActivity(new Intent(it.intent).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED));
            Recent.opened(this, it.id);
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, "Could not open that", Toast.LENGTH_SHORT).show();
        }
    }

    /**
     * As many columns as Options › Tile size fits across the screen, then each tile widened so
     * the grid runs the full width instead of leaving a gap on the right. Cards stay 16:9.
     */
    private int[] cardSize() {
        int base;
        switch (cfg.get(Config.TILES)) {
            case "small":
                base = dp(144);
                break;
            case "large":
                base = dp(224);
                break;
            default:
                base = dp(180);
        }
        int gap = dp(18);
        int avail = getResources().getDisplayMetrics().widthPixels - grid.getPaddingLeft() - grid.getPaddingRight();
        int cols = Math.max(1, (avail + gap) / (base + gap));
        int w = (avail - (cols - 1) * gap) / cols;
        return new int[] {w, w * 9 / 16};
    }

    private int dp(float v) {
        return Ui.dp(this, v);
    }
}
