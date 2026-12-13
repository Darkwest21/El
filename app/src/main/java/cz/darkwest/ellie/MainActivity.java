package cz.darkwest.ellie;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.RelativeSizeSpan;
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
    private List<Entry> entries;
    private final List<Object> rows = new ArrayList<>(); // String = nadpis dne, Entry = radek
    private Adapter adapter;
    private ListView list;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable midnight = () -> { refresh(); scheduleMidnight(); };
    private static boolean updateChecked = false;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        store = new Store(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        list = new ListView(this);
        list.setDivider(null);
        list.setClipToPadding(false);
        list.setPadding(0, dp(4), 0, dp(12));
        adapter = new Adapter();
        list.setAdapter(adapter);
        list.setOnItemLongClickListener((p, v, pos, id) -> {
            Object o = rows.get(pos);
            if (o instanceof Entry) { editOrDelete((Entry) o); return true; }
            return false;
        });
        root.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        View line = new View(this);
        line.setBackgroundColor(0xFFDDDDDD);
        root.addView(line, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setBackgroundColor(0xFFF7F3FB);
        for (int i = 0; i < Entry.ICONS.length; i++) {
            final int type = i;
            Button b = new Button(this, null, android.R.attr.borderlessButtonStyle);
            SpannableString s = new SpannableString(Entry.ICONS[i] + "\n" + Entry.NAMES[i]);
            s.setSpan(new RelativeSizeSpan(2.4f), 0, Entry.ICONS[i].length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            b.setText(s);
            b.setAllCaps(false);
            b.setTextSize(13);
            b.setTextColor(0xFF444444);
            b.setPadding(0, dp(8), 0, dp(8));
            b.setOnClickListener(v -> write(type, null));
            bar.addView(b, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        root.addView(bar);
        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
        scrollToEnd();
        scheduleMidnight();
        if (!updateChecked) {
            updateChecked = true;
            UpdateFlow.checkQuietly(this);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(midnight);
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        menu.add(0, 1, 0, "O aplikaci").setIcon(android.R.drawable.ic_menu_info_details)
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == 1) { startActivity(new Intent(this, InfoActivity.class)); return true; }
        return super.onOptionsItemSelected(item);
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

    /** Okno pro psani. existing == null znamena novy zaznam. */
    private void write(int type, Entry existing) {
        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setImeOptions(EditorInfo.IME_ACTION_DONE);
        input.setHint(type == 0 ? "např. 120 ml" : type == 2 ? "např. 37,2 °C" : "poznámka (nepovinné)");
        if (existing != null) { input.setText(existing.text); input.setSelection(existing.text.length()); }
        FrameLayout box = new FrameLayout(this);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        box.addView(input);

        final AlertDialog d = new AlertDialog.Builder(this)
                .setTitle(Entry.ICONS[type] + "  " + Entry.NAMES[type])
                .setView(box)
                .setPositiveButton("Uložit", (dlg, w) -> save(type, existing, input.getText().toString()))
                .setNegativeButton("Zrušit", null)
                .create();
        input.setOnEditorActionListener((v, actionId, ev) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                save(type, existing, input.getText().toString());
                d.dismiss();
                return true;
            }
            return false;
        });
        d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        d.show();
        input.requestFocus();
    }

    private void save(int type, Entry existing, String text) {
        text = text.trim();
        if (existing != null) {
            existing.text = text;
        } else {
            entries.add(new Entry(System.currentTimeMillis(), type, text));
        }
        store.save(entries);
        refresh();
        if (existing == null) scrollToEnd();
    }

    private void editOrDelete(Entry e) {
        new AlertDialog.Builder(this)
                .setTitle(e.icon() + "  " + time(e.time))
                .setItems(new String[]{"Upravit", "Smazat"}, (dlg, which) -> {
                    if (which == 0) {
                        write(e.type, e);
                    } else {
                        new AlertDialog.Builder(this)
                                .setMessage("Opravdu smazat tento záznam?")
                                .setPositiveButton("Smazat", (d2, w2) -> {
                                    entries.remove(e);
                                    store.save(entries);
                                    refresh();
                                })
                                .setNegativeButton("Zrušit", null)
                                .show();
                    }
                })
                .show();
    }

    /** Sestavi radky: nadpis dne + zaznamy. Dnesni den je vzdy videt, i kdyz je prazdny. */
    private void refresh() {
        entries = store.load();
        rows.clear();
        String lastDay = null;
        for (Entry e : entries) {
            String day = dayKey(e.time);
            if (!day.equals(lastDay)) { rows.add(dayTitle(e.time)); lastDay = day; }
            rows.add(e);
        }
        long now = System.currentTimeMillis();
        if (!dayKey(now).equals(lastDay)) {
            rows.add(dayTitle(now));
            rows.add(entries.isEmpty() ? "·Klepni dole na ikonku a napiš záznam." : "·Dnes zatím nic.");
        }
        adapter.notifyDataSetChanged();
    }

    private void scrollToEnd() {
        list.post(() -> list.setSelection(adapter.getCount() - 1));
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
                    row.setPadding(dp(16), dp(10), dp(16), dp(10));
                    TextView tTime = new TextView(MainActivity.this);
                    tTime.setTextSize(17);
                    tTime.setTypeface(Typeface.MONOSPACE);
                    tTime.setTextColor(0xFF666666);
                    TextView tIcon = new TextView(MainActivity.this);
                    tIcon.setTextSize(22);
                    tIcon.setPadding(dp(12), 0, dp(12), 0);
                    TextView tText = new TextView(MainActivity.this);
                    tText.setTextSize(17);
                    tText.setTextColor(Color.BLACK);
                    row.addView(tTime);
                    row.addView(tIcon);
                    row.addView(tText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                }
                ((TextView) row.getChildAt(0)).setText(time(e.time));
                ((TextView) row.getChildAt(1)).setText(e.icon());
                ((TextView) row.getChildAt(2)).setText(e.text);
                return row;
            }
            String s = (String) o;
            TextView t = (TextView) view;
            if (t == null) t = new TextView(MainActivity.this);
            if (s.startsWith("·")) { // napoveda
                t.setText(s.substring(1));
                t.setTextSize(15);
                t.setTypeface(Typeface.DEFAULT, Typeface.ITALIC);
                t.setTextColor(0xFF999999);
                t.setPadding(dp(16), dp(6), dp(16), dp(6));
            } else {
                t.setText(s);
                t.setTextSize(22);
                t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
                t.setTextColor(0xFF5E35B1);
                t.setPadding(dp(16), dp(20), dp(16), dp(6));
            }
            return t;
        }
    }
}
