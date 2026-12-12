package tv.dumbtv.home;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.widget.Toast;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Options › Updates: dumbtv home keeps itself up to date from the GitHub releases of the repo it
 * was built from. Each release carries update.json ({@code versionCode}, {@code versionName},
 * {@code sha256}) beside dumbtv-home.apk; the "latest" links always point at the newest.
 *
 * When a newer version is out, the APK is downloaded, checked against its hash, and handed to
 * Android's installer, which asks on screen before installing: Android installs nothing silently
 * for an app that is not the system's. The APK must be signed with the same key as the one
 * installed, or Android refuses it.
 *
 * Installing needs the "install unknown apps" grant, given once over adb:
 *   adb shell appops set tv.dumbtv.home REQUEST_INSTALL_PACKAGES allow
 *
 * Automatic checks happen at most once a day, on the way back home. home.conf's
 * {@code update.url} points them elsewhere (the folder that holds both files).
 */
final class Update {
    static final String URL_KEY = "update.url";
    private static final String DEFAULT_BASE = "https://github.com/borgesobruno/dumbtv/releases/latest/download/";
    private static final long DAY_MS = 24L * 60 * 60 * 1000;
    private static final String PREFS = "update", LAST = "last.check";

    private static final ExecutorService io = Executors.newSingleThreadExecutor();
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static boolean running;

    /** What a check found: the newest version, and whether it is newer than this one. */
    static final class Found {
        final int code;
        final String name, sha256;
        final boolean newer;

        Found(int code, String name, String sha256, boolean newer) {
            this.code = code;
            this.name = name;
            this.sha256 = sha256;
            this.newer = newer;
        }
    }

    interface Result {
        /** {@code found} is null when the check failed (offline, or no release yet). */
        void done(Found found);
    }

    private Update() {}

    static String installedName(Context c) {
        try {
            return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            return "?";
        }
    }

    @SuppressWarnings("deprecation") // versionCode: longVersionCode is Android 9 and later
    private static int installedCode(Context c) {
        try {
            return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionCode;
        } catch (PackageManager.NameNotFoundException e) {
            return Integer.MAX_VALUE;
        }
    }

    private static String base(Context c) {
        String b = Config.get(c).get(URL_KEY, "").trim();
        if (b.isEmpty()) return DEFAULT_BASE;
        return b.endsWith("/") ? b : b + "/";
    }

    /** On the way home: when Options › Updates is automatic and a day has passed, check and install. */
    static void daily(Context c) {
        if (!"auto".equals(Config.get(c).get(Config.UPDATES))) return;
        SharedPreferences prefs = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        long now = System.currentTimeMillis();
        if (now - prefs.getLong(LAST, 0) < DAY_MS) return;
        prefs.edit().putLong(LAST, now).apply();
        Context app = c.getApplicationContext();
        check(app, found -> {
            if (found != null && found.newer) install(app, found);
        });
    }

    /** Asks for update.json off the main thread; {@code r} runs on the main thread. */
    static void check(Context c, Result r) {
        if (running) return;
        running = true;
        Context app = c.getApplicationContext();
        String base = base(app);
        int mine = installedCode(app);
        io.execute(() -> {
            Found found = null;
            try {
                JSONObject j = new JSONObject(new String(fetch(base + "update.json"), "UTF-8"));
                int code = j.getInt("versionCode");
                found = new Found(code, j.optString("versionName", String.valueOf(code)),
                        j.getString("sha256").toLowerCase(Locale.ROOT), code > mine);
            } catch (IOException | JSONException | RuntimeException e) {
                Log.w("dumbtv", "update check: " + e);
            }
            Found got = found;
            main.post(() -> {
                running = false;
                r.done(got);
            });
        });
    }

    /** Downloads {@code f}'s APK, checks its hash, and hands it to Android's installer. */
    static void install(Context c, Found f) {
        Context app = c.getApplicationContext();
        if (!mayInstall(app)) {
            Toast.makeText(app, L.t("dumbtv home may not install updates yet. Over adb, once:") + "\n"
                    + "appops set tv.dumbtv.home REQUEST_INSTALL_PACKAGES allow", Toast.LENGTH_LONG).show();
            return;
        }
        Toast.makeText(app, L.f("Downloading dumbtv home %s…", f.name), Toast.LENGTH_SHORT).show();
        String base = base(app);
        io.execute(() -> {
            String failed = null;
            File apk = new File(app.getCacheDir(), "update.apk");
            try {
                byte[] bytes = fetch(base + "dumbtv-home.apk");
                if (!f.sha256.equals(hex(MessageDigest.getInstance("SHA-256").digest(bytes)))) {
                    failed = L.t("The update did not download correctly");
                } else {
                    try (OutputStream out = new FileOutputStream(apk)) {
                        out.write(bytes);
                    }
                    commit(app, apk);
                }
            } catch (IOException | NoSuchAlgorithmException | RuntimeException e) {
                Log.w("dumbtv", "update install: " + e);
                failed = L.t("Could not install the update");
            }
            String message = failed;
            if (message != null) main.post(() -> Toast.makeText(app, message, Toast.LENGTH_LONG).show());
        });
    }

    /** PackageManager.canRequestPackageInstalls, Android 8 and later; the build targets 7.1. */
    private static boolean mayInstall(Context c) {
        if (Build.VERSION.SDK_INT < 26) return true;
        try {
            return (Boolean) PackageManager.class.getMethod("canRequestPackageInstalls").invoke(c.getPackageManager());
        } catch (ReflectiveOperationException | RuntimeException e) {
            return true; // let the installer say
        }
    }

    private static void commit(Context c, File apk) throws IOException {
        PackageInstaller installer = c.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params =
                new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(c.getPackageName());
        int id = installer.createSession(params);
        try (PackageInstaller.Session session = installer.openSession(id)) {
            try (InputStream in = new FileInputStream(apk);
                    OutputStream out = session.openWrite("dumbtv-home.apk", 0, apk.length())) {
                byte[] buf = new byte[64 * 1024];
                for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
                session.fsync(out);
            }
            PendingIntent done = PendingIntent.getBroadcast(c, id,
                    new Intent(c, Installed.class), PendingIntent.FLAG_UPDATE_CURRENT);
            session.commit(done.getIntentSender());
        }
    }

    /**
     * Android's answer to the install: first that it needs the user's OK (its confirmation screen
     * is started here), then, if it fails, why. A success restarts the app, so it says nothing.
     */
    public static final class Installed extends BroadcastReceiver {
        @Override
        public void onReceive(Context c, Intent i) {
            int status = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
            if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                Intent confirm = i.getParcelableExtra(Intent.EXTRA_INTENT);
                if (confirm != null) c.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } else if (status != PackageInstaller.STATUS_SUCCESS) {
                String why = i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
                Toast.makeText(c, L.t("Update not installed") + (why == null ? "" : ": " + why),
                        Toast.LENGTH_LONG).show();
            }
        }
    }

    private static byte[] fetch(String url) throws IOException {
        for (int hops = 0; hops < 5; hops++) {
            HttpURLConnection http = (HttpURLConnection) new URL(url).openConnection();
            http.setConnectTimeout(10_000);
            http.setReadTimeout(30_000);
            http.setInstanceFollowRedirects(false); // GitHub hands the file over on another host
            int code = http.getResponseCode();
            if (code >= 300 && code < 400) {
                url = http.getHeaderField("Location");
                http.disconnect();
                if (url == null) throw new IOException("redirect without a location");
                continue;
            }
            if (code != 200) throw new IOException("HTTP " + code + " for " + url);
            try (InputStream in = http.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[64 * 1024];
                for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
                return out.toByteArray();
            } finally {
                http.disconnect();
            }
        }
        throw new IOException("too many redirects");
    }

    private static String hex(byte[] b) {
        StringBuilder s = new StringBuilder();
        for (byte x : b) s.append(String.format(Locale.ROOT, "%02x", x));
        return s.toString();
    }
}
