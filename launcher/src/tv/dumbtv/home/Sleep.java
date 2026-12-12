package tv.dumbtv.home;

import android.content.ContentResolver;
import android.content.Context;
import android.provider.Settings;
import android.widget.Toast;

/**
 * Options › TV sleep. Fire OS turns the screen off, then sleeps, after a set time without a key
 * press, and a paused video counts as no activity, so the TV went dark under a paused film.
 * This sets both timers: system screen_off_timeout and secure sleep_timeout ("never" is the
 * largest screen-off time and no sleep timer).
 *
 * Writing them needs two grants, given once over adb (see launcher/README.md):
 *   adb shell appops set tv.dumbtv.home WRITE_SETTINGS allow
 *   adb shell pm grant tv.dumbtv.home android.permission.WRITE_SECURE_SETTINGS
 */
final class Sleep {
    private Sleep() {}

    /** Applies {@code choice} ("never" or minutes); true when the TV took it. */
    static boolean apply(Context c, String choice) {
        int screenOff, sleep;
        if ("never".equals(choice)) {
            screenOff = Integer.MAX_VALUE;
            sleep = -1;
        } else {
            // Awake shows the countdown and sleeps the TV at the chosen time; Fire OS's own
            // timers run a few minutes longer, as a backstop should that service be stopped.
            screenOff = (Integer.parseInt(choice) + 5) * 60 * 1000;
            sleep = screenOff;
        }
        ContentResolver cr = c.getContentResolver();
        try {
            Settings.System.putInt(cr, Settings.System.SCREEN_OFF_TIMEOUT, screenOff);
            Settings.Secure.putInt(cr, "sleep_timeout", sleep);
            return true;
        } catch (SecurityException e) {
            Toast.makeText(c, L.t("dumbtv home may not change the sleep timer yet. Over adb, once:") + "\n"
                    + "appops set tv.dumbtv.home WRITE_SETTINGS allow\n"
                    + "pm grant tv.dumbtv.home android.permission.WRITE_SECURE_SETTINGS",
                    Toast.LENGTH_LONG).show();
            return false;
        }
    }
}
