package cz.darkwest.ellie;

import android.content.Context;

import java.util.ArrayList;
import java.util.List;

/** Ktere ikonky jsou dole a v jakem poradi (ulozeno jako "0,1,2,3"). */
public final class Bar {
    private Bar() {}

    public static List<Integer> get(Context c) {
        String s = Look.prefs(c).getString("bar", null);
        List<Integer> t = new ArrayList<>();
        if (s != null) {
            for (String p : s.split(",")) {
                try {
                    int x = Integer.parseInt(p.trim());
                    if (x >= 0 && x < Entry.ICONS.length && !t.contains(x)) t.add(x);
                } catch (NumberFormatException ignored) {}
            }
            if (!t.isEmpty()) return t;
        }
        // puvodni nastaveni (zakladni + zapnute volitelne + poznamka)
        t.add(0); t.add(1); t.add(2);
        for (int x : Entry.EXTRAS) if (Look.prefs(c).getBoolean("extra_" + x, false)) t.add(x);
        t.add(3);
        return t;
    }

    public static void save(Context c, List<Integer> types) {
        StringBuilder b = new StringBuilder();
        for (int x : types) { if (b.length() > 0) b.append(','); b.append(x); }
        Look.prefs(c).edit().putString("bar", b.toString()).putLong("stamp", System.currentTimeMillis()).commit();
    }

    /** Zapne ikonku (prida ji pred poznamku, pripadne na konec). */
    public static void enable(Context c, int type) {
        if (type == Entry.SOLID) return; // prikrm se vybira pod lahvickou
        List<Integer> t = get(c);
        if (t.contains(type)) return;
        int i = t.indexOf(Entry.NOTE);
        t.add(i >= 0 ? i : t.size(), type);
        save(c, t);
    }
}
