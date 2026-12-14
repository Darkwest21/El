package cz.darkwest.ellie;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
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
    static final int DAYS = 5;

    @Override
    protected void onCreate(Bundle state) {
        Look.apply(this);
        super.onCreate(state);
        if (getActionBar() != null) {
            getActionBar().setDisplayHomeAsUpEnabled(true);
            getActionBar().setTitle("🌡️ Teplota · " + DAYS + " dní");
        }
        Look look = Look.get(this);

        Calendar from = Calendar.getInstance();
        from.add(Calendar.DAY_OF_YEAR, -(DAYS - 1));
        from.set(Calendar.HOUR_OF_DAY, 0); from.set(Calendar.MINUTE, 0);
        from.set(Calendar.SECOND, 0); from.set(Calendar.MILLISECOND, 0);
        long t0 = from.getTimeInMillis();

        List<long[]> pts = new ArrayList<>(); // {cas, teplota*100}
        for (Entry e : new Store(this).load()) {
            if (e.type != 2 || e.time < t0) continue;
            double v = MainActivity.number(e.text);
            if (v >= 34 && v <= 43) pts.add(new long[]{e.time, Math.round(v * 100)});
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(look.bg);
        int p = dp(16);
        root.setPadding(p, p, p, p);

        TextView info = new TextView(this);
        info.setTextColor(look.sub);
        info.setTextSize(14);
        if (pts.isEmpty()) {
            info.setText("Za posledních " + DAYS + " dní není žádná teplota s číslem.\nZapiš ji přes 🌡️, třeba „37,8“.");
        } else {
            long max = 0;
            long[] last = pts.get(pts.size() - 1);
            for (long[] q : pts) max = Math.max(max, q[1]);
            info.setText(String.format(MainActivity.CS, "Poslední: %.1f °C (%s %s)    Nejvyšší: %.1f °C",
                    last[1] / 100.0, MainActivity.dayTitle(last[0]).replace("Dnes · ", "dnes ").replaceAll(" ·.*", ""),
                    MainActivity.time(last[0]), max / 100.0));
        }
        root.addView(info);
        root.addView(new Chart(this, look, pts, t0), new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(root);
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) { finish(); return true; }
        return super.onOptionsItemSelected(item);
    }

    int dp(float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    static class Chart extends View {
        final Look look; final List<long[]> pts; final long t0;
        final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG), dot = new Paint(Paint.ANTI_ALIAS_FLAG),
                grid = new Paint(), label = new Paint(Paint.ANTI_ALIAS_FLAG), fever = new Paint();

        Chart(Context c, Look look, List<long[]> pts, long t0) {
            super(c);
            this.look = look; this.pts = pts; this.t0 = t0;
            float d = c.getResources().getDisplayMetrics().density;
            line.setColor(0xFFFF8A65); line.setStrokeWidth(3 * d); line.setStyle(Paint.Style.STROKE);
            dot.setColor(0xFFFF8A65);
            grid.setColor(look.divider); grid.setStrokeWidth(d);
            label.setColor(look.sub); label.setTextSize(12 * d);
            fever.setColor(0xFFE57373); fever.setStrokeWidth(1.5f * d); fever.setStyle(Paint.Style.STROKE);
            fever.setPathEffect(new DashPathEffect(new float[]{8 * d, 6 * d}, 0));
        }

        @Override
        protected void onDraw(Canvas c) {
            float d = getResources().getDisplayMetrics().density;
            float left = 40 * d, top = 16 * d, right = getWidth() - 8 * d, bottom = getHeight() - 28 * d;
            double lo = 36.0, hi = 39.0;
            for (long[] q : pts) { lo = Math.min(lo, Math.floor(q[1] / 100.0)); hi = Math.max(hi, Math.ceil(q[1] / 100.0)); }
            long span = DAYS * 24L * 3600 * 1000;
            // vodorovne cary po 0,5 °C
            for (double v = lo; v <= hi + 0.001; v += 0.5) {
                float y = (float) (bottom - (v - lo) / (hi - lo) * (bottom - top));
                c.drawLine(left, y, right, y, grid);
                if (Math.abs(v - Math.rint(v)) < 0.01) c.drawText((int) v + "°", 4 * d, y + 4 * d, label);
            }
            // hranice horecky 38 °C
            float fy = (float) (bottom - (38.0 - lo) / (hi - lo) * (bottom - top));
            Path fp = new Path(); fp.moveTo(left, fy); fp.lineTo(right, fy);
            c.drawPath(fp, fever);
            // dny
            SimpleDateFormat f = new SimpleDateFormat("d. M.", MainActivity.CS);
            for (int i = 0; i < DAYS; i++) {
                float x = left + (right - left) * i / DAYS;
                c.drawLine(x, top, x, bottom, grid);
                Calendar cal = Calendar.getInstance(); cal.setTimeInMillis(t0); cal.add(Calendar.DAY_OF_YEAR, i);
                c.drawText(f.format(new Date(cal.getTimeInMillis())), x + 4 * d, bottom + 18 * d, label);
            }
            if (pts.isEmpty()) return;
            Path path = new Path();
            for (int i = 0; i < pts.size(); i++) {
                long[] q = pts.get(i);
                float x = left + (right - left) * (q[0] - t0) / (float) span;
                float y = (float) (bottom - (q[1] / 100.0 - lo) / (hi - lo) * (bottom - top));
                if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
                c.drawCircle(x, y, 4.5f * d, dot);
            }
            c.drawPath(path, line);
        }
    }
}
