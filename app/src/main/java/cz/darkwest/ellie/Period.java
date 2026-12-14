package cz.darkwest.ellie;

import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Calendar;

/** Vyber obdobi pro grafy: Tyden / Mesic a sipkami dozadu a dopredu. */
public class Period {
    public interface Listener { void changed(long from, int days); }

    private final Activity a;
    private final Look look;
    private final String key;
    private final Listener listener;
    private int mode;      // 0 = tyden, 1 = mesic
    private int offset;    // 0 = aktualni, -1 = predchozi ...
    public final LinearLayout view;
    private final LinearLayout modes;
    private final TextView label, prev, next;
    private final Timeline timeline;
    private long[] times = new long[0];
    private int minOffset = -5;

    public Period(Activity a, Look look, String key, Listener l) {
        this.a = a; this.look = look; this.key = key; this.listener = l;
        mode = Look.prefs(a).getInt(key + "_mode", 0);
        view = new LinearLayout(a);
        view.setOrientation(LinearLayout.VERTICAL);

        modes = new LinearLayout(a);
        modes.setOrientation(LinearLayout.HORIZONTAL);
        view.addView(modes);

        LinearLayout nav = new LinearLayout(a);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setGravity(Gravity.CENTER_VERTICAL);
        nav.setPadding(0, dp(8), 0, 0);
        prev = arrow("‹");
        next = arrow("›");
        label = new TextView(a);
        label.setTextSize(17);
        label.setTypeface(Typeface.DEFAULT_BOLD);
        label.setTextColor(look.text);
        label.setGravity(Gravity.CENTER);
        prev.setOnClickListener(v -> { if (offset > minOffset) { offset--; update(); } });
        next.setOnClickListener(v -> { if (offset < 0) { offset++; update(); } });
        prev.setContentDescription("Předchozí");
        next.setContentDescription("Další");
        nav.addView(prev, new LinearLayout.LayoutParams(dp(52), dp(44)));
        nav.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        nav.addView(next, new LinearLayout.LayoutParams(dp(52), dp(44)));
        view.addView(nav);

        timeline = new Timeline(a);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-1, dp(58));
        tl.setMargins(0, dp(8), 0, 0);
        view.addView(timeline, tl);
    }

    /** Casy zapisu, ktere graf ukazuje: posuvnik podle nich vi, odkdy data jsou a kde jich je vic. */
    public void setTimes(long[] times) {
        this.times = times == null ? new long[0] : times;
    }

    public void start() { update(); }

    private TextView arrow(String s) {
        TextView t = new TextView(a);
        t.setText(s);
        t.setTextSize(26);
        t.setGravity(Gravity.CENTER);
        t.setTextColor(look.header);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(22));
        g.setColor(look.card);
        t.setBackground(g);
        return t;
    }

    private void update() {
        computeRange();
        modes.removeAllViews();
        String[] names = {"Týden", "Měsíc"};
        for (int i = 0; i < 2; i++) {
            final int m = i;
            TextView t = new TextView(a);
            t.setText(names[i]);
            t.setTextSize(15);
            t.setGravity(Gravity.CENTER);
            t.setPadding(dp(4), dp(9), dp(4), dp(9));
            boolean on = i == mode;
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(dp(18));
            g.setColor(on ? look.header : look.card);
            t.setBackground(g);
            t.setTextColor(on ? (Look.isLight(look.header) ? 0xFF111111 : 0xFFFFFFFF) : look.text);
            t.setOnClickListener(v -> {
                mode = m; offset = 0;
                Look.prefs(a).edit().putInt(key + "_mode", m).apply();
                update();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(dp(3), 0, dp(3), 0);
            modes.addView(t, lp);
        }

        Calendar from = Calendar.getInstance();
        from.set(Calendar.HOUR_OF_DAY, 0); from.set(Calendar.MINUTE, 0);
        from.set(Calendar.SECOND, 0); from.set(Calendar.MILLISECOND, 0);
        int days;
        if (mode == 0) { // tyden pondeli - nedele
            int dow = (from.get(Calendar.DAY_OF_WEEK) + 5) % 7; // pondeli = 0
            from.add(Calendar.DAY_OF_YEAR, -dow + 7 * offset);
            days = 7;
            Calendar to = (Calendar) from.clone();
            to.add(Calendar.DAY_OF_YEAR, 6);
            SimpleDateFormat f = new SimpleDateFormat("d. M.", MainActivity.CS);
            label.setText(f.format(from.getTime()) + " – " + f.format(to.getTime())
                    + (to.get(Calendar.YEAR) != Calendar.getInstance().get(Calendar.YEAR) ? " " + to.get(Calendar.YEAR) : ""));
        } else {
            from.set(Calendar.DAY_OF_MONTH, 1);
            from.add(Calendar.MONTH, offset);
            days = from.getActualMaximum(Calendar.DAY_OF_MONTH);
            String m = new SimpleDateFormat("LLLL yyyy", MainActivity.CS).format(from.getTime());
            label.setText(Character.toUpperCase(m.charAt(0)) + m.substring(1));
        }
        next.setAlpha(offset < 0 ? 1f : 0.3f);
        prev.setAlpha(offset > minOffset ? 1f : 0.3f);
        timeline.invalidate();
        listener.changed(from.getTimeInMillis(), days);
    }

    /** Zacatek obdobi s danym posunem (tyden od pondeli, mesic od 1.). */
    private Calendar start(int off) {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
        if (mode == 0) {
            c.add(Calendar.DAY_OF_YEAR, -((c.get(Calendar.DAY_OF_WEEK) + 5) % 7) + 7 * off);
        } else {
            c.set(Calendar.DAY_OF_MONTH, 1);
            c.add(Calendar.MONTH, off);
        }
        return c;
    }

    /** Posun obdobi, do ktereho patri cas t (0 = aktualni). */
    private int offsetOf(long t) {
        Calendar now = start(0), c = Calendar.getInstance();
        c.setTimeInMillis(t);
        if (mode == 1) return (c.get(Calendar.YEAR) - now.get(Calendar.YEAR)) * 12 + c.get(Calendar.MONTH) - now.get(Calendar.MONTH);
        long d = Math.floorDiv(t - now.getTimeInMillis() + 2 * 3600000L, 24 * 3600000L); // +2 h kvuli letnimu casu
        return (int) Math.floorDiv(d, 7);
    }

    private void computeRange() {
        long first = Long.MAX_VALUE;
        for (long t : times) first = Math.min(first, t);
        int min = first == Long.MAX_VALUE ? 0 : offsetOf(first);
        int floor = mode == 0 ? -104 : -24, least = mode == 0 ? -7 : -5;
        minOffset = Math.max(floor, Math.min(min, least));
        if (offset < minOffset) offset = minOffset;
    }

    /** Posuvnik: kazde obdobi jeden dilek, slabe sloupky = kolik je zapisu, jezdec = zvolene obdobi. Tahem nebo klepnutim. */
    private class Timeline extends android.view.View {
        final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        final android.graphics.RectF r = new android.graphics.RectF();
        boolean dragging;

        Timeline(Activity c) {
            super(c);
            setContentDescription("Posuvník období");
        }

        int slots() { return -minOffset + 1; }

        float slotW() { return (getWidth() - 2f * pad()) / slots(); }

        float pad() { return dp(6); }

        int slotAt(float x) {
            int i = (int) Math.floor((x - pad()) / slotW());
            return Math.max(0, Math.min(slots() - 1, i));
        }

        @Override
        protected void onDraw(android.graphics.Canvas c) {
            int n = slots();
            float w = slotW(), top = dp(4), trackH = dp(30), bottom = top + trackH;
            // drazka
            p.setColor(look.card);
            r.set(pad(), top, getWidth() - pad(), bottom);
            c.drawRoundRect(r, dp(10), dp(10), p);
            // hustota zapisu
            int[] cnt = new int[n];
            int max = 1;
            for (long t : times) {
                int i = offsetOf(t) - minOffset;
                if (i >= 0 && i < n) max = Math.max(max, ++cnt[i]);
            }
            int sel = offset - minOffset;
            for (int i = 0; i < n; i++) {
                if (cnt[i] == 0) continue;
                float h = (trackH - dp(10)) * (0.15f + 0.85f * cnt[i] / max);
                float cx = pad() + w * (i + 0.5f), bw = Math.max(dp(2), Math.min(w * 0.45f, dp(10)));
                p.setColor(Look.mix(look.card, look.sub, 0.55f));
                r.set(cx - bw / 2, bottom - dp(5) - h, cx + bw / 2, bottom - dp(5));
                c.drawRoundRect(r, dp(2), dp(2), p);
            }
            // jezdec
            float x0 = pad() + w * sel, x1 = x0 + w;
            float min = dp(dragging ? 26 : 22);
            if (x1 - x0 < min) { float cx = (x0 + x1) / 2; x0 = cx - min / 2; x1 = cx + min / 2; }
            p.setColor(look.header);
            p.setAlpha(dragging ? 120 : 80);
            r.set(x0, top - dp(2), x1, bottom + dp(2));
            c.drawRoundRect(r, dp(11), dp(11), p);
            p.setAlpha(255);
            p.setStyle(android.graphics.Paint.Style.STROKE);
            p.setStrokeWidth(dp(2));
            c.drawRoundRect(r, dp(11), dp(11), p);
            p.setStyle(android.graphics.Paint.Style.FILL);
            // popisky mesicu
            p.setTextSize(dp(11));
            p.setTextAlign(android.graphics.Paint.Align.CENTER);
            SimpleDateFormat f = new SimpleDateFormat("LLL", MainActivity.CS);
            float lastRight = -1000;
            for (int i = 0; i < n; i++) {
                Calendar s0 = start(minOffset + i);
                boolean label = true;
                if (mode == 0) { // tyden: popisek jen u tydne, kde zacina mesic
                    Calendar end = (Calendar) s0.clone();
                    end.add(Calendar.DAY_OF_YEAR, 6);
                    boolean starts = s0.get(Calendar.DAY_OF_MONTH) == 1 || end.get(Calendar.MONTH) != s0.get(Calendar.MONTH);
                    label = i == 0 || starts;
                    if (end.get(Calendar.MONTH) != s0.get(Calendar.MONTH)) s0 = end;
                }
                if (!label) continue;
                String t = f.format(s0.getTime()).replace(".", "");
                float cx = pad() + w * (i + 0.5f), tw = p.measureText(t);
                cx = Math.max(pad() + tw / 2, Math.min(getWidth() - pad() - tw / 2, cx));
                if (cx - tw / 2 < lastRight + dp(4)) continue;
                p.setColor(i == sel ? look.header : look.sub);
                c.drawText(t, cx, bottom + dp(18), p);
                lastRight = cx + tw / 2;
            }
        }

        @Override
        public boolean onTouchEvent(android.view.MotionEvent e) {
            switch (e.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    getParent().requestDisallowInterceptTouchEvent(true);
                    dragging = true;
                    // fall through
                case android.view.MotionEvent.ACTION_MOVE: {
                    int o = minOffset + slotAt(e.getX());
                    if (o != offset) {
                        offset = o;
                        performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
                        update();
                    } else invalidate();
                    return true;
                }
                case android.view.MotionEvent.ACTION_UP:
                case android.view.MotionEvent.ACTION_CANCEL:
                    dragging = false;
                    invalidate();
                    return true;
            }
            return super.onTouchEvent(e);
        }
    }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, a.getResources().getDisplayMetrics());
    }
}
