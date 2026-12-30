package tv.dumbtv.home.watch;

import android.content.Context;
import android.util.Log;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * What to suggest. Without filters: a different handful of themed rows each time. With
 * filters: the same few angles (at random, best rated, overlooked…) on what they leave.
 */
final class Ideas {
    static final class Query {
        final String path;
        final int cap; // how deep into the results to draw from
        final boolean ordered; // pages in turn, rather than at random
        int total = -1, next = 1;
        final Set<Integer> used = new HashSet<>();

        Query(String path, int cap, boolean ordered) {
            this.path = path;
            this.cap = cap;
            this.ordered = ordered;
        }

        Query(JSONObject o) {
            this(o.optString("path"), o.optInt("cap"), o.optBoolean("ordered"));
            total = o.optInt("total", -1);
            next = o.optInt("next", 1);
            JSONArray a = o.optJSONArray("used");
            for (int i = 0; a != null && i < a.length(); i++) used.add(a.optInt(i));
        }

        JSONObject save() throws JSONException {
            return new JSONObject().put("path", path).put("cap", cap).put("ordered", ordered)
                    .put("total", total).put("next", next).put("used", new JSONArray(used));
        }

        boolean spent() {
            return total >= 0 && used.size() >= Math.min(cap, total);
        }
    }

    static final class Row {
        String label;
        String also = ""; // a language to let in beside the chosen ones
        final List<Query> queries = new ArrayList<>();
        final List<Title> items = new ArrayList<>();
        boolean started, loading, done, failed;
        int focus;
        float x, to; // scroll, and where it is heading

        JSONObject save() throws JSONException {
            JSONArray q = new JSONArray(), t = new JSONArray();
            for (Query one : queries) q.put(one.save());
            for (Title one : items) t.put(one.save());
            return new JSONObject().put("label", label).put("also", also).put("done", done).put("focus", focus)
                    .put("queries", q).put("items", t);
        }
    }

    /** The rows as {@link Row#save} left them. */
    List<Row> back(JSONArray saved) throws JSONException {
        shown.clear();
        hidden = Prefs.hidden();
        List<Row> rows = new ArrayList<>();
        for (int i = 0; i < saved.length(); i++) {
            JSONObject o = saved.getJSONObject(i);
            Row r = new Row();
            r.label = o.getString("label");
            r.also = o.optString("also");
            for (JSONObject q : Tmdb.each(o, "queries")) r.queries.add(new Query(q));
            for (JSONObject t : Tmdb.each(o, "items")) r.items.add(new Title(t, "movie"));
            for (Title t : r.items) shown.add(t.key());
            r.done = o.optBoolean("done");
            r.started = r.done || !r.items.isEmpty();
            r.focus = Math.max(0, Math.min(o.optInt("focus"), r.items.size() - 1));
            rows.add(r);
        }
        return rows;
    }

    private final Random random = new Random();
    private final Set<String> shown = new HashSet<>();
    private Set<String> hidden = Collections.emptySet();

    /** A theme for a row: its name, then what to ask for films and for series (null: none). */
    private static final String[][] THEMES = {
        {"Under the radar", "vote_average.gte=7.1&vote_count.gte=80&vote_count.lte=900", "vote_average.gte=7.6&vote_count.gte=40&vote_count.lte=350"},
        {"Under 90 minutes, and done", "with_runtime.gte=60&with_runtime.lte=90&vote_average.gte=6.7&vote_count.gte=250", null},
        {"Based on a true story", "with_keywords=9672&vote_average.gte=6.9&vote_count.gte=200", "with_keywords=9672&vote_average.gte=7&vote_count.gte=40"},
        {"Heists and cons", "with_keywords=10051|10453&vote_average.gte=6.3&vote_count.gte=150", "with_keywords=10051|10453&vote_count.gte=40"},
        {"Stuck in time", "with_keywords=4379|10854&vote_average.gte=6.3&vote_count.gte=150", "with_keywords=4379|10854&vote_average.gte=7&vote_count.gte=60"},
        {"Whodunnit?", "with_keywords=12570&vote_average.gte=6.2&vote_count.gte=100", "with_genres=80,9648&vote_average.gte=7.4&vote_count.gte=80"},
        {"Survive, whatever it takes", "with_keywords=10349&vote_average.gte=6.4&vote_count.gte=200", "with_keywords=10349&vote_average.gte=7&vote_count.gte=60"},
        {"Hit the road", "with_keywords=7312&vote_average.gte=6.5&vote_count.gte=120", null},
        {"After the end of the world", "with_keywords=4458|4565&vote_average.gte=6.4&vote_count.gte=200", "with_keywords=4458|4565&vote_average.gte=7.2&vote_count.gte=80"},
        {"Far from Earth", "with_keywords=9882&vote_average.gte=6.2&vote_count.gte=150", "with_keywords=9882&vote_average.gte=7&vote_count.gte=60"},
        {"Dark laughs", "with_keywords=10123&vote_average.gte=6.7&vote_count.gte=150", "with_keywords=10123&vote_average.gte=7.4&vote_count.gte=80"},
        {"Double agents", "with_keywords=470&vote_average.gte=6.4&vote_count.gte=150", "with_keywords=470&vote_average.gte=7&vote_count.gte=50"},
        {"Revenge, served cold", "with_keywords=9748&vote_average.gte=6.9&vote_count.gte=300", "with_keywords=9748&vote_average.gte=7.6&vote_count.gte=80"},
        {"Family business, mafia style", "with_keywords=10391&vote_average.gte=6.5&vote_count.gte=80", "with_keywords=10391&vote_average.gte=7.2&vote_count.gte=40"},
        {"Nothing but the truth", "with_keywords=33519&vote_average.gte=6.7&vote_count.gte=80", "with_keywords=33519&vote_count.gte=40"},
        {"Breaking out", "with_keywords=378|10685&vote_average.gte=6.6&vote_count.gte=200", "with_keywords=378|10685&vote_average.gte=7&vote_count.gte=40"},
        {"Growing up is complicated", "with_keywords=10683&vote_average.gte=7&vote_count.gte=200", "with_keywords=10683&vote_average.gte=7.8&vote_count.gte=80"},
        {"Proper laughs", "with_genres=35&vote_average.gte=6.8&vote_count.gte=700", "with_genres=35&vote_average.gte=7.8&vote_count.gte=250"},
        {"Leave the lights on", "with_genres=27&vote_average.gte=6.6&vote_count.gte=350", null},
        {"With the kids", "with_genres=10751&vote_average.gte=7&vote_count.gte=600", "with_genres=10751&vote_average.gte=7.5&vote_count.gte=100"},
        {"Done in a weekend", null, "with_type=2&vote_average.gte=7.4&vote_count.gte=60"},
        {"Series you can't put down", null, "vote_average.gte=8.2&vote_count.gte=500"},
        {"Learn, without the boredom", "with_genres=99&vote_average.gte=7.3&vote_count.gte=120", "with_genres=99&vote_average.gte=7.5&vote_count.gte=40"},
        {"The landmarks", "vote_average.gte=8.1&vote_count.gte=2500", null},
        {"Falling in love", "with_genres=10749&vote_average.gte=7.1&vote_count.gte=350", null},
        {"Animated, not only for kids", "with_genres=16&without_genres=10751&vote_average.gte=7.1&vote_count.gte=150", "with_genres=16&vote_average.gte=8.2&vote_count.gte=200"},
        {"Vampires and zombies", "with_keywords=3133|12377&vote_average.gte=6.3&vote_count.gte=200", "with_keywords=3133|12377&vote_average.gte=7.2&vote_count.gte=80"},
        {"At the table", "with_keywords=1918&vote_count.gte=80", null},
        {"Past their limits", "with_keywords=6075&vote_average.gte=6.8&vote_count.gte=150", "with_keywords=6075&vote_average.gte=7.5&vote_count.gte=50"},
        {"On a killer's trail", "with_keywords=10714&vote_average.gte=6.7&vote_count.gte=250", "with_keywords=10714&vote_average.gte=7.4&vote_count.gte=80"},
    };
    private static final String[][] CINEMAS = {
        {"KR", "Korean cinema", "ko"}, {"JP", "Japanese cinema", "ja"}, {"IT", "Italian cinema", "it"}, {"ES", "Spanish cinema", "es"},
        {"DK|SE|NO", "Nordic chill", "da|sv|no"}, {"FR", "French cinema", "fr"}, {"BE", "Belgian cinema", "fr|nl"},
        {"GB", "With a British accent", "en"}, {"BR|AR|MX|CL", "From Latin America", "es|pt"}, {"IR|TR", "From Iran and Turkey", "fa|tr"},
        {"HK|CN|TW", "Hong Kong, China, Taiwan", "zh|cn"}, {"DE|AT", "German cinema", "de"}, {"IN", "Indian cinema", "hi"},
    };
    private static final int[] DECADES = {1950, 1960, 1970, 1980, 1990, 2000, 2010};

    /** A fresh set of rows, none of them loaded yet. */
    List<Row> rows(Context c, Filters f) {
        shown.clear();
        hidden = Prefs.hidden();
        List<Row> rows = new ArrayList<>();
        if (f.active()) {
            add(rows, f, "At random, within your filters", "vote_count.gte=30", "vote_count.gte=15", 30, false);
            add(rows, f, "Best rated", "vote_count.gte=200&sort_by=vote_average.desc", "vote_count.gte=60&sort_by=vote_average.desc", 20, true);
            add(rows, f, "Under the radar", "vote_average.gte=6.8&vote_count.gte=30&vote_count.lte=700", "vote_average.gte=7.2&vote_count.gte=15&vote_count.lte=250", 20, false);
            add(rows, f, "Most seen", "sort_by=vote_count.desc", "sort_by=vote_count.desc", 20, true);
            add(rows, f, "Newest", "vote_count.gte=20&sort_by=primary_release_date.desc", "vote_count.gte=10&sort_by=first_air_date.desc", 20, true);
            return rows;
        }
        add(rows, f, "For tonight", "vote_average.gte=6.9&vote_count.gte=600", "vote_average.gte=7.5&vote_count.gte=500", 60, false);
        List<Title> list = Prefs.list("list");
        Row mine = new Row();
        mine.label = Words.t("My list");
        mine.started = mine.done = true;
        for (Title t : list) if (f.wants(t.type) && shown.add(t.key())) mine.items.add(t);
        if (!mine.items.isEmpty()) rows.add(mine);
        String installed = Open.installedIds(c);
        if (!installed.isEmpty()) {
            String on = Filters.offers(installed);
            add(rows, f, "On your apps already", "vote_average.gte=6.6&vote_count.gte=150" + on, "vote_average.gte=7.3&vote_count.gte=80" + on, 40, false);
        }
        List<Title> opened = new ArrayList<>();
        for (Title t : Prefs.list("opened")) if (f.wants(t.type) && Prefs.speaks(t.language)) opened.add(t);
        if (!opened.isEmpty()) rows.add(like(opened.get(random.nextInt(opened.size()))));
        Calendar yearAgo = Calendar.getInstance();
        yearAgo.add(Calendar.MONTH, -14);
        String since = String.format(java.util.Locale.ROOT, "%tF", yearAgo);

        List<Row> pool = new ArrayList<>();
        for (String[] t : THEMES) add(pool, f, t[0], t[1], t[2], 12, false);
        Collections.shuffle(pool, random);
        pool = new ArrayList<>(pool.subList(0, Math.min(8, pool.size())));
        List<String[]> cinemas = new ArrayList<>();
        for (String[] one : CINEMAS) {
            boolean spoken = false;
            for (String l : one[2].split("\\|")) spoken |= Prefs.speaks(l);
            if (spoken) cinemas.add(one);
        }
        if (!cinemas.isEmpty()) {
            String[] cinema = cinemas.get(random.nextInt(cinemas.size()));
            add(pool, f, cinema[1], "with_origin_country=" + cinema[0] + "&vote_average.gte=6.8&vote_count.gte=100",
                    f.kind == 2 ? "with_origin_country=" + cinema[0] + "&vote_average.gte=7.3&vote_count.gte=30" : null, 15, false);
        }
        int d = DECADES[random.nextInt(DECADES.length)];
        add(pool, f, Words.f("Back to the %ss", "" + (d < 2000 ? d - 1900 : d)),
                "primary_release_date.gte=" + d + "-01-01&primary_release_date.lte=" + (d + 9) + "-12-31&vote_average.gte=7&vote_count.gte=250",
                "first_air_date.gte=" + d + "-01-01&first_air_date.lte=" + (d + 9) + "-12-31&vote_average.gte=7.4&vote_count.gte=80", 15, false);
        add(pool, f, "Just out", "vote_average.gte=6.4&vote_count.gte=60&primary_release_date.gte=" + since,
                "vote_average.gte=7&vote_count.gte=25&first_air_date.gte=" + since, 10, false);
        Collections.shuffle(pool, random);
        rows.addAll(pool);
        return rows;
    }

    /** "Ma liste", films then series. */
    List<Row> mine() {
        shown.clear();
        List<Row> rows = new ArrayList<>();
        for (String type : new String[] {"movie", "tv"}) {
            Row r = new Row();
            r.label = Words.t("movie".equals(type) ? "Films to watch" : "Series to watch");
            r.started = r.done = true;
            for (Title t : Prefs.list("list")) if (type.equals(t.type) && shown.add(t.key())) r.items.add(t);
            if (!r.items.isEmpty()) rows.add(r);
        }
        return rows;
    }

    Row like(Title t) {
        Row r = new Row();
        r.label = Words.f("In the spirit of %s", t.name);
        r.also = t.language;
        shown.add(t.key());
        r.queries.add(new Query("/" + t.type + "/" + t.id + "/recommendations?language=" + Words.tag(), 2, true));
        return r;
    }

    private static void add(List<Row> rows, Filters f, String label, String movie, String tv, int cap, boolean ordered) {
        Row r = new Row();
        r.label = Words.t(label);
        if (movie != null) for (String q : f.paths("movie", movie)) r.queries.add(new Query(q, cap, ordered));
        if (tv != null) for (String q : f.paths("tv", tv)) r.queries.add(new Query(q, cap, ordered));
        if (!r.queries.isEmpty()) rows.add(r);
    }

    /** Adds more titles to {@code r}; {@code done} runs once it has changed. */
    void load(Row r, Runnable done) {
        load(r, done, 0);
    }

    private void load(Row r, Runnable done, int tries) {
        if (r.loading || r.done) return;
        r.started = r.loading = true;
        Tmdb.io.execute(() -> {
            List<List<Title>> pages = new ArrayList<>();
            boolean failed = false;
            for (Query q : r.queries) {
                try {
                    pages.add(page(q));
                } catch (IOException | JSONException e) {
                    Log.w("dumbtv", r.label + ": " + e);
                    failed = true;
                }
            }
            boolean broken = failed;
            Tmdb.main.post(() -> {
                r.loading = false;
                int before = r.items.size();
                for (int i = 0; i < 20; i++) {
                    for (List<Title> p : pages) {
                        if (i >= p.size()) continue;
                        Title t = p.get(i);
                        // What TMDB recommends beside a title comes in any language.
                        if (!r.also.isEmpty() && !Prefs.speaks(t.language) && !r.also.equals(t.language)) continue;
                        if (t.poster.isEmpty() || t.name.isEmpty() || hidden.contains(t.key()) || !shown.add(t.key())) continue;
                        r.items.add(t);
                    }
                }
                boolean spent = true;
                for (Query q : r.queries) spent &= q.spent();
                r.failed = broken && r.items.isEmpty();
                r.done = spent || r.failed;
                if (r.items.size() == before && !r.done && tries < 3) load(r, done, tries + 1);
                else {
                    if (r.items.size() == before) r.done = true;
                    done.run();
                }
            });
        });
    }

    private List<Title> page(Query q) throws IOException, JSONException {
        List<Title> out = new ArrayList<>();
        for (int tries = 0; tries < 3 && !q.spent(); tries++) {
            int max = q.total < 0 ? q.cap : Math.min(q.cap, q.total);
            int page = q.next;
            if (!q.ordered) {
                do page = 1 + random.nextInt(max); while (q.used.contains(page));
            }
            JSONObject o = Tmdb.get(q.path + "&page=" + page, 12);
            q.total = Math.min(500, o.optInt("total_pages"));
            if (page > q.total) continue; // drew past the end: draw again, now that it is known
            q.used.add(page);
            q.next = page + 1;
            String type = q.path.startsWith("/tv/") || q.path.startsWith("/discover/tv") ? "tv" : "movie";
            for (JSONObject t : Tmdb.each(o, "results")) out.add(new Title(t, type));
            if (!q.ordered) Collections.shuffle(out, random);
            break;
        }
        return out;
    }

    void hide(Title t) {
        hidden.add(t.key());
    }
}
