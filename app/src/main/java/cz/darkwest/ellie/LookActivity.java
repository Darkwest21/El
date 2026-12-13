package cz.darkwest.ellie;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Vzhled: hotove motivy + vlastni barvy pomoci posuvniku (odstin, sytost, jas)
 * s zivym nahledem. Obrazovka zustava otevrena, takze jde barvu hned zmenit.
 */
public class LookActivity extends Activity {
    private final int[] colors = new int[Look.PARTS.length];
    private int part = 0;
    private boolean loading = false;

    private LinearLayout root, preview, previewBar;
    private TextView pvHeader, pvRow1, pvRow2, pvBar;
    private View pvLine1, pvLine2;
    private final TextView[] partViews = new TextView[Look.PARTS.length];
    private final TextView[] presetViews = new TextView[3];
    private SeekBar hue, sat, val;
    private GradientDrawable satBg, valBg;

    @Override
    protected void onCreate(Bundle state) {
        Look.apply(this);
        super.onCreate(state);
        if (getActionBar() != null) {
            getActionBar().setDisplayHomeAsUpEnabled(true);
            getActionBar().setTitle("Vzhled");
        }
        Look cur = Look.get(this);
        colors[0] = cur.bg; colors[1] = cur.text; colors[2] = cur.header; colors[3] = cur.bar;

        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(12), dp(16), dp(16));

        // hotove motivy
        root.addView(label("Hotové motivy"));
        LinearLayout presets = new LinearLayout(this);
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            TextView t = chip(Look.NAMES[i]);
            t.setOnClickListener(v -> {
                Look.set(this, idx);
                Look l = Look.get(this);
                colors[0] = l.bg; colors[1] = l.text; colors[2] = l.header; colors[3] = l.bar;
                bump();
                recreate();
            });
            presetViews[i] = t;
            presets.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        root.addView(presets);

        // nahled
        root.addView(label("Náhled"));
        preview = new LinearLayout(this);
        preview.setOrientation(LinearLayout.VERTICAL);
        preview.setPadding(0, 0, 0, 0);
        pvHeader = new TextView(this);
        pvHeader.setTextSize(16);
        pvHeader.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        pvHeader.setPadding(dp(14), dp(10), dp(14), dp(4));
        pvHeader.setText("Dnes · Neděle 13. 12.   " + Entry.ICONS[0] + " 240 ml");
        pvRow1 = row("08:15   " + Entry.ICONS[0] + "   120 ml");
        pvLine1 = new View(this);
        pvRow2 = row("10:40   " + Entry.ICONS[2] + "   36,8 °C");
        pvLine2 = new View(this);
        pvBar = new TextView(this);
        pvBar.setText(Entry.ICONS[0] + "      " + Entry.ICONS[1] + "      " + Entry.ICONS[2] + "      " + Entry.ICONS[3]);
        pvBar.setTextSize(22);
        pvBar.setGravity(Gravity.CENTER);
        pvBar.setPadding(0, dp(8), 0, dp(8));
        preview.addView(pvHeader);
        preview.addView(pvRow1);
        preview.addView(pvLine1, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1));
        preview.addView(pvRow2);
        preview.addView(pvLine2, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1));
        preview.addView(pvBar);
        GradientDrawable frame = new GradientDrawable();
        frame.setCornerRadius(dp(12));
        frame.setStroke(dp(1), 0xFF888888);
        preview.setBackground(frame);
        preview.setClipToOutline(true);
        root.addView(preview);

        // co menim
        root.addView(label("Vlastní barvy – vyber, co chceš změnit"));
        LinearLayout parts = new LinearLayout(this);
        parts.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < Look.PARTS.length; i++) {
            final int idx = i;
            TextView t = chip(Look.PARTS[i]);
            t.setGravity(Gravity.CENTER_VERTICAL);
            t.setOnClickListener(v -> { part = idx; loadSliders(); refresh(); });
            partViews[i] = t;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
            lp.setMargins(0, dp(3), 0, dp(3));
            parts.addView(t, lp);
        }
        root.addView(parts);

        // posuvniky
        root.addView(label("Barva (odstín)"));
        hue = slider(360);
        GradientDrawable rainbow = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xFFFF0000, 0xFFFFFF00, 0xFF00FF00, 0xFF00FFFF, 0xFF0000FF, 0xFFFF00FF, 0xFFFF0000});
        rainbow.setCornerRadius(dp(8));
        hue.setBackground(rainbow);
        root.addView(hue, sliderLp());
        root.addView(label("Sytost"));
        sat = slider(100);
        satBg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{0xFF888888, 0xFFFF0000});
        satBg.setCornerRadius(dp(8));
        sat.setBackground(satBg);
        root.addView(sat, sliderLp());
        root.addView(label("Jas"));
        val = slider(100);
        valBg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{0xFF000000, 0xFFFFFFFF});
        valBg.setCornerRadius(dp(8));
        val.setBackground(valBg);
        root.addView(val, sliderLp());

        SeekBar.OnSeekBarChangeListener l = new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean user) {
                if (loading) return;
                float[] hsv = {hue.getProgress(), sat.getProgress() / 100f, val.getProgress() / 100f};
                colors[part] = Color.HSVToColor(hsv);
                refresh();
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        };
        hue.setOnSeekBarChangeListener(l);
        sat.setOnSeekBarChangeListener(l);
        val.setOnSeekBarChangeListener(l);

        LinearLayout buttons = new LinearLayout(this);
        buttons.setPadding(0, dp(16), 0, 0);
        Button reset = new Button(this);
        reset.setText("Výchozí");
        reset.setOnClickListener(v -> {
            System.arraycopy(Look.DEFAULTS, 0, colors, 0, colors.length);
            loadSliders();
            refresh();
        });
        Button save = new Button(this);
        save.setText("Uložit");
        save.setOnClickListener(v -> {
            for (int i = 0; i < colors.length; i++) Look.setPart(this, i, colors[i]);
            Look.set(this, Look.CUSTOM);
            bump();
            Toast.makeText(this, "Uloženo. Můžeš dál upravovat.", Toast.LENGTH_SHORT).show();
            recreate(); // obrazovka zustane otevrena v nove barve
        });
        buttons.addView(reset, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        buttons.addView(save, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(buttons);

        ScrollView sv = new ScrollView(this);
        sv.addView(root);
        setContentView(sv);
        if (state != null) part = state.getInt("part", 0);
        loadSliders();
        refresh();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("part", part);
    }

    /** Hlavni obrazovka pozna, ze se vzhled zmenil. */
    private void bump() {
        Look.prefs(this).edit().putLong("stamp", System.currentTimeMillis()).apply();
    }

    private void loadSliders() {
        loading = true;
        float[] hsv = new float[3];
        Color.colorToHSV(colors[part], hsv);
        hue.setProgress(Math.round(hsv[0]));
        sat.setProgress(Math.round(hsv[1] * 100));
        val.setProgress(Math.round(hsv[2] * 100));
        loading = false;
    }

    private void refresh() {
        int bg = colors[0], text = colors[1], header = colors[2], bar = colors[3];
        int sub = Look.mix(bg, text, 0.6f), div = Look.mix(bg, text, 0.15f);
        Look page = Look.get(this);
        ((View) root.getParent()).setBackgroundColor(page.bg);
        preview.setBackgroundColor(bg);
        pvHeader.setTextColor(header);
        pvRow1.setTextColor(text);
        pvRow2.setTextColor(text);
        pvLine1.setBackgroundColor(div);
        pvLine2.setBackgroundColor(div);
        pvBar.setBackgroundColor(bar);
        for (int i = 0; i < partViews.length; i++) {
            String sw = "\u25A0  ";
            partViews[i].setText(sw + Look.PARTS[i] + (i == part ? "   ← upravuješ" : ""));
            partViews[i].setTextColor(page.text);
            GradientDrawable g = (GradientDrawable) partViews[i].getBackground();
            g.setStroke(dp(i == part ? 3 : 1), i == part ? page.header : page.divider);
            // ctverecek v barve
            android.text.SpannableString s = new android.text.SpannableString(partViews[i].getText());
            s.setSpan(new android.text.style.ForegroundColorSpan(colors[i]), 0, 1, 0);
            s.setSpan(new android.text.style.RelativeSizeSpan(1.6f), 0, 1, 0);
            partViews[i].setText(s);
        }
        int idx = Look.index(this);
        for (int i = 0; i < presetViews.length; i++) {
            GradientDrawable g = (GradientDrawable) presetViews[i].getBackground();
            g.setStroke(dp(i == idx ? 3 : 1), i == idx ? page.header : page.divider);
            presetViews[i].setTextColor(page.text);
        }
        float[] hsv = {hue.getProgress(), 1f, 1f};
        satBg.setColors(new int[]{Color.HSVToColor(new float[]{hsv[0], 0f, val.getProgress() / 100f}),
                Color.HSVToColor(new float[]{hsv[0], 1f, Math.max(0.3f, val.getProgress() / 100f)})});
        valBg.setColors(new int[]{0xFF000000, Color.HSVToColor(new float[]{hsv[0], sat.getProgress() / 100f, 1f})});
    }

    private TextView label(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(14);
        t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        t.setPadding(0, dp(16), 0, dp(6));
        t.setTextColor(Look.get(this).sub);
        return t;
    }

    private TextView chip(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(15);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(12), dp(10), dp(12), dp(10));
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(10));
        g.setColor(Look.get(this).card);
        t.setBackground(g);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(3), 0, dp(3), 0);
        t.setLayoutParams(lp);
        return t;
    }

    private TextView row(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(16);
        t.setPadding(dp(14), dp(6), dp(14), dp(6));
        return t;
    }

    private SeekBar slider(int max) {
        SeekBar s = new SeekBar(this);
        s.setMax(max);
        s.setPadding(dp(14), dp(14), dp(14), dp(14));
        return s;
    }

    private LinearLayout.LayoutParams sliderLp() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(40));
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) { finish(); return true; }
        return super.onOptionsItemSelected(item);
    }

    int dp(int v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }
}
