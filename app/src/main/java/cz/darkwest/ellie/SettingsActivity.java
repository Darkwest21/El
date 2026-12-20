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
        row(root, "🔔", "Upozornění na léky", Reminders.soundName(this) + " · hlasitost " + Reminders.volume(this) + " %"
                + (Reminders.repeat(this) ? " · opakovat po " + Reminders.repeatMin(this) + " min" : ""), v -> notifications());
        row(root, "💾", "Zálohy", "zálohovat, obnovit, import poznámek", v -> backups());
        row(root, "📶", "Synchronizace (Wi-Fi)", Sync.status(this), v -> sync());
        row(root, "⬇️", "Aktualizace", "verze " + BuildConfig.VERSION_NAME, v -> UpdateFlow.checkLoud(this));
        View del = row(root, "🗑️", "Smazat všechny zápisy", null, v -> deleteAll());
        ((TextView) ((LinearLayout) del.getTag()).getChildAt(0)).setTextColor(0xFFE57373);
        setContentView(root);
        if (BuildConfig.DEBUG && getIntent().getBooleanExtra("notif", false)) {
            getIntent().removeExtra("notif");
            getWindow().getDecorView().postDelayed(this::notifications, 300);
        }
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

    /** Sparovani s druhym telefonem a synchronizace pres stejnou Wi-Fi. */
    private void sync() {
        final boolean paired = Sync.paired(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(6), dp(18), dp(6));
        TextView info = syncText("📶 Oba telefony musí být na stejné Wi-Fi. Nic nejde přes internet.", 14, look.sub);
        box.addView(info);
        final AlertDialog[] dlg = new AlertDialog[1];
        if (!paired) {
            LinearLayout a = syncCard(box, "Telefon A (tvůj)");
            a.addView(syncText("1. Klepni a ukáže se kód.", 14, look.text));
            a.addView(syncButton("Ukázat kód tohoto telefonu", true, v -> {
                dlg[0].dismiss();
                String code = Sync.newCode();
                Sync.pair(this, code);
                Sync.get(this).start(null); // at nas druhy telefon najde, zatimco se kod opisuje
                TextView big = syncText(code, 34, look.text);
                big.setTypeface(android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.BOLD);
                big.setGravity(Gravity.CENTER);
                big.setPadding(0, dp(16), 0, dp(8));
                big.setContentDescription("Kód " + code);
                LinearLayout cb = new LinearLayout(this);
                cb.setOrientation(LinearLayout.VERTICAL);
                cb.setPadding(dp(18), dp(4), dp(18), 0);
                cb.addView(big);
                cb.addView(syncText("Na druhém telefonu otevři ⚙ → Synchronizace → „Zadat kód z druhého telefonu“ a opiš tento kód. "
                        + "Nech toto okno otevřené, dokud to neopíše.", 14, look.sub));
                new AlertDialog.Builder(this)
                        .setTitle("Kód tohoto telefonu")
                        .setView(cb)
                        .setPositiveButton("Hotovo", (d2, w2) -> build())
                        .setCancelable(false)
                        .show();
            }));
            LinearLayout b = syncCard(box, "Telefon B (druhý)");
            b.addView(syncText("2. Klepni a opiš kód z telefonu A.", 14, look.text));
            b.addView(syncButton("Zadat kód z druhého telefonu", false, v -> { dlg[0].dismiss(); enterCode(); }));
            LinearLayout c = syncCard(box, "3. Hotovo");
            c.addView(syncText("Pak se zápisy synchronizují samy každý den ve 20:00, když jsou oba telefony na stejné Wi-Fi. Aplikace nemusí být otevřená.", 14, look.sub));
        } else {
            LinearLayout c = syncCard(box, "✓ Spárováno");
            c.addView(syncText(Sync.status(this), 15, look.text));
            String le = Sync.lastError(this);
            if (le != null) c.addView(syncText("Poslední chyba: " + le, 13, 0xFFE07070));
            c.addView(syncText("Synchronizuje se samo každý den ve 20:00, když jsou oba telefony na stejné Wi-Fi. Aplikace nemusí být otevřená.\n\n„Synchronizovat teď“ funguje, když je na druhém telefonu Ellie otevřená.", 14, look.sub));
            c.addView(syncButton("Synchronizovat teď", true, v -> {
                dlg[0].dismiss();
                Toast.makeText(this, "Hledám druhý telefon…", Toast.LENGTH_SHORT).show();
                Sync.get(this).syncNow((n, err) -> {
                    Toast.makeText(getApplicationContext(), err != null ? err
                            : n == 0 ? "Hotovo, vše už bylo stejné." : "Hotovo, změn: " + n, Toast.LENGTH_LONG).show();
                    Look.prefs(this).edit().putLong("stamp", System.currentTimeMillis()).commit();
                    build();
                });
            }));
            TextView un = syncButton("Zrušit spárování", false, v -> new AlertDialog.Builder(this)
                    .setMessage("Zrušit spárování s druhým telefonem? Zápisy zůstanou.")
                    .setPositiveButton("Zrušit spárování", (d2, w2) -> { Sync.unpair(this); dlg[0].dismiss(); build(); })
                    .setNegativeButton("Ne", null)
                    .show());
            un.setTextColor(0xFFE05555);
            c.addView(un);
        }
        ScrollView sv = new ScrollView(this);
        sv.addView(box);
        dlg[0] = new AlertDialog.Builder(this)
                .setTitle("Synchronizace přes Wi-Fi")
                .setView(sv)
                .setNegativeButton("Zavřít", null)
                .show();
    }

    private LinearLayout syncCard(LinearLayout box, String title) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(14));
        g.setColor(Look.mix(look.card, look.text, 0.07f));
        c.setBackground(g);
        c.setPadding(dp(14), dp(10), dp(14), dp(12));
        TextView t = syncText(title, 15, look.header);
        t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        c.addView(t);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(10), 0, 0);
        box.addView(c, lp);
        return c;
    }

    private TextView syncText(String text, int size, int color) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setPadding(0, dp(3), 0, dp(3));
        return t;
    }

    private TextView syncButton(String text, boolean solid, View.OnClickListener click) {
        TextView b = new TextView(this);
        b.setText(text);
        b.setTextSize(15);
        b.setGravity(Gravity.CENTER);
        b.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        b.setPadding(dp(12), dp(12), dp(12), dp(12));
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(24));
        if (solid) {
            g.setColor(look.header);
            b.setTextColor(Look.isLight(look.header) ? 0xFF111111 : 0xFFFFFFFF);
        } else {
            g.setColor(0);
            g.setStroke(dp(1), look.header);
            b.setTextColor(look.text);
        }
        b.setBackground(g);
        b.setContentDescription(text);
        b.setOnClickListener(click);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(8), 0, 0);
        b.setLayoutParams(lp);
        return b;
    }

    private void enterCode() {
        android.widget.EditText in = new android.widget.EditText(this);
        in.setHint("např. K7QM-3WZD");
        in.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
                | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        android.widget.FrameLayout box = new android.widget.FrameLayout(this);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        box.addView(in);
        new AlertDialog.Builder(this)
                .setTitle("Kód z druhého telefonu")
                .setView(box)
                .setPositiveButton("Spárovat", (d, w) -> {
                    if (Sync.pair(this, in.getText().toString())) {
                        Toast.makeText(this, "Spárováno. Synchronizuji…", Toast.LENGTH_SHORT).show();
                        Sync.get(this).syncNow((n, err) -> {
                            Toast.makeText(getApplicationContext(), err != null ? err
                                    : "Synchronizováno, změn: " + n, Toast.LENGTH_LONG).show();
                            Look.prefs(this).edit().putLong("stamp", System.currentTimeMillis()).commit();
                        });
                        build();
                    } else {
                        Toast.makeText(this, "Kód má 8 znaků (např. K7QM-3WZD).", Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton("Zrušit", null)
                .show();
    }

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

    static final int PICK_SOUND = 77;

    /** Nastaveni upozorneni: zvuk, hlasitost, vibrace, opakovani a odlozeni. */
    private void notifications() {
        final android.content.SharedPreferences p = Look.prefs(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(22), dp(8), dp(22), 0);

        android.widget.Button sound = new android.widget.Button(this);
        sound.setAllCaps(false);
        sound.setText("🎵  Zvuk: " + Reminders.soundName(this));
        sound.setOnClickListener(v -> {
            Intent i = new Intent(android.media.RingtoneManager.ACTION_RINGTONE_PICKER);
            i.putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_TYPE, android.media.RingtoneManager.TYPE_ALL);
            i.putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_TITLE, "Zvuk upozornění");
            i.putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true);
            i.putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true);
            String cur = Reminders.soundUri(this);
            i.putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, cur.isEmpty() ? null : android.net.Uri.parse(cur));
            pickingSound = true;
            if (notifDialog != null) notifDialog.dismiss();
            try { startActivityForResult(i, PICK_SOUND); }
            catch (Exception e) { Toast.makeText(this, "Výběr zvuku tu není k dispozici.", Toast.LENGTH_LONG).show(); }
        });
        box.addView(sound);

        final TextView volLbl = label("Hlasitost: " + Reminders.volume(this) + " %");
        box.addView(volLbl);
        android.widget.SeekBar vol = new android.widget.SeekBar(this);
        vol.setMax(100);
        vol.setProgress(Reminders.volume(this));
        vol.setContentDescription("Hlasitost");
        vol.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(android.widget.SeekBar s, int v, boolean user) {
                volLbl.setText("Hlasitost: " + v + " %");
                p.edit().putInt("n_vol", v).apply();
            }
            public void onStartTrackingTouch(android.widget.SeekBar s) { }
            public void onStopTrackingTouch(android.widget.SeekBar s) { Reminders.alert(SettingsActivity.this, null); }
        });
        box.addView(vol);
        android.widget.Button test = new android.widget.Button(this);
        test.setAllCaps(false);
        test.setText("▶  Vyzkoušet");
        test.setOnClickListener(v -> Reminders.alert(this, null));
        box.addView(test);

        final android.widget.CheckBox vib = new android.widget.CheckBox(this);
        vib.setText("Vibrovat");
        vib.setTextColor(look.text);
        vib.setChecked(Reminders.vibrate(this));
        vib.setOnCheckedChangeListener((b, on) -> p.edit().putBoolean("n_vib", on).apply());
        box.addView(vib);

        final android.widget.CheckBox rep = new android.widget.CheckBox(this);
        rep.setText("Opakovat, dokud dávku nepotvrdím");
        rep.setTextColor(look.text);
        rep.setChecked(Reminders.repeat(this));
        box.addView(rep);
        final android.widget.EditText repMin = minutes(Reminders.repeatMin(this), "Opakovat po minutách");
        final LinearLayout repRow = minutesRow("   znovu za ", repMin, " min");
        repRow.setVisibility(rep.isChecked() ? View.VISIBLE : View.GONE);
        rep.setOnCheckedChangeListener((b, on) -> { p.edit().putBoolean("n_rep", on).apply(); repRow.setVisibility(on ? View.VISIBLE : View.GONE); });
        box.addView(repRow);

        final android.widget.EditText snooze = minutes(Reminders.snoozeMin(this), "Odložit o minut");
        box.addView(minutesRow("Tlačítko Odložit o ", snooze, " min"));

        TextView note = label("Každá dávka má vlastní upozornění s tlačítky ✓ Podáno a Odložit. Dávky nastavené na druhém telefonu přijdou vždy potichu (🔇). Zvuk všech upozornění vypneš reproduktorem nahoře na hlavní obrazovce.");
        note.setTextSize(13);
        box.addView(note);

        ScrollView sv = new ScrollView(this);
        sv.addView(box);
        notifDialog = new AlertDialog.Builder(this)
                .setTitle("🔔  Upozornění na léky")
                .setView(sv)
                .setPositiveButton("Hotovo", null)
                .setOnDismissListener(d -> {
                    p.edit().putInt("n_rep_min", Math.max(1, num(repMin, 5)))
                            .putInt("n_snooze", Math.max(1, num(snooze, 10))).apply();
                    notifDialog = null;
                    Reminders.schedule(this);
                    if (!pickingSound && !isFinishing()) build();
                })
                .create();
        notifDialog.show();
    }

    private AlertDialog notifDialog;
    private boolean pickingSound;

    private TextView label(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextColor(look.text);
        t.setPadding(0, dp(10), 0, dp(2));
        return t;
    }

    private android.widget.EditText minutes(int v, String desc) {
        android.widget.EditText e = new android.widget.EditText(this);
        e.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        e.setText(String.valueOf(v));
        e.setSelectAllOnFocus(true);
        e.setGravity(Gravity.CENTER);
        e.setMinWidth(dp(56));
        e.setContentDescription(desc);
        e.setTextColor(look.text);
        return e;
    }

    private LinearLayout minutesRow(String before, android.widget.EditText e, String after) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        TextView a = label(before), b = label(after);
        a.setPadding(0, 0, 0, 0);
        b.setPadding(0, 0, 0, 0);
        r.addView(a);
        r.addView(e);
        r.addView(b);
        return r;
    }

    private static int num(android.widget.EditText e, int def) {
        try { return Integer.parseInt(e.getText().toString().trim()); } catch (Exception x) { return def; }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == PICK_SOUND) {
            if (res == RESULT_OK && data != null) {
                android.net.Uri u = data.getParcelableExtra(android.media.RingtoneManager.EXTRA_RINGTONE_PICKED_URI);
                Look.prefs(this).edit().putString("n_sound", u == null ? "" : u.toString()).apply();
            }
            pickingSound = false;
            notifications();
            return;
        }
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
