package tv.dumbtv.home;

import android.app.Activity;
import android.app.AlertDialog;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Rows the owner makes from the remote: each has a name and its own apps in its own order. In
 * home.conf, {@code rows} lists their ids, and each id has {@code row.<id>.name} and
 * {@code row.<id>.apps}. A row's kind (as tiles and Catalog know it) is {@code row.<id>}.
 * {@code rows.order} places every row, Apps and Inputs included.
 */
final class Rows {
    static final String PREFIX = "row.";
    private static final String LIST = "rows", ORDER = "rows.order";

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
        return cfg.get(kind + ".title", L.t(Catalog.APPS.equals(kind) ? "Apps" : "Inputs"));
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

    /** home.conf key: "off" once the Apps row was deleted; Options brings it back. */
    static final String APPS_ROW = "apps.row";

    /** Whether {@code kind} is on the home screen at all (Apps and Inputs can be taken off). */
    static boolean shown(Config cfg, String kind) {
        if (Catalog.APPS.equals(kind)) return !"off".equals(cfg.get(APPS_ROW, "on"));
        if (Catalog.INPUTS.equals(kind)) return "on".equals(cfg.get(Config.INPUTS));
        return true;
    }

    /** No row is the base one: any can go, as long as one is left. */
    static boolean canDelete(Config cfg, String kind) {
        int left = 0;
        for (String k : order(cfg)) {
            if (!k.equals(kind) && shown(cfg, k)) left++;
        }
        return left > 0;
    }

    /** Takes a row off: a row the owner made is gone; Apps and Inputs are hidden. */
    static void delete(Config cfg, String kind) {
        if (Catalog.APPS.equals(kind)) {
            cfg.set(APPS_ROW, "off");
            return;
        }
        if (Catalog.INPUTS.equals(kind)) {
            cfg.set(Config.INPUTS.key, "off");
            return;
        }
        List<String> ids = cfg.list(LIST);
        ids.remove(kind.substring(PREFIX.length()));
        cfg.set(kind + ".name", null);
        cfg.set(kind + ".apps", null);
        cfg.setList(LIST, ids);
    }

    /**
     * Every row's kind top to bottom, Apps and Inputs included, as the owner arranged them in
     * {@code rows.order}. Rows that order does not name yet keep their default place: Apps
     * first, new rows just above Inputs, Inputs last.
     */
    static List<String> order(Config cfg) {
        List<String> valid = new ArrayList<>();
        valid.add(Catalog.APPS);
        valid.addAll(kinds(cfg));
        valid.add(Catalog.INPUTS);
        List<String> out = new ArrayList<>();
        for (String k : cfg.list(ORDER)) {
            if (valid.contains(k) && !out.contains(k)) out.add(k);
        }
        if (!out.contains(Catalog.APPS)) out.add(0, Catalog.APPS);
        for (String k : kinds(cfg)) {
            if (out.contains(k)) continue;
            int inputs = out.indexOf(Catalog.INPUTS);
            out.add(inputs < 0 ? out.size() : inputs, k);
        }
        if (!out.contains(Catalog.INPUTS)) out.add(Catalog.INPUTS);
        return out;
    }

    /** Moves any row {@code by} places up (negative) or down. */
    static void move(Config cfg, String kind, int by) {
        List<String> all = order(cfg);
        int from = all.indexOf(kind), to = from + by;
        if (from < 0 || to < 0 || to >= all.size()) return;
        all.remove(from);
        all.add(to, kind);
        cfg.setList(ORDER, all);
    }

    /** Puts {@code app} in {@code kind} at {@code at}, taking it out of where it was first. */
    static void insert(Config cfg, String kind, String app, int at) {
        List<String> ids = apps(cfg, kind);
        ids.remove(app);
        ids.add(Math.max(0, Math.min(at, ids.size())), app);
        setApps(cfg, kind, ids);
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
                .setTitle(mine ? L.f("Apps in %s", name(cfg, kind)) : L.t("Apps on home screen"))
                .setMultiChoiceItems(names, on, (d, which, checked) -> {
                    Item it = all.get(which);
                    if (!mine) Catalog.setShown(cfg, Catalog.APPS, it, checked);
                    else if (checked) add(cfg, kind, it.id);
                    else remove(cfg, kind, it.id);
                })
                .setPositiveButton(L.t("Done"), null)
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
        names[kinds.size()] = L.t("New row…");
        new AlertDialog.Builder(a, Ui.DIALOG)
                .setTitle(L.f("Add %s to", Catalog.label(cfg, it)))
                .setItems(names, (d, which) -> {
                    if (which < kinds.size()) {
                        add(cfg, kinds.get(which), it.id);
                        done.run();
                    } else {
                        askName(a, L.t("New row"), "", name -> {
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
                .setPositiveButton(L.t("Save"), (dialog, w) -> {
                    String name = field.getText().toString().trim();
                    if (!name.isEmpty()) done.accept(name);
                })
                .setNegativeButton(L.t("Cancel"), null)
                .create();
        d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        d.show();
    }

    /**
     * What can be done to any row: choose its apps (rows the owner made, and Apps, where it means
     * shown or hidden), rename, move up or down, and delete (any row but the last one left).
     * {@code done} runs after any change.
     */
    static void manage(Activity a, Config cfg, String kind, Runnable done) {
        List<String> actions = new ArrayList<>();
        if (Catalog.isApps(kind)) actions.add("Choose apps");
        actions.add("Rename");
        actions.add("Move up");
        actions.add("Move down");
        actions.add("Delete row");
        new AlertDialog.Builder(a, Ui.DIALOG)
                .setTitle(title(cfg, kind))
                .setItems(L.all(actions), (d, which) -> {
                    switch (actions.get(which)) {
                        case "Choose apps":
                            pickApps(a, cfg, kind, Catalog.apps(a), done);
                            break;
                        case "Rename":
                            askName(a, L.t("Rename row"), title(cfg, kind), name -> {
                                retitle(cfg, kind, name);
                                done.run();
                            });
                            break;
                        case "Move up":
                            move(cfg, kind, -1);
                            done.run();
                            break;
                        case "Move down":
                            move(cfg, kind, 1);
                            done.run();
                            break;
                        default:
                            if (!canDelete(cfg, kind)) {
                                Toast.makeText(a, L.t("This is the last row; it stays."), Toast.LENGTH_LONG).show();
                                break;
                            }
                            new AlertDialog.Builder(a, Ui.DIALOG)
                                    .setTitle(L.f("Delete %s?", title(cfg, kind)))
                                    .setMessage(custom(kind)
                                            ? L.t("The row goes; its apps stay installed and in All apps.")
                                            : L.t("The row goes; Options brings it back."))
                                    .setPositiveButton(L.t("Delete"), (x, y) -> {
                                        delete(cfg, kind);
                                        done.run();
                                    })
                                    .setNegativeButton(L.t("Cancel"), null)
                                    .show();
                    }
                })
                .show();
    }
}
