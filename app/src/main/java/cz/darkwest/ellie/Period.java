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
        prev.setOnClickListener(v -> { offset--; update(); });
        next.setOnClickListener(v -> { if (offset < 0) { offset++; update(); } });
        prev.setContentDescription("Předchozí");
        next.setContentDescription("Další");
        nav.addView(prev, new LinearLayout.LayoutParams(dp(52), dp(44)));
        nav.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        nav.addView(next, new LinearLayout.LayoutParams(dp(52), dp(44)));
        view.addView(nav);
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
        listener.changed(from.getTimeInMillis(), days);
    }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, a.getResources().getDisplayMetrics());
    }
}
