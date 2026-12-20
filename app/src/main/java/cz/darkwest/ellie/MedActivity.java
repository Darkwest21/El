package cz.darkwest.ellie;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.MenuItem;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Graf leku po dnech: kolikrat se ktery lek dal, kazdy lek svou barvou. */
public class MedActivity extends Activity {
    static final int[] COLORS = {0xFF81C784, 0xFFE57373, 0xFF64B5F6, 0xFFFFB74D, 0xFFBA68C8, 0xFF4DD0E1, 0xFFF06292, 0xFFAED581};

    private Look look;
    private TextView summary;
    private Chart chart;
    private List<Entry> all;

    @Override
    protected void onCreate(Bundle state) {
        Look.apply(this);
        super.onCreate(state);
        if (getActionBar() != null) {
            getActionBar().setDisplayHomeAsUpEnabled(true);
            getActionBar().setTitle(Entry.ICONS[Entry.MED] + " Léky");
        }
        look = Look.get(this);
        all = new Store(this).load();

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(look.bg);
        root.setPadding(dp(16), dp(12), dp(16), dp(16));
        Period period = new Period(this, look, "med", this::show);
        root.addView(period.view);
        summary = new TextView(this);
        summary.setTextColor(look.text);
        summary.setTextSize(14);
        summary.setPadding(0, dp(10), 0, dp(6));
        root.addView(summary);
        chart = new Chart(this);
        root.addView(chart, new LinearLayout.LayoutParams(-1, 0, 1f));
        root.addView(Graphs.tabs(this, 2, look), 0);
        setContentView(root);
        List<Long> ts = new java.util.ArrayList<>();
        for (Entry e : all) if (e.type == Entry.MED && e.plan != 1) ts.add(e.time);
        long[] arr = new long[ts.size()];
        for (int i = 0; i < arr.length; i++) arr[i] = ts.get(i);
        period.setTimes(arr);
        period.start();
    }

    /** "BioGaia (23. den)" -> "BioGaia", "nurofen 2,5 ml" -> "Nurofen". */
    static String name(String text) {
        String t = text == null ? "" : text.trim();
        int p = t.indexOf('(');
        if (p > 0) t = t.substring(0, p).trim();
        t = t.replaceAll("[\\d.,]+\\s*(ml|mg|kapk\\w*|×|x)?", "").trim();
        if (t.isEmpty()) return "Lék";
        String first = t.split("\\s+")[0];
        if (first.equalsIgnoreCase("Oko")) return "Oko (kapky)";
        return Character.toUpperCase(first.charAt(0)) + first.substring(1);
    }

    private void show(long t0, int days) {
        Calendar from = Calendar.getInstance();
        from.setTimeInMillis(t0);
        long t1 = t0 + days * 24L * 3600 * 1000 + 3600 * 1000;
        Map<String, int[]> per = new LinkedHashMap<>();
        Map<String, Integer> total = new LinkedHashMap<>();
        for (Entry e : all) {
            if (e.type != Entry.MED || e.plan == 1 || e.time < t0 || e.time >= t1) continue;
            int i = FoodActivity.dayIndex(from, e.time);
            if (i < 0 || i >= days) continue;
            String n = name(e.text);
            int[] arr = per.get(n);
            if (arr == null) { arr = new int[days]; per.put(n, arr); }
            arr[i]++;
            total.put(n, (total.containsKey(n) ? total.get(n) : 0) + 1);
        }
        if (total.isEmpty()) summary.setText("V tomto období nejsou žádné léky.");
        else {
            StringBuilder b = new StringBuilder("Celkem: ");
            boolean first = true;
            for (Map.Entry<String, Integer> x : total.entrySet()) {
                if (!first) b.append(" · ");
                b.append(x.getKey()).append(" ").append(x.getValue()).append("×");
                first = false;
            }
            summary.setText(b);
        }
        chart.set(t0, days, new ArrayList<>(per.keySet()), new ArrayList<>(per.values()));
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) { finish(); return true; }
        return super.onOptionsItemSelected(item);
    }

    int dp(int v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    class Chart extends View {
        long t0; int days; List<String> names = new ArrayList<>(); List<int[]> counts = new ArrayList<>();
        final Paint grid = new Paint(), label = new Paint(Paint.ANTI_ALIAS_FLAG), value = new Paint(Paint.ANTI_ALIAS_FLAG),
                bar = new Paint(Paint.ANTI_ALIAS_FLAG);

        Chart(Context c) {
            super(c);
            float d = c.getResources().getDisplayMetrics().density;
            grid.setColor(look.divider); grid.setStrokeWidth(d);
            label.setColor(look.sub); label.setTextSize(11 * d); label.setTextAlign(Paint.Align.CENTER);
            value.setColor(look.text); value.setTextSize(11 * d); value.setTextAlign(Paint.Align.CENTER);
        }

        void set(long t0, int days, List<String> names, List<int[]> counts) {
            this.t0 = t0; this.days = days; this.names = names; this.counts = counts;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas c) {
            float d = getResources().getDisplayMetrics().density;
            int n = days;
            if (n == 0) return;
            // legenda, muze byt na vic radku
            Paint lt = new Paint(label); lt.setTextAlign(Paint.Align.LEFT); lt.setTextSize(13 * d); lt.setColor(look.text);
            float x = 4 * d, y = 6 * d;
            for (int k = 0; k < names.size(); k++) {
                float w = 18 * d + lt.measureText(names.get(k)) + 14 * d;
                if (x + w > getWidth() && x > 4 * d) { x = 4 * d; y += 20 * d; }
                bar.setColor(COLORS[k % COLORS.length]);
                c.drawRect(x, y, x + 12 * d, y + 12 * d, bar);
                c.drawText(names.get(k), x + 18 * d, y + 11 * d, lt);
                x += w;
            }
            float left = 4 * d, right = getWidth() - 4 * d, top = y + 28 * d, bottom = getHeight() - 30 * d;
            int max = 1;
            for (int i = 0; i < n; i++) {
                int s = 0;
                for (int[] a : counts) s += a[i];
                max = Math.max(max, s);
            }
            for (int k = 1; k <= max && max <= 8; k++) {
                float gy = bottom - (bottom - top) * k / (float) max;
                c.drawLine(left, gy, right, gy, grid);
            }
            c.drawLine(left, bottom, right, bottom, grid);
            float slot = (right - left) / n, w = Math.min(slot * 0.7f, 40 * d);
            SimpleDateFormat f = new SimpleDateFormat(n <= 7 ? "EE d." : "d.", MainActivity.CS);
            Calendar cal = Calendar.getInstance();
            for (int i = 0; i < n; i++) {
                float cx = left + slot * (i + 0.5f), yb = bottom;
                int s = 0;
                for (int k = 0; k < counts.size(); k++) {
                    int v = counts.get(k)[i];
                    if (v == 0) continue;
                    float h = (bottom - top) * v / (float) max;
                    bar.setColor(COLORS[k % COLORS.length]);
                    c.drawRoundRect(new RectF(cx - w / 2, yb - h + d, cx + w / 2, yb), 3 * d, 3 * d, bar);
                    yb -= h; s += v;
                }
                if (s > 0 && n <= 14) c.drawText(s + "×", cx, yb - 4 * d, value);
                cal.setTimeInMillis(t0); cal.add(Calendar.DAY_OF_YEAR, i);
                if (n <= 14 || i % 5 == 0 || i == n - 1)
                    c.drawText(f.format(new Date(cal.getTimeInMillis())), cx, bottom + 14 * d, label);
            }
        }
    }
}
