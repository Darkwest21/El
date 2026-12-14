package cz.darkwest.ellie;

import android.app.Activity;
import android.content.ClipData;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.DragEvent;
import android.view.Gravity;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/** Vyber ikonek dole ze vsech a jejich poradi: zapnout prepinacem, posunout podrzenim a tazenim. */
public class IconsActivity extends Activity {
    private Look look;
    private LinearLayout box;
    private View dragged;

    @Override
    protected void onCreate(Bundle state) {
        Look.apply(this);
        super.onCreate(state);
        if (getActionBar() != null) {
            getActionBar().setDisplayHomeAsUpEnabled(true);
            getActionBar().setTitle("Ikonky dole");
        }
        look = Look.get(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(12), dp(8), dp(12), dp(24));
        TextView help = new TextView(this);
        help.setText("Zapni, které ikonky chceš dole. Pořadí změníš tak, že řádek podržíš a přetáhneš.");
        help.setTextColor(look.sub);
        help.setTextSize(14);
        help.setPadding(dp(8), dp(4), dp(8), dp(10));
        root.addView(help);

        box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(14));
        g.setColor(look.card);
        box.setBackground(g);
        root.addView(box);

        List<Integer> on = Bar.get(this);
        List<Integer> order = new ArrayList<>(on);
        for (int t = 0; t < Entry.ICONS.length; t++) if (!order.contains(t)) order.add(t);
        for (int t : order) box.addView(row(t, on.contains(t)));

        box.setOnDragListener((v, e) -> {
            if (dragged == null) return false;
            switch (e.getAction()) {
                case DragEvent.ACTION_DRAG_LOCATION: {
                    int target = indexAt(e.getY());
                    int from = box.indexOfChild(dragged);
                    if (target >= 0 && target != from) {
                        box.removeView(dragged);
                        box.addView(dragged, target);
                    }
                    return true;
                }
                case DragEvent.ACTION_DROP:
                case DragEvent.ACTION_DRAG_ENDED:
                    dragged.setAlpha(1f);
                    dragged = null;
                    save();
                    return true;
                default:
                    return true;
            }
        });

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(look.bg);
        sv.addView(root);
        setContentView(sv);
    }

    private int indexAt(float y) {
        for (int i = 0; i < box.getChildCount(); i++) {
            View c = box.getChildAt(i);
            if (y >= c.getTop() && y < c.getBottom()) return i;
        }
        return y < 0 ? 0 : box.getChildCount() - 1;
    }

    private View row(int type, boolean checked) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(8), dp(10), dp(8));
        row.setMinimumHeight(dp(54));
        row.setTag(type);

        TextView handle = new TextView(this);
        handle.setText("☰");
        handle.setTextSize(18);
        handle.setTextColor(look.sub);
        row.addView(handle);

        TextView icon = new TextView(this);
        icon.setText(Entry.ICONS[type]);
        icon.setTextSize(24);
        icon.setPadding(dp(14), 0, dp(12), 0);
        row.addView(icon);

        TextView name = new TextView(this);
        name.setText(Entry.NAMES[type]);
        name.setTextSize(16);
        name.setTextColor(look.text);
        row.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Switch sw = new Switch(this);
        sw.setChecked(checked);
        sw.setContentDescription(Entry.NAMES[type]);
        sw.setOnCheckedChangeListener((b, isOn) -> {
            if (!isOn && enabled().size() <= 1) {
                b.setChecked(true);
                Toast.makeText(this, "Aspoň jedna ikonka musí zůstat.", Toast.LENGTH_SHORT).show();
                return;
            }
            save();
        });
        row.addView(sw);

        row.setOnLongClickListener(v -> {
            dragged = v;
            v.startDragAndDrop(ClipData.newPlainText("", ""), new View.DragShadowBuilder(v), v, 0);
            v.setAlpha(0.3f);
            return true;
        });
        return row;
    }

    private List<Integer> enabled() {
        List<Integer> t = new ArrayList<>();
        for (int i = 0; i < box.getChildCount(); i++) {
            LinearLayout r = (LinearLayout) box.getChildAt(i);
            Switch sw = (Switch) r.getChildAt(3);
            if (sw.isChecked()) t.add((Integer) r.getTag());
        }
        return t;
    }

    private void save() {
        Bar.save(this, enabled());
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
