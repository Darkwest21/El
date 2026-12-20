package cz.darkwest.ellie;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {
    static final Locale CS = new Locale("cs", "CZ");

    private Store store;
    private Look look;
    private float big = 1f; // nocni rezim = vetsi pismo
    private long lookStamp;
    private TextView profTitle, profPrev, profNext;
    private boolean switching;
    private List<Entry> entries;
    private final List<Object> rows = new ArrayList<>(); // String = nadpis dne, Entry = radek
    private Adapter adapter;
    private ListView list;
    private TextView since;
    private LinearLayout undoBar;
    private Entry removed;
    private final Runnable hideUndo = () -> { if (undoBar != null) undoBar.setVisibility(View.GONE); removed = null; };
    private final Runnable tick = new Runnable() { public void run() {
        updateSince();
        if (store != null) { // nastala dalsi davka opakovaneho leku -> novy radek
            List<Entry> l = store.load();
            if (Meds.extend(l, System.currentTimeMillis())) { store.save(l); refresh(); }
        }
        handler.postDelayed(this, 30000);
    } };
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable midnight = () -> { refresh(); scheduleMidnight(); };
    private static boolean updateChecked = false;

    @Override
    protected void onCreate(Bundle state) {
        if (BuildConfig.DEBUG && getIntent().hasExtra("look")) Look.set(this, getIntent().getIntExtra("look", 0));
        if (BuildConfig.DEBUG && getIntent().hasExtra("night")) Look.setNight(this, getIntent().getBooleanExtra("night", false));
        if (BuildConfig.DEBUG && getIntent().hasExtra("extras"))
            Bar.save(this, getIntent().getBooleanExtra("extras", false)
                    ? java.util.Arrays.asList(0, 8, 1, 9, 2, 4, 6, 3) : java.util.Arrays.asList(0, 1, 2, 3));
        Look.apply(this);
        super.onCreate(state);
        look = Look.get(this);
        lookStamp = Look.prefs(this).getLong("stamp", 0);
        store = new Store(this);
        if (!Look.prefs(this).getBoolean("med_bar", false)) { // jednou: ikonka leku dole pro vsechny
            Look.prefs(this).edit().putBoolean("med_bar", true).commit();
            if (!BuildConfig.DEBUG || !getIntent().hasExtra("extras")) Bar.enable(this, Entry.MED);
        }
        if (getActionBar() != null) {
            int fg = Look.night(this) ? look.text : 0xFFFFFFFF;
            LinearLayout bar = new LinearLayout(this);
            bar.setGravity(Gravity.CENTER_VERTICAL);
            profPrev = arrow("◀", "Předchozí profil", fg, -1);
            profNext = arrow("▶", "Další profil", fg, 1);
            profTitle = new TextView(this);
            profTitle.setTextSize(20);
            profTitle.setTextColor(fg);
            profTitle.setSingleLine(true);
            profTitle.setPadding(dp(6), dp(8), dp(6), dp(8));
            profTitle.setContentDescription("Profil");
            profTitle.setOnClickListener(v -> v.animate().scaleX(0.88f).scaleY(0.88f).setDuration(90)
                    .withEndAction(() -> v.animate().scaleX(1f).scaleY(1f).setDuration(140)
                            .withEndAction(this::profiles).start()).start());
            bar.addView(profPrev);
            bar.addView(profTitle);
            bar.addView(profNext);
            getActionBar().setDisplayShowTitleEnabled(false);
            getActionBar().setDisplayShowCustomEnabled(true);
            getActionBar().setCustomView(bar);
            showProfileTitle();
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(look.bg);
        boolean night = Look.night(this);
        big = night ? 1.25f : 1f;
        if (night) { // utlumeny jas jen v teto aplikaci
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.screenBrightness = 0.03f;
            getWindow().setAttributes(lp);
        }

        // cas od posledniho krmeni
        since = new TextView(this);
        since.setTextSize(night ? 20 : 15);
        since.setTextColor(look.text);
        since.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        since.setPadding(dp(16), dp(8), dp(16), dp(8));
        since.setBackgroundColor(look.card);
        root.addView(since);

        list = new ListView(this);
        list.setDivider(new ColorDrawable(look.divider));
        list.setDividerHeight(1);
        list.setClipToPadding(false);
        list.setPadding(0, dp(4), 0, dp(12));
        adapter = new Adapter();
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, v, pos, id) -> {
            Object o = rows.get(pos);
            if (o instanceof Entry) edit((Entry) o);
        });
        list.setOnItemLongClickListener((p, v, pos, id) -> {
            Object o = rows.get(pos);
            if (!(o instanceof Entry)) return false;
            final int at = pos;
            Entry e = (Entry) o;
            if (e.type == Entry.MED && e.rep > 0) { deleteMed(at, e); return true; }
            AlertDialog del = new AlertDialog.Builder(this)
                    .setTitle(e.icon() + "  Smazat záznam?")
                    .setMessage(time(e.time) + "  " + e.text)
                    .setPositiveButton("Smazat", (dd, w) -> swipeDelete(at))
                    .setNegativeButton("Zrušit", null)
                    .create();
            del.setOnShowListener(x -> del.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(0xFFEF5350));
            del.show();
            return true;
        });
        root.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        View line = new View(this);
        line.setBackgroundColor(look.divider);
        root.addView(line, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));

        // lista "Zaznam smazan · ZPET"
        undoBar = new LinearLayout(this);
        undoBar.setOrientation(LinearLayout.HORIZONTAL);
        undoBar.setGravity(Gravity.CENTER_VERTICAL);
        undoBar.setBackgroundColor(look.card);
        undoBar.setPadding(dp(16), 0, dp(4), 0);
        TextView undoText = new TextView(this);
        undoText.setText("Záznam smazán");
        undoText.setTextColor(look.text);
        undoText.setTextSize(15);
        undoBar.addView(undoText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button undo = new Button(this, null, android.R.attr.borderlessButtonStyle);
        undo.setText("Zpět");
        undo.setTextColor(look.header);
        undo.setTextSize(16);
        undo.setOnClickListener(v -> undoDelete());
        undoBar.addView(undo);
        undoBar.setVisibility(View.GONE);
        root.addView(undoBar);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setBackgroundColor(look.bar);
        for (int i : barTypes()) {
            final int type = i;
            Button b = new Button(this, null, android.R.attr.borderlessButtonStyle);
            b.setText(Entry.ICONS[i]);
            b.setContentDescription(Entry.NAMES[i]);
            b.setAllCaps(false);
            b.setTextSize((barTypes().size() > 5 ? 24 : 30) * big);
            b.setPadding(0, dp(night ? 18 : 10), 0, dp(night ? 18 : 10));
            b.setOnClickListener(v -> write(type, null));
            b.setOnLongClickListener(v -> { startActivity(new Intent(this, IconsActivity.class)); return true; });
            bar.addView(b, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        root.addView(bar);
        setContentView(root);
        if (BuildConfig.DEBUG) testHooks();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (Look.prefs(this).getLong("stamp", 0) != lookStamp) { recreate(); return; }
        refresh();
        scrollToEnd();
        scheduleMidnight();
        handler.removeCallbacks(tick);
        handler.post(tick);
        Sync.get(this).listen(this::synced); // jen poslouchat; synchronizuje se denne ve 20:00 nebo tlacitkem
        DailySync.schedule(this);
        showSyncSummary();
        if (!updateChecked && !BuildConfig.DEBUG) {
            updateChecked = true;
            UpdateFlow.checkQuietly(this);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(midnight);
        handler.removeCallbacks(tick);
        Sync.get(this).pause();
    }

    /** Ikonky dole: zakladni, zapnute volitelne a nakonec poznamka. */
    private List<Integer> barTypes() { return barTypes(this); }

    static List<Integer> barTypes(android.content.Context c) { return Bar.get(c); }

    /** Nahore: jak dlouho od posledniho krmeni (lahvicka nebo kojeni). */
    private void updateSince() {
        if (entries == null) return;
        long now = System.currentTimeMillis();
        Entry last = null;
        for (Entry e : entries) if (e.isFeeding() && e.time <= now && (last == null || e.time >= last.time)) last = e;
        if (last == null) { since.setVisibility(View.GONE); return; }
        long min = (now - last.time) / 60000;
        String ago = min < 1 ? "právě teď" : min < 60 ? "před " + min + " min"
                : "před " + (min / 60) + " h" + (min % 60 > 0 ? " " + (min % 60) + " min" : "");
        String what = last.text == null || last.text.isEmpty() ? "" : " · " + last.text;
        since.setText(last.icon() + "  " + ago + "   (" + time(last.time) + what + ")");
        since.setVisibility(View.VISIBLE);
    }

    private void swipeDelete(int pos) {
        if (pos < 0 || pos >= rows.size() || !(rows.get(pos) instanceof Entry)) return;
        Entry e = (Entry) rows.get(pos);
        entries = store.load(); // cerstvy stav (mezitim mohla probehnout synchronizace)
        removeKey(e.key());
        store.save(entries);
        removed = e;
        refresh();
        undoBar.setVisibility(View.VISIBLE);
        handler.removeCallbacks(hideUndo);
        handler.postDelayed(hideUndo, 6000);
    }

    private void undoDelete() {
        if (removed == null) return;
        entries = store.load();
        for (Entry x : entries) if (x.key().equals(removed.key())) { removed = null; break; }
        if (removed != null) entries.add(removed);
        java.util.Collections.sort(entries, (a, b) -> Long.compare(a.time, b.time));
        store.save(entries);
        removed = null;
        handler.removeCallbacks(hideUndo);
        undoBar.setVisibility(View.GONE);
        refresh();
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        boolean mute = Reminders.muted(this);
        MenuItem snd = menu.add(0, 4, 0, mute ? "Zapnout zvuk upozornění" : "Vypnout zvuk upozornění");
        snd.setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
        TextView sb = new TextView(this);
        sb.setText(mute ? "🔇" : "🔊");
        sb.setTextSize(22);
        sb.setGravity(Gravity.CENTER);
        sb.setPadding(dp(8), 0, dp(8), 0);
        sb.setContentDescription(mute ? "Zvuk upozornění vypnutý" : "Zvuk upozornění zapnutý");
        sb.setOnClickListener(v -> toggleSound());
        snd.setActionView(sb);
        MenuItem n = menu.add(0, 3, 0, Look.night(this) ? "Denní režim" : "Noční režim");
        n.setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
        n.setActionView(nightButton());
        menu.add(0, 2, 0, "\u2699\uFE0F")
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
        menu.add(0, 1, 1, "O aplikaci").setIcon(android.R.drawable.ic_menu_info_details)
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == 1) { startActivity(new Intent(this, InfoActivity.class)); return true; }
        if (item.getItemId() == 2) { settings(); return true; }
        if (item.getItemId() == 3) { Look.setNight(this, !Look.night(this)); recreate(); return true; }
        return super.onOptionsItemSelected(item);
    }

    /** Reproduktor nahore: zapne/vypne zvuk upozorneni, kratce ukaze text. */
    private void toggleSound() {
        boolean mute = !Reminders.muted(this);
        Look.prefs(this).edit().putBoolean("n_mute", mute).apply();
        android.widget.Toast.makeText(this, mute ? "Zvukové upozornění vypnuto" : "Zvukové upozornění zapnuto",
                android.widget.Toast.LENGTH_SHORT).show();
        invalidateOptionsMenu();
        refresh();
    }

    /** Velke tlacitko nocniho rezimu. V noci jasne slunce na zlutem kruhu, aby slo najit i za ostreho svetla. */
    private View nightButton() {
        boolean night = Look.night(this);
        TextView b = new TextView(this);
        b.setText(night ? "\u2600\uFE0F" : "\uD83C\uDF19");
        b.setTextSize(night ? 30 : 26);
        b.setGravity(Gravity.CENTER);
        b.setContentDescription(night ? "Denní režim" : "Noční režim");
        int size = dp(night ? 52 : 48);
        if (night) {
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(0xFFFFE04A);
            g.setStroke(dp(3), 0xFFFFFFFF);
            b.setBackground(g);
        }
        b.setLayoutParams(new ViewGroup.LayoutParams(size, size));
        b.setOnClickListener(v -> { Look.setNight(this, !Look.night(this)); recreate(); });
        FrameLayout f = new FrameLayout(this);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(size, size, Gravity.CENTER);
        lp.setMargins(dp(4), 0, dp(4), 0);
        f.addView(b, lp);
        return f;
    }

    private void settings() {
        startActivity(new Intent(this, SettingsActivity.class));
    }

    /** Jen v testovaci (debug) verzi: ukazkova data a prime otevreni obrazovek pro screenshoty. */
    private void testHooks() {
        Intent i = getIntent();
        if (i.hasExtra("demo") && store.load().isEmpty()) {
            List<Entry> d = new ArrayList<>();
            long day = 24L * 3600 * 1000, now = System.currentTimeMillis();
            Calendar c = Calendar.getInstance();
            c.set(Calendar.HOUR_OF_DAY, 7); c.set(Calendar.MINUTE, 30);
            long y = c.getTimeInMillis() - day;
            d.add(new Entry(y, 0, "120 ml"));
            d.add(new Entry(y + 2 * 3600000L, 1, ""));
            d.add(new Entry(y + 3 * 3600000L, 0, "140 ml"));
            d.add(new Entry(y + 5 * 3600000L, 2, "37,1 °C"));
            d.add(new Entry(y + 6 * 3600000L, 3, "Spala 2 hodiny"));
            d.add(new Entry(now - 3 * 3600000L, 0, "130 ml"));
            d.add(new Entry(now - 2 * 3600000L, 0, "110 ml"));
            d.add(new Entry(now - 3600000L, 1, "hodně"));
            for (int k = 4; k >= 1; k--) {
                d.add(new Entry(c.getTimeInMillis() - k * day + 3 * 3600000L, 2, String.format(CS, "%.1f °C", 36.6 + (4 - k) * 0.5)));
                d.add(new Entry(c.getTimeInMillis() - k * day + 12 * 3600000L, 2, String.format(CS, "%.1f °C", 37.0 + (4 - k) * 0.4)));
            }
            d.add(new Entry(now - 150 * 60000L, 6, "Nurofen 2,5 ml"));
            Entry due = new Entry(now - 10 * 60000L, Entry.MED, "Paralen · ½");
            due.plan = 1; due.rep = 480;
            d.add(due);
            Entry done = new Entry(now - 600 * 60000L, Entry.MED, "Paralen · ½");
            done.plan = 2; done.rep = 480;
            d.add(done);
            d.add(new Entry(now - 100 * 60000L, Entry.SOLID, "mrkev 80 g"));
            d.add(new Entry(y + 4 * 3600000L, Entry.SOLID, "banán 60 g"));
            java.util.Collections.sort(d, (a, b) -> Long.compare(a.time, b.time));
            store.save(d);
            if (Profiles.all(this).size() == 1) { Profiles.add(this, "Kvído"); Profiles.setActive(this, 0); }
        }
        String screen = i.getStringExtra("screen");
        // jen jednou: po recreate() se uz znovu neotevira ani neprepisuje demo
        i.removeExtra("screen");
        i.removeExtra("demo");
        if ("look".equals(screen)) startActivity(new Intent(this, LookActivity.class));
        else if ("info".equals(screen)) startActivity(new Intent(this, InfoActivity.class));
        else if ("bug".equals(screen)) startActivity(new Intent(this, InfoActivity.class).putExtra("bug", true));
        else if ("new".equals(screen)) list.post(() -> write(0, null));
        else if ("edit".equals(screen)) list.postDelayed(() -> { if (entries != null && !entries.isEmpty()) edit(entries.get(entries.size() - 1)); }, 500);
        else if ("settings".equals(screen)) list.postDelayed(this::settings, 800);
        else if ("food".equals(screen)) startActivity(new Intent(this, FoodActivity.class));
        else if ("import".equals(screen)) startActivity(new Intent(this, ImportActivity.class).putExtra("demo", true));
        else if ("temp".equals(screen)) startActivity(new Intent(this, TempActivity.class));
        else if ("med".equals(screen)) startActivity(new Intent(this, MedActivity.class));
        else if ("med_new".equals(screen)) list.post(() -> write(Entry.MED, null));
        else if ("notif".equals(screen)) startActivity(new Intent(this, SettingsActivity.class).putExtra("notif", true));
        else if ("medtest".equals(screen)) { // lek zadany zpetne: pred 2 h 5 min, kazdou hodinu
            long t0 = System.currentTimeMillis() - 125 * 60000L;
            MedRep r = new MedRep(); r.from = t0 - t0 % 60000;
            addMed("Doxyhexal · 1/4", t0 - t0 % 60000, 60, r);
        }
        else if ("profiles".equals(screen)) list.postDelayed(this::profiles, 500);
        else if ("icons".equals(screen)) startActivity(new Intent(this, IconsActivity.class));
    }

    /** Hned po pulnoci znovu sestavi seznam, aby se objevil nadpis noveho dne. */
    private void scheduleMidnight() {
        handler.removeCallbacks(midnight);
        Calendar c = Calendar.getInstance();
        c.add(Calendar.DAY_OF_YEAR, 1);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 1);
        c.set(Calendar.MILLISECOND, 0);
        handler.postDelayed(midnight, c.getTimeInMillis() - System.currentTimeMillis());
    }

    /** Okno pro psani noveho zaznamu (cas = ted). */
    private void write(int type, Entry unused) {
        final EditText input = textField(type, "");
        final int[] kind = {type};
        // datum a cas: predvyplnene (dnes, ted), jdou hned zmenit klepnutim
        final long[] picked = {-1};
        final boolean[] dateSet = {false};
        final TextView dateChip = chip(), clock = chip();
        dateChip.setContentDescription("Změnit datum");
        clock.setContentDescription("Změnit čas");
        final Runnable showClock = () -> {
            long t = picked[0] < 0 ? System.currentTimeMillis() : picked[0];
            String day = dayKey(t).equals(dayKey(System.currentTimeMillis())) ? "Dnes"
                    : new SimpleDateFormat("EE d. M.", CS).format(new Date(t));
            dateChip.setText("📅  " + day);
            clock.setText("🕐  " + time(t));
        };
        showClock.run();
        dateChip.setOnClickListener(v -> {
            Calendar c = Calendar.getInstance();
            if (picked[0] >= 0) c.setTimeInMillis(picked[0]);
            new DatePickerDialog(this, (dp, y, m, day) -> {
                Calendar n = Calendar.getInstance();
                if (picked[0] >= 0) n.setTimeInMillis(picked[0]);
                n.set(y, m, day);
                n.set(Calendar.SECOND, 0);
                n.set(Calendar.MILLISECOND, 0);
                picked[0] = n.getTimeInMillis();
                dateSet[0] = true;
                showClock.run();
                if (timeChanged != null) timeChanged.run();
            }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show();
        });
        clock.setOnClickListener(v -> {
            Calendar c = Calendar.getInstance();
            if (picked[0] >= 0) c.setTimeInMillis(picked[0]);
            new TimePickerDialog(this, (tp, h, min) -> {
                Calendar n = Calendar.getInstance();
                if (picked[0] >= 0) n.setTimeInMillis(picked[0]);
                n.set(Calendar.HOUR_OF_DAY, h);
                n.set(Calendar.MINUTE, min);
                n.set(Calendar.SECOND, 0);
                n.set(Calendar.MILLISECOND, 0);
                // budouci cas bez zvoleneho data = vcera (napr. zapis po pulnoci)
                if (!dateSet[0] && n.getTimeInMillis() > System.currentTimeMillis() + 60000) n.add(Calendar.DAY_OF_YEAR, -1);
                picked[0] = n.getTimeInMillis();
                showClock.run();
                if (timeChanged != null) timeChanged.run();
            }, c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), true).show();
        });
        LinearLayout when = new LinearLayout(this);
        when.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        wl.setMargins(0, 0, dp(4), 0);
        when.addView(dateChip, wl);
        LinearLayout.LayoutParams wl2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        wl2.setMargins(dp(4), 0, 0, 0);
        when.addView(clock, wl2);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        if (type == Entry.MILK) box.addView(kindRow(kind, input));
        box.addView(input);
        final int[] unit = {Meds.KS};
        final double[] amount = {1};
        final MedRep mr = new MedRep();
        if (type == Entry.MED) box.addView(card(medExtras(unit, amount)));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.setMargins(0, dp(8), 0, 0);
        box.addView(when, clp);
        Runnable fromFollows = null;
        if (type == Entry.MED) {
            mr.from = picked[0] < 0 ? System.currentTimeMillis() : picked[0];
            fromFollows = repeatSection(box, mr);
        }
        final Runnable follow = fromFollows;
        View content = box;
        if (type == Entry.MED) { // dlouhe okno leku: posouvat
            android.widget.ScrollView scroll = new android.widget.ScrollView(this);
            scroll.addView(box);
            content = scroll;
        }
        final AlertDialog d = new AlertDialog.Builder(this)
                .setCustomTitle(dialogTitle(type))
                .setView(content)
                .create();
        final Buttons btn = new Buttons(d, box, null);
        final Runnable save = () -> {
            if (type != Entry.MED) { add(kind[0], input.getText().toString(), picked[0]); return; }
            String t = input.getText().toString().trim();
            t = (t.isEmpty() ? "Lék" : t) + " · " + Meds.dose(unit[0], amount[0]);
            mr.read();
            addMed(t, picked[0], mr.on ? mr.rep : 0, mr);
        };
        btn.save.setOnClickListener(v -> { save.run(); d.dismiss(); });
        watch(input, btn);
        kindChanged = btn::dirty;
        timeChanged = () -> { // Od opakovani se predvyplnuje z casu davky
            btn.dirty();
            if (follow != null) { mr.followDose(picked[0] < 0 ? System.currentTimeMillis() : picked[0]); follow.run(); }
        };
        input.setOnEditorActionListener((v, actionId, ev) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                save.run();
                d.dismiss();
                return true;
            }
            return false;
        });
        d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        d.show();
        input.requestFocus();
    }

    /** Dve tlacitka "Mleko / Prikrm" pod lahvickou; vybrany typ je v kind[0]. */
    private View kindRow(int[] kind, EditText input) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, 0, 0, dp(8));
        final TextView[] btn = new TextView[2];
        final int[] types = {Entry.MILK, Entry.SOLID};
        final String[] labels = {"🍼  Mléko", "🥣  Příkrm"};
        final Runnable paint = () -> {
            for (int i = 0; i < 2; i++) {
                boolean on = kind[0] == types[i];
                android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
                g.setCornerRadius(dp(20));
                g.setColor(on ? look.header : 0x00000000);
                g.setStroke(dp(1), on ? look.header : look.sub);
                btn[i].setBackground(g);
                btn[i].setTextColor(on ? (Look.isLight(look.header) ? 0xFF111111 : 0xFFFFFFFF) : look.text);
            }
            input.setHint(Entry.HINTS[kind[0]]);
        };
        for (int i = 0; i < 2; i++) {
            final int t = types[i];
            TextView b = new TextView(this);
            b.setText(labels[i]);
            b.setTextSize(16 * big);
            b.setGravity(Gravity.CENTER);
            b.setPadding(dp(8), dp(10), dp(8), dp(10));
            b.setContentDescription(t == Entry.MILK ? "Mléko" : "Příkrm");
            b.setOnClickListener(v -> { kind[0] = t; paint.run(); if (kindChanged != null) kindChanged.run(); });
            btn[i] = b;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(i == 0 ? 0 : dp(6), 0, i == 0 ? dp(6) : 0, 0);
            row.addView(b, lp);
        }
        paint.run();
        return row;
    }

    private static int num(EditText e) {
        try { return Math.max(0, Integer.parseInt(e.getText().toString().trim())); } catch (Exception x) { return 0; }
    }

    /** Lek: zapis podani; s opakovanim doplni propadle davky (k odfajfkovani) a dalsi budouci. */
    private void addMed(String text, long at, int every, MedRep mr) {
        long now = System.currentTimeMillis();
        long t = at < 0 ? now : at + now % 60000;
        entries = store.load();
        Entry first = new Entry(t, Entry.MED, text);
        if (every > 0) {
            Meds.stop(entries, text); // stejny lek: stara serie konci, zacina nova
            first.rep = every;
            first.end = mr.until;
            first.pre = mr.pre;
            first.quiet = mr.quiet;
            if (Math.abs(mr.from - t) >= 60000) first.from = mr.from; // opakovani zacina jinde nez davka
            first.dev = Reminders.dev(this);
            first.plan = t < now - 60000 ? 1 : 2; // zpetne zadana = k odfajfkovani, ted = podano
        }
        entries.add(first);
        java.util.Collections.sort(entries, (x, y) -> Long.compare(x.time, y.time));
        if (every > 0) {
            Meds.extend(entries, now);
            askNotifications();
        }
        store.save(entries);
        refresh();
        scrollToEnd();
    }

    /** Odfajfkovani cekajici davky (podano), nebo vraceni zpet. */
    private void tick(Entry e) {
        entries = store.load();
        Entry cur = null;
        for (Entry x : entries) if (x.key().equals(e.key())) { cur = x; break; }
        if (cur == null) return;
        cur.plan = cur.plan == 2 ? 1 : 2;
        cur.mod = System.currentTimeMillis();
        Meds.extend(entries, System.currentTimeMillis());
        store.save(entries);
        Reminders.cancel(this, store.profile, cur.key());
        refresh();
    }

    private void askNotifications() {
        if (android.os.Build.VERSION.SDK_INT >= 33
                && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != android.content.pm.PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 5);
    }

    static String untilText(long t) {
        return t == 0 ? "bez konce" : new SimpleDateFormat("d. M. HH:mm", CS).format(new Date(t));
    }

    /** Nastaveni opakovani leku (okno A). */
    static class MedRep {
        boolean on;
        int rep = 480, pre;
        long from, until;
        boolean fromSet, quiet;
        EditText d, h, m, ph, pm;
        android.widget.CheckBox box;

        /** Cas davky se zmenil: Od se posune, dokud ho uzivatel sam nezmenil. */
        void followDose(long t) { if (!fromSet) from = t; }

        void read() {
            if (box != null) on = box.isChecked();
            if (d != null) rep = Meds.minutes(num(d), num(h), num(m));
            if (ph != null) pre = Math.min(num(ph) * 60 + num(pm), 7 * 1440);
            if (rep <= 0) on = false;
        }
    }

    private TextView section(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextColor(look.sub);
        t.setTextSize(13);
        t.setPadding(0, dp(10), 0, dp(4));
        return t;
    }

    private EditText numBox(int v, String desc) {
        EditText e = new EditText(this);
        e.setInputType(InputType.TYPE_CLASS_NUMBER);
        e.setText(String.valueOf(v));
        e.setSelectAllOnFocus(true);
        e.setGravity(Gravity.CENTER);
        e.setMinWidth(dp(52));
        e.setContentDescription(desc);
        e.setTextColor(look.text);
        return e;
    }

    private LinearLayout pair(View a, View b) {
        LinearLayout r = new LinearLayout(this);
        LinearLayout.LayoutParams l1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        l1.setMargins(0, 0, dp(4), 0);
        LinearLayout.LayoutParams l2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        l2.setMargins(dp(4), 0, 0, 0);
        r.addView(a, l1);
        r.addView(b, l2);
        return r;
    }

    /**
     * Cast okna leku "Opakovat a pripomenout kazdych" (navrh A): interval, Od
     * (predvyplneno z casu davky), Do kdy (cas predvyplnen, vybira se den) a
     * pripomenout predem. Vraci Runnable, ktery prekresli Od po zmene casu davky.
     */
    private Runnable repeatSection(LinearLayout outer, MedRep mr) {
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        outer.addView(card(box));
        final android.widget.CheckBox cb = new android.widget.CheckBox(this);
        cb.setText("Opakovat a připomenout každých");
        cb.setTextColor(look.text);
        cb.setChecked(mr.on);
        mr.box = cb;
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cl.setMargins(0, 0, 0, 0);
        box.addView(cb, cl);

        final LinearLayout sec = new LinearLayout(this);
        sec.setOrientation(LinearLayout.VERTICAL);
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        mr.d = numBox(mr.rep / 1440, "Dny");
        mr.h = numBox(mr.rep % 1440 / 60, "Hodiny");
        mr.m = numBox(mr.rep % 60, "Minuty");
        r.addView(mr.d); r.addView(unitLabel(" d   "));
        r.addView(mr.h); r.addView(unitLabel(" h   "));
        r.addView(mr.m); r.addView(unitLabel(" min"));
        sec.addView(r);

        sec.addView(section("Od (předvyplněno z času dávky, jde změnit)"));
        final TextView fromDay = chip(), fromTime = chip();
        fromDay.setContentDescription("Od den");
        fromTime.setContentDescription("Od čas");
        sec.addView(pair(fromDay, fromTime));

        sec.addView(section("Do kdy (čas předvyplněn, jen vybereš den)"));
        final TextView toDay = chip(), toTime = chip();
        toDay.setContentDescription("Do den");
        toTime.setContentDescription("Do čas");
        sec.addView(pair(toDay, toTime));

        sec.addView(section("Připomenout předem"));
        LinearLayout pr = new LinearLayout(this);
        pr.setGravity(Gravity.CENTER_VERTICAL);
        mr.ph = numBox(mr.pre / 60, "Předem hodiny");
        mr.pm = numBox(mr.pre % 60, "Předem minuty");
        pr.addView(mr.ph); pr.addView(unitLabel(" h   "));
        pr.addView(mr.pm); pr.addView(unitLabel(" min"));
        sec.addView(pr);

        // zvuk tohoto upozorneni
        final TextView snd = chip();
        snd.setContentDescription("Zvuk tohoto upozornění");
        final Runnable paintSnd = () -> snd.setText(mr.quiet ? "🔇  Zvukové upozornění vypnuto" : "🔊  Zvukové upozornění zapnuto");
        paintSnd.run();
        snd.setOnClickListener(v -> {
            mr.quiet = !mr.quiet;
            paintSnd.run();
            android.widget.Toast.makeText(this, mr.quiet ? "Zvukové upozornění vypnuto" : "Zvukové upozornění zapnuto", android.widget.Toast.LENGTH_SHORT).show();
            if (kindChanged != null) kindChanged.run();
        });
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT);
        sl.setMargins(0, dp(12), 0, 0);
        sec.addView(snd, sl);
        box.addView(sec);

        final Runnable paint = () -> {
            fromDay.setText("📅  " + dayLabel(mr.from));
            fromTime.setText("🕐  " + time(mr.from));
            if (mr.until == 0) {
                toDay.setText("⏳  Bez konce");
                toTime.setText("🕐  " + time(mr.from));
                toTime.setAlpha(0.45f);
            } else {
                toDay.setText("⏳  " + dayLabel(mr.until));
                toTime.setText("🕐  " + time(mr.until));
                toTime.setAlpha(1f);
            }
        };
        final Runnable changed = () -> { paint.run(); if (kindChanged != null) kindChanged.run(); };
        fromDay.setOnClickListener(v -> {
            Calendar c = Calendar.getInstance();
            c.setTimeInMillis(mr.from);
            new DatePickerDialog(this, (dv, y, mo, dd) -> {
                c.set(y, mo, dd);
                mr.from = c.getTimeInMillis();
                mr.fromSet = true;
                changed.run();
            }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show();
        });
        fromTime.setOnClickListener(v -> {
            Calendar c = Calendar.getInstance();
            c.setTimeInMillis(mr.from);
            new TimePickerDialog(this, (tp, hh, mm) -> {
                c.set(Calendar.HOUR_OF_DAY, hh);
                c.set(Calendar.MINUTE, mm);
                c.set(Calendar.SECOND, 0);
                c.set(Calendar.MILLISECOND, 0);
                if (mr.until > 0) { // konec drzi stejny cas jako Od
                    Calendar u = Calendar.getInstance();
                    u.setTimeInMillis(mr.until);
                    u.set(Calendar.HOUR_OF_DAY, hh);
                    u.set(Calendar.MINUTE, mm);
                    mr.until = u.getTimeInMillis();
                }
                mr.from = c.getTimeInMillis();
                mr.fromSet = true;
                changed.run();
            }, c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), true).show();
        });
        toDay.setOnClickListener(v -> {
            final Calendar c = Calendar.getInstance();
            c.setTimeInMillis(mr.until > 0 ? mr.until : mr.from + 7 * 24 * 3600000L);
            DatePickerDialog dp = new DatePickerDialog(this, (dv, y, mo, dd) -> {
                Calendar f = Calendar.getInstance();
                f.setTimeInMillis(mr.until > 0 ? mr.until : mr.from); // cas predvyplneny
                c.set(y, mo, dd, f.get(Calendar.HOUR_OF_DAY), f.get(Calendar.MINUTE), 0);
                c.set(Calendar.MILLISECOND, 0);
                mr.until = c.getTimeInMillis();
                changed.run();
            }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH));
            dp.setButton(android.content.DialogInterface.BUTTON_NEUTRAL, "Bez konce", (dd2, w) -> { mr.until = 0; changed.run(); });
            dp.getDatePicker().setMinDate(Math.min(mr.from, System.currentTimeMillis()) - 60000);
            dp.show();
        });
        toTime.setOnClickListener(v -> {
            if (mr.until == 0) { toDay.performClick(); return; }
            Calendar c = Calendar.getInstance();
            c.setTimeInMillis(mr.until);
            new TimePickerDialog(this, (tp, hh, mm) -> {
                c.set(Calendar.HOUR_OF_DAY, hh);
                c.set(Calendar.MINUTE, mm);
                mr.until = c.getTimeInMillis();
                changed.run();
            }, c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), true).show();
        });
        sec.setVisibility(mr.on ? View.VISIBLE : View.GONE);
        cb.setOnCheckedChangeListener((b, on) -> {
            sec.setVisibility(on ? View.VISIBLE : View.GONE);
            if (kindChanged != null) kindChanged.run();
        });
        paint.run();
        return paint;
    }

    private String dayLabel(long t) {
        return dayKey(t).equals(dayKey(System.currentTimeMillis())) ? "Dnes"
                : new SimpleDateFormat("EE d. M.", CS).format(new Date(t));
    }

    /** Nadpis okna; u leku vpravo tlacitko pro upravu nastavenych opakovani. */
    private View dialogTitle(int type) {
        LinearLayout t = new LinearLayout(this);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setPadding(dp(22), dp(18), dp(16), dp(4));
        TextView name = new TextView(this);
        name.setText(Entry.ICONS[type] + "  " + Entry.NAMES[type]);
        name.setTextSize(20);
        name.setTextColor(look.text);
        t.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (type == Entry.MED) {
            int n = Meds.active(store.load(), System.currentTimeMillis()).size();
            if (n > 0) {
                TextView b = pill("🔁 Nastavené (" + n + ")");
                b.setTextSize(14);
                b.setContentDescription("Nastavená opakování");
                android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
                g.setCornerRadius(dp(18));
                g.setStroke(dp(1), look.header);
                b.setBackground(g);
                b.setTextColor(look.text);
                b.setOnClickListener(v -> repeats());
                t.addView(b);
            }
        }
        return t;
    }

    /** Nastavena opakovani: 💊 🔊/🔇 nazev … cas dalsiho upozorneni; klepnutim uprava. */
    private void repeats() {
        final long now = System.currentTimeMillis();
        final List<Entry> act = Meds.active(store.load(), now);
        if (act.isEmpty()) return;
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(4), dp(16), dp(4));
        final AlertDialog[] dlg = new AlertDialog[1];
        for (final Entry e : act) {
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(6), dp(12), dp(6), dp(12));
            android.util.TypedValue tv = new android.util.TypedValue();
            getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
            row.setBackgroundResource(tv.resourceId);
            TextView pill = new TextView(this);
            pill.setText("💊");
            pill.setTextSize(20);
            final TextView snd = new TextView(this);
            snd.setTextSize(20);
            snd.setPadding(dp(10), dp(4), dp(10), dp(4));
            final Runnable paint = () -> {
                snd.setText(e.quiet ? "🔇" : "🔊");
                snd.setContentDescription(e.quiet ? "Zvuk vypnutý" : "Zvuk zapnutý");
            };
            paint.run();
            snd.setOnClickListener(v -> {
                e.quiet = !e.quiet;
                entries = store.load();
                Meds.setQuiet(entries, e.text, e.quiet);
                store.save(entries);
                refresh();
                paint.run();
                android.widget.Toast.makeText(this, e.quiet ? "Zvukové upozornění vypnuto" : "Zvukové upozornění zapnuto", android.widget.Toast.LENGTH_SHORT).show();
            });
            TextView name = new TextView(this);
            name.setText(e.text);
            name.setTextSize(17);
            name.setTextColor(look.text);
            TextView when = new TextView(this);
            long t = Meds.nextAlert(store.load(), e.text, now);
            when.setText(t == 0 ? "" : (dayKey(t).equals(dayKey(now)) ? time(t) : new SimpleDateFormat("d. M. HH:mm", CS).format(new Date(t))));
            when.setTextSize(15);
            when.setTextColor(look.sub);
            row.addView(pill);
            row.addView(snd);
            row.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(when);
            row.setOnClickListener(v -> { if (dlg[0] != null) dlg[0].dismiss(); editRepeat(e); });
            box.addView(row);
        }
        TextView hint = new TextView(this);
        hint.setText("Vpravo čas dalšího upozornění. Klepnutím na 🔊/🔇 zapneš nebo vypneš zvuk.");
        hint.setTextSize(13);
        hint.setTextColor(look.sub);
        hint.setPadding(dp(6), dp(8), dp(6), 0);
        box.addView(hint);
        dlg[0] = new AlertDialog.Builder(this)
                .setTitle("Nastavená opakování")
                .setView(box)
                .setNegativeButton("Zavřít", null)
                .show();
    }

    /** Uprava opakovani ve stejnem okne jako pri zadani (navrh A). */
    private void editRepeat(Entry s0) {
        Object[] sp = Meds.split(s0.text);
        final EditText input = textField(Entry.MED, (String) sp[0]);
        final int[] unit = {(Integer) sp[1]};
        final double[] amount = {(Double) sp[2]};
        final MedRep mr = new MedRep();
        mr.on = true;
        mr.rep = s0.rep;
        mr.pre = s0.pre;
        mr.quiet = s0.quiet;
        mr.until = s0.end;
        mr.from = s0.from > 0 ? s0.from : Meds.slotAfter(s0, Math.max(s0.time, System.currentTimeMillis()));
        mr.fromSet = true;
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        box.addView(input);
        box.addView(card(medExtras(unit, amount)));
        repeatSection(box, mr);
        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        sv.addView(box);
        AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle("💊  " + s0.text)
                .setView(sv)
                .setPositiveButton("Uložit", (d, w) -> {
                    mr.read();
                    String n = input.getText().toString().trim();
                    String nt = (n.isEmpty() ? "Lék" : n) + " · " + Meds.dose(unit[0], amount[0]);
                    entries = store.load();
                    if (!mr.on) Meds.stop(entries, s0.text);
                    else Meds.update(entries, s0.text, nt, mr.rep, mr.until, mr.from, mr.pre, mr.quiet);
                    Meds.extend(entries, System.currentTimeMillis());
                    store.save(entries);
                    refresh();
                    android.widget.Toast.makeText(this, mr.on ? "Opakování uloženo" : "Opakování ukončeno", android.widget.Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Zrušit", null)
                .setNeutralButton("Ukončit", (d, w) -> {
                    entries = store.load();
                    Meds.stop(entries, s0.text);
                    store.save(entries);
                    refresh();
                    android.widget.Toast.makeText(this, "Opakování ukončeno", android.widget.Toast.LENGTH_SHORT).show();
                })
                .create();
        dlg.setOnShowListener(x -> dlg.getButton(AlertDialog.BUTTON_NEUTRAL).setTextColor(0xFFEF5350));
        dlg.show();
    }

    /** Smazani davky opakovaneho leku: jen tuto, nebo ukoncit cele opakovani. */
    private void deleteMed(int pos, Entry e) {
        entries = store.load();
        Entry last = Meds.latest(entries, e.text);
        boolean isLast = last != null && last.key().equals(e.key());
        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle(e.icon() + "  " + e.text)
                .setMessage(time(e.time) + "  ·  opakuje se každých " + Meds.every(e.rep)
                        + (isLast ? "\n\nPoslední dávku nejde smazat samotnou, další by se zase doplnila. Můžeš ukončit opakování." : ""))
                .setNeutralButton("Zrušit", null)
                .setPositiveButton("Ukončit opakování", (d, w) -> {
                    entries = store.load();
                    Meds.stop(entries, e.text);
                    store.save(entries);
                    refresh();
                    android.widget.Toast.makeText(this, "Opakování „" + e.text + "“ ukončeno", android.widget.Toast.LENGTH_SHORT).show();
                });
        if (!isLast) b.setNegativeButton("Smazat jen tuto", (d, w) -> swipeDelete(pos));
        AlertDialog dlg = b.create();
        dlg.setOnShowListener(x -> dlg.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(0xFFEF5350));
        dlg.show();
    }

    private TextView pill(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(17);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(14), dp(8), dp(14), dp(8));
        return t;
    }

    private void paintSeg(TextView t, boolean on) {
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setCornerRadius(dp(19));
        g.setColor(on ? look.header : 0);
        t.setBackground(g);
        t.setTextColor(on ? (Look.isLight(look.header) ? 0xFF111111 : 0xFFFFFFFF) : look.text);
    }

    private TextView round(String s, String desc) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(24);
        t.setGravity(Gravity.CENTER);
        t.setTextColor(look.text);
        t.setContentDescription(desc);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        g.setStroke(dp(1), look.sub);
        t.setBackground(g);
        t.setLayoutParams(new LinearLayout.LayoutParams(dp(46), dp(46)));
        return t;
    }

    private TextView unitLabel(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextColor(look.text);
        t.setTextSize(16);
        return t;
    }

    /** Davka (kusy, nebo 1/ a cislo) a opakovani po dnech, hodinach a minutach. */
    /** Karta: zaoblene pozadi kolem casti okna. */
    private View card(View inner) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setCornerRadius(dp(14));
        g.setColor(Look.mix(look.card, look.text, 0.06f));
        c.setBackground(g);
        c.setPadding(dp(12), dp(4), dp(12), dp(10));
        c.addView(inner);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(8), 0, 0);
        c.setLayoutParams(lp);
        return c;
    }

    /** Davka: jednotka (ks / cast / ml / kapky) a − hodnota +; na hodnotu jde klepnout a prepsat ji. */
    private View medExtras(int[] unit, double[] amount) {
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        TextView lbl = new TextView(this);
        lbl.setText("Dávka");
        lbl.setTextColor(look.sub);
        lbl.setPadding(0, dp(8), 0, dp(6));
        v.addView(lbl);

        LinearLayout seg = new LinearLayout(this);
        final TextView[] u = new TextView[Meds.UNITS.length];
        for (int i = 0; i < u.length; i++) {
            u[i] = pill(Meds.UNITS[i]);
            u[i].setTextSize(16);
            u[i].setPadding(dp(4), dp(8), dp(4), dp(8));
            u[i].setContentDescription("Jednotka " + Meds.UNITS[i]);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(i == 0 ? 0 : dp(3), 0, i == u.length - 1 ? 0 : dp(3), 0);
            seg.addView(u[i], lp);
        }
        v.addView(seg, new LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout step = new LinearLayout(this);
        step.setGravity(Gravity.CENTER);
        step.setPadding(0, dp(10), 0, 0);
        final TextView minus = round("−", "Méně"), plus = round("+", "Více");
        final TextView val = new TextView(this);
        val.setTextSize(26);
        val.setTextColor(look.text);
        val.setGravity(Gravity.CENTER);
        val.setMinWidth(dp(150));
        val.setContentDescription("Upravit dávku");
        step.addView(minus);
        step.addView(val);
        step.addView(plus);
        v.addView(step, new LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT));

        final Runnable paint = () -> {
            for (int i = 0; i < u.length; i++) {
                boolean on = i == unit[0];
                android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
                g.setCornerRadius(dp(18));
                g.setColor(on ? look.header : 0);
                g.setStroke(dp(1), on ? look.header : look.sub);
                u[i].setBackground(g);
                u[i].setTextColor(on ? (Look.isLight(look.header) ? 0xFF111111 : 0xFFFFFFFF) : look.text);
            }
            val.setText(Meds.dose(unit[0], amount[0]));
            minus.setAlpha(amount[0] - Meds.step(unit[0]) >= Meds.min(unit[0]) - 1e-9 ? 1f : 0.35f);
        };
        final Runnable changed = () -> { paint.run(); if (kindChanged != null) kindChanged.run(); };
        final double[] defaults = {1, 2, 2.5, 3};
        for (int i = 0; i < u.length; i++) {
            final int k = i;
            u[i].setOnClickListener(x -> {
                if (unit[0] != k) { unit[0] = k; amount[0] = defaults[k]; }
                changed.run();
            });
        }
        minus.setOnClickListener(x -> {
            double n = amount[0] - Meds.step(unit[0]);
            if (n >= Meds.min(unit[0]) - 1e-9) { amount[0] = n; changed.run(); }
        });
        plus.setOnClickListener(x -> {
            if (amount[0] < 999) { amount[0] += Meds.step(unit[0]); changed.run(); }
        });
        val.setOnClickListener(x -> {
            final EditText in = new EditText(this);
            in.setInputType(InputType.TYPE_CLASS_NUMBER | (unit[0] == Meds.ML || unit[0] == Meds.KS ? InputType.TYPE_NUMBER_FLAG_DECIMAL : 0));
            double shown = amount[0];
            in.setText(shown == Math.rint(shown) ? String.valueOf((long) shown) : String.valueOf(shown).replace('.', ','));
            in.setSelectAllOnFocus(true);
            in.setGravity(Gravity.CENTER);
            in.setContentDescription("Zadat dávku");
            android.widget.FrameLayout fb = new android.widget.FrameLayout(this);
            fb.setPadding(dp(24), dp(8), dp(24), 0);
            fb.addView(in);
            AlertDialog dd = new AlertDialog.Builder(this)
                    .setTitle(unit[0] == Meds.PART ? "Část: 1 / …" : "Dávka (" + Meds.UNITS[unit[0]] + ")")
                    .setView(fb)
                    .setPositiveButton("OK", (a, b) -> {
                        try {
                            double n = Double.parseDouble(in.getText().toString().trim().replace(',', '.'));
                            if (unit[0] == Meds.ML) n = Math.round(n * 100) / 100.0;
                            else if (unit[0] == Meds.KS) n = Math.round(n * 2) / 2.0;
                            else n = Math.round(n);
                            if (n >= Meds.min(unit[0]) - 1e-9 && n < 1000) { amount[0] = n; changed.run(); }
                        } catch (Exception ignored) { }
                    })
                    .setNegativeButton("Zrušit", null)
                    .create();
            dd.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
            dd.show();
        });
        paint.run();
        return v;
    }

    private TextView arrow(String t, String desc, int color, int dir) {
        TextView a = new TextView(this);
        a.setText(t);
        a.setTextSize(18);
        a.setTextColor(color);
        a.setGravity(Gravity.CENTER);
        a.setPadding(dp(10), dp(8), dp(10), dp(8));
        a.setContentDescription(desc);
        a.setOnClickListener(v -> {
            v.animate().scaleX(1.3f).scaleY(1.3f).setDuration(80)
                    .withEndAction(() -> v.animate().scaleX(1f).scaleY(1f).setDuration(120).start()).start();
            switchProfile(dir);
        });
        return a;
    }

    private void showProfileTitle() {
        if (profTitle == null) return;
        boolean many = Profiles.all(this).size() > 1;
        profTitle.setText(Profiles.label(this, Profiles.active(this)) + (many ? "" : "  ▾"));
        profPrev.setVisibility(many ? View.VISIBLE : View.GONE);
        profNext.setVisibility(many ? View.VISIBLE : View.GONE);
    }

    /** Sipkami: hned prepne na predchozi/dalsi profil, se slidem seznamu. */
    private void switchProfile(int dir) {
        java.util.List<Object[]> all = Profiles.all(this);
        if (all.size() < 2 || switching) return;
        int cur = Profiles.active(this), idx = 0;
        for (int i = 0; i < all.size(); i++) if ((Integer) all.get(i)[0] == cur) idx = i;
        final int id = (Integer) all.get((idx + dir + all.size()) % all.size())[0];
        switching = true;
        final float w = list.getWidth() > 0 ? list.getWidth() : dp(400);
        profTitle.animate().alpha(0f).setDuration(120).start();
        list.animate().translationX(-dir * w).alpha(0f).setDuration(160).withEndAction(() -> {
            Profiles.setActive(this, id);
            lookStamp = Look.prefs(this).getLong("stamp", 0);
            store = new Store(this);
            removed = null;
            undoBar.setVisibility(View.GONE);
            showProfileTitle();
            refresh();
            list.setSelection(0);
            list.setTranslationX(dir * w);
            profTitle.animate().alpha(1f).setDuration(160).start();
            list.animate().translationX(0f).alpha(1f).setDuration(200).withEndAction(() -> switching = false).start();
        }).start();
    }

    /** Vyber profilu (dite), pridani a prejmenovani. */
    private void profiles() {
        final java.util.List<Object[]> all = Profiles.all(this);
        final int cur = Profiles.active(this);
        String[] items = new String[all.size() + 3];
        for (int i = 0; i < all.size(); i++)
            items[i] = ((Integer) all.get(i)[0] == cur ? "✓  " : "     ") + Profiles.label(this, (Integer) all.get(i)[0]);
        items[all.size()] = "➕  Přidat profil";
        items[all.size() + 1] = "✏️  Přejmenovat „" + Profiles.name(this, cur) + "“";
        items[all.size() + 2] = "🙂  Změnit ikonku „" + Profiles.name(this, cur) + "“";
        new AlertDialog.Builder(this)
                .setTitle("Profil")
                .setItems(items, (d, w) -> {
                    if (w < all.size()) {
                        int id = (Integer) all.get(w)[0];
                        if (id != cur) { Profiles.setActive(this, id); recreate(); }
                    } else if (w == all.size() + 2) {
                        String[] ic = new String[Profiles.ICONS.length + 1];
                        System.arraycopy(Profiles.ICONS, 0, ic, 0, Profiles.ICONS.length);
                        ic[Profiles.ICONS.length] = "bez ikonky";
                        new AlertDialog.Builder(this).setTitle("Ikonka profilu")
                                .setItems(ic, (a, b) -> {
                                    Profiles.setIcon(this, cur, b < Profiles.ICONS.length ? Profiles.ICONS[b] : "");
                                    recreate();
                                })
                                .show();
                    } else {
                        boolean adding = w == all.size();
                        EditText in = new EditText(this);
                        in.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
                        if (!adding) in.setText(Profiles.name(this, cur));
                        android.widget.FrameLayout fb = new android.widget.FrameLayout(this);
                        fb.setPadding(dp(20), dp(8), dp(20), 0);
                        fb.addView(in);
                        new AlertDialog.Builder(this)
                                .setTitle(adding ? "Nový profil" : "Přejmenovat")
                                .setView(fb)
                                .setPositiveButton("Uložit", (a, b) -> {
                                    String n = in.getText().toString().trim();
                                    if (n.isEmpty()) return;
                                    if (adding) Profiles.setActive(this, Profiles.add(this, n));
                                    else Profiles.rename(this, cur, n);
                                    recreate();
                                })
                                .setNegativeButton("Zrušit", null)
                                .show();
                    }
                })
                .show();
    }

    private void add(int type, String text, long at) {
        long now = System.currentTimeMillis();
        entries = store.load();
        entries.add(new Entry(at < 0 ? now : at + now % 60000, type, text.trim())); // sekundy z "ted" drzi poradi
        java.util.Collections.sort(entries, (a, b) -> Long.compare(a.time, b.time));
        store.save(entries);
        refresh();
        scrollToEnd();
    }

    /** Uprava zaznamu: text, datum a cas. Zmeny se ulozi az tlacitkem Ulozit. */
    private void edit(Entry e) {
        final Calendar when = Calendar.getInstance();
        when.setTimeInMillis(e.time);
        final EditText input = textField(e.type, e.text);

        final Button date = new Button(this);
        final Button time = new Button(this);
        final Runnable show = () -> {
            date.setText(new SimpleDateFormat("d. M. yyyy", CS).format(when.getTime()));
            time.setText(time(when.getTimeInMillis()));
        };
        show.run();
        date.setOnClickListener(v -> new DatePickerDialog(this, (dp, y, m, day) -> {
            when.set(Calendar.YEAR, y);
            when.set(Calendar.MONTH, m);
            when.set(Calendar.DAY_OF_MONTH, day);
            show.run();
            if (timeChanged != null) timeChanged.run();
        }, when.get(Calendar.YEAR), when.get(Calendar.MONTH), when.get(Calendar.DAY_OF_MONTH)).show());
        time.setOnClickListener(v -> new TimePickerDialog(this, (tp, h, min) -> {
            when.set(Calendar.HOUR_OF_DAY, h);
            when.set(Calendar.MINUTE, min);
            show.run();
            if (timeChanged != null) timeChanged.run();
        }, when.get(Calendar.HOUR_OF_DAY), when.get(Calendar.MINUTE), true).show());

        LinearLayout timeRow = new LinearLayout(this);
        timeRow.setOrientation(LinearLayout.HORIZONTAL);
        timeRow.addView(date, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        timeRow.addView(time, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        final int[] kind = {e.type};
        if (e.type == Entry.MILK || e.type == Entry.SOLID) box.addView(kindRow(kind, input));
        box.addView(input);
        box.addView(timeRow);

        final AlertDialog ed = new AlertDialog.Builder(this)
                .setTitle(e.icon() + "  Upravit záznam")
                .setView(box)
                .create();
        final Buttons btn = new Buttons(ed, box, "Smazat");
        watch(input, btn);
        kindChanged = btn::dirty;
        timeChanged = btn::dirty;
        final String oldKey = e.key();
        btn.save.setOnClickListener(v -> {
            ed.dismiss();
            entries = store.load();
            Entry cur = null;
            for (Entry x : entries) if (x.key().equals(oldKey)) { cur = x; break; }
            if (cur == null) { cur = new Entry(e.time, e.type, e.text); entries.add(cur); }
            final Entry e2 = cur;
            e2.text = input.getText().toString().trim();
            e2.type = kind[0];
            long keep = e2.time % 60000; // sekundy: zachova poradi v ramci minuty
            when.set(Calendar.SECOND, 0);
            when.set(Calendar.MILLISECOND, 0);
            e2.time = when.getTimeInMillis() + keep;
            java.util.Collections.sort(entries, (a, b) -> Long.compare(a.time, b.time));
            store.save(entries);
            refresh(); // znovu seradi podle casu (i do jineho dne)
            int pos = -1;
            for (int i = 0; i < rows.size(); i++) {
                Object o = rows.get(i);
                if (o instanceof Entry && ((Entry) o).time == e2.time && ((Entry) o).type == e2.type) { pos = i; break; }
            }
            if (pos >= 0) { final int p2 = pos; list.post(() -> list.setSelection(Math.max(0, p2 - 2))); }
        });
        btn.del.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setMessage("Opravdu smazat tento záznam?")
                .setPositiveButton("Smazat", (d2, w2) -> {
                    ed.dismiss();
                    entries = store.load();
                    removeKey(oldKey);
                    store.save(entries);
                    refresh();
                })
                .setNegativeButton("Zrušit", null)
                .show());
        ed.show();
    }

    private Runnable kindChanged, timeChanged;

    /** Po synchronizaci: obnovit seznam a ukazat, co se doplnilo. */
    private void synced() {
        refresh();
        showSyncSummary();
    }

    private void showSyncSummary() {
        String sum = Sync.takeSummary(this);
        if (sum == null) return;
        new AlertDialog.Builder(this)
                .setTitle("📶 Doplněno z druhého telefonu")
                .setMessage(sum)
                .setPositiveButton("OK", null)
                .show();
    }

    private void removeKey(String key) {
        for (java.util.Iterator<Entry> it = entries.iterator(); it.hasNext(); )
            if (it.next().key().equals(key)) it.remove();
    }

    /** Oramovane tlacitko s datem nebo casem v okne noveho zapisu. */
    private TextView chip() {
        TextView t = new TextView(this);
        t.setTextSize(16 * big);
        t.setTextColor(look.text);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(10), dp(9), dp(10), dp(9));
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setCornerRadius(dp(18));
        g.setStroke(dp(1), look.sub);
        t.setBackground(g);
        return t;
    }

    private void watch(EditText input, Buttons btn) {
        input.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence c, int a, int b, int n) {}
            public void onTextChanged(CharSequence c, int a, int b, int n) {}
            public void afterTextChanged(android.text.Editable ed) { btn.dirty(); }
        });
    }

    /**
     * Vlastni tlacitka dole v okne zapisu (Smazat vlevo, Zrusit a Ulozit vpravo).
     * Dokud se nic nezmeni, jsou nenapadna a okno jde zavrit i klepnutim vedle.
     * Po zmene se Ulozit vyplni barvou, Zrusit dostane ramecek a okno uz jde zavrit jen tlacitkem.
     */
    private class Buttons {
        final AlertDialog d;
        final TextView save, cancel, del;
        boolean dirty;

        Buttons(AlertDialog d, LinearLayout box, String delLabel) {
            this.d = d;
            LinearLayout row = new LinearLayout(MainActivity.this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(14), 0, dp(14));
            del = button(delLabel != null ? delLabel : "");
            del.setTextColor(0xFFEF5350);
            if (delLabel != null) row.addView(del);
            View gap = new View(MainActivity.this);
            row.addView(gap, new LinearLayout.LayoutParams(0, 1, 1f));
            cancel = button("Zrušit");
            save = button("Uložit");
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(46));
            lp.setMargins(dp(8), 0, 0, 0);
            row.addView(cancel, lp);
            LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(46));
            lp2.setMargins(dp(8), 0, 0, 0);
            row.addView(save, lp2);
            box.addView(row);
            cancel.setOnClickListener(v -> d.dismiss());
            paint();
        }

        TextView button(String t) {
            TextView b = new TextView(MainActivity.this);
            b.setText(t);
            b.setTextSize(16);
            b.setTypeface(Typeface.DEFAULT_BOLD);
            b.setGravity(Gravity.CENTER);
            b.setMinWidth(dp(88));
            b.setPadding(dp(16), 0, dp(16), 0);
            b.setMinHeight(dp(46));
            TypedValue tv = new TypedValue();
            getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
            b.setForeground(getDrawable(tv.resourceId));
            return b;
        }

        void dirty() {
            if (dirty) return;
            dirty = true;
            paint();
        }

        void paint() {
            d.setCancelable(!dirty);
            d.setCanceledOnTouchOutside(!dirty);
            android.graphics.drawable.GradientDrawable gs = new android.graphics.drawable.GradientDrawable();
            gs.setCornerRadius(dp(23));
            android.graphics.drawable.GradientDrawable gc = new android.graphics.drawable.GradientDrawable();
            gc.setCornerRadius(dp(23));
            if (dirty) {
                gs.setColor(look.header);
                save.setTextColor(Look.isLight(look.header) ? 0xFF111111 : 0xFFFFFFFF);
                gc.setColor(0x00000000);
                gc.setStroke(dp(2), look.sub);
                cancel.setTextColor(look.text);
            } else {
                gs.setColor(0x00000000);
                save.setTextColor(look.header);
                gc.setColor(0x00000000);
                cancel.setTextColor(look.sub);
            }
            save.setBackground(gs);
            cancel.setBackground(gc);
        }
    }

    private EditText textField(int type, String text) {
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setImeOptions(EditorInfo.IME_ACTION_DONE);
        input.setHint(type >= 0 && type < Entry.HINTS.length ? Entry.HINTS[type] : "poznámka");
        input.setText(text);
        input.setSelection(text.length());
        return input;
    }

    private View pad(View v) {
        FrameLayout box = new FrameLayout(this);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        box.addView(v);
        return box;
    }

    /** Sestavi radky: nadpis dne + zaznamy. Dnesni den je vzdy videt, i kdyz je prazdny. */
    private void refresh() {
        entries = store.load();
        if (Meds.extend(entries, System.currentTimeMillis())) store.save(entries);
        Reminders.schedule(this);
        rows.clear();
        // soucty za kazdy den: mleko (ml) a prikrm zvlast
        java.util.Map<String, Double> ml = new java.util.HashMap<>(), solid = new java.util.HashMap<>();
        java.util.Map<String, String> solidUnit = new java.util.HashMap<>();
        for (Entry e : entries) {
            if (e.type != Entry.MILK && e.type != Entry.SOLID) continue;
            double v = number(e.text);
            if (v <= 0) continue;
            String k = dayKey(e.time);
            java.util.Map<String, Double> m = e.type == Entry.MILK ? ml : solid;
            Double prev = m.get(k);
            m.put(k, (prev == null ? 0 : prev) + v);
            if (e.type == Entry.SOLID && !solidUnit.containsKey(k)) {
                String u = unit(e.text);
                if (u != null) solidUnit.put(k, u);
            }
        }
        // nejnovejsi nahore: dnesek prvni, v ramci dne od posledniho zapisu
        long now = System.currentTimeMillis();
        String lastDay = null;
        boolean todayHas = false;
        for (Entry e : entries) if (dayKey(e.time).equals(dayKey(now))) { todayHas = true; break; }
        if (!todayHas) {
            rows.add(dayTitle(now));
            rows.add(entries.isEmpty() ? "·Klepni dole na ikonku a napiš záznam." : "·Dnes zatím nic.");
        }
        for (int idx = entries.size() - 1; idx >= 0; idx--) {
            Entry e = entries.get(idx);
            String day = dayKey(e.time);
            if (!day.equals(lastDay)) {
                String title = dayTitle(e.time);
                Double sum = ml.get(day), sol = solid.get(day);
                // bez jednotek: lahvicka 800 · prikrm 300 · celkem 1,1 l
                if (sum != null) title += "   " + Entry.ICONS[0] + " " + formatNum(sum);
                if (sol != null) title += (sum != null ? " · " : "   ") + Entry.ICONS[Entry.SOLID] + " " + formatNum(sol);
                if (sum != null && sol != null) title += " · celkem " + liters(sum + sol);
                rows.add(title);
                lastDay = day;
            }
            rows.add(e);
        }
        adapter.notifyDataSetChanged();
        updateSince();
    }

    static final java.util.regex.Pattern NUM = java.util.regex.Pattern.compile("(\\d+(?:[.,]\\d+)?)");

    /** Prvni cislo v textu, napr. "120 ml" -> 120. Bez cisla 0. */
    static double number(String text) {
        if (text == null) return 0;
        java.util.regex.Matcher m = NUM.matcher(text);
        if (!m.find()) return 0;
        try { return Double.parseDouble(m.group(1).replace(',', '.')); } catch (Exception e) { return 0; }
    }

    static String formatMl(double v) {
        return formatNum(v) + "\u00A0ml";
    }

    /** 1100 -> "1,1 l", 950 -> "0,95 l". */
    static String liters(double v) {
        String t = String.format(CS, "%.2f", v / 1000.0);
        while (t.endsWith("0")) t = t.substring(0, t.length() - 1);
        if (t.endsWith(",") || t.endsWith(".")) t = t.substring(0, t.length() - 1);
        return t + "\u00A0l";
    }

    static String formatNum(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.format(CS, "%.1f", v);
    }

    static final java.util.regex.Pattern UNIT = java.util.regex.Pattern.compile("\\d\\s*(ml|g|ks|lžič\\w*)", java.util.regex.Pattern.CASE_INSENSITIVE);

    /** Jednotka za prvnim cislem (g, ml, ...), jinak null. */
    static String unit(String text) {
        if (text == null) return null;
        java.util.regex.Matcher m = UNIT.matcher(text);
        return m.find() ? m.group(1).toLowerCase(CS) : null;
    }

    private void scrollToEnd() {
        list.post(() -> list.setSelection(0)); // nejnovejsi jsou nahore
    }

    static String dayKey(long t) {
        return new SimpleDateFormat("yyyyMMdd", CS).format(new Date(t));
    }

    static String time(long t) {
        return new SimpleDateFormat("HH:mm", CS).format(new Date(t)); // 24h format
    }

    static String dayTitle(long t) {
        Calendar now = Calendar.getInstance();
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(t);
        String pattern = c.get(Calendar.YEAR) == now.get(Calendar.YEAR) ? "EEEE d. M." : "EEEE d. M. yyyy";
        String text = new SimpleDateFormat(pattern, CS).format(new Date(t));
        text = Character.toUpperCase(text.charAt(0)) + text.substring(1);
        String key = dayKey(t);
        if (key.equals(dayKey(now.getTimeInMillis()))) return "Dnes · " + text;
        now.add(Calendar.DAY_OF_YEAR, -1);
        if (key.equals(dayKey(now.getTimeInMillis()))) return "Včera · " + text;
        return text;
    }

    int dp(int v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    private class Adapter extends BaseAdapter {
        @Override public int getCount() { return rows.size(); }
        @Override public Object getItem(int p) { return rows.get(p); }
        @Override public long getItemId(int p) { return p; }
        @Override public int getViewTypeCount() { return 2; }
        @Override public int getItemViewType(int p) { return rows.get(p) instanceof Entry ? 1 : 0; }
        @Override public boolean isEnabled(int p) { return rows.get(p) instanceof Entry; }

        @Override
        public View getView(int p, View view, ViewGroup parent) {
            Object o = rows.get(p);
            if (o instanceof Entry) {
                Entry e = (Entry) o;
                LinearLayout row = (LinearLayout) view;
                if (row == null) {
                    row = new LinearLayout(MainActivity.this);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setPadding(dp(16), dp(6), dp(16), dp(6));
                    TextView tTime = new TextView(MainActivity.this);
                    tTime.setTextSize(15 * big);
                    tTime.setTypeface(Typeface.MONOSPACE);
                    tTime.setFontFeatureSettings("tnum");
                    tTime.setTextColor(look.sub);
                    // pevna sirka casu a ikonky: vsechno je pod sebou, i kdyz je "11:18" uzsi nez "08:00"
                    int timeW = (int) Math.ceil(tTime.getPaint().measureText("00:00")) + dp(2);
                    TextView tIcon = new TextView(MainActivity.this);
                    tIcon.setTextSize(19 * big);
                    tIcon.setGravity(Gravity.CENTER);
                    TextView tText = new TextView(MainActivity.this);
                    tText.setTextSize(16 * big);
                    tText.setTextColor(look.text);
                    row.addView(tTime, new LinearLayout.LayoutParams(timeW, ViewGroup.LayoutParams.WRAP_CONTENT));
                    LinearLayout.LayoutParams il = new LinearLayout.LayoutParams((int) (dp(30) * big), ViewGroup.LayoutParams.WRAP_CONTENT);
                    il.setMargins(dp(8), 0, dp(10), 0);
                    row.addView(tIcon, il);
                    row.addView(tText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                    android.widget.CheckBox cb = new android.widget.CheckBox(MainActivity.this);
                    cb.setFocusable(false);
                    row.addView(cb);
                }
                row.setTranslationX(0);
                row.setAlpha(1);
                ((TextView) row.getChildAt(0)).setText(time(e.time));
                ((TextView) row.getChildAt(1)).setText(e.icon());
                TextView tt = (TextView) row.getChildAt(2), ti = (TextView) row.getChildAt(0);
                android.widget.CheckBox cb = (android.widget.CheckBox) row.getChildAt(3);
                tt.setPaintFlags(tt.getPaintFlags() & ~android.graphics.Paint.STRIKE_THRU_TEXT_FLAG);
                tt.setTextColor(look.text);
                ti.setTextColor(look.sub);
                if (e.plan == 0) {
                    cb.setVisibility(View.GONE);
                    tt.setText(e.text);
                } else {
                    cb.setVisibility(View.VISIBLE);
                    cb.setOnCheckedChangeListener(null);
                    cb.setChecked(e.plan == 2);
                    cb.setOnCheckedChangeListener((b, on) -> tick(e));
                    if (e.plan == 2) {
                        tt.setText(e.text);
                        tt.setPaintFlags(tt.getPaintFlags() | android.graphics.Paint.STRIKE_THRU_TEXT_FLAG);
                        tt.setTextColor(look.sub);
                    } else if (e.time <= System.currentTimeMillis()) {
                        tt.setText("❗ " + Reminders.bell(MainActivity.this, e) + " " + e.text);
                        tt.setTextColor(0xFFEF5350);
                        ti.setTextColor(0xFFEF5350);
                    } else {
                        tt.setText(Reminders.bell(MainActivity.this, e) + " " + e.text);
                        tt.setTextColor(look.sub);
                    }
                }
                return row;
            }
            String s = (String) o;
            TextView t = (TextView) view;
            if (t == null) t = new TextView(MainActivity.this);
            if (s.startsWith("·")) { // napoveda
                t.setText(s.substring(1));
                t.setTextSize(14 * big);
                t.setTypeface(Typeface.DEFAULT, Typeface.ITALIC);
                t.setTextColor(look.sub);
                t.setPadding(dp(16), dp(6), dp(16), dp(6));
            } else {
                t.setText(s);
                t.setTextSize(16 * big);
                t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
                t.setTextColor(look.header);
                t.setPadding(dp(16), dp(14), dp(16), dp(4));
            }
            return t;
        }
    }
}
