package tv.dumbtv.home;

import android.content.Context;
import android.graphics.Color;
import android.text.TextUtils;
import android.util.Log;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

/**
 * All settings live in one plain {@code key=value} file in the app's external files dir,
 * so {@code adb pull}/{@code adb push} is the whole export/import story and a hand edit is
 * picked up on the next return to the home screen. Where adb cannot reach that folder
 * (Fire OS 8), the same file can be pushed into the app's media folder instead.
 */
final class Config {
    static final String FILE = "home.conf";

    static final class Choice {
        final String key, title;
        final String[] values, names;
        final String fallback;

        Choice(String key, String title, String fallback, String[] values, String[] names) {
            this.key = key;
            this.title = title;
            this.fallback = fallback;
            this.values = values;
            this.names = names;
        }

        String name(String value) {
            int i = Arrays.asList(values).indexOf(value);
            return i < 0 ? value : names[i];
        }
    }

    /** The words on screen; automatic follows the TV's language. Names stay in their own language. */
    static final Choice LANGUAGE = new Choice("language", "Language", "auto",
            new String[] {"auto", "en", "fr", "pt"},
            new String[] {"Automatic", "English", "Français", "Português (Portugal)"});
    /** Soft pastels, then neutral tones, then dark ones down to near black. */
    static final Choice ACCENT = new Choice("accent", "Accent color", "slate",
            new String[] {"sand", "sage", "mist", "white", "stone", "slate", "graphite",
                    "moss", "ocean", "plum", "charcoal", "onyx", "navy", "forest", "wine"},
            new String[] {"Sand", "Sage", "Mist", "White", "Stone", "Slate", "Graphite",
                    "Moss", "Ocean", "Plum", "Charcoal", "Onyx", "Navy", "Forest", "Wine"});
    static final Choice TILES = new Choice("tiles", "Tile size", "medium",
            new String[] {"xsmall", "small", "medium", "large", "xlarge"},
            new String[] {"Extra small", "Small", "Medium", "Large", "Extra large"});
    /** Whether the banner and clock scroll away with the rows, or stay while only the rows move. */
    static final Choice HEADER = new Choice("header", "Banner", "scrolls",
            new String[] {"scrolls", "fixed"},
            new String[] {"Scrolls with the rows", "Stays, rows move under it"});
    static final Choice LAYOUT = new Choice("layout", "Layout", "rows",
            new String[] {"rows", "grid"},
            new String[] {"Rows", "Grid"});
    static final Choice ORDER = new Choice("order", "App order", "custom",
            new String[] {"custom", "recent"},
            new String[] {"Your order", "Recently used"});
    static final Choice LABELS = new Choice("labels", "App names", "focus",
            new String[] {"focus", "always", "never"},
            new String[] {"On focus", "Always", "Never"});
    static final Choice CLOCK = new Choice("clock", "Clock", "auto",
            new String[] {"auto", "24h", "12h"},
            new String[] {"System", "24-hour", "12-hour"});
    /** Free memory under the date, for TVs that are short of it. Shows only; frees nothing. */
    static final Choice MEMORY = new Choice("memory", "Memory meter", "off",
            new String[] {"off", "on"},
            new String[] {"Hidden", "Shown"});
    static final Choice INPUTS = new Choice("inputs", "Inputs row", "on",
            new String[] {"on", "off"},
            new String[] {"Shown", "Hidden"});
    /** The banner of films and series that apps suggest; needs notification access (Picks). */
    static final Choice PICKS = new Choice("picks", "Suggestions banner", "on",
            new String[] {"on", "off"},
            new String[] {"Shown", "Hidden"});
    /** The What to watch button beside the +; it only shows once a TMDB key is set. */
    static final Choice WATCH = new Choice("watch", "What to watch", "on",
            new String[] {"on", "off"},
            new String[] {"Shown", "Hidden"});
    /** How long the banner shows each suggestion before the next, in seconds; off stays put. */
    static final Choice PICKS_SPEED = new Choice("picks.speed", "Banner speed", "5",
            new String[] {"3", "4", "5", "6", "7", "8", "9", "10", "off"},
            new String[] {"3 s", "4 s", "5 s", "6 s", "7 s", "8 s", "9 s", "10 s", "Off"});
    /**
     * How long the TV waits, untouched, before its screen goes off and it sleeps; Fire OS counts
     * a paused video as untouched. Applied by {@link Sleep}, which needs two grants over adb.
     */
    static final Choice SLEEP = new Choice("sleep", "TV sleep", "never",
            new String[] {"never", "15", "30", "60", "120", "240"},
            new String[] {"Never", "After 15 min", "After 30 min", "After 1 h", "After 2 h", "After 4 h"});
    /** How many suggestions the banner takes turns with, for all apps or for the one in focus. */
    static final Choice PICKS_MAX = new Choice("picks.max", "Suggestions in the banner", "8",
            new String[] {"5", "8", "12", "16"},
            new String[] {"5", "8", "12", "16"});
    /** Where OK on a TMDB suggestion goes: the streaming service's app, or Stremio's page for it. */
    static final Choice OPEN_IN = new Choice("picks.open", "Open TMDB suggestions in", "app",
            new String[] {"app", "stremio"},
            new String[] {"The service's app", "Stremio"});
    /** Where the remote's HOME button goes: here, or the TV's own home screen (Amazon's or Android TV's). */
    static final Choice HOME_BUTTON = new Choice("home.button", "Home button opens", "dumbtv",
            new String[] {"dumbtv", "amazon"},
            new String[] {"dumbtv home", "The TV's own home screen"});
    /** Options › Updates: check the GitHub releases once a day and offer to install, or never. */
    static final Choice UPDATES = new Choice("updates", "Updates", "auto",
            new String[] {"auto", "off"},
            new String[] {"Check every day", "Off"});
    static final Choice SWITCH = new Choice("switch", "Open inputs with", "auto",
            new String[] {"auto", "tv", "home"},
            new String[] {"Automatic", "The TV's app", "dumbtv home"});
    static final Choice BACKGROUND = new Choice("background", "Background", "black",
            new String[] {"black", "graphite", "midnight", "image", "adaptive", "adaptive-tint", "ambient"},
            new String[] {"Black", "Graphite", "Midnight", "Image file", "Adaptive solid", "Adaptive wallpaper tint",
                    "Ambient (the banner, blurred)"});
    static final Choice DIM = new Choice("dim", "Image dim", "40",
            new String[] {"0", "20", "40", "60", "80"},
            new String[] {"0%", "20%", "40%", "60%", "80%"});

    static final Choice ROTATE = new Choice("rotate", "Wallpaper rotation", "off",
            new String[] {"off", "visit", "hourly", "daily", "daytime"},
            new String[] {"Off", "Every return home", "Every hour", "Every day", "By time of day"});

    /**
     * For a TV children use: hides Options and Settings and turns off the tile menu, so the home
     * screen only opens apps and inputs. Holding Menu for {@link Home#UNLOCK_MS} opens Options.
     */
    static final Choice LOCK = new Choice("lock", "Child lock", "off",
            new String[] {"off", "on"},
            new String[] {"Off", "On"});

    /** The focus ring's colour: each app card's own main colour, or the accent everywhere. */
    static final Choice RING = new Choice("ring", "Focus ring", "tile",
            new String[] {"tile", "accent"},
            new String[] {"Tile colour", "Accent"});

    /** How round the corners of the app and input cards are, in dp. */
    static final Choice CORNERS = new Choice("corners", "Tile corners", "10",
            new String[] {"0", "4", "6", "8", "10", "12", "14", "16", "20", "24", "32"},
            new String[] {"Square", "4", "6", "8", "10", "12", "14", "16", "20", "24", "32"});

    static final Choice TILE_STYLE = new Choice("tile_style", "App tile style", "original",
            new String[] {"original", "afterglow"}, new String[] {"Original", "Afterglow"});
    static final Choice[] CHOICES = {LANGUAGE, HOME_BUTTON, ACCENT, TILES, HEADER, LAYOUT, ORDER, LABELS, CLOCK, MEMORY, INPUTS, SLEEP, WATCH, PICKS, PICKS_SPEED, PICKS_MAX, OPEN_IN, SWITCH, BACKGROUND, DIM, ROTATE, LOCK, TILE_STYLE, CORNERS, RING, UPDATES};

    /** Folder of wallpapers, next to home.conf, that Background › Image file rotates through. */
    static final String WALLPAPERS = "wallpapers";
    private static final String OFFSET = "wallpaper.offset";

    private static final int[] ACCENTS = {
        0xFFE3D3B6, 0xFFB5C9AE, 0xFFB3C6DD, 0xFFF2F2F3, 0xFFB3ADA6, 0xFF7D8DA3, 0xFF77777D,
        0xFF75866A, 0xFF557891, 0xFF866682, 0xFF3C3D42, 0xFF232427, 0xFF2C3A52, 0xFF2F4436, 0xFF4E2832,
    };
    private static final int[] BACKGROUNDS = {0xFF000000, 0xFF141518, 0xFF0B1220, 0xFF000000, 0xFF141518, 0xFF141518, 0xFF000000};

    private static Config instance;

    final File dir;
    private final File file;
    /** The app's media folder, /sdcard/Android/media/tv.dumbtv.home: adb can write there. */
    private final File shared;
    private final File sharedFile;
    /** What was last applied from the media folder, so the same push is not applied twice. */
    private final File appliedFile;
    private final Map<String, String> values = new LinkedHashMap<>();
    private long signature = Long.MIN_VALUE;
    private int version;
    private long visits;

    static Config get(Context c) {
        if (instance == null) instance = new Config(c.getApplicationContext());
        return instance;
    }

    private Config(Context c) {
        File external = c.getExternalFilesDir(null);
        dir = external != null ? external : c.getFilesDir();
        file = new File(dir, FILE);
        // Fire OS 8 (Android 11) hides /sdcard/Android/data/<pkg> from adb, so nothing can be
        // pushed into the app's own folder. The app's media folder is still writable by adb,
        // so it is used as a second source: wallpapers are read from it, and a settings file
        // pushed there is merged in once.
        File[] media = c.getExternalMediaDirs();
        shared = (media != null && media.length > 0 && media[0] != null) ? media[0] : null;
        sharedFile = shared == null ? null : new File(shared, FILE);
        appliedFile = new File(dir, FILE + ".applied");
        refresh();
    }

    /** Changes every time a setting changes, from the UI or from the file on disk. */
    int version() {
        return version;
    }

    void refresh() {
        long sig = signature();
        if (sig == signature) return;
        signature = sig;
        values.clear();
        if (file.isFile()) read();
        if (mergeShared()) save();
        version++;
        L.use(get(LANGUAGE));
    }

    /** Both files count: a settings file pushed into the media folder has to be noticed too. */
    private long signature() {
        long sig = file.lastModified() * 31 + file.length();
        if (sharedFile != null) sig = sig * 31 + hash(sharedFile);
        return sig;
    }

    /** Content hash, so a push is noticed even when it carries an old timestamp. */
    private static long hash(File f) {
        if (!f.isFile()) return 0;
        try (InputStream in = new FileInputStream(f)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return Arrays.hashCode(out.toByteArray());
        } catch (IOException e) {
            return 0;
        }
    }

    /**
     * Takes the settings from a file pushed into the media folder, the one folder adb can still
     * write on Fire OS 8. The push is applied once: what was applied is remembered, so the same
     * file is not applied again and a later change on the TV is not overwritten by it.
     */
    private boolean mergeShared() {
        if (sharedFile == null || !sharedFile.isFile()) return false;
        Map<String, String> incoming = parse(sharedFile);
        if (incoming.isEmpty()) return false;
        if (incoming.equals(parse(appliedFile))) return false;
        values.putAll(incoming);
        writeSettings(appliedFile, incoming);
        return true;
    }

    private void read() {
        values.putAll(parse(file));
    }

    private static Map<String, String> parse(File f) {
        Map<String, String> out = new LinkedHashMap<>();
        try (BufferedReader r = new BufferedReader(
                new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) {
            for (String line; (line = r.readLine()) != null; ) {
                line = line.trim();
                int eq = line.indexOf('=');
                if (line.startsWith("#") || eq <= 0) continue;
                out.put(line.substring(0, eq).trim(), line.substring(eq + 1).trim());
            }
        } catch (IOException e) {
            Log.w("dumbtv", "could not read " + f, e);
        }
        return out;
    }

    private void save() {
        writeSettings(file, values);
        signature = signature();
    }

    private static void writeSettings(File target, Map<String, String> settings) {
        File tmp = new File(target.getParentFile(), target.getName() + ".tmp");
        try (Writer w = new OutputStreamWriter(new FileOutputStream(tmp), StandardCharsets.UTF_8)) {
            w.write("# dumbtv home. Edit on the TV (Options) or here; unknown keys are kept.\n");
            for (Map.Entry<String, String> e : settings.entrySet()) {
                w.write(e.getKey() + "=" + e.getValue() + "\n");
            }
        } catch (IOException e) {
            Log.w("dumbtv", "could not write " + tmp, e);
            return;
        }
        if (!tmp.renameTo(target)) Log.w("dumbtv", "could not replace " + target);
    }

    String get(String key, String fallback) {
        String v = values.get(key);
        return v == null || v.isEmpty() ? fallback : v;
    }

    String get(Choice c) {
        String v = values.get(c.key);
        return v != null && Arrays.asList(c.values).contains(v) ? v : c.fallback;
    }

    void set(String key, String value) {
        if (value == null || value.isEmpty()) values.remove(key);
        else values.put(key, value);
        version++;
        save();
        if (LANGUAGE.key.equals(key)) L.use(get(LANGUAGE));
    }

    List<String> list(String key) {
        List<String> out = new ArrayList<>();
        for (String s : get(key, "").split(",")) {
            if (!s.trim().isEmpty()) out.add(s.trim());
        }
        return out;
    }

    void setList(String key, List<String> items) {
        // String.join is Android 8+; TextUtils.join keeps Fire OS 6 (Android 7.1) working.
        set(key, TextUtils.join(",", items));
    }

    void removePrefix(String... prefixes) {
        for (Iterator<String> it = values.keySet().iterator(); it.hasNext(); ) {
            String k = it.next();
            for (String p : prefixes) {
                if (k.startsWith(p)) {
                    it.remove();
                    break;
                }
            }
        }
        version++;
        save();
    }

    int accent() {
        String v = values.get(ACCENT.key);
        if (v != null && v.startsWith("#")) {
            try {
                return Color.parseColor(v) | 0xFF000000;
            } catch (IllegalArgumentException ignored) {
                // falls through to the named palette
            }
        }
        return ACCENTS[Arrays.asList(ACCENT.values).indexOf(get(ACCENT))];
    }

    /** Corner radius of a card, in dp, following Tile corners. */
    float corners() {
        return Float.parseFloat(get(CORNERS));
    }

    int background() {
        return BACKGROUNDS[Arrays.asList(BACKGROUND.values).indexOf(get(BACKGROUND))];
    }

    /** Counts returns to the home screen, for the "visit" rotation. */
    void visited() {
        visits++;
    }

    /** Steps the rotation forward by one, so the next wallpaper shows now. */
    void nextWallpaper() {
        set(OFFSET, String.valueOf(offset() + 1));
    }

    private int offset() {
        try {
            return Integer.parseInt(get(OFFSET, "0"));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** 0 morning (6-13 h), 1 afternoon (13-20 h), 2 night. */
    static int period() {
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        return h >= 6 && h < 13 ? 0 : h >= 13 && h < 20 ? 1 : 2;
    }

    private static final String[][] PERIOD_WORDS = {
        {"morning", "day"},
        {"afternoon", "evening"},
        {"night", "midnight"},
    };

    /**
     * Files whose name carries a word for {@code period}; empty when others are tagged but not
     * this one, null when no file is tagged at all (then the period just indexes the pool).
     */
    private static List<File> forPeriod(List<File> pool, int period) {
        List<File> fit = new ArrayList<>();
        boolean tagged = false;
        for (File f : pool) {
            // Whole words only, so "sunday.jpg" or "holiday.jpg" is not a morning picture.
            List<String> words = Arrays.asList(f.getName().toLowerCase(Locale.ROOT).split("[^a-z]+"));
            for (int p = 0; p < PERIOD_WORDS.length; p++) {
                for (String w : PERIOD_WORDS[p]) {
                    if (words.contains(w)) {
                        tagged = true;
                        if (p == period && !fit.contains(f)) fit.add(f);
                    }
                }
            }
        }
        return tagged ? fit : null;
    }

    List<File> wallpapers() {
        List<File> out = new ArrayList<>();
        addPictures(new File(dir, WALLPAPERS), out);
        if (shared != null) addPictures(new File(shared, WALLPAPERS), out);
        Collections.sort(out, new Comparator<File>() {
            @Override
            public int compare(File a, File b) {
                int byName = a.getName().compareToIgnoreCase(b.getName());
                return byName != 0 ? byName : a.getPath().compareTo(b.getPath());
            }
        });
        return out;
    }

    private static void addPictures(File folder, List<File> out) {
        File[] files = folder.listFiles();
        if (files == null) return;
        for (File f : files) {
            String n = f.getName().toLowerCase(Locale.ROOT);
            if (f.isFile() && (n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".png")
                    || n.endsWith(".webp"))) {
                out.add(f);
            }
        }
    }

    File wallpaper() {
        List<File> pool = wallpapers();
        if (!pool.isEmpty()) {
            long now = System.currentTimeMillis();
            long step;
            String mode = get(ROTATE);
            if ("daytime".equals(mode)) {
                int period = period();
                List<File> fit = forPeriod(pool, period);
                if (fit == null) {
                    // Keep Options › Next wallpaper working here too.
                    int n = pool.size();
                    return pool.get(((period + offset()) % n + n) % n);
                }
                if (!fit.isEmpty()) pool = fit;
                mode = "visit";
            }
            switch (mode) {
                case "visit": step = visits; break;
                case "hourly": step = now / 3_600_000L; break;
                case "daily": step = (now + TimeZone.getDefault().getOffset(now)) / 86_400_000L; break;
                default: step = 0;
            }
            int n = pool.size();
            return pool.get((int) (((step + offset()) % n + n) % n));
        }
        for (String name : new String[] {"wallpaper.jpg", "wallpaper.jpeg", "wallpaper.png", "wallpaper.webp"}) {
            File f = new File(dir, name);
            if (f.isFile()) return f;
            if (shared != null) {
                File s = new File(shared, name);
                if (s.isFile()) return s;
            }
        }
        return null;
    }
}
