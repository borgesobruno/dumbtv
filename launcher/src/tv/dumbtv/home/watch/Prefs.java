package tv.dumbtv.home.watch;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TimeZone;
import org.json.JSONArray;
import org.json.JSONException;

/**
 * What this screen remembers, on this device only. The TMDB key, the language and where OK goes
 * come from the home screen's own settings, with the intent that opens this: home.conf has one
 * reader and writer, the home screen's process.
 */
final class Prefs {
    /** How trailers show: not at all, in the picture's place, or taking the whole screen when left alone. */
    static final int NONE = 0, PLACE = 1, FULL = 2;
    private static SharedPreferences p;
    private static String key = "";
    private static boolean stremio;

    private Prefs() {}

    static void init(Context c, Intent i) {
        p = c.getApplicationContext().getSharedPreferences("watch", Context.MODE_PRIVATE);
        String k = i.getStringExtra(Watch.KEY);
        key = k == null ? "" : k.trim();
        stremio = i.getBooleanExtra(Watch.STREMIO, false);
        Words.use(i.getStringExtra(Watch.LANGUAGE));
    }

    static String key() {
        return key;
    }

    static boolean muted() {
        return p.getBoolean("muted", false);
    }

    static void muted(boolean m) {
        p.edit().putBoolean("muted", m).apply();
    }

    static int trailers() {
        return p.getInt("trailers", FULL);
    }

    static void trailers(int how) {
        p.edit().putInt("trailers", how).apply();
    }

    /** As Options › Open TMDB suggestions in says, until it is changed here. */
    static boolean stremioFirst() {
        return p.getBoolean("stremio", stremio);
    }

    static void stremioFirst(boolean b) {
        p.edit().putBoolean("stremio", b).apply();
    }

    /** The country whose streaming offers count: chosen, else guessed from the clock's time zone. */
    static String region() {
        String r = p.getString("region", "");
        if (!r.isEmpty()) return r;
        switch (TimeZone.getDefault().getID()) {
            case "Europe/Brussels": return "BE";
            case "Europe/Paris": return "FR";
            case "Europe/Zurich": return "CH";
            case "Europe/Luxembourg": return "LU";
            case "Europe/Lisbon": return "PT";
            default: return Locale.getDefault().getCountry().isEmpty() ? "FR" : Locale.getDefault().getCountry();
        }
    }

    static void region(String r) {
        p.edit().putString("region", r).apply();
    }

    /** The languages films and series are to be in, as TMDB codes; none: any. The screen's own and English until chosen. */
    static List<String> languages() {
        String s = p.getString("languages", null);
        if (s == null) s = "en".equals(Words.lang()) ? "en" : Words.lang() + "|en";
        List<String> out = new ArrayList<>();
        for (String l : s.split("\\|")) if (!l.isEmpty()) out.add(l);
        return out;
    }

    static void languages(List<String> codes) {
        p.edit().putString("languages", Tmdb.join(codes, "|")).apply();
    }

    static boolean speaks(String language) {
        List<String> l = languages();
        return l.isEmpty() || l.contains(language);
    }

    /** Titles seen or refused: never suggested again. */
    static Set<String> hidden() {
        return new HashSet<>(p.getStringSet("hidden", new HashSet<>()));
    }

    static void hide(Title t) {
        Set<String> s = hidden();
        s.add(t.key());
        p.edit().putStringSet("hidden", s).apply();
        if (listed(t)) toggleListed(t);
    }

    static List<Title> list(String which) {
        List<Title> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(p.getString(which, "[]"));
            for (int i = 0; i < a.length(); i++) out.add(new Title(a.getJSONObject(i), "movie"));
        } catch (JSONException e) {
            android.util.Log.w("dumbtv", which + ": " + e);
        }
        return out;
    }

    static boolean listed(Title t) {
        for (Title o : list("list")) if (o.key().equals(t.key())) return true;
        return false;
    }

    static void toggleListed(Title t) {
        push("list", t, listed(t), 60);
    }

    /** Titles opened lately: they seed the "In the spirit of" row. */
    static void opened(Title t) {
        push("opened", t, false, 12);
    }

    private static void push(String which, Title t, boolean removeOnly, int max) {
        try {
            JSONArray a = new JSONArray();
            if (!removeOnly) a.put(t.save());
            for (Title o : list(which)) if (!o.key().equals(t.key()) && a.length() < max) a.put(o.save());
            p.edit().putString(which, a.toString()).apply();
        } catch (JSONException e) {
            android.util.Log.w("dumbtv", which + ": " + e);
        }
    }

    // ---- A player that takes the whole screen down with it ----

    private static final long DAY_MS = 24L * 60 * 60 * 1000;

    /**
     * Before the web view is made: false when the last two each ended this process, as one does
     * where the TV's graphics driver is not up to it. Pictures only for a day, then it is tried again.
     */
    @SuppressLint("ApplySharedPref") // written now: the process may be about to end
    static boolean dare() {
        long now = System.currentTimeMillis();
        int falls = p.getInt("player.falls", 0);
        if (falls >= 2 && Math.abs(now - p.getLong("player.tried", 0)) < DAY_MS) return false;
        p.edit().putInt("player.falls", falls >= 2 ? 1 : falls + 1).putLong("player.tried", now).commit();
        return true;
    }

    /** The player was seen to work, or was let go in the ordinary way. */
    static void safe() {
        if (p.getInt("player.falls", 0) != 0) p.edit().putInt("player.falls", 0).commit();
    }
}
