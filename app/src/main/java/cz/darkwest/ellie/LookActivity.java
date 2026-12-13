package cz.darkwest.ellie;

import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Vzhled: hotove motivy a pro kazdou cast rada barevnych kolecek.
 * Klepnuti se hned pouzije (zmena je videt primo), obrazovka zustava otevrena.
 */
public class LookActivity extends Activity {
    // hezke barvy pro kazdou cast (pozadi, text, nadpisy dnu, spodni lista)
    static final int[][] PALETTES = {
            {0xFF121212, 0xFF1A1326, 0xFF0D1B2A, 0xFF10201C, 0xFF2B1B17, 0xFF263238, 0xFFFFFFFF, 0xFFFFF8E7, 0xFFF3EEFB, 0xFFEAF4FB},
            {0xFFFFFFFF, 0xFFEDEDED, 0xFFF1ECFA, 0xFFFFF3E0, 0xFFE3F2FD, 0xFF111111, 0xFF37474F, 0xFF3E2723, 0xFF311B92},
            {0xFFB39DDB, 0xFFCBB6F5, 0xFF90CAF9, 0xFF80CBC4, 0xFFA5D6A7, 0xFFFFCC80, 0xFFF48FB1, 0xFFFF8A65, 0xFF5E35B1, 0xFF1565C0},
            {0xFF1E1E1E, 0xFF241A36, 0xFF1B263B, 0xFF16302B, 0xFF3A2A25, 0xFF37474F, 0xFFF7F3FB, 0xFFFFF3D6, 0xFFE3F2FD, 0xFFFFE0EC},
    };

    @Override
    protected void onCreate(Bundle state) {
        Look.apply(this);
        super.onCreate(state);
        if (getActionBar() != null) {
            getActionBar().setDisplayHomeAsUpEnabled(true);
            getActionBar().setTitle("Vzhled");
        }
        Look look = Look.get(this);
        int current = Look.index(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(8), dp(16), dp(24));

        root.addView(label("Motiv", look));
        LinearLayout presets = new LinearLayout(this);
        presets.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            TextView t = new TextView(this);
            t.setText(Look.NAMES[i]);
            t.setTextSize(15);
            t.setGravity(Gravity.CENTER);
            t.setTextColor(look.text);
            t.setPadding(dp(6), dp(12), dp(6), dp(12));
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(dp(24));
            g.setColor(look.card);
            g.setStroke(dp(current == i ? 2 : 1), current == i ? look.header : look.divider);
            t.setBackground(g);
            t.setOnClickListener(v -> { Look.set(this, idx); changed(); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(dp(4), 0, dp(4), 0);
            presets.addView(t, lp);
        }
        root.addView(presets);

        TextView hint = new TextView(this);
        hint.setText("Nebo si vyber vlastní barvy. Klepnutím se hned použijí.");
        hint.setTextSize(14);
        hint.setTextColor(look.sub);
        hint.setPadding(dp(4), dp(20), dp(4), 0);
        root.addView(hint);

        int[] now = {look.bg, look.text, look.header, look.bar};
        for (int part = 0; part < Look.PARTS.length; part++) {
            root.addView(label(Look.PARTS[part], look));
            LinearLayout rowView = new LinearLayout(this);
            rowView.setOrientation(LinearLayout.HORIZONTAL);
            rowView.setPadding(0, 0, 0, dp(4));
            for (int c : PALETTES[part]) {
                final int fPart = part, fColor = c;
                View dot = new View(this);
                GradientDrawable g = new GradientDrawable();
                g.setShape(GradientDrawable.OVAL);
                g.setColor(c);
                boolean sel = (c | 0xFF000000) == (now[part] | 0xFF000000);
                g.setStroke(dp(sel ? 3 : 1), sel ? look.header : look.divider);
                dot.setBackground(g);
                dot.setContentDescription(Look.PARTS[part]);
                dot.setOnClickListener(v -> pick(fPart, fColor));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(40), dp(40));
                lp.setMargins(dp(4), dp(4), dp(6), dp(4));
                rowView.addView(dot, lp);
            }
            HorizontalScrollView hs = new HorizontalScrollView(this);
            hs.setHorizontalScrollBarEnabled(false);
            hs.addView(rowView);
            root.addView(hs);
        }

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(look.bg);
        sv.addView(root);
        setContentView(sv);
    }

    /** Vlastni barva: vezme aktualni vzhled, zmeni jednu cast a hned pouzije. */
    private void pick(int part, int color) {
        Look l = Look.get(this);
        int[] cur = {l.bg, l.text, l.header, l.bar};
        cur[part] = color;
        for (int i = 0; i < cur.length; i++) Look.setPart(this, i, cur[i]);
        Look.set(this, Look.CUSTOM);
        changed();
    }

    private void changed() {
        Look.prefs(this).edit().putLong("stamp", System.currentTimeMillis()).apply();
        recreate();
    }

    private TextView label(String s, Look look) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(15);
        t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        t.setTextColor(look.header);
        t.setPadding(dp(4), dp(18), dp(4), dp(4));
        return t;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) { finish(); return true; }
        return super.onOptionsItemSelected(item);
    }

    int dp(int v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }
}
