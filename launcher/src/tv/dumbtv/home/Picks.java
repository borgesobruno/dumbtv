package tv.dumbtv.home;

import android.app.Notification;
import android.app.PendingIntent;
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
import java.util.HashMap;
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
    /** Enough for a carousel; Netflix alone posts about fifteen. */
    private static final int MAX = 12;

    static final class Pick {
        /** The package that posted it, so the banner can follow the app in focus. */
        final String key, pkg;
        final CharSequence app, title, text;
        /** The notification's picture: the app's own card, title and badges drawn in. */
        final Drawable image;
        /** The bare artwork, without text, when the app shares it; loaded after the rest. */
        volatile Drawable backdrop;
        final Uri backdropUri;
        final PendingIntent open;
        final int rank, color;

        Pick(String key, String pkg, CharSequence app, CharSequence title, CharSequence text,
                Drawable image, Uri backdropUri, PendingIntent open, int rank, int color) {
            this.key = key;
            this.pkg = pkg;
            this.app = app;
            this.title = title;
            this.text = text;
            this.image = image;
            this.backdropUri = backdropUri;
            this.open = open;
            this.rank = rank;
            this.color = color;
        }
    }

    /** Backdrops already decoded, by URI, so a reload does not read them again. */
    private static final Map<Uri, Drawable> backdrops = new HashMap<>();
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());

    // Only touched on the main thread: listener callbacks and Home both run there.
    private static List<Pick> current = Collections.emptyList();
    private static Runnable watcher;

    static List<Pick> current() {
        return current;
    }

    /** The suggestions {@code pkg} posted, or all of them when it posted none. */
    static List<Pick> from(String pkg) {
        List<Pick> own = new ArrayList<>();
        for (Pick p : current) {
            if (p.pkg.equals(pkg)) own.add(p);
        }
        return own.isEmpty() ? current : own;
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

    private static boolean isPick(StatusBarNotification sbn) {
        return Notification.CATEGORY_RECOMMENDATION.equals(sbn.getNotification().category);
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
        // The app's own rank when it gives one; Netflix numbers its row from 1.
        Collections.sort(out, (a, b) -> Integer.compare(a.rank, b.rank));
        List<Pick> shown = out.size() > MAX ? new ArrayList<>(out.subList(0, MAX)) : out;
        publish(shown);
        loadBackdrops(shown);
    }

    /**
     * Android TV's recommendation extras name a background image; Netflix serves its bare
     * artwork there from a content provider on the TV. Read off the main thread, cached, and
     * shown as each one arrives. An app that does not share it keeps its notification picture.
     */
    private void loadBackdrops(List<Pick> picks) {
        // About 1.7 MB each: keep only the ones still on show.
        List<Uri> wanted = new ArrayList<>();
        for (Pick p : picks) wanted.add(p.backdropUri);
        backdrops.keySet().retainAll(wanted);
        for (Pick p : picks) {
            if (p.backdropUri == null) continue;
            Drawable cached = backdrops.get(p.backdropUri);
            if (cached != null) {
                p.backdrop = cached;
                continue;
            }
            io.execute(() -> {
                Drawable d = null;
                try (InputStream in = getContentResolver().openInputStream(p.backdropUri)) {
                    Bitmap b = in == null ? null : BitmapFactory.decodeStream(in);
                    if (b != null) d = new BitmapDrawable(getResources(), b);
                } catch (IOException | RuntimeException ignored) {
                    // not shared with us: the notification picture stays
                }
                Drawable found = d;
                main.post(() -> {
                    if (found == null) return;
                    backdrops.put(p.backdropUri, found);
                    p.backdrop = found;
                    if (watcher != null) watcher.run();
                });
            });
        }
    }

    @Override
    public void onDestroy() {
        io.shutdownNow();
        super.onDestroy();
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
                n.contentIntent, x.getInt("com.amazon.extra.RANK", Integer.MAX_VALUE), n.color);
    }

    private static void publish(List<Pick> picks) {
        current = Collections.unmodifiableList(picks);
        if (watcher != null) watcher.run();
    }
}
