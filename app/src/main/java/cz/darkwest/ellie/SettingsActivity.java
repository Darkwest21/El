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

/** Nastaveni jako panel zespodu: nahore rychla tlacitka (grafy, nocni rezim), pod tim seznam. */
public class SettingsActivity extends Activity {
    static final int PICK_BACKUP = 41, SAVE_BACKUP = 42;
    private Look look;

    @Override
    protected void onCreate(Bundle state) {
        look = Look.get(this);
        setTheme(Look.isLight(look.bg) ? R.style.Sheet_Light : R.style.Sheet);
        super.onCreate(state);
        setFinishOnTouchOutside(true);
        android.view.Window w = getWindow();
        w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        w.setGravity(Gravity.BOTTOM);
        w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0));
        w.addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        w.setDimAmount(0.6f);
        w.setWindowAnimations(android.R.style.Animation_InputMethod);
        build();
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
        root.setPadding(0, dp(10), 0, dp(14));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(look.card == look.bg ? look.bar : Look.mix(look.bg, look.text, 0.07f));
        float r = dp(22);
        bg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        root.setBackground(bg);

        View grab = new View(this);
        GradientDrawable gg = new GradientDrawable();
        gg.setCornerRadius(dp(2));
        gg.setColor(look.sub);
        grab.setBackground(gg);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(dp(40), dp(4));
        glp.gravity = Gravity.CENTER_HORIZONTAL;
        glp.setMargins(0, 0, 0, dp(10));
        root.addView(grab, glp);

        // rychla tlacitka
        LinearLayout chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        chips.setPadding(dp(12), 0, dp(12), dp(12));
        chip(chips, "🍼", "Graf jídla", false, v -> startActivity(new Intent(this, FoodActivity.class)));
        chip(chips, "🌡️", "Teplota", false, v -> startActivity(new Intent(this, TempActivity.class)));
        chip(chips, Entry.ICONS[Entry.MED], "Léky", false, v -> startActivity(new Intent(this, MedActivity.class)));
        boolean night = Look.night(this);
        chip(chips, night ? "☀️" : "🌙", night ? "Denní" : "Noční", night, v -> {
            Look.setNight(this, !Look.night(this));
            finish();
        });
        root.addView(chips);

        View line = new View(this);
        line.setBackgroundColor(look.divider);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(-1, dp(1));
        llp.setMargins(dp(18), 0, dp(18), dp(4));
        root.addView(line, llp);

        row(root, "🎨", "Barvy", Look.NAMES[Look.index(this)], v -> startActivity(new Intent(this, LookActivity.class)));
        StringBuilder icons = new StringBuilder();
        for (int t : MainActivity.barTypes(this)) icons.append(Entry.ICONS[t]).append(" ");
        row(root, "🩲", "Ikonky dole", icons.toString().trim(), v -> startActivity(new Intent(this, IconsActivity.class)));
        row(root, "💾", "Zálohy", "zálohovat, obnovit, import poznámek", v -> backups());
        row(root, "⬇️", "Aktualizace", "verze " + BuildConfig.VERSION_NAME, v -> UpdateFlow.checkLoud(this));
        View del = row(root, "🗑️", "Smazat všechny zápisy", null, v -> deleteAll());
        ((TextView) ((LinearLayout) del.getTag()).getChildAt(0)).setTextColor(0xFFE57373);
        setContentView(root);
    }

    private void chip(LinearLayout parent, String icon, String label, boolean on, View.OnClickListener click) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER);
        c.setPadding(dp(4), dp(12), dp(4), dp(12));
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(16));
        g.setColor(on ? look.header : Look.mix(look.card, look.header, 0.18f));
        c.setBackground(g);
        TypedValue tv = new TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
        c.setForeground(getDrawable(tv.resourceId));
        TextView i = new TextView(this);
        i.setText(icon);
        i.setTextSize(24);
        i.setGravity(Gravity.CENTER);
        c.addView(i);
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextSize(13);
        t.setGravity(Gravity.CENTER);
        t.setTextColor(on ? (Look.isLight(look.header) ? 0xFF111111 : 0xFFFFFFFF) : look.text);
        c.addView(t);
        c.setContentDescription(label);
        c.setOnClickListener(click);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(dp(4), 0, dp(4), 0);
        parent.addView(c, lp);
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
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(18), dp(9), dp(18), dp(9));
        row.setMinimumHeight(dp(52));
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
        row.setTag(texts);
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

    private boolean replace;

    /** Zalohy: ulozit zalohu, obnovit ze zalohy, importovat textove poznamky. */
    private void backups() {
        String[] items = {"💾  Zálohovat (uložit soubor)", "♻️  Obnovit ze zálohy", "📥  Importovat poznámky (text)"};
        new AlertDialog.Builder(this)
                .setTitle("Zálohy")
                .setItems(items, (d, w) -> {
                    if (w == 0) saveBackup();
                    else if (w == 1) restore();
                    else startActivity(new Intent(this, ImportActivity.class));
                })
                .setNegativeButton("Zavřít", null)
                .show();
    }

    private void saveBackup() {
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("application/json");
        String day = new java.text.SimpleDateFormat("yyyy-MM-dd", MainActivity.CS).format(new java.util.Date());
        i.putExtra(Intent.EXTRA_TITLE, "ellie-zaloha-" + day + ".json");
        try { startActivityForResult(i, SAVE_BACKUP); } catch (Exception e) {
            Toast.makeText(this, "Nejde otevřít ukládání souboru.", Toast.LENGTH_LONG).show();
        }
    }

    /** Smazat vse: dvakrat potvrdit, podruhe cervene. */
    private void deleteAll() {
        new AlertDialog.Builder(this)
                .setTitle("Smazat všechno?")
                .setMessage("Chcete smazat všechny zápisy? Potom můžete importovat poznámky nebo obnovit zálohu načisto.")
                .setPositiveButton("Ano", (d, w) -> {
                    AlertDialog a = new AlertDialog.Builder(this)
                            .setTitle("Opravdu?")
                            .setMessage("Všechny zápisy se nenávratně smažou.")
                            .setPositiveButton("Opravdu smazat", (d2, w2) -> {
                                new Store(this).deleteAll();
                                Look.prefs(this).edit().putLong("stamp", System.currentTimeMillis()).commit();
                                Toast.makeText(this, "Všechny zápisy jsou smazané.", Toast.LENGTH_LONG).show();
                                finish();
                            })
                            .setNegativeButton("Ne", null)
                            .create();
                    a.setOnShowListener(x -> {
                        a.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(0xFFE53935);
                        TextView t = a.findViewById(android.R.id.message);
                        if (t != null) t.setTextColor(0xFFE53935);
                    });
                    a.show();
                })
                .setNegativeButton("Ne", null)
                .show();
    }

    /** Vybere soubor zalohy (Download/Ellie/ellie-zaloha.json): bud doplni chybejici zapisy, nebo nahradi obdobi zalohy. */
    private void restore() {
        new AlertDialog.Builder(this)
                .setTitle("Obnovit zápisy")
                .setMessage("Vyber soubor se zálohou (Stažené soubory → Ellie).\n\n"
                        + "Doplnit: přidá jen chybějící zápisy, nic se nesmaže.\n\n"
                        + "Nahradit: zápisy ve dnech, které záloha obsahuje, se smažou a nahradí zálohou "
                        + "(opraví zdvojené zápisy). Dny mimo zálohu zůstanou.")
                .setPositiveButton("Doplnit", (d, w) -> pick(false))
                .setNeutralButton("Nahradit", (d, w) -> pick(true))
                .setNegativeButton("Zrušit", null)
                .show();
    }

    private void pick(boolean replace) {
        this.replace = replace;
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        try { startActivityForResult(i, PICK_BACKUP); } catch (Exception e) {
            Toast.makeText(this, "Nejde otevřít výběr souboru.", Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        if (req == SAVE_BACKUP) {
            java.util.List<Entry> list = new Store(this).load();
            String m;
            try (java.io.OutputStream out = getContentResolver().openOutputStream(data.getData(), "wt")) {
                out.write(Store.toJson(list).getBytes(java.nio.charset.StandardCharsets.UTF_8));
                m = "Záloha uložena (" + list.size() + " zápisů).";
            } catch (Exception e) {
                m = "Zálohu se nepodařilo uložit.";
            }
            Toast.makeText(this, m, Toast.LENGTH_LONG).show();
            return;
        }
        if (req != PICK_BACKUP) return;
        String msg;
        try (java.io.InputStream in = getContentResolver().openInputStream(data.getData())) {
            String json = Updater.readAll(in);
            if (replace) {
                int n = new Store(this).replaceDays(json);
                msg = n < 0 ? "Tohle není záloha Ellie." : "Nahrazeno, zápisů ze zálohy: " + n;
            } else {
                int n = new Store(this).merge(json);
                msg = n < 0 ? "Tohle není záloha Ellie." : n == 0 ? "Všechny zápisy už v aplikaci jsou." : "Obnoveno zápisů: " + n;
            }
            if (replace) for (Entry e : Store.parse(json)) Bar.enable(this, e.type);
            Look.prefs(this).edit().putLong("stamp", System.currentTimeMillis()).commit();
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
