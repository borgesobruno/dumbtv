package tv.dumbtv.home;

import android.app.Activity;
import android.app.AlertDialog;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Rows the owner makes from the remote, shown under Apps: each has a name and its own apps in
 * its own order. In home.conf, {@code rows} lists their ids in display order, and each id has
 * {@code row.<id>.name} and {@code row.<id>.apps}. A row's kind (as tiles and Catalog know it)
 * is {@code row.<id>}.
 */
final class Rows {
    static final String PREFIX = "row.";
    private static final String LIST = "rows";

    private Rows() {}

    static boolean custom(String kind) {
        return kind != null && kind.startsWith(PREFIX);
    }

    /** The kinds of every row, in display order. */
    static List<String> kinds(Config cfg) {
        List<String> out = new ArrayList<>();
        for (String id : cfg.list(LIST)) out.add(PREFIX + id);
        return out;
    }

    static String name(Config cfg, String kind) {
        return cfg.get(kind + ".name", "Row");
    }

    /** The heading of any row: the owner's name for it, or Apps and Inputs by default. */
    static String title(Config cfg, String kind) {
        if (custom(kind)) return name(cfg, kind);
        return cfg.get(kind + ".title", Catalog.APPS.equals(kind) ? "Apps" : "Inputs");
    }

    /** Renames any row, Apps and Inputs included. Options › Reset gives those two theirs back. */
    static void retitle(Config cfg, String kind, String name) {
        if (custom(kind)) rename(cfg, kind, name);
        else cfg.set(kind + ".title", name);
    }

    static List<String> apps(Config cfg, String kind) {
        return cfg.list(kind + ".apps");
    }

    static void setApps(Config cfg, String kind, List<String> ids) {
        cfg.setList(kind + ".apps", ids);
    }

    static String create(Config cfg, String name) {
        String id = Long.toString(System.currentTimeMillis(), 36);
        List<String> ids = cfg.list(LIST);
        ids.add(id);
        cfg.set(PREFIX + id + ".name", name);
        cfg.setList(LIST, ids);
        return PREFIX + id;
    }

    static void rename(Config cfg, String kind, String name) {
        cfg.set(kind + ".name", name);
    }

    static void delete(Config cfg, String kind) {
        List<String> ids = cfg.list(LIST);
        ids.remove(kind.substring(PREFIX.length()));
        cfg.set(kind + ".name", null);
        cfg.set(kind + ".apps", null);
        cfg.setList(LIST, ids);
    }

    /** Moves the row {@code by} places up (negative) or down among the custom rows. */
    static void move(Config cfg, String kind, int by) {
        List<String> ids = cfg.list(LIST);
        String id = kind.substring(PREFIX.length());
        int from = ids.indexOf(id), to = from + by;
        if (from < 0 || to < 0 || to >= ids.size()) return;
        ids.remove(from);
        ids.add(to, id);
        cfg.setList(LIST, ids);
    }

    static void add(Config cfg, String kind, String app) {
        List<String> ids = apps(cfg, kind);
        if (!ids.contains(app)) ids.add(app);
        setApps(cfg, kind, ids);
    }

    static void remove(Config cfg, String kind, String app) {
        List<String> ids = apps(cfg, kind);
        ids.remove(app);
        setApps(cfg, kind, ids);
    }

    /**
     * Ticks apps in or out of {@code kind}: membership for a custom row (new ones go at its
     * end), shown or hidden for the Apps row. {@code done} runs when the list closes.
     */
    static void pickApps(Activity a, Config cfg, String kind, List<Item> all, Runnable done) {
        boolean mine = custom(kind);
        CharSequence[] names = new CharSequence[all.size()];
        boolean[] on = new boolean[all.size()];
        List<String> members = mine ? apps(cfg, kind) : null;
        for (int i = 0; i < all.size(); i++) {
            names[i] = Catalog.label(cfg, all.get(i));
            on[i] = mine ? members.contains(all.get(i).id) : Catalog.shown(cfg, Catalog.APPS, all.get(i));
        }
        new AlertDialog.Builder(a, Ui.DIALOG)
                .setTitle(mine ? "Apps in " + name(cfg, kind) : "Apps on home screen")
                .setMultiChoiceItems(names, on, (d, which, checked) -> {
                    Item it = all.get(which);
                    if (!mine) Catalog.setShown(cfg, Catalog.APPS, it, checked);
                    else if (checked) add(cfg, kind, it.id);
                    else remove(cfg, kind, it.id);
                })
                .setPositiveButton("Done", null)
                .setOnDismissListener(d -> done.run())
                .show();
    }

    /** Puts {@code it} in a row the owner picks, or in a new one they name. */
    static void addTo(Activity a, Config cfg, Item it, Runnable done) {
        List<String> kinds = kinds(cfg);
        CharSequence[] names = new CharSequence[kinds.size() + 1];
        for (int i = 0; i < kinds.size(); i++) {
            boolean in = apps(cfg, kinds.get(i)).contains(it.id);
            names[i] = name(cfg, kinds.get(i)) + (in ? "  ✓" : "");
        }
        names[kinds.size()] = "New row…";
        new AlertDialog.Builder(a, Ui.DIALOG)
                .setTitle("Add " + Catalog.label(cfg, it) + " to")
                .setItems(names, (d, which) -> {
                    if (which < kinds.size()) {
                        add(cfg, kinds.get(which), it.id);
                        done.run();
                    } else {
                        askName(a, "New row", "", name -> {
                            add(cfg, create(cfg, name), it.id);
                            done.run();
                        });
                    }
                })
                .show();
    }

    /** A one-line name from the remote's keyboard; {@code done} gets it trimmed and not empty. */
    static void askName(Activity a, String title, String initial, Consumer<String> done) {
        EditText field = new EditText(a);
        field.setSingleLine();
        field.setText(initial);
        field.setSelectAllOnFocus(true);
        FrameLayout box = new FrameLayout(a);
        int pad = Ui.dp(a, 24);
        box.setPadding(pad, Ui.dp(a, 8), pad, 0);
        box.addView(field);
        AlertDialog d = new AlertDialog.Builder(a, Ui.DIALOG)
                .setTitle(title)
                .setView(box)
                .setPositiveButton("Save", (dialog, w) -> {
                    String name = field.getText().toString().trim();
                    if (!name.isEmpty()) done.accept(name);
                })
                .setNegativeButton("Cancel", null)
                .create();
        d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        d.show();
    }

    /** Rename, move or delete {@code kind}; {@code done} runs after any change. */
    static void manage(Activity a, Config cfg, String kind, Runnable done) {
        String[] actions = {"Choose apps", "Rename", "Move up", "Move down", "Delete row"};
        new AlertDialog.Builder(a, Ui.DIALOG)
                .setTitle(name(cfg, kind))
                .setItems(actions, (d, which) -> {
                    switch (which) {
                        case 0:
                            pickApps(a, cfg, kind, Catalog.apps(a), done);
                            break;
                        case 1:
                            askName(a, "Rename row", name(cfg, kind), name -> {
                                rename(cfg, kind, name);
                                done.run();
                            });
                            break;
                        case 2:
                            move(cfg, kind, -1);
                            done.run();
                            break;
                        case 3:
                            move(cfg, kind, 1);
                            done.run();
                            break;
                        default:
                            new AlertDialog.Builder(a, Ui.DIALOG)
                                    .setTitle("Delete " + name(cfg, kind) + "?")
                                    .setMessage("The row goes; its apps stay installed and in All apps.")
                                    .setPositiveButton("Delete", (x, y) -> {
                                        delete(cfg, kind);
                                        done.run();
                                    })
                                    .setNegativeButton("Cancel", null)
                                    .show();
                    }
                })
                .show();
    }
}
