package tv.dumbtv.home;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.text.SimpleDateFormat;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Optional suggestions for the streaming apps that keep theirs private (Prime Video, Disney+,
 * Max…): what is popular on each in the TV's country, from TMDB. Off unless home.conf has a
 * TMDB key ({@code tmdb.key}, an API key or a read access token). Only services whose app is
 * installed are asked for; the pictures are saved in the app's cache and decoded one at a time
 * by {@link Picks#request}. Refreshed at most every few hours, on the way back home.
 *
 * This is the one part of dumbtv home that uses the internet. It sends the key, the country,
 * the language and the service names to api.themoviedb.org, and fetches pictures from
 * image.tmdb.org; nothing about what is watched.
 */
final class Tmdb {
    static final String KEY = "tmdb.key";
    private static final String API = "https://api.themoviedb.org/3";
    private static final String IMAGES = "https://image.tmdb.org/t/p/w780";
    private static final long FRESH_MS = 6L * 60 * 60 * 1000;
    private static final int PER_SERVICE = 16; // so one service alone can fill the banner at its largest

    /**
     * A service: its app (the first of {@code pkgs} that can be launched; Prime Video is
     * com.amazon.firebat on current Fire OS, com.amazon.avod on older builds,
     * com.amazon.amazonvideo.livingroom on Android TV), the name shown,
     * a readable brand colour, and the names TMDB may give it.
     */
    private static final class Service {
        final String[] pkgs;
        final String shown;
        /** The app's search link, %s for the encoded title; null when it has none we know. */
        final String search;
        final String[] names;
        final int color;

        Service(String[] pkgs, String shown, int color, String search, String... names) {
            this.pkgs = pkgs;
            this.shown = shown;
            this.color = color;
            this.search = search;
            this.names = names;
        }
    }

    // Netflix posts its own suggestions, made for the person watching; TMDB's stand in when it
    // posts none (signed out, or not installed), see Picks#current. Netflix is asked for even
    // when its app is missing: OK then goes to Stremio.
    // Search links, each tried on the TV: Prime Video's goes through its public deep-link
    // activity to its results screen (its own firebat://search-v2 screen is not exported);
    // Disney+ searches; Max and TF1+ are the web search addresses those apps claim.
    static final String NETFLIX = "com.netflix.ninja";

    private static final Service[] SERVICES = {
        new Service(new String[] {NETFLIX}, "Netflix", 0xFFE50914, null, "Netflix"),
        new Service(new String[] {"com.amazon.firebat", "com.amazon.avod", "com.amazon.amazonvideo.livingroom"}, "Prime Video", 0xFF1A98FF,
                "https://app.primevideo.com/search?phrase=%s", "Amazon Prime Video", "Prime Video"),
        new Service(new String[] {"com.disney.disneyplus"}, "Disney+", 0xFF5B8DFF,
                "https://www.disneyplus.com/search?q=%s", "Disney Plus", "Disney+"),
        new Service(new String[] {"com.wbd.hbomax", "com.hbo.hbonow"}, "Max", 0xFF8C9BFF,
                "https://play.max.com/search?q=%s", "Max", "HBO Max"),
        new Service(new String[] {"fr.tf1.mytf1"}, "TF1+", 0xFF5C86FF,
                "https://www.tf1.fr/recherche?q=%s", "TF1+", "TF1"),
        new Service(new String[] {"com.apple.atve.amazon.appletv"}, "Apple TV+", 0xFFE8E8E8, null,
                "Apple TV Plus", "Apple TV+"),
        new Service(new String[] {"com.canal.android.canal"}, "CANAL+", 0xFFE8E8E8, null, "Canal+", "CANAL+"),
    };

    private static final ExecutorService io = Executors.newSingleThreadExecutor();
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static volatile List<Picks.Pick> picks = Collections.emptyList();
    private static long fetched;
    private static String fetchedWith;
    private static boolean running;

    private Tmdb() {}

    static List<Picks.Pick> picks() {
        return picks;
    }

    static final String STREMIO = "com.stremio.one";

    private static boolean fromTmdb(Picks.Pick p) {
        return p.key.startsWith("tmdb:");
    }

    /**
     * Whether OK on {@code p} goes to Stremio: a TMDB suggestion, Stremio installed, and the
     * option on or the service's app missing.
     */
    static boolean viaStremio(Context c, Picks.Pick p) {
        return fromTmdb(p) && hasStremio(c) && ("stremio".equals(Config.get(c).get(Config.OPEN_IN)) || p.launch == null);
    }

    /** Whether holding OK on {@code p} has somewhere else to go than OK does. */
    static boolean holdOpensOther(Context c, Picks.Pick p) {
        return fromTmdb(p) && hasStremio(c) && p.launch != null;
    }

    private static boolean hasStremio(Context c) {
        try {
            c.getPackageManager().getPackageInfo(STREMIO, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    /** OK on a TMDB suggestion: Stremio or the service's app, as Options › Open TMDB suggestions in says. */
    static void open(Context c, Picks.Pick p) {
        if (viaStremio(c, p)) openStremio(c, p);
        else openApp(c, p);
    }

    /** Holding OK: the other of the two. */
    static void openOther(Context c, Picks.Pick p) {
        if (viaStremio(c, p)) openApp(c, p);
        else openStremio(c, p);
    }

    /**
     * Stremio's page for the title, found by its IMDb id (TMDB is asked for it now); Stremio's
     * search for its name when there is no IMDb id or TMDB cannot be reached.
     */
    static void openStremio(Context c, Picks.Pick p) {
        String[] parts = p.key.split(":"); // tmdb:tv:1234
        String key = Config.get(c).get(KEY, "").trim();
        Context app = c.getApplicationContext();
        io.execute(() -> {
            String imdb = null;
            try {
                imdb = get(key, "/" + parts[1] + "/" + parts[2] + "/external_ids").optString("imdb_id", null);
            } catch (IOException | JSONException | RuntimeException e) {
                Log.w("dumbtv", "TMDB external ids: " + e);
            }
            String page = imdb == null || !imdb.startsWith("tt") ? null
                    : "stremio:///detail/" + ("tv".equals(parts[1]) ? "series" : "movie") + "/" + imdb;
            main.post(() -> {
                Uri search = Uri.parse("stremio:///search").buildUpon()
                        .appendQueryParameter("search", p.title.toString()).build();
                Intent view = new Intent(Intent.ACTION_VIEW, page != null ? Uri.parse(page) : search)
                        .setPackage(STREMIO).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                if (!start(app, view)) openApp(app, p);
            });
        });
    }

    /**
     * The streaming service's own app, as close to the title as it lets us get. TMDB has no ids
     * for these services' own pages, so that is their search for the title, by the link each
     * app answers to (checked: it must resolve to that app), or else the app's start screen.
     */
    static void openApp(Context c, Picks.Pick p) {
        if (p.launch == null) {
            Toast.makeText(c, L.f("%s is not installed", p.app), Toast.LENGTH_SHORT).show();
            return;
        }
        String search = searchLink(p.pkg);
        if (search != null) {
            Intent view = new Intent(Intent.ACTION_VIEW,
                    Uri.parse(String.format(Locale.ROOT, search, Uri.encode(p.title.toString()))))
                    .setPackage(p.pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            // Only activities other apps may start: Prime Video also lists a private search screen.
            List<ResolveInfo> found = new ArrayList<>(c.getPackageManager().queryIntentActivities(view, 0));
            // The app's own launch activity first: for Prime Video that is the router that opens
            // the native results; another match is a web view.
            String main = p.launch.getComponent() == null ? "" : p.launch.getComponent().getClassName();
            Collections.sort(found, (a, b) -> Boolean.compare(!main.equals(a.activityInfo.name),
                    !main.equals(b.activityInfo.name)));
            for (ResolveInfo r : found) {
                if (!r.activityInfo.exported) continue;
                view.setClassName(r.activityInfo.packageName, r.activityInfo.name);
                try {
                    c.startActivity(view);
                    return;
                } catch (ActivityNotFoundException | SecurityException e) {
                    break; // the start screen below, without a message in between
                }
            }
        }
        start(c, p.launch);
    }

    private static String searchLink(String pkg) {
        for (Service s : SERVICES) {
            for (String candidate : s.pkgs) {
                if (candidate.equals(pkg)) return s.search;
            }
        }
        return null;
    }

    private static boolean start(Context c, Intent i) {
        try {
            c.startActivity(i);
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(c, L.t("Could not open that"), Toast.LENGTH_SHORT).show();
            return false;
        }
    }

    /**
     * Fetches again when the key changed or the last fetch is old; {@code done} runs on the main
     * thread when new suggestions are in. Without a key, any earlier ones are dropped.
     */
    static void refresh(Context c, Config cfg, Runnable done) {
        String key = cfg.get(KEY, "").trim();
        if (key.isEmpty()) {
            if (!picks.isEmpty()) {
                picks = Collections.emptyList();
                fetchedWith = null;
                done.run();
            }
            return;
        }
        long now = System.currentTimeMillis();
        if (running || key.equals(fetchedWith) && now - fetched < FRESH_MS) return;
        running = true;
        Context app = c.getApplicationContext();
        io.execute(() -> {
            List<Picks.Pick> out = null;
            try {
                out = fetch(app, key);
            } catch (IOException | JSONException | RuntimeException e) {
                Log.w("dumbtv", "TMDB suggestions: " + e);
            }
            List<Picks.Pick> got = out;
            main.post(() -> {
                running = false;
                if (got == null) return; // offline or refused: keep what was there, try next time
                picks = got;
                fetched = System.currentTimeMillis();
                fetchedWith = key;
                done.run();
            });
        });
    }

    private static List<Picks.Pick> fetch(Context c, String key) throws IOException, JSONException {
        Locale locale = Locale.getDefault();
        String region = locale.getCountry().isEmpty() ? "FR" : locale.getCountry();
        String language = locale.getLanguage() + "-" + region;
        PackageManager pm = c.getPackageManager();

        // TMDB's own ids for the services, looked up by name rather than written in here.
        List<JSONObject> offered = new ArrayList<>();
        for (String type : new String[] {"tv", "movie"}) {
            JSONArray r = get(key, "/watch/providers/" + type + "?watch_region=" + region
                    + "&language=" + language).getJSONArray("results");
            for (int i = 0; i < r.length(); i++) offered.add(r.getJSONObject(i));
        }

        // The six-hour window this refresh falls in: it seeds the draw, so each refresh differs.
        long window = System.currentTimeMillis() / FRESH_MS;
        SimpleDateFormat day = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT);
        String since = day.format(new Date(System.currentTimeMillis() - 183L * 24 * 60 * 60 * 1000));
        File dir = new File(c.getCacheDir(), "tmdb");
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("no cache dir");
        Set<String> kept = new HashSet<>(), seen = new HashSet<>();
        List<List<Picks.Pick>> lists = new ArrayList<>();
        for (Service s : SERVICES) {
            String pkg = null;
            Intent launch = null;
            for (String candidate : s.pkgs) {
                launch = launchIntent(pm, candidate);
                if (launch != null) {
                    pkg = candidate;
                    break;
                }
            }
            if (launch == null) {
                if (!NETFLIX.equals(s.pkgs[0])) continue; // not installed
                pkg = NETFLIX;
            }
            int id = providerId(offered, s.names);
            if (id < 0) continue;
            // Two pools: what is popular on the service (two pages each of series and films), and
            // what came out in the last six months. Each refresh draws a different few from both,
            // still leaning towards the most popular, so the banner does not show the same
            // classics every evening.
            String base = "?watch_region=" + region + "&with_watch_providers=" + id
                    + "&with_watch_monetization_types=flatrate&include_adult=false&sort_by=popularity.desc"
                    + "&language=" + language;
            List<JSONObject> popular = new ArrayList<>(), recent = new ArrayList<>();
            for (String type : new String[] {"tv", "movie"}) {
                for (int page = 1; page <= 2; page++) {
                    collect(popular, get(key, "/discover/" + type + base + "&page=" + page), type);
                }
                String from = "tv".equals(type) ? "&first_air_date.gte=" : "&primary_release_date.gte=";
                collect(recent, get(key, "/discover/" + type + base + from + since), type);
            }
            byPopularity(popular);
            byPopularity(recent);
            Random draw = new Random(window * 31 + id);
            List<JSONObject> newer = pick(recent, PER_SERVICE, draw), known = pick(popular, PER_SERVICE * 2, draw);
            // New and popular in turn; the rest of the longer list fills in what turns out unusable.
            List<JSONObject> titles = new ArrayList<>();
            for (int i = 0; i < Math.max(newer.size(), known.size()); i++) {
                if (i < newer.size()) titles.add(newer.get(i));
                if (i < known.size()) titles.add(known.get(i));
            }
            List<Picks.Pick> mine = new ArrayList<>();
            for (JSONObject t : titles) {
                if (mine.size() >= PER_SERVICE) break;
                String backdrop = t.optString("backdrop_path", "");
                String title = t.optString(t.has("name") ? "name" : "title", "");
                if (backdrop.isEmpty() || backdrop.equals("null") || title.isEmpty()) continue;
                // A title on several services shows once, under the first of them.
                if (!seen.add(t.optString("_type") + ":" + t.optInt("id"))) continue;
                File file = new File(dir, backdrop.replace("/", ""));
                if (!file.exists()) download(IMAGES + backdrop, file);
                kept.add(file.getName());
                mine.add(new Picks.Pick("tmdb:" + t.optString("_type") + ":" + t.optInt("id"), pkg,
                        s.shown, title, t.optString("overview", ""), null, Uri.fromFile(file), null,
                        launch, mine.size(), s.color));
            }
            if (!mine.isEmpty()) lists.add(mine);
        }
        // Pictures of titles that dropped out are not kept.
        File[] files = dir.listFiles();
        if (files != null) {
            for (File f : files) {
                if (!kept.contains(f.getName()) && !f.delete()) Log.w("dumbtv", "could not delete " + f);
            }
        }
        return Picks.interleave(lists);
    }

    private static void collect(List<JSONObject> into, JSONObject page, String type) throws JSONException {
        JSONArray r = page.getJSONArray("results");
        for (int i = 0; i < r.length(); i++) into.add(r.getJSONObject(i).put("_type", type));
    }

    private static void byPopularity(List<JSONObject> titles) {
        Collections.sort(titles, (a, b) -> Double.compare(b.optDouble("popularity"), a.optDouble("popularity")));
    }

    /**
     * Up to {@code n} of {@code ranked}, drawn without repeats, each with a chance that falls off
     * with its rank (1 / (rank + 4)): the top titles come up often, the rest in turn.
     */
    private static List<JSONObject> pick(List<JSONObject> ranked, int n, Random draw) {
        List<JSONObject> left = new ArrayList<>(ranked), out = new ArrayList<>();
        List<Integer> ranks = new ArrayList<>();
        for (int i = 0; i < left.size(); i++) ranks.add(i);
        while (out.size() < n && !left.isEmpty()) {
            double total = 0;
            for (int r : ranks) total += 1.0 / (r + 4);
            double at = draw.nextDouble() * total;
            int chosen = left.size() - 1;
            for (int i = 0; i < left.size(); i++) {
                at -= 1.0 / (ranks.get(i) + 4);
                if (at <= 0) {
                    chosen = i;
                    break;
                }
            }
            out.add(left.remove(chosen));
            ranks.remove(chosen);
        }
        return out;
    }

    private static int providerId(List<JSONObject> offered, String[] names) {
        for (String name : names) {
            for (JSONObject p : offered) {
                if (name.equalsIgnoreCase(p.optString("provider_name"))) return p.optInt("provider_id", -1);
            }
        }
        return -1;
    }

    private static Intent launchIntent(PackageManager pm, String pkg) {
        Intent i = pm.getLeanbackLaunchIntentForPackage(pkg);
        if (i == null) i = pm.getLaunchIntentForPackage(pkg);
        return i == null ? null : i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    /** A v3 API key goes in the query; a v4 read access token (a JWT, "eyJ…") as a bearer. */
    private static JSONObject get(String key, String path) throws IOException, JSONException {
        boolean token = key.startsWith("eyJ");
        String url = API + path + (token ? "" : (path.contains("?") ? "&" : "?")
                + "api_key=" + URLEncoder.encode(key, "UTF-8"));
        HttpURLConnection http = (HttpURLConnection) new URL(url).openConnection();
        try {
            http.setConnectTimeout(8000);
            http.setReadTimeout(8000);
            http.setRequestProperty("Accept", "application/json");
            if (token) http.setRequestProperty("Authorization", "Bearer " + key);
            if (http.getResponseCode() != 200) throw new IOException("HTTP " + http.getResponseCode() + " for " + path);
            try (InputStream in = http.getInputStream()) {
                ByteArrayOutputStream body = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                for (int n; (n = in.read(buf)) > 0; ) body.write(buf, 0, n);
                return new JSONObject(body.toString("UTF-8"));
            }
        } finally {
            http.disconnect();
        }
    }

    private static void download(String url, File to) throws IOException {
        HttpURLConnection http = (HttpURLConnection) new URL(url).openConnection();
        File part = new File(to.getPath() + ".part");
        try {
            http.setConnectTimeout(8000);
            http.setReadTimeout(15000);
            if (http.getResponseCode() != 200) throw new IOException("HTTP " + http.getResponseCode() + " for " + url);
            try (InputStream in = http.getInputStream(); OutputStream out = new FileOutputStream(part)) {
                byte[] buf = new byte[16384];
                for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
            }
            if (!part.renameTo(to)) throw new IOException("could not save " + to);
        } finally {
            http.disconnect();
            if (part.exists() && !part.delete()) Log.w("dumbtv", "could not delete " + part);
        }
    }
}
