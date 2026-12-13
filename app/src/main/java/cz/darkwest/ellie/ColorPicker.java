package cz.darkwest.ellie;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.util.TypedValue;
import android.view.View;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.Toast;

/** Jednoduchy vyber barvy: paleta + vlastni kod #RRGGBB. */
public final class ColorPicker {
    public interface Done { void pick(int color); }

    static final int[] PALETTE = {
            0xFF000000, 0xFF121212, 0xFF1E1E1E, 0xFF2C2C2C, 0xFF424242, 0xFF757575,
            0xFFBDBDBD, 0xFFEDEDED, 0xFFFFFFFF, 0xFFFFF8E1, 0xFFFFECB3, 0xFFFFE0B2,
            0xFF1A1326, 0xFF2A2140, 0xFF5E35B1, 0xFF7E57C2, 0xFFB39DDB, 0xFFEDE7F6,
            0xFF0D1B2A, 0xFF1B263B, 0xFF1565C0, 0xFF42A5F5, 0xFF90CAF9, 0xFFE3F2FD,
            0xFF0B2E2B, 0xFF00695C, 0xFF26A69A, 0xFF80CBC4, 0xFF2E7D32, 0xFFA5D6A7,
            0xFF3E2723, 0xFFBF360C, 0xFFFF7043, 0xFFFFB74D, 0xFFF06292, 0xFFF8BBD0,
    };

    private ColorPicker() {}

    public static void show(Activity a, String title, int current, Done done) {
        int dp = (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 1, a.getResources().getDisplayMetrics());
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(16 * dp, 12 * dp, 16 * dp, 0);

        GridLayout grid = new GridLayout(a);
        grid.setColumnCount(6);
        box.addView(grid);

        final EditText hex = new EditText(a);
        hex.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        hex.setHint("#RRGGBB");
        hex.setText(String.format("#%06X", current & 0xFFFFFF));
        box.addView(hex);

        final AlertDialog[] dlg = new AlertDialog[1];
        for (int c : PALETTE) {
            View v = new View(a);
            GradientDrawable g = new GradientDrawable();
            g.setColor(c);
            g.setCornerRadius(8 * dp);
            g.setStroke(c == current ? 4 * dp : 1 * dp, c == current ? 0xFFFFB74D : 0xFF888888);
            v.setBackground(g);
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = 40 * dp;
            lp.height = 40 * dp;
            lp.setMargins(4 * dp, 4 * dp, 4 * dp, 4 * dp);
            v.setLayoutParams(lp);
            v.setOnClickListener(x -> { done.pick(c); if (dlg[0] != null) dlg[0].dismiss(); });
            grid.addView(v);
        }

        dlg[0] = new AlertDialog.Builder(a)
                .setTitle(title)
                .setView(box)
                .setPositiveButton("Uložit", (d, w) -> {
                    try {
                        done.pick(Color.parseColor(hex.getText().toString().trim()));
                    } catch (Exception e) {
                        Toast.makeText(a, "Neplatný kód barvy, použij např. #1E88E5", Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton("Zrušit", null)
                .show();
    }
}
