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
    static final int MILK_COLOR = 0xFF64B5F6, SOLID_COLOR = 0xFFFFB74D;

    private Look look;
    private LinearLayout tiles;
    private TextView tMilk, tSolid, tFeeds, detail;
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

        Period period = new Period(this, look, "food", this::show);
        root.addView(period.view);

        tiles = new LinearLayout(this);
        tiles.setOrientation(LinearLayout.HORIZONTAL);
        tiles.setPadding(0, dp(10), 0, dp(4));
        tMilk = tile(tiles, "Ø mléko za den", MILK_COLOR);
        tSolid = tile(tiles, "Ø příkrm za den", SOLID_COLOR);
        tFeeds = tile(tiles, "Ø krmení za den", look.header);
        root.addView(tiles);

        detail = new TextView(this);
        detail.setTextColor(look.text);
        detail.setTextSize(15);
        detail.setGravity(android.view.Gravity.CENTER);
        detail.setPadding(dp(8), dp(8), dp(8), dp(8));
        GradientDrawable dg = new GradientDrawable();
        dg.setCornerRadius(dp(12));
        dg.setColor(look.card);
        detail.setBackground(dg);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-1, -2);
        dlp.setMargins(0, dp(6), 0, dp(4));
        root.addView(detail, dlp);

        chart = new Chart(this);
        root.addView(chart, new LinearLayout.LayoutParams(-1, 0, 1f));
        Graphs.bar(this, 0, look);
        setContentView(root);
        List<Long> ts = new java.util.ArrayList<>();
        for (Entry e : all) if (e.isFeeding()) ts.add(e.time);
        long[] arr = new long[ts.size()];
        for (int i = 0; i < arr.length; i++) arr[i] = ts.get(i);
        period.setTimes(arr);
        period.start();
    }

    private void show(long t0, int days) {
        Calendar from = Calendar.getInstance();
        from.setTimeInMillis(t0);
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
        // prumer jen ze dnu, kdy neco bylo zapsane (a ne z budoucnosti)
        double sm = 0, ss = 0; int sf = 0, used = 0;
        for (int i = 0; i < days; i++) {
            sm += milk[i]; ss += solid[i]; sf += feeds[i];
            if (milk[i] + solid[i] + feeds[i] > 0) used++;
        }
        int u = Math.max(used, 1);
        tMilk.setText(used == 0 ? "–" : Math.round(sm / u) + "\u00A0ml");
        tSolid.setText(used == 0 ? "–" : String.valueOf(Math.round(ss / u)));
        tFeeds.setText(used == 0 ? "–" : String.format(MainActivity.CS, "%.1f×", sf / (double) u));
        chart.set(from.getTimeInMillis(), milk, solid, feeds, used == 0 ? 0 : (sm + ss) / u);
    }

    private TextView tile(LinearLayout parent, String caption, int color) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(android.view.Gravity.CENTER);
        box.setPadding(dp(4), dp(8), dp(4), dp(8));
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(12));
        g.setColor(look.card);
        box.setBackground(g);
        TextView v = new TextView(this);
        v.setTextSize(20);
        v.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        v.setTextColor(color);
        v.setGravity(android.view.Gravity.CENTER);
        box.addView(v);
        TextView c = new TextView(this);
        c.setText(caption);
        c.setTextSize(12);
        c.setTextColor(look.sub);
        c.setGravity(android.view.Gravity.CENTER);
        box.addView(c);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
        lp.setMargins(dp(3), 0, dp(3), 0);
        parent.addView(box, lp);
        return v;
    }

    /** Text nad grafem pro vybrany den. */
    void showDay(int i, long t0, double[] milk, double[] solid, int[] feeds) {
        if (i < 0) { detail.setText("Klepni na sloupec a uvidíš přesná čísla dne."); return; }
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(t0);
        c.add(Calendar.DAY_OF_YEAR, i);
        String d = new SimpleDateFormat("EEEE d. M.", MainActivity.CS).format(c.getTime());
        d = Character.toUpperCase(d.charAt(0)) + d.substring(1);
        StringBuilder b = new StringBuilder(d).append(":  ");
        b.append(Entry.ICONS[Entry.MILK]).append(" ").append(MainActivity.formatMl(milk[i]));
        if (solid[i] > 0) b.append("  ").append(Entry.ICONS[Entry.SOLID]).append(" ").append(MainActivity.formatNum(solid[i]));
        b.append("  · ").append(feeds[i]).append("× krmení");
        detail.setText(b);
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
        long t0; double[] milk = {}, solid = {}; int[] feeds = {}; double avg;
        int sel = -1;
        final Paint pm = new Paint(Paint.ANTI_ALIAS_FLAG), ps = new Paint(Paint.ANTI_ALIAS_FLAG),
                grid = new Paint(), label = new Paint(Paint.ANTI_ALIAS_FLAG), value = new Paint(Paint.ANTI_ALIAS_FLAG),
                avgP = new Paint(Paint.ANTI_ALIAS_FLAG), hl = new Paint(Paint.ANTI_ALIAS_FLAG);
        float left, right, top, bottom, slot;

        Chart(Context c) {
            super(c);
            float d = c.getResources().getDisplayMetrics().density;
            pm.setColor(MILK_COLOR); ps.setColor(SOLID_COLOR);
            grid.setColor(look.divider); grid.setStrokeWidth(d);
            label.setColor(look.sub); label.setTextSize(12 * d); label.setTextAlign(Paint.Align.CENTER);
            value.setColor(look.text); value.setTextSize(12 * d); value.setTextAlign(Paint.Align.CENTER);
            value.setFakeBoldText(true);
            avgP.setColor(look.text); avgP.setStrokeWidth(1.5f * d); avgP.setStyle(Paint.Style.STROKE);
            avgP.setPathEffect(new android.graphics.DashPathEffect(new float[]{6 * d, 5 * d}, 0));
            hl.setColor(Look.mix(look.bg, look.text, 0.10f));
        }

        void set(long t0, double[] milk, double[] solid, int[] feeds, double avg) {
            this.t0 = t0; this.milk = milk; this.solid = solid; this.feeds = feeds; this.avg = avg;
            sel = -1;
            for (int i = milk.length - 1; i >= 0; i--) if (milk[i] + solid[i] + feeds[i] > 0) { sel = i; break; }
            showDay(sel, t0, milk, solid, feeds);
            invalidate();
        }

        @Override
        public boolean onTouchEvent(android.view.MotionEvent e) {
            if (milk.length == 0 || slot <= 0) return false;
            int a = e.getActionMasked();
            if (a == android.view.MotionEvent.ACTION_DOWN || a == android.view.MotionEvent.ACTION_MOVE) {
                getParent().requestDisallowInterceptTouchEvent(true);
                int i = (int) ((e.getX() - left) / slot);
                if (i >= 0 && i < milk.length && i != sel) {
                    sel = i;
                    showDay(sel, t0, milk, solid, feeds);
                    invalidate();
                }
                return true;
            }
            return a == android.view.MotionEvent.ACTION_UP || super.onTouchEvent(e);
        }

        /** Hezky krok osy: 50, 100, 200, 250, 500 ... */
        double step(double max) {
            double[] nice = {50, 100, 200, 250, 500, 1000, 2000, 2500, 5000};
            for (double s : nice) if (max / s <= 5) return s;
            return Math.ceil(max / 5000) * 1000;
        }

        @Override
        protected void onDraw(Canvas c) {
            float d = getResources().getDisplayMetrics().density;
            int n = milk.length;
            if (n == 0) return;
            double max = 1;
            for (int i = 0; i < n; i++) max = Math.max(max, milk[i] + solid[i]);
            max = Math.max(max, avg);
            double st = step(max);
            double top_ = Math.ceil(max / st) * st;
            if (top_ < max * 1.08) top_ += st; // misto na cisla nad sloupci
            // osa Y vlevo
            Paint yl = new Paint(label); yl.setTextAlign(Paint.Align.RIGHT);
            String widest = (long) top_ + "";
            left = yl.measureText(widest) + 10 * d;
            right = getWidth() - 4 * d; top = 24 * d; bottom = getHeight() - 26 * d;
            for (double v = 0; v <= top_ + 0.1; v += st) {
                float y = (float) (bottom - (bottom - top) * v / top_);
                c.drawLine(left, y, right, y, grid);
                c.drawText(String.valueOf((long) v), left - 6 * d, y + 4 * d, yl);
            }
            Paint unit = new Paint(yl); unit.setTextAlign(Paint.Align.LEFT);
            c.drawText("ml", 0, 11 * d, unit);
            slot = (right - left) / n;
            float w = Math.max(2 * d, Math.min(slot * 0.72f, 44 * d));
            // vybrany den - podklad
            if (sel >= 0) c.drawRoundRect(new RectF(left + slot * sel, top, left + slot * (sel + 1), bottom), 6 * d, 6 * d, hl);
            SimpleDateFormat f = new SimpleDateFormat(n <= 7 ? "EE d." : "d.", MainActivity.CS);
            Calendar cal = Calendar.getInstance();
            for (int i = 0; i < n; i++) {
                float cx = left + slot * (i + 0.5f);
                float hm = (float) ((bottom - top) * milk[i] / top_), hs = (float) ((bottom - top) * solid[i] / top_);
                float r = Math.min(4 * d, w / 2);
                if (hm > 0) c.drawRoundRect(new RectF(cx - w / 2, bottom - hm, cx + w / 2, bottom), r, r, pm);
                if (hs > 0) c.drawRoundRect(new RectF(cx - w / 2, bottom - hm - hs, cx + w / 2, bottom - hm + (hm > 0 ? r : 0)), r, r, ps);
                double tot = milk[i] + solid[i];
                if (tot > 0 && (n <= 7 || i == sel))
                    c.drawText(MainActivity.formatNum(tot), cx, bottom - hm - hs - 5 * d, value);
                cal.setTimeInMillis(t0); cal.add(Calendar.DAY_OF_YEAR, i);
                int dom = cal.get(Calendar.DAY_OF_MONTH);
                if (n <= 7 || i == sel || ((dom == 1 || dom % 5 == 0) && Math.abs(i - sel) > 1)) {
                    Paint lp = i == sel ? value : label;
                    c.drawText(f.format(new Date(cal.getTimeInMillis())), cx, bottom + 17 * d, lp);
                }
            }
            // prumer
            if (avg > 0) {
                float y = (float) (bottom - (bottom - top) * avg / top_);
                android.graphics.Path path = new android.graphics.Path();
                path.moveTo(left, y); path.lineTo(right, y);
                c.drawPath(path, avgP);
                String t = "Ø " + Math.round(avg);
                // popisek vlevo na ose (neprekryva cisla nad sloupci)
                Paint at = new Paint(value); at.setTextAlign(Paint.Align.RIGHT);
                float room = left - 4 * d;
                while (at.measureText(t) > room && at.getTextSize() > 6 * d) at.setTextSize(at.getTextSize() - d);
                float tw = at.measureText(t);
                Paint bgp = new Paint(Paint.ANTI_ALIAS_FLAG); bgp.setColor(look.bg);
                c.drawRoundRect(new RectF(left - tw - 6 * d, y - 9 * d, left, y + 9 * d), 6 * d, 6 * d, bgp);
                c.drawText(t, left - 3 * d, y + 4 * d, at);
            }
        }
    }
}
