package cz.darkwest.ellie;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Jedna ikonka grafu: prepinac Jidlo / Teplota / Leky, pamatuje si posledni. */
final class Graphs {
    private Graphs() {}

    static final String[] NAMES = {"🍼 Jídlo", "🌡️ Teplota", Entry.ICONS[Entry.MED] + " Léky"};
    static final Class<?>[] PAGES = {FoodActivity.class, TempActivity.class, MedActivity.class};

    /** Otevre graf, ve kterem byl clovek naposledy (prvne jidlo). */
    static void open(Context c) {
        int k = Look.prefs(c).getInt("graph", 0);
        if (k < 0 || k >= PAGES.length) k = 0;
        c.startActivity(new Intent(c, PAGES[k]));
    }

    /** Prepinac v horni liste: ◀ 🍼 Jidlo ▶ uprostred; zaroven si zapamatuje tento graf. */
    static void bar(final Activity a, final int current, Look look) {
        Look.prefs(a).edit().putInt("graph", current).apply();
        android.app.ActionBar ab = a.getActionBar();
        if (ab == null) return;
        float d = a.getResources().getDisplayMetrics().density;
        Context c = ab.getThemedContext(); // barvy textu podle lisy
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER);
        row.setPadding(0, 0, (int) (56 * d), 0); // vyvazit sipku zpet vlevo, at je nazev opravdu uprostred
        TextView prev = arrow(c, "◀", "Předchozí graf", d);
        TextView title = new TextView(c);
        title.setText(NAMES[current]);
        title.setTextSize(20);
        title.setGravity(Gravity.CENTER);
        title.setMinWidth((int) (140 * d));
        TextView next = arrow(c, "▶", "Další graf", d);
        prev.setOnClickListener(v -> go(a, (current + PAGES.length - 1) % PAGES.length));
        next.setOnClickListener(v -> go(a, (current + 1) % PAGES.length));
        row.addView(prev);
        row.addView(title);
        row.addView(next);
        ab.setDisplayShowTitleEnabled(false);
        ab.setDisplayShowCustomEnabled(true);
        ab.setCustomView(row, new android.app.ActionBar.LayoutParams(
                android.app.ActionBar.LayoutParams.MATCH_PARENT, android.app.ActionBar.LayoutParams.MATCH_PARENT));
    }

    private static TextView arrow(Context a, String t, String desc, float d) {
        TextView v = new TextView(a);
        v.setText(t);
        v.setTextSize(18);
        v.setGravity(Gravity.CENTER);
        v.setPadding((int) (16 * d), (int) (8 * d), (int) (16 * d), (int) (8 * d));
        v.setContentDescription(desc);
        return v;
    }

    private static void go(final Activity a, int k) {
        Look.prefs(a).edit().putInt("graph", k).apply();
        Intent i = new Intent(a, PAGES[k]).addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION);
        a.startActivity(i);
        // puvodni graf zavrit az po spusteni noveho (jinak se nekdy vratil na hlavni obrazovku)
        a.getWindow().getDecorView().postDelayed(() -> { a.finish(); a.overridePendingTransition(0, 0); }, 400);
    }
}
