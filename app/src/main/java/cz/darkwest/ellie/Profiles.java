package cz.darkwest.ellie;

import android.content.Context;

import java.util.ArrayList;
import java.util.List;

/** Nezavisle profily (deti): kazdy ma vlastni zapisy. Profil 0 = puvodni "Ellie". */
public final class Profiles {
    private Profiles() {}

    public static int active(Context c) { return Look.prefs(c).getInt("profile", 0); }

    public static void setActive(Context c, int id) {
        Look.prefs(c).edit().putInt("profile", id).putLong("stamp", System.currentTimeMillis()).commit();
    }

    public static final String[] ICONS = {"👶", "🧒", "👧", "👦", "👩", "👨", "👵", "👴", "🐱", "🐶", "🐰", "🐹", "🐦", "🐠"};

    /** Seznam {id, jmeno, ikonka}. */
    public static List<Object[]> all(Context c) {
        List<Object[]> out = new ArrayList<>();
        String s = Look.prefs(c).getString("profiles", "0:Ellie");
        for (String part : s.split("\n")) {
            int i = part.indexOf(':');
            if (i <= 0) continue;
            String rest = part.substring(i + 1), icon = "";
            int bar = rest.indexOf('|');
            if (bar >= 0) { icon = rest.substring(0, bar); rest = rest.substring(bar + 1); }
            try { out.add(new Object[]{Integer.parseInt(part.substring(0, i)), rest, icon}); } catch (Exception ignored) { }
        }
        if (out.isEmpty()) out.add(new Object[]{0, "Ellie", ""});
        return out;
    }

    private static void save(Context c, List<Object[]> list) {
        StringBuilder b = new StringBuilder();
        for (Object[] p : list) { if (b.length() > 0) b.append('\n'); b.append(p[0]).append(':').append(p[2]).append('|').append(((String) p[1]).replace("\n", " ").replace("|", "/")); }
        Look.prefs(c).edit().putString("profiles", b.toString()).putLong("stamp", System.currentTimeMillis()).commit();
    }

    public static String name(Context c, int id) {
        for (Object[] p : all(c)) if ((Integer) p[0] == id) return (String) p[1];
        return "Ellie";
    }

    /** Jmeno pro soubor zalohy (bez diakritiky a mezer). */
    public static String fileName(Context c, int id) {
        String n = java.text.Normalizer.normalize(name(c, id), java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        n = n.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
        return n.isEmpty() ? "profil-" + id : n;
    }

    public static int add(Context c, String name) {
        List<Object[]> list = all(c);
        int max = 0;
        for (Object[] p : list) max = Math.max(max, (Integer) p[0]);
        list.add(new Object[]{max + 1, name.trim(), ""});
        save(c, list);
        return max + 1;
    }

    public static String icon(Context c, int id) {
        for (Object[] p : all(c)) if ((Integer) p[0] == id) return (String) p[2];
        return "";
    }

    /** Ikonka + jmeno, napr. "👶 Ellie". */
    public static String label(Context c, int id) {
        String i = icon(c, id);
        return (i.isEmpty() ? "" : i + " ") + name(c, id);
    }

    public static void setIcon(Context c, int id, String icon) {
        List<Object[]> list = all(c);
        for (Object[] p : list) if ((Integer) p[0] == id) p[2] = icon;
        save(c, list);
    }

    /** Pro synchronizaci: profil z druheho telefonu, ktery tu jeste neni, zalozi se stejnym cislem. */
    public static void ensure(Context c, int id, String name, String icon) {
        List<Object[]> list = all(c);
        for (Object[] p : list) if ((Integer) p[0] == id) return;
        list.add(new Object[]{id, name == null || name.isEmpty() ? "Profil " + id : name, icon == null ? "" : icon});
        save(c, list);
    }

    public static void rename(Context c, int id, String name) {
        List<Object[]> list = all(c);
        for (Object[] p : list) if ((Integer) p[0] == id) p[1] = name.trim();
        save(c, list);
    }
}
