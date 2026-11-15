package tv.dumbtv.home;

import android.app.Notification;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.text.TextUtils;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The films and series that apps suggest, for the banner at the top of the home screen.
 *
 * On Fire OS, Netflix and other apps post their suggestions as notifications in the
 * "recommendation" category, each with a 16:9 picture, a title, a summary and the intent that
 * plays it. This listener keeps those and ignores every other notification. The picture is in
 * the notification itself, so nothing is downloaded. Fire OS only binds it once access is
 * granted: {@code adb shell cmd notification allow_listener tv.dumbtv.home/tv.dumbtv.home.Picks}.
 */
public final class Picks extends NotificationListenerService {
    /** From each app: enough for a carousel; Netflix alone posts about fifteen. */
    private static final int MAX = 12;

    static final class Pick {
        /** The package that posted it, so the banner can follow the app in focus. */
        final String key, pkg;
        final CharSequence app, title, text;
        /** The notification's picture: the app's own card, title and badges drawn in. Null for TMDB. */
        final Drawable image;
        /** The bare artwork, without text; decoded when shown, see {@link #request}. */
        volatile Drawable backdrop;
        final Uri backdropUri;
        /** What OK does: the app's own intent for a notification, or opening the app for TMDB. */
        final PendingIntent open;
        final Intent launch;
        final int rank, color;
        boolean loading;

        Pick(String key, String pkg, CharSequence app, CharSequence title, CharSequence text,
                Drawable image, Uri backdropUri, PendingIntent open, Intent launch, int rank, int color) {
            this.key = key;
            this.pkg = pkg;
            this.app = app;
            this.title = title;
            this.text = text;
            this.image = image;
            this.backdropUri = backdropUri;
            this.open = open;
            this.launch = launch;
            this.rank = rank;
            this.color = color;
        }
    }

    /** How many backdrops stay decoded at once (about 1.5 MB each): the one shown and its neighbours. */
    private static final int DECODED = 4;
    private static final List<Pick> decoded = new ArrayList<>();
    private static final ExecutorService io = Executors.newSingleThreadExecutor();
    private static final Handler main = new Handler(Looper.getMainLooper());

    // Only touched on the main thread: listener callbacks and Home both run there.
    private static List<Pick> posted = Collections.emptyList();
    private static Runnable watcher;

    /**
     * Every suggestion, the ones apps posted and TMDB's, taking turns app by app: each TMDB
     * service counts as an app of its own, so Netflix's posted row does not outweigh them.
     * TMDB's Netflix titles only stand in while Netflix itself posts none.
     */
    static List<Pick> current() {
        Map<String, List<Pick>> byApp = new LinkedHashMap<>();
        List<Pick> all = new ArrayList<>(posted);
        boolean netflixPosted = false;
        for (Pick p : posted) netflixPosted |= Tmdb.NETFLIX.equals(p.pkg);
        for (Pick p : Tmdb.picks()) {
            if (!netflixPosted || !Tmdb.NETFLIX.equals(p.pkg)) all.add(p);
        }
        for (Pick p : all) {
            List<Pick> l = byApp.get(p.pkg);
            if (l == null) byApp.put(p.pkg, l = new ArrayList<>());
            l.add(p);
        }
        return interleave(new ArrayList<>(byApp.values()));
    }

    /** The suggestions for {@code pkg}, or all of them when there are none for it. */
    static List<Pick> from(String pkg) {
        List<Pick> all = current(), own = new ArrayList<>();
        for (Pick p : all) {
            if (p.pkg.equals(pkg)) own.add(p);
        }
        return own.isEmpty() ? all : own;
    }

    /** One from each list in turn, so no single app fills the banner. */
    static List<Pick> interleave(List<List<Pick>> lists) {
        List<Pick> out = new ArrayList<>();
        for (int i = 0; ; i++) {
            boolean any = false;
            for (List<Pick> l : lists) {
                if (i < l.size()) {
                    out.add(l.get(i));
                    any = true;
                }
            }
            if (!any) return out;
        }
    }

    /**
     * Decodes {@code p}'s backdrop off the main thread if it is not already, then redraws. Only a
     * few stay decoded; the oldest is let go, and decoded again if it comes round. A Netflix
     * backdrop comes from Netflix's provider on the TV, a TMDB one from the app's cache.
     */
    static void request(Context c, Pick p) {
        if (p.backdrop != null || p.loading || p.backdropUri == null) return;
        p.loading = true;
        Context app = c.getApplicationContext();
        io.execute(() -> {
            Drawable d = null;
            try (InputStream in = app.getContentResolver().openInputStream(p.backdropUri)) {
                Bitmap b = in == null ? null : BitmapFactory.decodeStream(in);
                if (b != null) d = new BitmapDrawable(app.getResources(), b);
            } catch (IOException | RuntimeException ignored) {
                // not shared with us, or gone: the notification picture stays
            }
            Drawable found = d;
            main.post(() -> {
                p.loading = false;
                if (found == null) return;
                p.backdrop = found;
                decoded.remove(p);
                decoded.add(p);
                while (decoded.size() > DECODED) decoded.remove(0).backdrop = null;
                if (watcher != null) watcher.run();
            });
        });
    }

    /** {@code r} runs after every change while it is set; null stops it. */
    static void watch(Runnable r) {
        watcher = r;
    }

    @Override
    public void onListenerConnected() {
        reload();
    }

    @Override
    public void onListenerDisconnected() {
        publish(Collections.<Pick>emptyList());
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        if (isPick(sbn)) reload();
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn) {
        if (isPick(sbn)) reload();
    }

    /** Amazon Kids posts a row of children's shows on every TV, wanted or not. */
    private static final String KIDS = "com.amazon.tahoe";

    private static boolean isPick(StatusBarNotification sbn) {
        return Notification.CATEGORY_RECOMMENDATION.equals(sbn.getNotification().category)
                && !KIDS.equals(sbn.getPackageName());
    }

    private void reload() {
        StatusBarNotification[] all;
        try {
            all = getActiveNotifications();
        } catch (RuntimeException e) {
            return; // not bound yet, or access was taken away
        }
        List<Pick> out = new ArrayList<>();
        if (all != null) {
            for (StatusBarNotification sbn : all) {
                if (!isPick(sbn)) continue;
                Pick p = pick(sbn);
                if (p != null) out.add(p);
            }
        }
        // The app's own rank when it gives one; Netflix numbers its row from 1. At most MAX
        // from each app, so one app's long row does not crowd out another's.
        Collections.sort(out, (a, b) -> Integer.compare(a.rank, b.rank));
        Map<String, Integer> count = new LinkedHashMap<>();
        List<Pick> kept = new ArrayList<>();
        for (Pick p : out) {
            Integer n = count.get(p.pkg);
            n = n == null ? 1 : n + 1;
            count.put(p.pkg, n);
            if (n <= MAX) kept.add(p);
        }
        publish(kept);
    }

    private Pick pick(StatusBarNotification sbn) {
        Notification n = sbn.getNotification();
        Bundle x = n.extras;
        CharSequence title = x.getCharSequence(Notification.EXTRA_TITLE);
        Icon large = n.getLargeIcon();
        if (TextUtils.isEmpty(title) || large == null || n.contentIntent == null) return null;
        Drawable image = large.loadDrawable(this);
        if (image == null) return null;
        CharSequence app = x.getCharSequence("com.amazon.extra.DISPLAY_NAME");
        if (TextUtils.isEmpty(app)) {
            try {
                app = getPackageManager().getApplicationLabel(
                        getPackageManager().getApplicationInfo(sbn.getPackageName(), 0));
            } catch (Exception e) {
                app = sbn.getPackageName();
            }
        }
        String background = x.getString("android.backgroundImageUri");
        return new Pick(sbn.getKey(), sbn.getPackageName(), app, title, x.getCharSequence(Notification.EXTRA_TEXT),
                image, TextUtils.isEmpty(background) ? null : Uri.parse(background),
                n.contentIntent, null, x.getInt("com.amazon.extra.RANK", Integer.MAX_VALUE), n.color);
    }

    private static void publish(List<Pick> picks) {
        posted = Collections.unmodifiableList(picks);
        if (watcher != null) watcher.run();
    }
}
