package cz.darkwest.ellie;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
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

    /** Prepinac nahore v grafu; zaroven si zapamatuje tento graf. */
    static View tabs(final Activity a, final int current, Look look) {
        Look.prefs(a).edit().putInt("graph", current).apply();
        float d = a.getResources().getDisplayMetrics().density;
        LinearLayout row = new LinearLayout(a);
        row.setPadding((int) (12 * d), (int) (8 * d), (int) (12 * d), (int) (4 * d));
        for (int i = 0; i < NAMES.length; i++) {
            final int k = i;
            TextView t = new TextView(a);
            t.setText(NAMES[i]);
            t.setTextSize(15);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, (int) (8 * d), 0, (int) (8 * d));
            t.setContentDescription("Graf " + NAMES[i].substring(NAMES[i].indexOf(' ') + 1));
            boolean on = i == current;
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(18 * d);
            g.setColor(on ? look.header : 0);
            g.setStroke((int) d, on ? look.header : look.sub);
            t.setBackground(g);
            t.setTextColor(on ? (Look.isLight(look.header) ? 0xFF111111 : 0xFFFFFFFF) : look.text);
            if (!on) t.setOnClickListener(v -> {
                Look.prefs(a).edit().putInt("graph", k).apply();
                a.startActivity(new Intent(a, PAGES[k]));
                a.overridePendingTransition(0, 0);
                a.finish();
                a.overridePendingTransition(0, 0);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(i == 0 ? 0 : (int) (3 * d), 0, i == NAMES.length - 1 ? 0 : (int) (3 * d), 0);
            row.addView(t, lp);
        }
        return row;
    }
}
