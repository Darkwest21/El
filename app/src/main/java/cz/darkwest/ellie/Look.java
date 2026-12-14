package cz.darkwest.ellie;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;

/** Vzhled aplikace (motiv). Vychozi je tmavy, posledni volba = vlastni barvy. */
public final class Look {
    public static final String[] NAMES = {"Tmavý", "Tmavě fialový", "Světlý", "Vlastní barvy"};
    public static final int CUSTOM = 3;

    /** Co jde ve vlastnich barvach nastavit. */
    public static final String[] PARTS = {"Pozadí", "Text", "Nadpisy dnů", "Spodní lišta"};
    static final String[] KEYS = {"c_bg", "c_text", "c_header", "c_bar"};
    static final int[] DEFAULTS = {0xFF121212, 0xFFEDEDED, 0xFFB39DDB, 0xFF1E1E1E};

    public final int bg, text, sub, header, bar, divider, card;

    private Look(int bg, int text, int sub, int header, int bar, int divider, int card) {
        this.bg = bg; this.text = text; this.sub = sub; this.header = header;
        this.bar = bar; this.divider = divider; this.card = card;
    }

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("settings", Context.MODE_PRIVATE);
    }

    public static int index(Context c) { return prefs(c).getInt("look", 0); }

    public static void set(Context c, int i) { prefs(c).edit().putInt("look", i).apply(); }

    public static int part(Context c, int i) { return prefs(c).getInt(KEYS[i], DEFAULTS[i]); }

    public static void setPart(Context c, int i, int color) { prefs(c).edit().putInt(KEYS[i], color).apply(); }

    static int mix(int a, int b, float t) {
        return Color.rgb(
                (int) (Color.red(a) + (Color.red(b) - Color.red(a)) * t),
                (int) (Color.green(a) + (Color.green(b) - Color.green(a)) * t),
                (int) (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t));
    }

    static boolean isLight(int color) {
        return (0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color)) > 150;
    }

    /** Nocni rezim: cerne pozadi, tlumene teple barvy, nizky jas, velka tlacitka. */
    public static boolean night(Context c) { return prefs(c).getBoolean("night", false); }

    public static void setNight(Context c, boolean on) {
        prefs(c).edit().putBoolean("night", on).putLong("stamp", System.currentTimeMillis()).commit();
    }

    public static Look get(Context c) {
        if (night(c)) return new Look(0xFF000000, 0xFFC8A27C, 0xFF7D6550, 0xFFB5804F, 0xFF080605, 0xFF1C1510, 0xFF120E0B);
        switch (index(c)) {
            case 1: return new Look(0xFF1A1326, 0xFFF1ECFA, 0xFFA99BC4, 0xFFCBB6F5, 0xFF241A36, 0xFF33264A, 0xFF2A2140);
            case 2: return new Look(0xFFFFFFFF, 0xFF111111, 0xFF666666, 0xFF5E35B1, 0xFFF7F3FB, 0xFFE6E6E6, 0xFFF2F2F2);
            case CUSTOM: {
                int bg = part(c, 0), text = part(c, 1), header = part(c, 2), bar = part(c, 3);
                return new Look(bg, text, mix(bg, text, 0.6f), header, bar, mix(bg, text, 0.15f), mix(bg, text, 0.08f));
            }
            default: return new Look(0xFF121212, 0xFFEDEDED, 0xFF9E9E9E, 0xFFB39DDB, 0xFF1E1E1E, 0xFF2C2C2C, 0xFF242424);
        }
    }

    /** Volat v onCreate pred super.onCreate. */
    public static void apply(Activity a) {
        if (night(a)) { a.setTheme(R.style.AppTheme_Night); return; }
        switch (index(a)) {
            case 1: a.setTheme(R.style.AppTheme_Purple); break;
            case 2: a.setTheme(R.style.AppTheme_Light); break;
            case CUSTOM: a.setTheme(isLight(part(a, 0)) ? R.style.AppTheme_Light : R.style.AppTheme); break;
            default: a.setTheme(R.style.AppTheme);
        }
    }
}
