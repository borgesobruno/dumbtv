package tv.dumbtv.home.watch;

import java.util.ArrayList;
import java.util.List;
import org.json.JSONException;
import org.json.JSONObject;

/** A film or a series, first as a search result, then with its details. */
final class Title {
    final String type; // movie or tv, as TMDB says
    final int id;
    final String name, original, overview, poster, backdrop, language;
    final int year, votes;
    final double vote;

    // From the details:
    boolean detailed;
    String fullOverview, imdb, logo, people = "";
    int runtime, seasons;
    final List<String> genres = new ArrayList<>(), stills = new ArrayList<>(), trailers = new ArrayList<>();
    final List<Integer> providers = new ArrayList<>();
    final List<String> providerNames = new ArrayList<>();

    Title(JSONObject o, String type) {
        this.type = o.has("_type") ? o.optString("_type") : type;
        id = o.optInt("id");
        name = text(o, series() ? "name" : "title");
        original = text(o, series() ? "original_name" : "original_title");
        overview = text(o, "overview");
        poster = text(o, "poster_path");
        backdrop = text(o, "backdrop_path");
        language = text(o, "original_language");
        String date = text(o, series() ? "first_air_date" : "release_date");
        year = date.length() >= 4 ? Integer.parseInt(date.substring(0, 4)) : 0;
        vote = o.optDouble("vote_average", 0);
        votes = o.optInt("vote_count");
        fullOverview = overview;
    }

    boolean series() {
        return "tv".equals(type);
    }

    String key() {
        return type + ":" + id;
    }

    /** What is kept of a title in "Ma liste". */
    JSONObject save() throws JSONException {
        return new JSONObject().put("_type", type).put("id", id).put(series() ? "name" : "title", name)
                .put(series() ? "original_name" : "original_title", original)
                .put("overview", overview).put("poster_path", poster).put("backdrop_path", backdrop)
                .put("original_language", language).put("vote_average", vote).put("vote_count", votes)
                .put(series() ? "first_air_date" : "release_date", year == 0 ? "" : year + "-01-01");
    }

    static String text(JSONObject o, String k) {
        return o == null || o.isNull(k) ? "" : o.optString(k, "");
    }
}
