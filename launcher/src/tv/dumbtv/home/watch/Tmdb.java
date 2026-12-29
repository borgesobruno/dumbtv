package tv.dumbtv.home.watch;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** The film database: searches and details, each kept on disk for a while. */
final class Tmdb {
    interface Got<T> {
        /** On the main thread; null when TMDB could not be reached. */
        void got(T value);
    }

    private static final String API = "https://api.themoviedb.org/3";
    private static final long HOUR = 60L * 60 * 1000;
    static final ExecutorService io = Executors.newFixedThreadPool(6);
    static final Handler main = new Handler(Looper.getMainLooper());
    private static File dir;

    private Tmdb() {}

    static void init(Context c) {
        dir = new File(c.getCacheDir(), "watch/tmdb");
        if (!dir.isDirectory() && !dir.mkdirs()) Log.w("dumbtv", "no cache directory");
        io.execute(() -> {
            File[] old = dir.listFiles();
            if (old == null) return;
            long limit = System.currentTimeMillis() - 7 * 24 * HOUR;
            for (File f : old) if (f.lastModified() < limit && !f.delete()) Log.w("dumbtv", "kept " + f);
        });
    }

    static JSONObject get(String path, long hours) throws IOException, JSONException {
        File cached = new File(dir, Integer.toHexString(path.hashCode()) + "-" + path.length());
        if (cached.lastModified() > System.currentTimeMillis() - hours * HOUR) {
            try (InputStream in = new FileInputStream(cached)) {
                return new JSONObject(new String(read(in), "UTF-8"));
            } catch (IOException | JSONException e) {
                Log.w("dumbtv", "unreadable cache: " + e);
            }
        }
        String key = Prefs.key();
        boolean token = key.startsWith("eyJ"); // a v4 token; otherwise a v3 key
        URL url = new URL(API + path.replace("|", "%7C") + (token ? "" : (path.contains("?") ? "&" : "?")
                + "api_key=" + URLEncoder.encode(key, "UTF-8")));
        HttpURLConnection http = (HttpURLConnection) url.openConnection();
        try {
            http.setConnectTimeout(8000);
            http.setReadTimeout(10000);
            if (token) http.setRequestProperty("Authorization", "Bearer " + key);
            int code = http.getResponseCode();
            if (code != 200) throw new IOException("HTTP " + code + " for " + path);
            byte[] body;
            try (InputStream in = http.getInputStream()) {
                body = read(in);
            }
            JSONObject o = new JSONObject(new String(body, "UTF-8"));
            File part = new File(cached.getPath() + "." + Thread.currentThread().getId());
            try (FileOutputStream out = new FileOutputStream(part)) {
                out.write(body);
            }
            if (!part.renameTo(cached)) Log.w("dumbtv", "could not cache " + path);
            return o;
        } finally {
            http.disconnect();
        }
    }

    static byte[] read(InputStream in) throws IOException {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        for (int n; (n = in.read(buf)) > 0; ) body.write(buf, 0, n);
        return body.toByteArray();
    }

    /** What some filters leave: how many (-1 for a kind left out), and the best known of them. */
    static final class Left {
        int films = -1, series = -1;
        final List<Title> titles = new ArrayList<>();
    }

    static void left(Filters f, Got<Left> done) {
        String[] paths = {f.path("movie", "vote_count.gte=10"), f.path("tv", "vote_count.gte=10")};
        io.execute(() -> {
            Left out = new Left();
            List<List<JSONObject>> pages = new ArrayList<>();
            try {
                for (int i = 0; i < 2; i++) {
                    if (paths[i] == null) continue;
                    JSONObject o = get(paths[i] + "&page=1", 12);
                    if (i == 0) out.films = o.optInt("total_results");
                    else out.series = o.optInt("total_results");
                    pages.add(each(o, "results"));
                }
            } catch (IOException | JSONException e) {
                Log.w("dumbtv", "count: " + e);
                out = null;
            }
            for (int n = 0; out != null && n < 20; n++) {
                for (List<JSONObject> p : pages) {
                    if (n >= p.size() || Title.text(p.get(n), "poster_path").isEmpty()) continue;
                    out.titles.add(new Title(p.get(n), p.get(n).has("title") ? "movie" : "tv"));
                }
            }
            Left result = out;
            main.post(() -> done.got(result));
        });
    }

    /** Fills in {@code t}: length, genres, stills, trailers, where it streams. */
    static void details(Title t, Got<Title> done) {
        if (t.detailed) {
            done.got(t);
            return;
        }
        io.execute(() -> {
            JSONObject got = null;
            String english = "";
            try {
                String languages = ("en".equals(Words.lang()) ? "" : Words.lang() + ",") + "en,null"
                        + (Words.lang().equals(t.language) || "en".equals(t.language) || t.language.isEmpty() ? "" : "," + t.language);
                String path = "/" + t.type + "/" + t.id;
                got = get(path + "?language=" + Words.tag() + "&append_to_response=videos,images,external_ids,credits,watch/providers"
                        + "&include_video_language=" + languages + "&include_image_language=" + languages, 72);
                if (Title.text(got, "overview").isEmpty() && !"en".equals(Words.lang())) {
                    english = Title.text(get(path + "?language=en-US", 72), "overview");
                }
            } catch (IOException | JSONException e) {
                Log.w("dumbtv", "details: " + e);
            }
            JSONObject o = got;
            String fallback = english;
            main.post(() -> {
                if (o != null && !t.detailed) fill(t, o, fallback);
                done.got(o == null ? null : t);
            });
        });
    }

    private static void fill(Title t, JSONObject o, String english) {
        t.detailed = true;
        String overview = Title.text(o, "overview");
        t.fullOverview = overview.isEmpty() ? english : overview;
        t.runtime = o.optInt("runtime");
        t.seasons = o.optInt("number_of_seasons");
        t.imdb = Title.text(o.optJSONObject("external_ids"), "imdb_id");
        for (JSONObject g : each(o, "genres")) t.genres.add(Title.text(g, "name"));

        JSONObject images = o.optJSONObject("images");
        for (JSONObject b : each(images, "backdrops")) {
            // Those with a language have the title written on them.
            if (b.isNull("iso_639_1") && t.stills.size() < 9) t.stills.add(Title.text(b, "file_path"));
        }
        if (t.stills.isEmpty() && !t.backdrop.isEmpty()) t.stills.add(t.backdrop);
        t.logo = logo(each(images, "logos"), t);
        t.trailers.addAll(trailers(each(o.optJSONObject("videos"), "results")));

        List<String> by = new ArrayList<>(), with = new ArrayList<>();
        for (JSONObject p : each(o, "created_by")) name(by, p, 2);
        JSONObject credits = o.optJSONObject("credits");
        if (by.isEmpty()) {
            for (JSONObject p : each(credits, "crew")) {
                if ("Director".equals(p.optString("job"))) name(by, p, 2);
            }
        }
        for (JSONObject p : each(credits, "cast")) name(with, p, 3);
        String makers = join(by, Words.t(" and ")), cast = join(with, ", ");
        t.people = by.isEmpty() ? with.isEmpty() ? "" : Words.f("With %s", cast)
                : with.isEmpty() ? Words.f("By %s", makers) : Words.f("By %1$s, with %2$s", makers, cast);

        JSONObject offers = o.optJSONObject("watch/providers");
        offers = offers == null ? null : offers.optJSONObject("results");
        offers = offers == null ? null : offers.optJSONObject(Prefs.region());
        for (String kind : new String[] {"flatrate", "free", "ads"}) {
            for (JSONObject p : each(offers, kind)) {
                t.providers.add(p.optInt("provider_id"));
                t.providerNames.add(Title.text(p, "provider_name"));
            }
        }
    }

    /** Adds a person's name, unless TMDB only has it in a script the reader may not know. */
    private static void name(List<String> to, JSONObject person, int max) {
        String n = Title.text(person, "name");
        if (to.size() < max && !n.isEmpty() && n.charAt(0) < 0x250) to.add(n);
    }

    /** Trailers before teasers, the language of the screen first, official first: YouTube refuses some, so a few are kept. */
    private static List<String> trailers(List<JSONObject> videos) {
        List<JSONObject> v = new ArrayList<>();
        for (JSONObject o : videos) {
            String type = o.optString("type");
            if ("YouTube".equals(o.optString("site")) && ("Trailer".equals(type) || "Teaser".equals(type))) v.add(o);
        }
        Collections.sort(v, (a, b) -> Integer.compare(rank(a), rank(b)));
        List<String> keys = new ArrayList<>();
        for (JSONObject o : v) if (keys.size() < 4) keys.add(o.optString("key"));
        return keys;
    }

    private static int rank(JSONObject v) {
        return (Words.lang().equals(v.optString("iso_639_1")) ? 0 : 4) + ("Trailer".equals(v.optString("type")) ? 0 : 2)
                + (v.optBoolean("official") ? 0 : 1);
    }

    /** The title's own lettering, as long as it spells the title it is known by here. */
    private static String logo(List<JSONObject> logos, Title t) {
        String[] order = t.name.equalsIgnoreCase(t.original) ? new String[] {Words.lang(), t.language, "en", "null"} : new String[] {Words.lang()};
        for (String l : order) {
            for (JSONObject o : logos) {
                String path = Title.text(o, "file_path");
                String lang = o.isNull("iso_639_1") ? "null" : o.optString("iso_639_1");
                if (l.equals(lang) && path.endsWith(".png")) return path;
            }
        }
        return "";
    }

    static List<JSONObject> each(JSONObject o, String k) {
        List<JSONObject> out = new ArrayList<>();
        JSONArray a = o == null ? null : o.optJSONArray(k);
        for (int i = 0; a != null && i < a.length(); i++) {
            JSONObject e = a.optJSONObject(i);
            if (e != null) out.add(e);
        }
        return out;
    }

    static String join(List<String> parts, String between) {
        StringBuilder b = new StringBuilder();
        for (String p : parts) b.append(b.length() == 0 ? "" : between).append(p);
        return b.toString();
    }
}
