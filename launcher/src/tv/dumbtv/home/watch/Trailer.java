package tv.dumbtv.home.watch;

import android.annotation.SuppressLint;
import android.app.ActivityManager;
import android.content.Context;
import android.os.SystemClock;
import android.util.Log;
import android.webkit.JavascriptInterface;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * YouTube's own embedded player, behind the picture. {@link Stage} takes the picture away once a
 * video really plays, so a trailer that is missing, refused or slow leaves the pictures there.
 *
 * It is by far the heaviest thing here (a browser engine in a process of its own), so it is let
 * go the moment the screen is left, and a TV short of memory does with less of it, or without.
 */
@SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface", "ViewConstructor"})
final class Trailer extends FrameLayout {
    interface Listener {
        /** It runs behind the picture, unheard, with YouTube's button still over it. */
        void started();

        /** Nothing is over it any more: it can be seen. */
        void clear();

        /** One that had started is no more. */
        void over();
    }

    /** YouTube wants an embedding app to name itself as the page's address. */
    private static final String ORIGIN = "https://tv.dumbtv.home";
    private static final long PATIENCE_MS = 14000;
    /** With less than this free, the player would only push out something else that is needed. */
    private static final long ENOUGH = 120L << 20;
    /** This much stays free whatever is fetched ahead. */
    private static final long SPARE = 200L << 20;
    /** What one that waits takes. A smaller player takes as much, and is blurred when its turn comes. */
    private static final long WAITING = 100L << 20;
    private static final int AHEAD = 5;
    /**
     * Players take turns: one shows the current title's trailer while the others fetch those that
     * may be next, muted, one after the other. YouTube lays a pause button over the first four
     * seconds after a start, a resume or a seek, but not after a change of speed: so a waiting
     * one is not paused, it creeps along at a quarter of its speed, and is there at once when its
     * turn comes. The one whose turn it is creeps too, until the picture in front of it goes:
     * then go() gives it its speed and its sound.
     */
    private static final String PAGE = "<!doctype html><html><head><meta name=referrer content=strict-origin-when-cross-origin>"
            + "<style>html,body{margin:0;height:100%;background:#000;overflow:hidden}"
            + ".d{position:absolute;left:0;right:0;top:-18%;bottom:-18%;opacity:0}.d.on{opacity:1}iframe{width:100%;height:100%;border:0;display:block}</style>"
            + "</head><body><script>"
            + "var api=false,mute=false,turn=0,live=-1,D=[],want=[],BARE=4300,still=false;"
            + "for(var n=0;n<=" + AHEAD + ";n++){D.push({});document.body.insertAdjacentHTML('beforeend','<div class=d id=d'+n+'><div id=p'+n+'></div></div>')}"
            // A deck: pl its player, ok once it answers, key its video, pre while only fetching, held once fetched, go once seen.
            + "function load(i){var d=D[i];if(!api||!d.key)return;"
            + "if(!d.pl){d.pl=new YT.Player('p'+i,{host:'https://www.youtube-nocookie.com',videoId:d.key,playerVars:{autoplay:1,mute:1,controls:0,rel:0,playsinline:1,fs:0,"
            + "disablekb:1,iv_load_policy:3,hl:'LANG',origin:'" + ORIGIN + "'},events:{"
            + "onReady:function(){d.ok=true;if(!d.key){d.pl.stopVideo();return}sound(i);d.pl.loadVideoById(d.key)},"
            + "onStateChange:function(e){state(i,e.data)},onError:function(e){failed(i,e.data)}}})}"
            + "else if(d.ok){sound(i);d.pl.loadVideoById(d.key)}}"
            + "function state(i,s){var d=D[i];if(!d.key)return;"
            + "if(s==1&&!d.bare){d.bare=Date.now()+BARE;d.pl.setPlaybackRate(.25);if(d.pre){d.held=true;if(still)d.pl.pauseVideo();A.fetched();fill()}"
            + "else on(i);return}"
            + "if(s==0&&!d.pre&&i==live)A.over(turn)}"
            // The deck now on: it can be seen when nothing is laid over it.
            + "function on(i){var d=D[i],t=turn;if(d.pl.getPlayerState()!=1){d.bare=Date.now()+BARE;d.pl.playVideo()}A.started(t);setTimeout(function(){if(t==turn)A.clear(t)},Math.max(0,d.bare-Date.now()))}"
            + "function go(t){if(t!=turn||live<0)return;var d=D[live];d.go=true;d.pl.setPlaybackRate(1);swell(live,t,10)}"
            // Another title was chosen: silence, while the new picture comes up in front.
            + "function leave(t){turn=t;if(live>=0&&D[live].ok&&!D[live].pre)D[live].pl.mute()}"
            + "function swell(i,t,v){var d=D[i];if(t!=turn||mute||d.pre)return;d.pl.unMute();d.pl.setVolume(v);"
            + "if(v<80)setTimeout(function(){swell(i,t,v+10)},130)}"
            // Never far from its start.
            + "setInterval(function(){for(var i=0;i<D.length;i++){var d=D[i];if(d.pre&&d.held&&d.pl.getCurrentTime()>8){"
            + "d.pl.seekTo(0,true);d.bare=Date.now()+BARE}}},1000);"
            + "function failed(i,c){var d=D[i],k=d.key;if(!k)return;d.key=null;if(d.pre)A.unfit(k,c);else if(i==live)A.failed(turn,c)}"
            + "function sound(i){var d=D[i];if(!d.ok)return;if(mute||!d.go){d.pl.mute()}else{d.pl.unMute();d.pl.setVolume(80)}}"
            + "function drop(i){var d=D[i];d.key=null;d.pre=d.held=d.go=false;d.bare=0;if(d.ok)d.pl.stopVideo()}"
            + "function show(i){live=i;for(var n=0;n<D.length;n++)document.getElementById('d'+n).className=n==i?'d on':'d'}"
            + "function play(k,m,t){mute=m;turn=t;var i=at(k);"
            + "if(i>=0&&D[i].pre){var d=D[i],h=d.held;d.pre=d.held=d.go=false;show(i);if(h)on(i);return}"
            + "i=free();if(i<0)i=Math.max(0,at(want[want.length-1]));D[i].pre=D[i].held=D[i].go=false;D[i].bare=0;D[i].key=k;show(i);load(i)}"
            + "function at(k){for(var i=0;i<D.length;i++)if(D[i].key==k)return i;return -1}"
            // What to have waiting, the likelier first; what is no longer in it goes.
            + "function pre(w){want=w;for(var i=0;i<D.length;i++)if(D[i].pre&&w.indexOf(D[i].key)<0)drop(i);fill()}"
            + "function free(){for(var i=0;i<D.length;i++)if(i!=live&&!D[i].key)return i;return -1}"
            // One at a time: the first has the connection to itself.
            + "function fill(){for(var n=0;n<want.length;n++){var i=at(want[n]);if(i>=0){if(D[i].pre&&!D[i].held)return;continue}"
            + "i=free();if(i<0)return;"
            + "var d=D[i];d.key=want[n];d.pre=true;d.held=d.go=false;d.bare=0;load(i);return}}"
            + "function stop(t){turn=t;if(live>=0&&!D[live].pre)keep(live)}"
            // The one just left waits too, where it was: going back to it is as quick. The next pre() may let it go.
            + "function keep(i){var d=D[i];if(!want.length||!d.key||!d.ok||!d.bare||d.pl.getPlayerState()!=1){drop(i);return}"
            + "d.pre=d.held=true;d.go=false;d.pl.mute();d.pl.setPlaybackRate(.25);if(still)d.pl.pauseVideo()}"
            // Covered or left: the waiting one waits for real.
            + "function rest(b){still=b;for(var i=0;i<D.length;i++){var d=D[i];if(!d.pre||!d.held)continue;"
            + "if(b)d.pl.pauseVideo();else{d.pl.playVideo();d.bare=Date.now()+BARE}}}"
            + "function hush(m){mute=m;if(live>=0)sound(live)}"
            + "function onYouTubeIframeAPIReady(){api=true;for(var i=0;i<D.length;i++)load(i)}A.ready()"
            + "</script><script src='https://www.youtube.com/iframe_api' onerror='A.failed(turn,-1)'></script></body></html>";

    private final Listener listener;
    private WebView web;
    private boolean ready; // the page answers
    private final StringBuilder waiting = new StringBuilder(); // what to tell it once it does
    private final List<String> keys = new ArrayList<>();
    private String showing = "";
    private int turn; // which request an answer belongs to
    private long asked;
    private boolean running;
    private int most = AHEAD; // how many may be fetched ahead: fewer once the TV needs the memory
    private int ahead; // how many were asked for last
    private List<List<String>> coming = new ArrayList<>(); // the next titles' trailers, best first
    private boolean without; // no web view here, or no memory for one
    private final Set<String> unfit = new HashSet<>(); // videos YouTube will not play here
    private final Runnable giveUp = () -> {
        Log.i("dumbtv", "trailer: nothing after " + PATIENCE_MS + " ms");
        next();
    };

    Trailer(Context c, Listener listener) {
        super(c);
        this.listener = listener;
        setVisibility(INVISIBLE);
        setPivotX(0);
        setPivotY(0);
        setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
        setFocusable(false);
    }

    /** Starts the player before it is needed: the first trailer then comes as fast as the others. */
    void warm() {
        if (web != null || without || Prefs.trailers() == Prefs.NONE) return;
        ActivityManager.MemoryInfo m = memory();
        if (m.lowMemory || m.availMem < ENOUGH) {
            Log.i("dumbtv", "trailer: only " + (m.availMem >> 20) + " MB free, pictures instead");
            return;
        }
        if (!Prefs.dare()) {
            Log.i("dumbtv", "trailer: the player crashed twice, pictures instead for a day");
            without = true;
            return;
        }
        WebView w;
        try {
            w = new WebView(getContext());
        } catch (RuntimeException e) { // no WebView on this device, or it is being updated
            Log.w("dumbtv", "no web view: " + e);
            without = true;
            return;
        }
        w.setBackgroundColor(0xFF000000);
        w.setFocusable(false);
        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        ready = false;
        w.addJavascriptInterface(this, "A");
        w.setWebViewClient(new Client());
        addView(w, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        w.loadDataWithBaseURL(ORIGIN, PAGE.replace("LANG", Words.lang()), "text/html", "UTF-8", null);
        web = w;
    }

    private ActivityManager.MemoryInfo memory() {
        ActivityManager.MemoryInfo m = new ActivityManager.MemoryInfo();
        ((ActivityManager) getContext().getSystemService(Context.ACTIVITY_SERVICE)).getMemoryInfo(m);
        return m;
    }

    private final class Client extends WebViewClient {
        @Override
        public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
            return r.isForMainFrame(); // nothing here leads anywhere else
        }

        /**
         * Android 8 and later (no {@code @Override}: the build targets 7.1, see stubs/). Short of
         * memory, Android ends the player; without this it would end the whole screen too. The
         * pictures go on alone: asking for the memory again would only start that over.
         */
        @SuppressWarnings("unused")
        public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) {
            Log.i("dumbtv", "trailer: Android took the player's memory back");
            without = true;
            release();
            return true;
        }
    }

    /** Lets go of the player and all its memory; {@link #warm} brings a new one. */
    void release() {
        WebView w = web;
        web = null;
        ready = false;
        waiting.setLength(0);
        keys.clear();
        ahead = 0;
        removeCallbacks(giveUp);
        turn++;
        over();
        if (w == null) return;
        removeView(w);
        w.destroy();
        Prefs.safe();
    }

    /** As {@link #release}, and for good: the TV needs the memory. */
    void forgo() {
        without = true;
        release();
    }

    /** From now on, no more than this many trailers are fetched ahead. */
    void ahead(int count) {
        most = Math.min(most, count);
        if (ahead > most) preload(coming);
    }

    /** Fetches the trailers that will probably be wanted next: the likelier title first. */
    void preload(List<List<String>> titles) {
        coming = titles;
        if (web == null) return;
        ActivityManager.MemoryInfo m = memory();
        // What already waits is counted as free: it makes room for what is asked for now.
        long free = m.lowMemory ? 0 : m.availMem + ahead * WAITING;
        StringBuilder want = new StringBuilder();
        ahead = 0;
        for (List<String> candidates : titles) {
            if (ahead >= most || free - (ahead + 1) * WAITING < SPARE) break;
            for (String k : candidates) {
                if (unfit.contains(k)) continue;
                want.append(ahead++ > 0 ? ",'" : "'").append(clean(k)).append('\'');
                break;
            }
        }
        Log.i("dumbtv", "trailer: " + ahead + " ahead, " + (m.availMem >> 20) + " MB free");
        js("pre([" + want + "])");
    }

    private static String clean(String key) {
        return key.replaceAll("[^A-Za-z0-9_-]", "");
    }

    void play(List<String> candidates) {
        stop();
        if (Prefs.trailers() == Prefs.NONE) return;
        for (String k : candidates) if (!unfit.contains(k)) keys.add(k);
        next();
    }

    private void next() {
        removeCallbacks(giveUp);
        turn++;
        if (keys.isEmpty()) {
            over();
            js("stop(" + turn + ")");
            return;
        }
        warm();
        if (web == null) return;
        asked = SystemClock.elapsedRealtime();
        showing = keys.remove(0);
        js("play('" + clean(showing) + "'," + Prefs.muted() + "," + turn + ")");
        postDelayed(giveUp, PATIENCE_MS);
    }

    void stop() {
        keys.clear();
        removeCallbacks(giveUp);
        turn++;
        js("stop(" + turn + ")");
        over();
    }

    /** The picture in front of it goes: at its speed now, and heard. */
    void go() {
        js("go(" + turn + ")");
        Prefs.safe();
    }

    /** Another title was chosen. Silence at once; {@link #stop} once the new picture covers it. */
    void leave() {
        keys.clear();
        removeCallbacks(giveUp);
        turn++;
        running = false;
        js("leave(" + turn + ")");
    }

    /** Covered for a while: the waiting one waits for real. */
    void rest(boolean rest) {
        js("rest(" + rest + ")");
    }

    void sound() {
        js("hush(" + Prefs.muted() + ")");
    }

    private void over() {
        boolean was = running;
        running = false;
        setVisibility(INVISIBLE);
        if (was) listener.over();
    }

    private void js(String code) {
        if (web == null) return;
        if (ready) web.evaluateJavascript(code, null);
        else waiting.append(code).append(';');
    }

    @JavascriptInterface
    public void ready() {
        post(() -> {
            if (web == null || ready) return;
            ready = true;
            if (waiting.length() > 0) js(waiting.toString());
            waiting.setLength(0);
        });
    }

    @JavascriptInterface
    public void started(int of) {
        post(() -> {
            if (of != turn) return;
            Log.i("dumbtv", "trailer: started after " + (SystemClock.elapsedRealtime() - asked) + " ms");
            removeCallbacks(giveUp);
            running = true;
            setVisibility(VISIBLE); // so that its picture is drawn by the time it is uncovered
            listener.started();
        });
    }

    @JavascriptInterface
    public void clear(int of) {
        post(() -> {
            if (of == turn && running) listener.clear();
        });
    }

    @JavascriptInterface
    public void over(int of) {
        post(() -> {
            if (of == turn) stop();
        });
    }

    @JavascriptInterface
    public void failed(int of, int code) {
        post(() -> {
            Log.i("dumbtv", "trailer: refused, code " + code);
            if (of != turn) return;
            if (code > 0) unfit.add(showing);
            next();
        });
    }

    @JavascriptInterface
    public void fetched() {
        post(() -> {
            ActivityManager.MemoryInfo m = memory();
            Log.i("dumbtv", "trailer: next one is ready, " + (m.availMem >> 20) + " MB free");
            // It took more than expected: from now on, one less.
            if (ahead > 0 && (m.lowMemory || m.availMem < ENOUGH)) ahead(ahead - 1);
        });
    }

    @JavascriptInterface
    public void unfit(String key, int code) {
        post(() -> {
            if (code == 5 && ahead > 1) { // not the video: the TV cannot play this many at once
                Log.i("dumbtv", "trailer: " + (ahead - 1) + " ahead is all this TV can do");
                ahead(ahead - 1);
                return;
            }
            unfit.add(key);
            preload(coming); // its title's next best
        });
    }

    /** A touch is for the preview itself (full screen), not for YouTube's page inside it. */
    @Override
    public boolean onInterceptTouchEvent(android.view.MotionEvent e) {
        return true;
    }
}
