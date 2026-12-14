package cz.darkwest.ellie;

import android.app.Activity;
import android.app.DatePickerDialog;
import android.content.ClipboardManager;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MenuItem;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/** Import rucne psanych poznamek: vlozit text, zvolit den posledniho zapisu, zkontrolovat nahled, importovat. */
public class ImportActivity extends Activity {
    private Look look;
    private EditText input;
    private Button dateBtn, go;
    private TextView preview;
    private final Calendar lastDay = Calendar.getInstance();
    private boolean dateChosen = false;
    private android.widget.CheckBox replace;
    private ImportParser.Result result;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable update = this::update;

    @Override
    protected void onCreate(Bundle state) {
        Look.apply(this);
        super.onCreate(state);
        if (getActionBar() != null) {
            getActionBar().setDisplayHomeAsUpEnabled(true);
            getActionBar().setTitle("Import poznámek");
        }
        look = Look.get(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(12), dp(16), dp(24));

        TextView help = text("Vlož poznámky tak, jak je máš (česky i rusky). Rozpozná se K = krmení (lahvička), P = přebalení, "
                + "teplota, čůrání, kakání, koupání, léky (BioGaia, Paralen, Nurofen, Oko), ml mléka a Nutrilonu. "
                + "Dny se poznají podle řádků s datem (např. 24.09) a podle přechodu přes půlnoc.", 14, look.sub);
        root.addView(help);

        input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setMinLines(5);
        input.setMaxLines(9);
        input.setGravity(Gravity.TOP);
        input.setTextSize(14);
        input.setTextColor(look.text);
        input.setHint("K 12:00 30 ml Nutrilon\nP 13:25 teplota 36,8\n…");
        input.setVerticalScrollBarEnabled(true);
        input.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(Editable e) { handler.removeCallbacks(update); handler.postDelayed(update, 300); }
        });
        root.addView(input, new LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT));

        Button paste = new Button(this);
        paste.setText("Vložit ze schránky");
        paste.setAllCaps(false);
        paste.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip().getItemCount() > 0) {
                CharSequence t = cm.getPrimaryClip().getItemAt(0).coerceToText(this);
                input.setText(t);
            } else Toast.makeText(this, "Schránka je prázdná.", Toast.LENGTH_SHORT).show();
        });
        root.addView(paste);

        root.addView(text("Poslední den v poznámkách (s daty v textu se nastaví sám):", 14, look.sub));
        dateBtn = new Button(this);
        dateBtn.setAllCaps(false);
        dateBtn.setOnClickListener(v -> new DatePickerDialog(this, (dp, y, m, d) -> {
            lastDay.set(y, m, d);
            dateChosen = true;
            update();
        }, lastDay.get(Calendar.YEAR), lastDay.get(Calendar.MONTH), lastDay.get(Calendar.DAY_OF_MONTH)).show());
        root.addView(dateBtn);

        preview = text("", 14, look.text);
        preview.setPadding(dp(12), dp(10), dp(12), dp(10));
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(10));
        g.setColor(look.card);
        preview.setBackground(g);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(10), 0, dp(10));
        root.addView(preview, lp);

        replace = new android.widget.CheckBox(this);
        replace.setText("Nahradit dosavadní zápisy v těchto dnech (opraví zdvojené zápisy z dřívějšího importu)");
        replace.setTextColor(look.text);
        replace.setTextSize(14);
        replace.setOnCheckedChangeListener((b, on) -> update());
        root.addView(replace);

        go = new Button(this);
        go.setAllCaps(false);
        go.setTextSize(16);
        go.setTypeface(Typeface.DEFAULT_BOLD);
        go.setOnClickListener(v -> doImport());
        root.addView(go);

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(look.bg);
        sv.addView(root);
        setContentView(sv);
        getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN
                | android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);

        if (BuildConfig.DEBUG && getIntent().getBooleanExtra("demo", false)) {
            try (java.io.InputStream in = new java.io.FileInputStream(new java.io.File(getFilesDir(), "import.txt"))) {
                input.setText(Updater.readAll(in));
            } catch (Exception ignored) {}
        }
        update();
    }

    private void update() {
        result = ImportParser.parse(input.getText().toString());
        if (!dateChosen && !result.anchors.isEmpty()) {
            // v textu jsou data: posledni den = datum posledniho radku s datem + zbyvajici dny
            ImportParser.Anchor a = result.anchors.get(result.anchors.size() - 1);
            Calendar now = Calendar.getInstance();
            int year = now.get(Calendar.YEAR);
            if (a.month - 1 > now.get(Calendar.MONTH)) year--; // datum "z budoucna" = loni
            lastDay.clear();
            lastDay.set(year, a.month - 1, a.dom, 12, 0, 0);
            lastDay.add(Calendar.DAY_OF_YEAR, result.lastDay() - a.day);
        } else if (!dateChosen && !result.items.isEmpty()) {
            // vychozi: posledni zapis je dnes, pokud jeho cas uz probehl, jinak vcera
            Calendar now = Calendar.getInstance();
            int nowMin = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE);
            lastDay.setTimeInMillis(now.getTimeInMillis());
            if (result.items.get(result.items.size() - 1).minute > nowMin) lastDay.add(Calendar.DAY_OF_YEAR, -1);
        }
        SimpleDateFormat f = new SimpleDateFormat("EEEE d. M. yyyy", MainActivity.CS);
        dateBtn.setText(f.format(lastDay.getTime()));

        if (result.items.isEmpty()) {
            preview.setText(input.length() == 0 ? "Náhled se ukáže po vložení textu." : "V textu jsem nenašel žádný čas (např. 13:45).");
            go.setEnabled(false);
            go.setText("Importovat");
            return;
        }
        List<Entry> list = entries();
        int[] cnt = new int[Entry.ICONS.length];
        for (Entry e : list) cnt[e.type]++;
        StringBuilder b = new StringBuilder();
        SimpleDateFormat d = new SimpleDateFormat("d. M.", MainActivity.CS);
        b.append("Rozpoznáno ").append(result.days()).append(" dní: ")
                .append(d.format(list.get(0).time)).append(" až ").append(d.format(list.get(list.size() - 1).time)).append("\n");
        for (int t = 0; t < cnt.length; t++)
            if (cnt[t] > 0) b.append(Entry.ICONS[t]).append(" ").append(Entry.NAMES[t]).append(": ").append(cnt[t]).append("×\n");
        // prvni a posledni den pro kontrolu
        b.append("\nPrvní den:\n").append(dayText(list, list.get(0).time));
        if (result.days() > 1) b.append("\nPoslední den:\n").append(dayText(list, list.get(list.size() - 1).time));
        if (!result.skipped.isEmpty()) {
            b.append("\nNerozpoznané řádky (přeskočí se):\n");
            for (int i = 0; i < Math.min(5, result.skipped.size()); i++) b.append("• ").append(result.skipped.get(i)).append("\n");
        }
        b.append(replace.isChecked() ? "\nZápisy v těchto dnech se nahradí importem." : "\nExistující zápisy zůstanou, stejné se nezdvojí.");
        preview.setText(b.toString().trim());
        go.setEnabled(true);
        go.setText("Importovat " + list.size() + " zápisů");
    }

    private String dayText(List<Entry> list, long t) {
        String key = MainActivity.dayKey(t);
        StringBuilder b = new StringBuilder();
        int n = 0;
        for (Entry e : list) {
            if (!MainActivity.dayKey(e.time).equals(key)) continue;
            if (n++ >= 8) { b.append("  …\n"); break; }
            b.append("  ").append(MainActivity.time(e.time)).append(" ").append(e.icon()).append(" ").append(e.text).append("\n");
        }
        return b.toString();
    }

    /** Polozky z poznamek -> zaznamy s datem (posledni den = zvolene datum). */
    private List<Entry> entries() {
        List<Entry> out = new ArrayList<>();
        int last = result.lastDay();
        int seq = 0;
        for (ImportParser.Item it : result.items) {
            Calendar c = (Calendar) lastDay.clone();
            c.add(Calendar.DAY_OF_YEAR, it.day - last);
            c.set(Calendar.HOUR_OF_DAY, it.minute / 60);
            c.set(Calendar.MINUTE, it.minute % 60);
            c.set(Calendar.SECOND, 0);
            c.set(Calendar.MILLISECOND, 0);
            out.add(new Entry(c.getTimeInMillis(), it.type, it.text));
        }
        java.util.Collections.sort(out, (a, b) -> Long.compare(a.time, b.time));
        return out;
    }

    private void doImport() {
        List<Entry> list = entries();
        int added = replace.isChecked() ? new Store(this).replaceDays(Store.toJson(list)) : new Store(this).addAll(list);
        // ikonky, ktere import pouzil, zapnout dole
        android.content.SharedPreferences.Editor ed = Look.prefs(this).edit();
        for (Entry e : list) Bar.enable(this, e.type);
        ed.putLong("stamp", System.currentTimeMillis()).commit();
        Toast.makeText(this, added == 0 ? "Všechny zápisy už v aplikaci jsou." : "Importováno zápisů: " + added, Toast.LENGTH_LONG).show();
        finish();
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) { finish(); return true; }
        return super.onOptionsItemSelected(item);
    }

    private TextView text(String s, int size, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setPadding(0, dp(6), 0, dp(4));
        return t;
    }

    int dp(int v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }
}
