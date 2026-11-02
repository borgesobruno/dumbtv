package tv.dumbtv.home;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.util.Locale;

/**
 * Options › TV sleep, as a TV's own sleep timer works: when no button has been pressed for the
 * chosen time, less a minute, a "Still watching?" card shows over whatever is on screen with a
 * one-minute countdown. Any button dismisses it (that press goes no further, so it cannot pause
 * or skip what plays); at zero the TV goes to sleep. Sound playing counts as watching, so a film
 * running untouched is never interrupted; a paused one is.
 *
 * Run by {@link Guard}, which sees every key press (flagRequestFilterKeyEvents) and may draw over
 * other apps and put the TV to sleep. Fire OS's own timers are set a
 * few minutes beyond ours by {@link Sleep}, as a backstop should this service be stopped.
 */
final class Awake {
    private static final long WARN_MS = 60_000, CHECK_MS = 10_000;

    private final AccessibilityService service;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private long lastInput = SystemClock.elapsedRealtime();
    private View card;
    private TextView countdown;
    private ProgressBar bar;
    private long sleepAt;

    private final Runnable check = new Runnable() {
        @Override
        public void run() {
            evaluate();
            handler.postDelayed(this, CHECK_MS);
        }
    };
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            long left = sleepAt - SystemClock.elapsedRealtime();
            if (left <= 0) {
                hide();
                lastInput = SystemClock.elapsedRealtime();
                sleepNow();
                return;
            }
            long s = (left + 999) / 1000;
            countdown.setText(String.format(Locale.ROOT, "The TV goes to sleep in %d:%02d", s / 60, s % 60));
            bar.setProgress((int) (1000 * left / WARN_MS));
            handler.postDelayed(this, 250);
        }
    };

    /** AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN, Android 9 and later; the build targets 7.1. */
    private static final int LOCK_SCREEN = 8;

    /**
     * Puts the TV to sleep: the lock-screen action, which sends the panel to standby. Fire OS 6
     * lacks it, so there the screen-off timer is cut to a few seconds and restored as the
     * screen goes off ({@link #reset}).
     */
    private void sleepNow() {
        if (Build.VERSION.SDK_INT >= 28 && service.performGlobalAction(LOCK_SCREEN)) return;
        try {
            Settings.System.putInt(service.getContentResolver(), Settings.System.SCREEN_OFF_TIMEOUT, 3000);
            shortened = true;
        } catch (SecurityException ignored) {
            // no grant: Fire OS's own, longer timer will do it
        }
    }

    private boolean shortened;

    Awake(AccessibilityService service) {
        this.service = service;
    }

    void start() {
        handler.removeCallbacks(check);
        handler.postDelayed(check, CHECK_MS);
    }

    void stop() {
        handler.removeCallbacks(check);
        hide();
    }

    /** A button was pressed; true when the press only dismissed the alert and should go no further. */
    boolean input() {
        lastInput = SystemClock.elapsedRealtime();
        if (card == null) return false;
        hide();
        return true;
    }

    /** The screen came on, or went off: either way the idle time starts again. */
    void reset() {
        lastInput = SystemClock.elapsedRealtime();
        hide();
        if (shortened) {
            shortened = false;
            Sleep.apply(service, Config.get(service).get(Config.SLEEP));
        }
    }

    private void evaluate() {
        long minutes = minutes();
        PowerManager power = (PowerManager) service.getSystemService(Context.POWER_SERVICE);
        AudioManager audio = (AudioManager) service.getSystemService(Context.AUDIO_SERVICE);
        if (minutes <= 0 || power == null || !power.isInteractive()) {
            hide();
            return;
        }
        if (audio != null && audio.isMusicActive()) lastInput = SystemClock.elapsedRealtime();
        long idle = SystemClock.elapsedRealtime() - lastInput;
        if (card == null && idle >= minutes * 60_000 - WARN_MS) show();
    }

    private long minutes() {
        Config cfg = Config.get(service);
        cfg.refresh();
        String v = cfg.get(Config.SLEEP);
        return "never".equals(v) ? 0 : Long.parseLong(v);
    }

    private void show() {
        Context c = service;
        FrameLayout root = new FrameLayout(c);
        root.setBackgroundColor(0x99000000);
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        int pad = Ui.dp(c, 36);
        box.setPadding(pad, Ui.dp(c, 30), pad, Ui.dp(c, 30));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xF21C1D21);
        bg.setCornerRadius(Ui.dp(c, 20));
        box.setBackground(bg);
        TextView title = Ui.text(c, 30, Ui.TEXT, Ui.LIGHT);
        title.setText("Still watching?");
        box.addView(title);
        countdown = Ui.text(c, 17, Ui.TEXT, Ui.MEDIUM);
        LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(-2, -2);
        gap.topMargin = Ui.dp(c, 14);
        box.addView(countdown, gap);
        bar = new ProgressBar(c, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(1000);
        LinearLayout.LayoutParams wide = new LinearLayout.LayoutParams(Ui.dp(c, 320), Ui.dp(c, 6));
        wide.topMargin = Ui.dp(c, 18);
        box.addView(bar, wide);
        TextView hint = Ui.text(c, 14, Ui.MUTED, Ui.MEDIUM);
        hint.setText("Press any button to keep watching");
        LinearLayout.LayoutParams under = new LinearLayout.LayoutParams(-2, -2);
        under.topMargin = Ui.dp(c, 18);
        box.addView(hint, under);
        root.addView(box, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        try {
            ((WindowManager) c.getSystemService(Context.WINDOW_SERVICE)).addView(root, lp);
        } catch (RuntimeException e) {
            return; // not allowed right now; the next check tries again
        }
        card = root;
        sleepAt = SystemClock.elapsedRealtime() + WARN_MS;
        handler.post(tick);
    }

    private void hide() {
        handler.removeCallbacks(tick);
        if (card == null) return;
        try {
            ((WindowManager) service.getSystemService(Context.WINDOW_SERVICE)).removeView(card);
        } catch (RuntimeException ignored) {
            // already gone with the service
        }
        card = null;
    }
}
