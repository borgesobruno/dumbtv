package tv.dumbtv.home.watch;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Shader;
import android.util.Log;
import android.util.LruCache;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.LinkedBlockingDeque;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** Posters, stills and title lettering: memory, then disk, then TMDB. Call from the main thread. */
final class Images {
    private static final String CDN = "https://image.tmdb.org/t/p/";
    private static final LruCache<String, Bitmap> memory =
            new LruCache<String, Bitmap>((int) Math.min(40L << 20, Runtime.getRuntime().maxMemory() / 5)) {
                @Override
                protected int sizeOf(String key, Bitmap b) {
                    return b.getByteCount();
                }
            };
    private static final Map<String, int[]> rings = new HashMap<>();
    private static final Set<String> asked = new HashSet<>();
    /** Newest request first: what is on screen now matters more than what was scrolled past. */
    private static final ThreadPoolExecutor io = new ThreadPoolExecutor(5, 5, 1, TimeUnit.MINUTES,
            new LinkedBlockingDeque<Runnable>() {
                @Override
                public boolean offer(Runnable r) {
                    return offerFirst(r);
                }
            });
    private static File dir;

    private Images() {}

    static void init(Context c) {
        dir = new File(c.getCacheDir(), "watch/img");
        if (!dir.isDirectory() && !dir.mkdirs()) Log.w("dumbtv", "no image cache");
        io.execute(() -> {
            File[] all = dir.listFiles();
            if (all == null) return;
            Arrays.sort(all, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
            long size = 0;
            for (File f : all) {
                size += f.length();
                if (size > 60L << 20 && !f.delete()) Log.w("dumbtv", "kept " + f);
            }
        });
    }

    /** A poster cut to {@code w} × {@code h} with round corners; null until {@code ready} runs. */
    static Bitmap poster(String path, int w, int h, float radius, Runnable ready) {
        return find("p" + path, ready, () -> {
            Bitmap b = load("w342", path);
            if (b == null) return null;
            int[] ring = ring(b);
            Tmdb.main.post(() -> rings.put(path, ring));
            return round(b, w, h, radius);
        });
    }

    static Bitmap still(String path, Runnable ready) {
        return find("s" + path, ready, () -> load("w1280", path));
    }

    static Bitmap logo(String path, Runnable ready) {
        return find("l" + path, ready, () -> {
            Bitmap b = load("w500", path);
            return b == null ? null : legible(b);
        });
    }

    /** Lets go of everything, or of the older half: it is all still on disk. */
    static void trim(boolean all) {
        memory.trimToSize(all ? 0 : memory.maxSize() / 2);
    }

    private interface Make {
        Bitmap make() throws IOException;
    }

    private static Bitmap find(String key, Runnable ready, Make make) {
        Bitmap b = memory.get(key);
        if (b != null) return b;
        if (!asked.add(key)) {
            // Already on its way for someone else: look again shortly.
            Tmdb.main.postDelayed(() -> {
                if (memory.get(key) != null) ready.run();
                else if (asked.contains(key)) find(key, ready, make);
            }, 120);
            return null;
        }
        io.execute(() -> {
            Bitmap got = null;
            try {
                got = make.make();
            } catch (IOException | RuntimeException e) {
                Log.w("dumbtv", "image " + key + ": " + e);
            }
            Bitmap done = got;
            Tmdb.main.post(() -> {
                asked.remove(key);
                if (done == null) return;
                memory.put(key, done);
                ready.run();
            });
        });
        return null;
    }

    private static Bitmap load(String size, String path) throws IOException {
        File f = new File(dir, size + path.replace("/", "-"));
        if (!f.isFile()) {
            HttpURLConnection http = (HttpURLConnection) new URL(CDN + size + path).openConnection();
            File part = new File(f.getPath() + "." + Thread.currentThread().getId());
            try {
                http.setConnectTimeout(8000);
                http.setReadTimeout(12000);
                if (http.getResponseCode() != 200) throw new IOException("HTTP " + http.getResponseCode());
                try (InputStream in = http.getInputStream(); FileOutputStream out = new FileOutputStream(part)) {
                    byte[] buf = new byte[16384];
                    for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
                }
                if (!part.renameTo(f)) throw new IOException("could not save");
            } finally {
                http.disconnect();
                if (part.exists() && !part.delete()) Log.w("dumbtv", "kept " + part);
            }
        }
        Bitmap b = BitmapFactory.decodeFile(f.getPath());
        if (b == null && !f.delete()) Log.w("dumbtv", "kept " + f);
        return b;
    }

    private static Bitmap round(Bitmap b, int w, int h, float radius) {
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        BitmapShader s = new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        float k = Math.max((float) w / b.getWidth(), (float) h / b.getHeight());
        Matrix m = new Matrix();
        m.setScale(k, k);
        m.postTranslate((w - b.getWidth() * k) / 2, (h - b.getHeight() * k) / 2);
        s.setLocalMatrix(m);
        p.setShader(s);
        new Canvas(out).drawRoundRect(0, 0, w, h, radius, radius, p);
        return out;
    }

    /** Lettering drawn for a light page would vanish here: when it is dark all over, it is made white. */
    private static Bitmap legible(Bitmap b) {
        long light = 0, seen = 0;
        int step = Math.max(1, Math.min(b.getWidth(), b.getHeight()) / 24);
        for (int y = 0; y < b.getHeight(); y += step) {
            for (int x = 0; x < b.getWidth(); x += step) {
                int c = b.getPixel(x, y);
                if (Color.alpha(c) < 128) continue;
                light += (Color.red(c) * 3 + Color.green(c) * 6 + Color.blue(c)) / 10;
                seen++;
            }
        }
        if (seen == 0 || light / seen > 70) return b;
        Bitmap out = Bitmap.createBitmap(b.getWidth(), b.getHeight(), Bitmap.Config.ARGB_8888);
        Paint p = new Paint();
        p.setColorFilter(new android.graphics.PorterDuffColorFilter(U.INK, android.graphics.PorterDuff.Mode.SRC_IN));
        new Canvas(out).drawBitmap(b, 0, 0, p);
        return out;
    }

    /** The picture's strongest colour, brought to an even brightness: it lights the screen around it. */
    static int light(Bitmap b) {
        Bitmap s = Bitmap.createScaledBitmap(b, 12, 8, true);
        float[] hsv = new float[3];
        double r = 0, g = 0, bl = 0, total = 0.0001;
        for (int y = 0; y < 8; y++) {
            for (int x = 0; x < 12; x++) {
                int c = s.getPixel(x, y);
                Color.colorToHSV(c, hsv);
                double w = 0.02 + hsv[1] * hsv[2];
                r += Color.red(c) * w;
                g += Color.green(c) * w;
                bl += Color.blue(c) * w;
                total += w;
            }
        }
        Color.RGBToHSV((int) (r / total), (int) (g / total), (int) (bl / total), hsv);
        hsv[1] = Math.min(0.65f, hsv[1] * 1.15f);
        hsv[2] = 0.42f;
        return Color.HSVToColor(hsv);
    }

    /** The two colours of the ring around a poster, or null until it is in. */
    static int[] rings(String path) {
        return rings.get(path);
    }

    /**
     * The poster's own two main colours, as on dumbtv's tiles: the heaviest of twelve hue groups
     * and one for greys, saturated pixels counting most. With only one, a whitened version of it.
     */
    private static int[] ring(Bitmap b) {
        Bitmap small = Bitmap.createScaledBitmap(b, 20, 30, true);
        int[] px = new int[600];
        small.getPixels(px, 0, 20, 0, 0, 20, 30);
        float[] w = new float[13], r = new float[13], g = new float[13], bl = new float[13], hsv = new float[3];
        for (int c : px) {
            Color.colorToHSV(c, hsv);
            int bin = hsv[1] < 0.15f || hsv[2] < 0.12f ? 0 : 1 + (int) (hsv[0] / 30f) % 12;
            float weight = bin == 0 ? 0.35f : 0.5f + hsv[1] * 1.5f;
            w[bin] += weight;
            r[bin] += Color.red(c) * weight;
            g[bin] += Color.green(c) * weight;
            bl[bin] += Color.blue(c) * weight;
        }
        int first = -1, second = -1;
        for (int i = 0; i < 13; i++) {
            if (w[i] <= 0) continue;
            if (first < 0 || w[i] > w[first]) {
                second = first;
                first = i;
            } else if (second < 0 || w[i] > w[second]) {
                second = i;
            }
        }
        int one = bright(r[first] / w[first], g[first] / w[first], bl[first] / w[first]);
        boolean two = second >= 0 && w[second] >= w[first] * 0.2f;
        return new int[] {one, two ? bright(r[second] / w[second], g[second] / w[second], bl[second] / w[second])
                : U.mix(one, 0xFFFFFFFF, 0.45f)};
    }

    private static int bright(float r, float g, float b) {
        float[] hsv = new float[3];
        Color.RGBToHSV((int) r, (int) g, (int) b, hsv);
        if (hsv[1] < 0.15f) return 0xFFE8E8EA;
        hsv[1] = Math.min(hsv[1], 0.8f);
        hsv[2] = 0.95f;
        return Color.HSVToColor(hsv);
    }
}
