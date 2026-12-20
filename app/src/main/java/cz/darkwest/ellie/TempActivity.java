package cz.darkwest.ellie;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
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
import java.util.List;

/** Graf teploty z zapisu s teplomerem za posledni dny. */
public class TempActivity extends Activity {

    private Look look;
    private TextView info, detail;
    private Chart chart;
    private List<Entry> all;

    @Override
    protected void onCreate(Bundle state) {
        Look.apply(this);
        super.onCreate(state);
        if (getActionBar() != null) {
            getActionBar().setDisplayHomeAsUpEnabled(true);
            getActionBar().setTitle("🌡️ Teplota");
        }
        look = Look.get(this);
        all = new Store(this).load();

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(look.bg);
        int p = dp(16);
        root.setPadding(p, dp(12), p, p);
        Period period = new Period(this, look, "temp", this::show);
        root.addView(period.view);
        info = new TextView(this);
        info.setTextColor(look.sub);
        info.setTextSize(14);
        info.setPadding(0, dp(10), 0, dp(4));
        root.addView(info);
        detail = new TextView(this);
        detail.setTextColor(look.text);
        detail.setTextSize(15);
        detail.setGravity(android.view.Gravity.CENTER);
        detail.setPadding(dp(8), dp(8), dp(8), dp(8));
        android.graphics.drawable.GradientDrawable dg = new android.graphics.drawable.GradientDrawable();
        dg.setCornerRadius(dp(12));
        dg.setColor(look.card);
        detail.setBackground(dg);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-1, -2);
        dlp.setMargins(0, dp(4), 0, dp(6));
        root.addView(detail, dlp);
        chart = new Chart(this, look);
        chart.onDay = this::showDay;
        root.addView(chart, new LinearLayout.LayoutParams(-1, 0, 1f));
        root.addView(Graphs.tabs(this, 1, look), 0);
        setContentView(root);
        List<Long> ts = new java.util.ArrayList<>();
        for (Entry e : all) if (e.type == Entry.TEMP) ts.add(e.time);
        long[] arr = new long[ts.size()];
        for (int i = 0; i < arr.length; i++) arr[i] = ts.get(i);
        period.setTimes(arr);
        period.start();
    }

    private void show(long t0, int days) {
        long t1 = t0 + days * 24L * 3600 * 1000;
        List<long[]> pts = new ArrayList<>(); // {cas, teplota*100}
        for (Entry e : all) {
            if (e.type != 2 || e.time < t0 || e.time >= t1) continue;
            double v = MainActivity.number(e.text);
            if (v >= 34 && v <= 43) pts.add(new long[]{e.time, Math.round(v * 100)});
        }
        if (pts.isEmpty()) {
            info.setText("V tomto období není žádná teplota s číslem.");
        } else {
            long max = 0;
            long[] last = pts.get(pts.size() - 1);
            for (long[] q : pts) max = Math.max(max, q[1]);
            info.setText(String.format(MainActivity.CS, "Poslední: %.1f °C (%s %s)   ·   Nejvyšší: %.1f °C",
                    last[1] / 100.0, new SimpleDateFormat("d. M.", MainActivity.CS).format(new Date(last[0])),
                    MainActivity.time(last[0]), max / 100.0));
        }
        chart.set(pts, t0, days);
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) { finish(); return true; }
        return super.onOptionsItemSelected(item);
    }

    int dp(float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    /** Vypise vsechna mereni vybraneho dne. */
    void showDay(int i, long t0, List<long[]> pts) {
        if (i < 0) { detail.setText("Klepni na den a uvidíš všechna měření."); return; }
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(t0);
        c.add(Calendar.DAY_OF_YEAR, i);
        String d = new SimpleDateFormat("EEEE d. M.", MainActivity.CS).format(c.getTime());
        StringBuilder b = new StringBuilder(Character.toUpperCase(d.charAt(0)) + d.substring(1)).append("\n");
        int n = 0;
        for (long[] q : pts) {
            if (FoodActivity.dayIndex(start(t0), q[0]) != i) continue;
            if (n++ > 0) b.append("  ·  ");
            b.append(MainActivity.time(q[0])).append(" ");
            b.append(String.format(MainActivity.CS, "%.1f°", q[1] / 100.0));
            if (q[1] >= 3800) b.append("🔥");
        }
        if (n == 0) b.append("bez měření");
        detail.setText(b);
    }

    static Calendar start(long t0) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(t0);
        return c;
    }

    static int color(double v) {
        if (v >= 38.0) return 0xFFEF5350;   // horecka
        if (v >= 37.5) return 0xFFFFB74D;   // zvysena
        return 0xFF66BB6A;                  // v poradku
    }

    /** Za kazdy den jeden sloupek od nejnizsi po nejvyssi teplotu, barva podle nejvyssi. Klepnutim vyber dne. */
    static class Chart extends View {
        interface OnDay { void day(int i, long t0, List<long[]> pts); }
        final Look look; List<long[]> pts = new ArrayList<>(); long t0; int days = 7;
        OnDay onDay;
        double[] lo = {}, hi = {}; int sel = -1;
        float left, right, slot;
        final Paint bar = new Paint(Paint.ANTI_ALIAS_FLAG), grid = new Paint(), label = new Paint(Paint.ANTI_ALIAS_FLAG),
                value = new Paint(Paint.ANTI_ALIAS_FLAG), fever = new Paint(Paint.ANTI_ALIAS_FLAG), hl = new Paint(Paint.ANTI_ALIAS_FLAG);

        void set(List<long[]> pts, long t0, int days) {
            this.pts = pts; this.t0 = t0; this.days = days;
            lo = new double[days]; hi = new double[days];
            Calendar from = start(t0);
            for (long[] q : pts) {
                int i = FoodActivity.dayIndex(from, q[0]);
                if (i < 0 || i >= days) continue;
                double v = q[1] / 100.0;
                lo[i] = lo[i] == 0 ? v : Math.min(lo[i], v);
                hi[i] = Math.max(hi[i], v);
            }
            sel = -1;
            for (int i = days - 1; i >= 0; i--) if (hi[i] > 0) { sel = i; break; }
            if (onDay != null) onDay.day(sel, t0, pts);
            invalidate();
        }

        Chart(Context c, Look look) {
            super(c);
            this.look = look;
            float d = c.getResources().getDisplayMetrics().density;
            grid.setColor(look.divider); grid.setStrokeWidth(d);
            label.setColor(look.sub); label.setTextSize(12 * d); label.setTextAlign(Paint.Align.CENTER);
            value.setColor(look.text); value.setTextSize(12 * d); value.setTextAlign(Paint.Align.CENTER); value.setFakeBoldText(true);
            fever.setColor(0xFFEF5350); fever.setStrokeWidth(1.5f * d); fever.setStyle(Paint.Style.STROKE);
            fever.setPathEffect(new DashPathEffect(new float[]{8 * d, 6 * d}, 0));
            hl.setColor(Look.mix(look.bg, look.text, 0.10f));
        }

        @Override
        public boolean onTouchEvent(android.view.MotionEvent e) {
            if (days == 0 || slot <= 0) return false;
            int a = e.getActionMasked();
            if (a == android.view.MotionEvent.ACTION_DOWN || a == android.view.MotionEvent.ACTION_MOVE) {
                getParent().requestDisallowInterceptTouchEvent(true);
                int i = (int) ((e.getX() - left) / slot);
                if (i >= 0 && i < days && i != sel) {
                    sel = i;
                    if (onDay != null) onDay.day(sel, t0, pts);
                    invalidate();
                }
                return true;
            }
            return a == android.view.MotionEvent.ACTION_UP || super.onTouchEvent(e);
        }

        @Override
        protected void onDraw(Canvas c) {
            float d = getResources().getDisplayMetrics().density;
            left = 38 * d; right = getWidth() - 6 * d;
            float top = 12 * d, bottom = getHeight() - 26 * d;
            double min = 36.0, max = 38.5;
            for (int i = 0; i < days; i++) if (hi[i] > 0) { min = Math.min(min, lo[i]); max = Math.max(max, hi[i]); }
            min = Math.floor(min * 2) / 2 - 0.5; max = Math.ceil(max * 2) / 2 + 0.5;
            final double fmin = min, fmax = max;
            java.util.function.DoubleUnaryOperator Y = v -> bottom - (v - fmin) / (fmax - fmin) * (bottom - top);
            Paint yl = new Paint(label); yl.setTextAlign(Paint.Align.RIGHT);
            for (double v = min; v <= max + 0.001; v += 0.5) {
                float y = (float) Y.applyAsDouble(v);
                boolean whole = Math.abs(v - Math.rint(v)) < 0.01;
                if (whole) { c.drawLine(left, y, right, y, grid); c.drawText((int) v + "°", left - 6 * d, y + 4 * d, yl); }
            }
            float fy = (float) Y.applyAsDouble(38.0);
            Path fp = new Path(); fp.moveTo(left, fy); fp.lineTo(right, fy);
            c.drawPath(fp, fever);
            Paint ft = new Paint(label); ft.setColor(0xFFEF5350); ft.setTextAlign(Paint.Align.LEFT);
            c.drawText("horečka", left + 4 * d, fy - 5 * d, ft);

            slot = (right - left) / days;
            float w = Math.max(4 * d, Math.min(slot * 0.6f, 28 * d));
            if (sel >= 0) c.drawRoundRect(new RectF(left + slot * sel, top, left + slot * (sel + 1), bottom), 6 * d, 6 * d, hl);
            SimpleDateFormat f = new SimpleDateFormat(days <= 7 ? "EE d." : "d.", MainActivity.CS);
            Calendar cal = Calendar.getInstance();
            for (int i = 0; i < days; i++) {
                float cx = left + slot * (i + 0.5f);
                if (hi[i] > 0) {
                    float y1 = (float) Y.applyAsDouble(hi[i]), y0 = (float) Y.applyAsDouble(lo[i]);
                    if (y0 - y1 < w) { float m = (y0 + y1) / 2; y0 = Math.max(y0, m + w / 2); y1 = Math.min(y1, m - w / 2); }
                    bar.setColor(color(hi[i]));
                    c.drawRoundRect(new RectF(cx - w / 2, y1, cx + w / 2, y0), w / 2, w / 2, bar);
                    if (days <= 7 || i == sel)
                        c.drawText(String.format(MainActivity.CS, "%.1f", hi[i]), cx, y1 - 5 * d, value);
                }
                cal.setTimeInMillis(t0); cal.add(Calendar.DAY_OF_YEAR, i);
                int dom = cal.get(Calendar.DAY_OF_MONTH);
                if (days <= 7 || i == sel || ((dom == 1 || dom % 5 == 0) && Math.abs(i - sel) > 1))
                    c.drawText(f.format(new Date(cal.getTimeInMillis())), cx, bottom + 17 * d, i == sel ? value : label);
            }
        }
    }
}
