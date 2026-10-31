package tv.dumbtv.home;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Every launchable app in one grid, A to Z, including the ones hidden from the home screen and
 * the phone apps that are not shown there by default. OK opens an app; BACK returns home.
 */
public final class AllApps extends Activity {
    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private Config cfg;
    private Grid grid;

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

        TextView title = Ui.text(this, 30, Ui.TEXT, Ui.LIGHT);
        title.setText("All apps");
        title.setPadding(dp(56), 0, dp(56), dp(8));
        column.addView(title);

        grid = new Grid(this);
        grid.setPadding(dp(56), dp(12), dp(56), dp(8));
        column.addView(grid, new LinearLayout.LayoutParams(MATCH, WRAP));

        setContentView(scroll);
        io.submit(() -> {
            List<Item> all = Catalog.apps(this);
            runOnUiThread(() -> show(all));
        });
    }

    @Override
    protected void onDestroy() {
        io.shutdownNow();
        super.onDestroy();
    }

    private void show(List<Item> all) {
        if (isDestroyed()) return;
        int[] size = cardSize();
        int accent = cfg.accent();
        List<Tile> tiles = new ArrayList<>();
        for (Item it : all) {
            Tile t = new Tile(this, it, Catalog.APPS, Catalog.label(cfg, it), size[0], size[1],
                    "always", accent);
            t.setOnClickListener(v -> open(it));
            grid.addView(t, new ViewGroup.LayoutParams(WRAP, WRAP));
            tiles.add(t);
        }
        if (!tiles.isEmpty()) tiles.get(0).requestFocus();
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

    /** Same sizes as the home screen, following Options › Tile size. */
    private int[] cardSize() {
        switch (cfg.get(Config.TILES)) {
            case "small":
                return new int[] {dp(144), dp(81)};
            case "large":
                return new int[] {dp(224), dp(126)};
            default:
                return new int[] {dp(180), dp(101)};
        }
    }

    private int dp(float v) {
        return Ui.dp(this, v);
    }
}
