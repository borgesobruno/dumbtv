package tv.dumbtv.home.watch;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Leaving for the film: Stremio's page for it, or a streaming service's search. */
final class Open {
    static final String STREMIO = "com.stremio.one";

    static final class Service {
        final String name, search; // the app's search link, %s for the title; null when none is known
        final int color;
        final int[] providers; // TMDB's ids for it
        final String[] pkgs; // its app, by device

        Service(String name, int color, int[] providers, String search, String... pkgs) {
            this.name = name;
            this.color = color;
            this.providers = providers;
            this.search = search;
            this.pkgs = pkgs;
        }

        String ids() {
            StringBuilder b = new StringBuilder();
            for (int p : providers) b.append(b.length() == 0 ? "" : "|").append(p);
            return b.toString();
        }

        boolean has(Title t) {
            for (int p : providers) if (t.providers.contains(p)) return true;
            return false;
        }

        Intent launch(Context c) {
            PackageManager pm = c.getPackageManager();
            for (String p : pkgs) {
                Intent i = pm.getLeanbackLaunchIntentForPackage(p);
                if (i == null) i = pm.getLaunchIntentForPackage(p);
                if (i != null) return i.setPackage(p).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            }
            return null;
        }
    }

    static final Service[] SERVICES = {
        new Service("Netflix", 0xFFE50914, new int[] {8, 1796}, null, "com.netflix.ninja", "com.netflix.mediaclient"),
        new Service("Prime Video", 0xFF1A98FF, new int[] {119, 2100}, "https://app.primevideo.com/search?phrase=%s",
                "com.amazon.firebat", "com.amazon.avod", "com.amazon.amazonvideo.livingroom", "com.amazon.avod.thirdpartyclient"),
        new Service("Disney+", 0xFF5B8DFF, new int[] {337}, "https://www.disneyplus.com/search?q=%s", "com.disney.disneyplus"),
        new Service("HBO Max", 0xFF8C9BFF, new int[] {1899}, "https://play.max.com/search?q=%s", "com.wbd.stream", "com.wbd.hbomax", "com.hbo.hbonow"),
        new Service("Apple TV+", 0xFFE8E8E8, new int[] {350}, null, "com.apple.atve.amazon.appletv", "com.apple.atve.androidtv.appletv"),
        new Service("Canal+", 0xFFE8E8E8, new int[] {381, 345}, null, "com.canal.android.canal"),
        new Service("Paramount+", 0xFF4F8DFF, new int[] {531, 2303}, null),
        new Service("Arte", 0xFFFA7A3C, new int[] {234}, null, "tv.arte.plus7"),
        new Service("TF1+", 0xFF5C86FF, new int[] {1754}, "https://www.tf1.fr/recherche?q=%s", "fr.tf1.mytf1"),
        new Service("M6+", 0xFFE8E8E8, new int[] {147}, null, "fr.m6.m6replay"),
        new Service("Auvio", 0xFFFFD23C, new int[] {461}, null),
        new Service("Crunchyroll", 0xFFFF8A3C, new int[] {283}, null, "com.crunchyroll.crunchyroid"),
        new Service("MUBI", 0xFFE8E8E8, new int[] {11}, null, "com.mubi"),
    };

    private Open() {}

    static String installedIds(Context c) {
        List<String> ids = new ArrayList<>();
        for (Service s : SERVICES) if (s.launch(c) != null) ids.add(s.ids());
        return Tmdb.join(ids, "|");
    }

    /** The services that have {@code t} and whose app is here. */
    static List<Service> on(Context c, Title t) {
        List<Service> out = new ArrayList<>();
        for (Service s : SERVICES) if (s.has(t) && s.launch(c) != null) out.add(s);
        return out;
    }

    static boolean stremio(Context c) {
        return c.getPackageManager().getLaunchIntentForPackage(STREMIO) != null
                || c.getPackageManager().getLeanbackLaunchIntentForPackage(STREMIO) != null;
    }

    /** Where OK goes for {@code t}: a service, or null for Stremio. */
    static Service first(Context c, Title t) {
        List<Service> on = on(c, t);
        return on.isEmpty() || Prefs.stremioFirst() && stremio(c) ? null : on.get(0);
    }

    static void go(Context c, Title t) {
        Service s = first(c, t);
        if (s == null) stremio(c, t);
        else service(c, s, t);
    }

    static void stremio(Context c, Title t) {
        Prefs.opened(t);
        boolean known = t.imdb != null && t.imdb.startsWith("tt");
        Uri page = known ? Uri.parse("stremio:///detail/" + (t.series() ? "series" : "movie") + "/" + t.imdb)
                : Uri.parse("stremio:///search").buildUpon().appendQueryParameter("search", t.name).build();
        if (!start(c, new Intent(Intent.ACTION_VIEW, page).setPackage(STREMIO))) {
            Toast.makeText(c, Words.t("Stremio is not installed here"), Toast.LENGTH_LONG).show();
        }
    }

    static void service(Context c, Service s, Title t) {
        Prefs.opened(t);
        Intent launch = s.launch(c);
        if (launch == null) return;
        if (s.search != null) {
            Intent view = new Intent(Intent.ACTION_VIEW, Uri.parse(s.search.replace("%s", Uri.encode(t.name))))
                    .setPackage(launch.getPackage());
            List<ResolveInfo> found = new ArrayList<>(c.getPackageManager().queryIntentActivities(view, 0));
            // The app's own launch activity first: Prime Video's other match is a web page.
            String main = launch.getComponent() == null ? "" : launch.getComponent().getClassName();
            Collections.sort(found, (a, b) -> Boolean.compare(!main.equals(a.activityInfo.name), !main.equals(b.activityInfo.name)));
            for (ResolveInfo r : found) {
                if (!r.activityInfo.exported) continue;
                if (start(c, view.setClassName(r.activityInfo.packageName, r.activityInfo.name))) return;
                break;
            }
        }
        if (start(c, launch)) Toast.makeText(c, Words.f("Look for “%1$s” in %2$s", t.name, s.name), Toast.LENGTH_LONG).show();
    }

    private static boolean start(Context c, Intent i) {
        try {
            c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            return false;
        }
    }
}
