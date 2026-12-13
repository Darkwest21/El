package cz.darkwest.ellie;

import android.app.Activity;
import android.content.Context;

/** Vzhled aplikace (motiv). Vychozi je tmavy. */
public final class Look {
    public static final String[] NAMES = {"Tmavý", "Tmavě fialový", "Světlý"};

    public final int bg, text, sub, header, bar, divider, card;

    private Look(int bg, int text, int sub, int header, int bar, int divider, int card) {
        this.bg = bg; this.text = text; this.sub = sub; this.header = header;
        this.bar = bar; this.divider = divider; this.card = card;
    }

    public static int index(Context c) {
        return c.getSharedPreferences("settings", Context.MODE_PRIVATE).getInt("look", 0);
    }

    public static void set(Context c, int i) {
        c.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().putInt("look", i).apply();
    }

    public static Look get(Context c) {
        switch (index(c)) {
            case 1: return new Look(0xFF1A1326, 0xFFF1ECFA, 0xFFA99BC4, 0xFFCBB6F5, 0xFF241A36, 0xFF33264A, 0xFF2A2140);
            case 2: return new Look(0xFFFFFFFF, 0xFF111111, 0xFF666666, 0xFF5E35B1, 0xFFF7F3FB, 0xFFE6E6E6, 0xFFF2F2F2);
            default: return new Look(0xFF121212, 0xFFEDEDED, 0xFF9E9E9E, 0xFFB39DDB, 0xFF1E1E1E, 0xFF2C2C2C, 0xFF242424);
        }
    }

    /** Volat v onCreate pred setContentView. */
    public static void apply(Activity a) {
        switch (index(a)) {
            case 1: a.setTheme(R.style.AppTheme_Purple); break;
            case 2: a.setTheme(R.style.AppTheme_Light); break;
            default: a.setTheme(R.style.AppTheme);
        }
    }
}
