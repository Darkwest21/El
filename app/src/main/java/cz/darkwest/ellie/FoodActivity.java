package cz.darkwest.ellie;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MenuItem;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.List;

/** Graf jidla po dnech za zvolene obdobi: mleko a prikrm zvlast, pod tim pocet krmeni. */
public class FoodActivity extends Activity {
    static final int[] RANGES = {3, 7, 14, 30};
    static final int MILK_COLOR = 0xFF64B5F6, SOLID_COLOR = 0xFFFFB74D;

    private Look look;
    private LinearLayout chips;
    private TextView summary;
    private Chart chart;
    private List<Entry> all;

    @Override
    protected void onCreate(Bundle state) {
        Look.apply(this);
        super.onCreate(state);
        if (getActionBar() != null) {
            getActionBar().setDisplayHomeAsUpEnabled(true);
            getActionBar().setTitle("🍼 Jídlo");
        }
        look = Look.get(this);
        all = new Store(this).load();

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(look.bg);
        root.setPadding(dp(16), dp(12), dp(16), dp(16));

        chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        root.addView(chips);

        summary = new TextView(this);
        summary.setTextColor(look.text);
        summary.setTextSize(14);
        summary.setPadding(0, dp(10), 0, dp(6));
        root.addView(summary);

        chart = new Chart(this);
        root.addView(chart, new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(root);
        show(Look.prefs(this).getInt("food_days", 7));
    }

    private void show(int days) {
        Look.prefs(this).edit().putInt("food_days", days).apply();
        chips.removeAllViews();
        for (int r : RANGES) {
            TextView t = new TextView(this);
            t.setText(r + " dní");
            t.setTextSize(14);
            t.setGravity(Gravity.CENTER);
            t.setPadding(dp(4), dp(8), dp(4), dp(8));
            boolean on = r == days;
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(dp(18));
            g.setColor(on ? look.header : look.card);
            g.setStroke(dp(1), on ? look.header : look.divider);
            t.setBackground(g);
            t.setTextColor(on ? (Look.isLight(look.header) ? 0xFF111111 : 0xFFFFFFFF) : look.text);
            t.setOnClickListener(v -> show(r));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
            lp.setMargins(dp(3), 0, dp(3), 0);
            chips.addView(t, lp);
        }

        Calendar from = Calendar.getInstance();
        from.add(Calendar.DAY_OF_YEAR, -(days - 1));
        from.set(Calendar.HOUR_OF_DAY, 0); from.set(Calendar.MINUTE, 0);
        from.set(Calendar.SECOND, 0); from.set(Calendar.MILLISECOND, 0);
        double[] milk = new double[days], solid = new double[days];
        int[] feeds = new int[days];
        for (Entry e : all) {
            if (!e.isFeeding() || e.time < from.getTimeInMillis()) continue;
            int i = dayIndex(from, e.time);
            if (i < 0 || i >= days) continue;
            double v = MainActivity.number(e.text);
            if (e.type == Entry.MILK) milk[i] += v;
            else if (e.type == Entry.SOLID) solid[i] += v;
            feeds[i]++;
        }
        double sm = 0, ss = 0; int sf = 0, used = 0;
        for (int i = 0; i < days; i++) {
            sm += milk[i]; ss += solid[i]; sf += feeds[i];
            if (milk[i] + solid[i] + feeds[i] > 0) used++;
        }
        used = Math.max(used, 1);
        summary.setText(String.format(MainActivity.CS,
                "Průměr na den: 🍼 mléko %s · 🥣 příkrm %s · krmení %.1f×",
                MainActivity.formatMl(sm / used), MainActivity.formatNum(Math.round(ss / used)), sf / (double) used));
        chart.set(from.getTimeInMillis(), milk, solid, feeds);
    }

    static int dayIndex(Calendar from, long t) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(t);
        int i = 0;
        Calendar k = (Calendar) from.clone();
        while (i < 400) {
            k.add(Calendar.DAY_OF_YEAR, 1);
            if (t < k.getTimeInMillis()) return i;
            i++;
        }
        return -1;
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
        long t0; double[] milk = {}, solid = {}; int[] feeds = {};
        final Paint pm = new Paint(Paint.ANTI_ALIAS_FLAG), ps = new Paint(Paint.ANTI_ALIAS_FLAG),
                grid = new Paint(), label = new Paint(Paint.ANTI_ALIAS_FLAG), value = new Paint(Paint.ANTI_ALIAS_FLAG);

        Chart(Context c) {
            super(c);
            float d = c.getResources().getDisplayMetrics().density;
            pm.setColor(MILK_COLOR); ps.setColor(SOLID_COLOR);
            grid.setColor(look.divider); grid.setStrokeWidth(d);
            label.setColor(look.sub); label.setTextSize(11 * d); label.setTextAlign(Paint.Align.CENTER);
            value.setColor(look.text); value.setTextSize(11 * d); value.setTextAlign(Paint.Align.CENTER);
        }

        void set(long t0, double[] milk, double[] solid, int[] feeds) {
            this.t0 = t0; this.milk = milk; this.solid = solid; this.feeds = feeds;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas c) {
            float d = getResources().getDisplayMetrics().density;
            int n = milk.length;
            if (n == 0) return;
            float left = 4 * d, right = getWidth() - 4 * d, top = 34 * d, bottom = getHeight() - (n <= 14 ? 44 : 30) * d;
            // legenda
            c.drawRect(left, 6 * d, left + 12 * d, 18 * d, pm);
            Paint lt = new Paint(label); lt.setTextAlign(Paint.Align.LEFT); lt.setTextSize(13 * d); lt.setColor(look.text);
            c.drawText("mléko (ml)", left + 18 * d, 17 * d, lt);
            float x2 = left + 18 * d + lt.measureText("mléko (ml)") + 18 * d;
            c.drawRect(x2, 6 * d, x2 + 12 * d, 18 * d, ps);
            c.drawText("příkrm", x2 + 18 * d, 17 * d, lt);

            double max = 1;
            for (int i = 0; i < n; i++) max = Math.max(max, milk[i] + solid[i]);
            max = Math.ceil(max / 100) * 100;
            for (int k = 1; k <= 4; k++) {
                float y = (float) (bottom - (bottom - top) * k / 4.0);
                c.drawLine(left, y, right, y, grid);
            }
            c.drawLine(left, bottom, right, bottom, grid);
            float slot = (right - left) / n, w = Math.min(slot * 0.7f, 40 * d);
            SimpleDateFormat f = new SimpleDateFormat(n <= 7 ? "EE d." : "d.", MainActivity.CS);
            Calendar cal = Calendar.getInstance();
            for (int i = 0; i < n; i++) {
                float cx = left + slot * (i + 0.5f);
                float hm = (float) ((bottom - top) * milk[i] / max), hs = (float) ((bottom - top) * solid[i] / max);
                c.drawRoundRect(new RectF(cx - w / 2, bottom - hm, cx + w / 2, bottom), 3 * d, 3 * d, pm);
                c.drawRoundRect(new RectF(cx - w / 2, bottom - hm - hs, cx + w / 2, bottom - hm), 3 * d, 3 * d, ps);
                double tot = milk[i] + solid[i];
                if (tot > 0 && n <= 14) c.drawText(MainActivity.formatNum(tot), cx, bottom - hm - hs - 4 * d, value);
                cal.setTimeInMillis(t0); cal.add(Calendar.DAY_OF_YEAR, i);
                if (n <= 14 || i % 3 == 0 || i == n - 1)
                    c.drawText(f.format(new Date(cal.getTimeInMillis())), cx, bottom + 14 * d, label);
                if (n <= 14 && feeds[i] > 0) c.drawText(feeds[i] + "×", cx, bottom + 30 * d, label);
            }
        }
    }
}
