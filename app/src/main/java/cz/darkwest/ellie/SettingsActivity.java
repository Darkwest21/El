package cz.darkwest.ellie;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

/** Nastaveni: skupiny Prehledy, Vzhled, Zapisy, Aplikace. */
public class SettingsActivity extends Activity {
    static final int PICK_BACKUP = 41;
    private Look look;

    @Override
    protected void onCreate(Bundle state) {
        Look.apply(this);
        super.onCreate(state);
        if (getActionBar() != null) {
            getActionBar().setDisplayHomeAsUpEnabled(true);
            getActionBar().setTitle("Nastavení");
        }
        build();
        if (BuildConfig.DEBUG && getIntent().getBooleanExtra("icons", false)) chooseIcons();
    }

    @Override
    protected void onResume() {
        super.onResume();
        build(); // napr. po zmene barev
    }

    private void build() {
        look = Look.get(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(0, 0, 0, dp(24));

        LinearLayout c = group(root, "Přehledy");
        row(c, "🍼", "Graf jídla", null, v -> startActivity(new Intent(this, FoodActivity.class)));
        row(c, "🌡️", "Graf teploty", null, v -> startActivity(new Intent(this, TempActivity.class)));

        c = group(root, "Vzhled");
        Switch sw = new Switch(this);
        sw.setChecked(Look.night(this));
        sw.setClickable(false);
        View night = row(c, "🌙", "Noční režim", "tlumený jas, větší tlačítka", null);
        ((LinearLayout) night).addView(sw);
        night.setOnClickListener(v -> { Look.setNight(this, !Look.night(this)); recreate(); });
        row(c, "🎨", "Barvy", Look.NAMES[Look.index(this)], v -> startActivity(new Intent(this, LookActivity.class)));
        StringBuilder icons = new StringBuilder();
        for (int t : MainActivity.barTypes(this)) icons.append(Entry.ICONS[t]).append(" ");
        row(c, "🧷", "Ikonky dole", icons.toString().trim(), v -> chooseIcons());

        c = group(root, "Zápisy");
        row(c, "📥", "Importovat poznámky", null, v -> startActivity(new Intent(this, ImportActivity.class)));
        row(c, "♻️", "Obnovit ze zálohy", null, v -> restore());

        c = group(root, "Aplikace");
        row(c, "⬇️", "Zkontrolovat aktualizace", "verze " + BuildConfig.VERSION_NAME, v -> UpdateFlow.checkLoud(this));

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(look.bg);
        sv.addView(root);
        setContentView(sv);
    }

    private LinearLayout group(LinearLayout root, String title) {
        TextView t = new TextView(this);
        t.setText(title.toUpperCase(MainActivity.CS));
        t.setTextColor(look.header);
        t.setTextSize(13);
        t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        t.setLetterSpacing(0.04f);
        t.setPadding(dp(22), dp(18), dp(22), dp(6));
        root.addView(t);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(14));
        g.setColor(look.card);
        card.setBackground(g);
        card.setClipToOutline(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(12), 0, dp(12), 0);
        root.addView(card, lp);
        return card;
    }

    private View row(LinearLayout card, String icon, String title, String sub, View.OnClickListener click) {
        if (card.getChildCount() > 0) {
            View line = new View(this);
            line.setBackgroundColor(look.divider);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(1));
            lp.setMargins(dp(62), 0, 0, 0);
            card.addView(line, lp);
        }
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(12), dp(14), dp(12));
        row.setMinimumHeight(dp(56));
        TypedValue tv = new TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
        row.setForeground(getDrawable(tv.resourceId));

        TextView ic = new TextView(this);
        ic.setText(icon);
        ic.setTextSize(18);
        ic.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(10));
        g.setColor(Look.mix(look.card, look.header, 0.18f));
        ic.setBackground(g);
        row.addView(ic, new LinearLayout.LayoutParams(dp(36), dp(36)));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(dp(14), 0, dp(8), 0);
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(16);
        t.setTextColor(look.text);
        texts.addView(t);
        if (sub != null && !sub.isEmpty()) {
            TextView s = new TextView(this);
            s.setText(sub);
            s.setTextSize(13);
            s.setTextColor(look.sub);
            texts.addView(s);
        }
        row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (click != null) {
            TextView chev = new TextView(this);
            chev.setText("›");
            chev.setTextSize(22);
            chev.setTextColor(look.sub);
            row.addView(chev);
            row.setOnClickListener(click);
        }
        card.addView(row);
        return row;
    }

    /** Zapnuti volitelnych ikonek dole. */
    private void chooseIcons() {
        String[] names = new String[Entry.EXTRAS.length];
        boolean[] on = new boolean[Entry.EXTRAS.length];
        for (int i = 0; i < names.length; i++) {
            int t = Entry.EXTRAS[i];
            names[i] = Entry.ICONS[t] + "  " + Entry.NAMES[t];
            on[i] = Look.prefs(this).getBoolean("extra_" + t, false);
        }
        new AlertDialog.Builder(this)
                .setTitle("Další ikonky dole")
                .setMultiChoiceItems(names, on, (d, i, checked) -> on[i] = checked)
                .setPositiveButton("Uložit", (d, w) -> {
                    android.content.SharedPreferences.Editor ed = Look.prefs(this).edit();
                    for (int i = 0; i < on.length; i++) ed.putBoolean("extra_" + Entry.EXTRAS[i], on[i]);
                    ed.putLong("stamp", System.currentTimeMillis()).commit();
                    build();
                })
                .setNegativeButton("Zrušit", null)
                .show();
    }

    /** Vybere soubor zalohy (Download/Ellie/ellie-zaloha.json) a prida z nej chybejici zapisy. */
    private void restore() {
        new AlertDialog.Builder(this)
                .setTitle("Obnovit zápisy")
                .setMessage("Ellie si zápisy po každé změně sama zálohuje do složky Stažené soubory → Ellie (ellie-zaloha.json). "
                        + "Vyber tento soubor a chybějící zápisy se doplní. Nic se nesmaže.")
                .setPositiveButton("Vybrat soubor", (d, w) -> {
                    Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                    i.addCategory(Intent.CATEGORY_OPENABLE);
                    i.setType("*/*");
                    try { startActivityForResult(i, PICK_BACKUP); } catch (Exception e) {
                        Toast.makeText(this, "Nejde otevřít výběr souboru.", Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton("Zrušit", null)
                .show();
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != PICK_BACKUP || res != RESULT_OK || data == null || data.getData() == null) return;
        String msg;
        try (java.io.InputStream in = getContentResolver().openInputStream(data.getData())) {
            int n = new Store(this).merge(Updater.readAll(in));
            msg = n < 0 ? "Tohle není záloha Ellie." : n == 0 ? "Všechny zápisy už v aplikaci jsou." : "Obnoveno zápisů: " + n;
        } catch (Exception e) {
            msg = "Soubor se nepodařilo přečíst.";
        }
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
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
