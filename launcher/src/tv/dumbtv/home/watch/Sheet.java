package tv.dumbtv.home.watch;

import android.annotation.SuppressLint;
import android.content.Context;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.AbsoluteSizeSpan;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Every filter on one screen: what to filter by, its choices, and what is left, live. */
@SuppressLint("ViewConstructor")
final class Sheet extends FrameLayout {
    private static final String[] NAMES = {"Genres", "Themes", "Years", "Length", "Rating", "Countries", "Languages", "Where to watch", "Settings"};
    private static final int TOP = 72;
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT, MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private final Filters filters;
    private final Set<Filters.Choice> languages = new LinkedHashSet<>();
    private final Column names, body, side;
    private final Chip[] name = new Chip[NAMES.length];
    private final TextView count;
    private final Chip see, clear;
    private final Wall wall;
    private int at = -1;
    private int asked;
    private final Runnable ask = this::ask;

    Sheet(Context c, Filters filters, int margin, int width, int page, Runnable close) {
        super(c);
        this.filters = filters;
        for (Filters.Choice l : Filters.LANGUAGES) {
            for (String code : l.movie.split("\\|")) if (Prefs.languages().contains(code)) languages.add(l);
        }
        setBackgroundColor(page);
        setClickable(true); // nothing behind it answers a finger

        names = new Column(c, d -> d == FOCUS_RIGHT ? first() : null);
        body = new Column(c, d -> d == FOCUS_LEFT ? name[at] : d == FOCUS_RIGHT ? see() : null);
        side = new Column(c, d -> d == FOCUS_LEFT ? first() : null);
        for (int i = 0; i < NAMES.length; i++) {
            int n = i;
            name[i] = new Chip(c, Chip.BLOCK, "", () -> {
                if (at != n) show(n);
                else if (!isInTouchMode()) first().requestFocus();
            });
            name[i].setOnFocusChangeListener((v, has) -> {
                if (has) show(n);
            });
            names.addView(name[i], line(MATCH, U.px(40), i == NAMES.length - 1 ? 10 : 1));
        }
        clear = new Chip(c, Chip.BLOCK, Words.t("Clear all"), () -> {
            filters.clear();
            int now = at;
            at = -1;
            show(now);
            changed();
            name[now].requestFocus();
        });
        names.addView(clear, line(MATCH, U.px(30), 1));
        LayoutParams l = new LayoutParams(U.px(176), WRAP, Gravity.LEFT | Gravity.TOP);
        l.topMargin = U.px(TOP);
        l.leftMargin = margin - U.px(12);
        addView(names, l);

        int right = U.px(268), from = margin + U.px(196);
        LayoutParams b = new LayoutParams(width - from - right - margin - U.px(34), WRAP, Gravity.LEFT | Gravity.TOP);
        b.topMargin = U.px(TOP + 5); // the first choice level with the first name
        b.width = Math.min(b.width, U.px(470));
        b.leftMargin = from;
        addView(body, b);

        count = U.style(new TextView(c), 25, U.INK, U.LIGHT);
        count.setMaxLines(2);
        count.setLineSpacing(U.px(3), 1);
        count.setGravity(Gravity.TOP);
        side.addView(count, line(MATCH, U.px(66), 0));
        see = new Chip(c, Chip.OPTION, Words.t("Show them"), close);
        Column.LayoutParams s = line(WRAP, WRAP, 8);
        s.leftMargin = -U.px(3);
        side.addView(see, s);
        wall = new Wall(c, page);
        Column.LayoutParams w = new Column.LayoutParams(MATCH, 0, 1);
        w.topMargin = U.px(14);
        side.addView(wall, w);
        LayoutParams r = new LayoutParams(right, MATCH, Gravity.RIGHT);
        r.rightMargin = margin;
        r.topMargin = U.px(TOP);
        addView(side, r);
        show(0);
        ask();
    }

    void begin() {
        name[at].requestFocus();
    }

    private Column.LayoutParams line(int w, int h, int top) {
        Column.LayoutParams l = new Column.LayoutParams(w, h);
        l.topMargin = U.px(top);
        return l;
    }

    private View see() {
        return see.getVisibility() == VISIBLE ? see : null;
    }

    /** Where the remote lands among the choices: in the first group, on the chosen one, else the first. */
    private View first() {
        View any = null;
        ViewGroup group = body;
        for (int i = body.getChildCount() - 1; i >= 0; i--) {
            if (body.getChildAt(i) instanceof Flow) group = (Flow) body.getChildAt(i);
        }
        for (View v : focusables(group)) {
            if (v.isSelected()) return v;
            if (any == null) any = v;
        }
        return any;
    }

    private static List<View> focusables(ViewGroup g) {
        List<View> out = new ArrayList<>();
        for (int i = 0; i < g.getChildCount(); i++) {
            View v = g.getChildAt(i);
            if (v instanceof Chip) out.add(v);
            else if (v instanceof ViewGroup) out.addAll(focusables((ViewGroup) v));
        }
        return out;
    }

    private void show(int n) {
        if (at == n) return;
        at = n;
        body.removeAllViews();
        switch (n) {
            case 0: genres(); break;
            case 1: several(Filters.THEMES, filters.themes); break;
            case 2: years(); break;
            case 3: lengths(); break;
            case 4: ratings(); break;
            case 5: several(Filters.COUNTRIES, filters.countries); break;
            case 6: languages(); break;
            case 7: services(); break;
            default: settings(); break;
        }
        body.setAlpha(0);
        body.animate().alpha(1).setDuration(160).start();
        label();
    }

    /** The names on the left, each with what it is set to. */
    private void label() {
        String[] now = {Tmdb.join(Filters.labels(filters.genres), filters.anyGenre ? Words.t(" or ") : " + "),
                Tmdb.join(Filters.labels(filters.themes), ", "), filters.years() ? filters.yearsLabel() : "", length(),
                filters.rating == null ? "" : Filters.ratingLabel(filters.rating),
                Tmdb.join(Filters.labels(filters.countries), ", "), Tmdb.join(Filters.labels(languages), ", "),
                Tmdb.join(filters.names(), ", "), ""};
        for (int i = 0; i < NAMES.length; i++) {
            String called = Words.t(NAMES[i]);
            SpannableString s = new SpannableString(now[i].isEmpty() ? called : called + "\n" + now[i]);
            if (!now[i].isEmpty()) s.setSpan(new AbsoluteSizeSpan(U.px(9.5f)), called.length(), s.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            name[i].setText(s);
            name[i].on(i == at);
        }
        clear.setVisibility(filters.active() ? VISIBLE : INVISIBLE);
    }

    private String length() {
        List<String> l = new ArrayList<>();
        if (filters.length != null && filters.kind != 2) l.add(filters.length.label());
        if (filters.episodes != null && filters.kind != 1) l.add(filters.episodes.label());
        return Tmdb.join(l, ", ");
    }

    private void changed() {
        label();
        removeCallbacks(ask);
        postDelayed(ask, 160);
    }

    private void ask() {
        int me = ++asked;
        Tmdb.left(filters, n -> {
            if (me != asked) return; // changed again since
            if (n == null) {
                count.setText(Words.t("TMDB does not answer"));
                return;
            }
            List<String> parts = new ArrayList<>();
            if (n.films > 0) parts.add(number(n.films, "1 film", "%,d films"));
            if (n.series > 0) parts.add(number(n.series, "1 series", "%,d series"));
            count.setText(parts.isEmpty() ? Words.t("Nothing matches") : Tmdb.join(parts, "\n"));
            see.setVisibility(parts.isEmpty() ? INVISIBLE : VISIBLE);
            wall.set(n.titles);
        });
    }

    private static String number(int n, String one, String many) {
        return n == 1 ? Words.t(one) : (n > 20000 ? "> " : "") + Words.f(many, Math.min(n, 20000));
    }

    // ---- The choices ----

    private void note(String text) {
        TextView t = U.style(new TextView(getContext()), 10.5f, U.SOFT, U.REGULAR);
        t.setText(text);
        t.setLineSpacing(U.px(3), 1);
        body.addView(t, line(MATCH, WRAP, body.getChildCount() == 0 ? 0 : 18));
        ((ViewGroup.MarginLayoutParams) t.getLayoutParams()).bottomMargin = U.px(5);
        ((ViewGroup.MarginLayoutParams) t.getLayoutParams()).leftMargin = U.px(4);
    }

    private Flow flow() {
        Flow f = new Flow(getContext());
        body.addView(f, line(MATCH, WRAP, 0));
        return f;
    }

    private void several(Filters.Choice[] all, Set<Filters.Choice> chosen) {
        Flow f = flow();
        for (Filters.Choice c : all) {
            Chip[] chip = new Chip[1];
            chip[0] = new Chip(getContext(), Chip.OPTION, c.label(), () -> {
                if (!chosen.remove(c)) chosen.add(c);
                chip[0].on(chosen.contains(c));
                changed();
            }).on(chosen.contains(c));
            f.addView(chip[0]);
        }
    }

    private static List<String> words(String... en) {
        List<String> out = new ArrayList<>();
        for (String s : en) out.add(Words.t(s));
        return out;
    }

    private interface Pick<T> {
        void pick(T value);
    }

    /** One of several; {@code optional}: choosing the chosen one again lets go of it. */
    private <T> void one(List<T> values, List<String> labels, T now, boolean optional, Pick<T> pick) {
        Flow f = flow();
        List<Chip> chips = new ArrayList<>();
        for (int i = 0; i < values.size(); i++) {
            T v = values.get(i);
            Chip[] me = new Chip[1];
            me[0] = new Chip(getContext(), Chip.OPTION, labels.get(i), () -> {
                boolean on = !me[0].isSelected() || !optional;
                for (Chip c : chips) c.on(false);
                me[0].on(on);
                pick.pick(on ? v : null);
                changed();
            }).on(v.equals(now));
            chips.add(me[0]);
            f.addView(me[0]);
        }
    }

    private void one(Filters.Choice[] all, Filters.Choice now, Pick<Filters.Choice> pick) {
        List<String> labels = new ArrayList<>();
        for (Filters.Choice c : all) labels.add(c.label());
        one(Arrays.asList(all), labels, now, true, pick);
    }

    private void genres() {
        several(Filters.GENRES, filters.genres);
        note(Words.t("If you pick several"));
        one(Arrays.asList(false, true), words("All of them at once", "Any of them"), filters.anyGenre, false,
                any -> filters.anyGenre = any);
    }

    private void years() {
        int now = Filters.LAST_YEAR;
        int[][] spans = {{Filters.FIRST_YEAR, now}, {now, now}, {now - 4, now}, {2010, 2019}, {2000, 2009}, {1990, 1999},
                {1980, 1989}, {1970, 1979}, {Filters.FIRST_YEAR, 1969}};
        String[] labels = {"Any year", "" + now, "Last 5 years", "2010s", "2000s", "90s", "80s", "70s", Words.f("Before %s", "1970")};
        Flow f = flow();
        List<Chip> quick = new ArrayList<>();
        Chip from = new Chip(getContext(), Chip.OPTION, "", null), to = new Chip(getContext(), Chip.OPTION, "", null);
        Runnable update = () -> {
            from.setText(filters.from == Filters.FIRST_YEAR ? Words.t("The start") : Words.f("From %s", "" + filters.from));
            to.setText(filters.to == now ? Words.t("Today") : Words.f("To %s", "" + filters.to));
            for (int i = 0; i < spans.length; i++) quick.get(i).on(filters.from == spans[i][0] && filters.to == spans[i][1]);
        };
        for (int i = 0; i < spans.length; i++) {
            int[] span = spans[i];
            quick.add(new Chip(getContext(), Chip.OPTION, Words.t(labels[i]), () -> {
                filters.from = span[0];
                filters.to = span[1];
                update.run();
                changed();
            }));
            f.addView(quick.get(i));
        }
        note(Words.t("To the year, with left and right"));
        Flow exact = flow();
        from.steps(by -> {
            // From the very start, the first step goes somewhere useful rather than to 1921.
            int y = filters.from == Filters.FIRST_YEAR ? Math.min(filters.to, by > 0 ? 1980 : now) : filters.from + by;
            filters.from = Math.max(Filters.FIRST_YEAR, Math.min(now, y));
            filters.to = Math.max(filters.to, filters.from);
            update.run();
            changed();
        });
        to.steps(by -> {
            filters.to = Math.max(Filters.FIRST_YEAR, Math.min(now, filters.to + by));
            filters.from = Math.min(filters.from, filters.to);
            update.run();
            changed();
        });
        exact.addView(from);
        exact.addView(to);
        update.run();
    }

    private void lengths() {
        if (filters.kind != 2) {
            if (filters.kind != 1) note(Words.t("Films"));
            one(Filters.LENGTHS, filters.length, c -> filters.length = c);
        }
        if (filters.kind != 1) {
            if (filters.kind != 2) note(Words.t("Series"));
            one(Filters.EPISODES, filters.episodes, c -> filters.episodes = c);
        }
    }

    private void ratings() {
        List<String> labels = new ArrayList<>();
        for (String r : Filters.RATINGS) labels.add(Filters.ratingLabel(r));
        one(Arrays.asList(Filters.RATINGS), labels, filters.rating, true, r -> filters.rating = r);
    }

    /** Kept from one evening to the next: "Clear all" leaves it alone. */
    private void languages() {
        Flow f = flow();
        List<Chip> chips = new ArrayList<>();
        Chip any = new Chip(getContext(), Chip.OPTION, Words.t("Any language"), () -> {
            languages.clear();
            spoken(chips);
        });
        chips.add(any);
        f.addView(any);
        for (Filters.Choice l : Filters.LANGUAGES) {
            Chip chip = new Chip(getContext(), Chip.OPTION, l.label(), () -> {
                if (!languages.remove(l)) languages.add(l);
                spoken(chips);
            });
            chips.add(chip);
            f.addView(chip);
        }
        light(chips);
        note(Words.t("The language a film or series was made in. Kept until you change it; a country picked under Countries goes first."));
    }

    private void spoken(List<Chip> chips) {
        List<String> codes = new ArrayList<>();
        for (Filters.Choice l : languages) codes.add(l.movie);
        Prefs.languages(codes);
        light(chips);
        changed();
    }

    private void light(List<Chip> chips) {
        chips.get(0).on(languages.isEmpty());
        for (int i = 0; i < Filters.LANGUAGES.length; i++) chips.get(i + 1).on(languages.contains(Filters.LANGUAGES[i]));
    }

    private void services() {
        Flow f = flow();
        for (Open.Service o : Open.SERVICES) {
            Chip[] me = new Chip[1];
            me[0] = new Chip(getContext(), Chip.OPTION, o.name, () -> {
                if (!filters.services.remove(o)) filters.services.add(o);
                me[0].on(filters.services.contains(o));
                changed();
            }).on(filters.services.contains(o));
            f.addView(me[0]);
        }
        note(Words.t("Whose streaming offers?"));
        one(Arrays.asList("FR", "BE", "CH", "LU", "PT"), words("France", "Belgium", "Switzerland", "Luxembourg", "Portugal"),
                Prefs.region(), false, Prefs::region);
    }

    private void settings() {
        note(Words.t("OK on a title opens"));
        one(Arrays.asList(false, true), words("Your app, else Stremio", "Always Stremio"), Prefs.stremioFirst(), false, Prefs::stremioFirst);
        note(Words.t("Trailers, when nothing is pressed"));
        one(Arrays.asList(Prefs.FULL, Prefs.PLACE, Prefs.NONE), words("Take the whole screen", "Stay in their place", "None, pictures only"),
                Prefs.trailers(), false, Prefs::trailers);
        note(Words.t("Films and pictures: TMDB. Where they stream: JustWatch. Trailers: YouTube, under its terms of service (youtube.com/t/terms). "
                + "This product uses the TMDB API but is not endorsed or certified by TMDB."));
    }
}
