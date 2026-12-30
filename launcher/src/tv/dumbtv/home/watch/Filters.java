package tv.dumbtv.home.watch;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** What the person asked for. Every filter combines with every other. */
final class Filters {
    /** A choice in a panel: what it says, and what TMDB is asked for films and for series. */
    static final class Choice {
        final String name, movie, tv; // its English name, see Words

        Choice(String name, String movie, String tv) {
            this.name = name;
            this.movie = movie;
            this.tv = tv;
        }

        String value(String type) {
            return "tv".equals(type) ? tv : movie;
        }

        String label() {
            return Words.t(name);
        }
    }

    private static Choice same(String name, String value) {
        return new Choice(name, value, value);
    }

    // TMDB has fewer genres for series; "" means it has none to ask for.
    static final Choice[] GENRES = {
        new Choice("Action", "28", "10759"), new Choice("Adventure", "12", "10759"), same("Animation", "16"),
        same("Comedy", "35"), same("Crime", "80"), same("Documentary", "99"), same("Drama", "18"),
        same("Family", "10751"), new Choice("Fantasy", "14", "10765"), new Choice("War", "10752", "10768"),
        new Choice("History", "36", ""), new Choice("Horror", "27", ""), new Choice("Music", "10402", ""),
        same("Mystery", "9648"), new Choice("Romance", "10749", ""), new Choice("Science fiction", "878", "10765"),
        new Choice("Thriller", "53", ""), same("Western", "37"),
    };
    static final Choice[] THEMES = {
        same("True story", "9672"), same("Heist", "10051"), same("Con", "10453"),
        same("Time travel", "4379|10854"), same("Investigation", "5340|12570"), same("Serial killer", "10714"),
        same("Mafia", "10391"), same("Spies", "470"), same("Trial", "33519"), same("Prison and escape", "378|10685"),
        same("Revenge", "9748"), same("Survival", "10349"), same("End of the world", "4458|4565"), same("Space", "9882"),
        same("Artificial intelligence", "310"), same("Vampires", "3133"), same("Zombies", "12377"),
        same("Haunted house", "3358"), same("Road trip", "7312"), same("Island", "2041"), same("Small town", "1415"),
        same("Dark humour", "10123"), same("Coming of age", "10683"), same("Sport", "6075"), same("Cooking", "1918"),
        same("Christmas", "207317"),
    };
    static final Choice[] COUNTRIES = {
        same("France", "FR"), same("Belgium", "BE"), same("Portugal", "PT"), same("Spain", "ES"), same("Italy", "IT"),
        same("United Kingdom", "GB"), same("Ireland", "IE"), same("Germany", "DE"), same("Denmark", "DK"),
        same("Sweden", "SE"), same("Norway", "NO"), same("Poland", "PL"), same("United States", "US"),
        same("Canada", "CA"), same("Mexico", "MX"), same("Brazil", "BR"), same("Argentina", "AR"),
        same("South Korea", "KR"), same("Japan", "JP"), same("China", "CN"), same("Hong Kong", "HK"),
        same("India", "IN"), same("Iran", "IR"), same("Turkey", "TR"), same("Australia", "AU"),
    };
    /** Chosen once and kept, unlike the rest: see {@link Prefs#languages}. */
    static final Choice[] LANGUAGES = {
        same("French", "fr"), same("English", "en"), same("Spanish", "es"), same("Italian", "it"), same("Portuguese", "pt"),
        same("German", "de"), same("Dutch", "nl"), same("Danish", "da"), same("Swedish", "sv"), same("Norwegian", "no"),
        same("Polish", "pl"), same("Russian", "ru"), same("Turkish", "tr"), same("Arabic", "ar"), same("Persian", "fa"),
        same("Korean", "ko"), same("Japanese", "ja"), same("Chinese", "zh|cn"), same("Hindi", "hi"),
    };
    static final Choice[] LENGTHS = {
        same("Under 1 h 30", "with_runtime.gte=50&with_runtime.lte=90"),
        same("1 h 30 to 2 h", "with_runtime.gte=90&with_runtime.lte=120"),
        same("Over 2 h", "with_runtime.gte=120"),
    };
    static final Choice[] EPISODES = {
        same("Short episodes", "with_runtime.gte=5&with_runtime.lte=35"),
        same("Long episodes", "with_runtime.gte=40"),
        same("Miniseries", "with_type=2"),
    };
    static final String[] RATINGS = {"6", "6.5", "7", "7.5", "8"};
    static final int FIRST_YEAR = 1920, LAST_YEAR = Calendar.getInstance().get(Calendar.YEAR);
    private static final String[] TYPES = {"", "movie", "tv"};
    private static final Pattern VOTES = Pattern.compile("(vote_count\\.[gl]te=)(\\d+)");

    int kind; // 0 both, 1 films, 2 series
    final Set<Choice> genres = new LinkedHashSet<>(), themes = new LinkedHashSet<>(), countries = new LinkedHashSet<>();
    final Set<Open.Service> services = new LinkedHashSet<>();
    boolean anyGenre; // one of the genres is enough, rather than all of them together
    int from = FIRST_YEAR, to = LAST_YEAR;
    Choice length, episodes;
    String rating;

    boolean years() {
        return from > FIRST_YEAR || to < LAST_YEAR;
    }

    boolean active() {
        return !genres.isEmpty() || !themes.isEmpty() || !countries.isEmpty() || !services.isEmpty() || years()
                || length != null || episodes != null || rating != null;
    }

    void clear() {
        genres.clear();
        themes.clear();
        countries.clear();
        services.clear();
        anyGenre = false;
        from = FIRST_YEAR;
        to = LAST_YEAR;
        length = episodes = null;
        rating = null;
    }

    boolean wants(String type) {
        return kind == 0 || TYPES[kind].equals(type);
    }

    /** The search for one kind, with {@code more} on top; null when these filters leave that kind out. */
    String path(String type, String more) {
        return path(type, more, Prefs.languages());
    }

    /**
     * The same as one search or two: English apart from the other languages. In one search it
     * would leave them next to no room, and their titles get far fewer votes on TMDB.
     */
    List<String> paths(String type, String more) {
        List<String> others = countries.isEmpty() ? Prefs.languages() : new ArrayList<>();
        boolean english = others.remove("en");
        List<String> out = new ArrayList<>();
        if (english) out.add(path(type, more, Collections.singletonList("en")));
        if (!others.isEmpty()) out.add(path(type, fewer(more), others));
        if (out.isEmpty()) out.add(path(type, more)); // any language, or a country's
        out.removeAll(Collections.singleton(null)); // this kind is left out
        return out;
    }

    /** The numbers of votes asked for, brought down to what titles in other languages than English get. */
    private static String fewer(String more) {
        Matcher m = VOTES.matcher(more);
        StringBuffer out = new StringBuffer();
        while (m.find()) {
            int n = Integer.parseInt(m.group(2));
            m.appendReplacement(out, m.group(1) + Math.max(n / 4, Math.min(n, 25)));
        }
        return m.appendTail(out).toString();
    }

    private String path(String type, String more, List<String> languages) {
        if (!wants(type)) return null;
        boolean tv = "tv".equals(type);
        if (kind == 0 && (tv ? length != null && episodes == null : episodes != null && length == null)) return null;
        StringBuilder q = new StringBuilder(discover(type));
        if (!genres.isEmpty()) {
            Set<String> ids = new LinkedHashSet<>();
            for (Choice g : genres) {
                if (!g.value(type).isEmpty()) ids.add(g.value(type));
                else if (!anyGenre) return null;
            }
            if (ids.isEmpty()) return null;
            q.append("&with_genres=").append(Tmdb.join(new ArrayList<>(ids), anyGenre ? "|" : ","));
        }
        if (!themes.isEmpty()) q.append("&with_keywords=").append(values(themes));
        // A country was picked for this search: that says more than the usual languages.
        if (!countries.isEmpty()) q.append("&with_origin_country=").append(values(countries));
        else if (!languages.isEmpty()) q.append("&with_original_language=").append(Tmdb.join(languages, "|"));
        if (!services.isEmpty()) {
            List<String> ids = new ArrayList<>();
            for (Open.Service s : services) ids.add(s.ids());
            q.append(offers(Tmdb.join(ids, "|")));
        }
        String date = tv ? "first_air_date" : "primary_release_date";
        if (from > FIRST_YEAR) q.append('&').append(date).append(".gte=").append(from).append("-01-01");
        if (to < LAST_YEAR) q.append('&').append(date).append(".lte=").append(to).append("-12-31");
        if (!tv && length != null) q.append('&').append(length.movie);
        if (tv && episodes != null) q.append('&').append(episodes.tv);
        if (rating != null) q.append("&vote_average.gte=").append(rating);
        return q.append('&').append(more).toString();
    }

    static String discover(String type) {
        return "/discover/" + type + "?language=" + Words.tag() + "&include_adult=false"
                // Talk shows, news, soaps, reality and toddlers' programmes are not an evening's choice.
                + ("tv".equals(type) ? "&without_genres=10763,10767,10764,10766,10762" : "");
    }

    static String offers(String ids) {
        return "&watch_region=" + Prefs.region() + "&with_watch_monetization_types=flatrate|free|ads&with_watch_providers=" + ids;
    }

    private static String values(Set<Choice> choices) {
        List<String> v = new ArrayList<>();
        for (Choice c : choices) v.add(c.movie);
        return Tmdb.join(v, "|");
    }

    /** What a chip says for a set of choices: the first, and how many more. */
    static String label(String empty, List<String> chosen) {
        if (chosen.isEmpty()) return empty;
        return chosen.size() <= 2 ? Tmdb.join(chosen, ", ") : chosen.get(0) + " +" + (chosen.size() - 1);
    }

    static List<String> labels(Set<Choice> choices) {
        List<String> v = new ArrayList<>();
        for (Choice c : choices) v.add(c.label());
        return v;
    }

    /** Everything asked for, in one line. */
    String summary() {
        List<String> v = new ArrayList<>();
        if (!genres.isEmpty()) v.add(Tmdb.join(labels(genres), anyGenre ? Words.t(" or ") : " + "));
        if (!themes.isEmpty()) v.add(label("", labels(themes)));
        if (years()) v.add(yearsLabel());
        if (length != null && kind != 2) v.add(length.label());
        if (episodes != null && kind != 1) v.add(episodes.label());
        if (rating != null) v.add(ratingLabel(rating));
        if (!countries.isEmpty()) v.add(label("", labels(countries)));
        if (!services.isEmpty()) v.add(label("", names()));
        return Tmdb.join(v, ", ");
    }

    List<String> names() {
        List<String> v = new ArrayList<>();
        for (Open.Service s : services) v.add(s.name);
        return v;
    }

    static String ratingLabel(String r) {
        return Words.f("%s and up", "en".equals(Words.lang()) ? r : r.replace('.', ','));
    }

    String yearsLabel() {
        if (!years()) return Words.t("Years");
        if (from == to) return "" + from;
        return from == FIRST_YEAR ? Words.f("Before %s", "" + (to + 1)) : to == LAST_YEAR ? Words.f("Since %s", "" + from) : from + "–" + to;
    }

    // ---- Kept across being closed ----

    JSONObject save() throws JSONException {
        JSONObject o = new JSONObject().put("kind", kind).put("any", anyGenre).put("from", from).put("to", to)
                .put("genres", names(genres)).put("themes", names(themes)).put("countries", names(countries))
                .put("services", new JSONArray(names()));
        if (length != null) o.put("length", length.name);
        if (episodes != null) o.put("episodes", episodes.name);
        if (rating != null) o.put("rating", rating);
        return o;
    }

    void back(JSONObject o) {
        clear();
        kind = o.optInt("kind");
        anyGenre = o.optBoolean("any");
        from = o.optInt("from", FIRST_YEAR);
        to = o.optInt("to", LAST_YEAR);
        named(GENRES, o.optJSONArray("genres"), genres);
        named(THEMES, o.optJSONArray("themes"), themes);
        named(COUNTRIES, o.optJSONArray("countries"), countries);
        String on = " " + o.optJSONArray("services") + " ";
        for (Open.Service s : Open.SERVICES) if (on.contains("\"" + s.name + "\"")) services.add(s);
        for (Choice c : LENGTHS) if (c.name.equals(o.optString("length"))) length = c;
        for (Choice c : EPISODES) if (c.name.equals(o.optString("episodes"))) episodes = c;
        rating = o.has("rating") ? o.optString("rating") : null;
    }

    private static JSONArray names(Set<Choice> choices) {
        JSONArray a = new JSONArray();
        for (Choice c : choices) a.put(c.name);
        return a;
    }

    private static void named(Choice[] all, JSONArray names, Set<Choice> into) {
        for (int i = 0; names != null && i < names.length(); i++) {
            for (Choice c : all) if (c.name.equals(names.optString(i))) into.add(c);
        }
    }
}
