package cz.darkwest.ellie;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.AtomicFile;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Ulozeni zaznamu v telefonu. Aby se zapisy nikdy neztratily:
 * - zapis je okamzity a atomicky (soubor se nikdy nezapise napul, ani kdyz aktualizace aplikaci ukonci),
 * - drzi se i predchozi kopie, kdyby hlavni soubor byl poskozeny,
 * - kdyz se data nepodari nacist, nic se neprepise prazdnym seznamem,
 * - starsi verze ukladaly do SharedPreferences: ty se jednou prevezmou a nemazou se,
 * - po kazde zmene se udela zaloha do Stazenych (Download/Ellie), ta prezije i odinstalovani.
 */
public class Store {
    private final Context ctx;
    private final AtomicFile file, prev, tombs;
    static final Object LOCK = new Object();
    private static boolean loadFailed = false;

    final int profile;

    /** Zapisy aktivniho profilu (Profiles). */
    public Store(Context context) { this(context, Profiles.active(context)); }

    public Store(Context context, int profile) {
        ctx = context.getApplicationContext();
        this.profile = profile;
        String sfx = profile == 0 ? "" : "-" + profile;
        file = new AtomicFile(new File(ctx.getFilesDir(), "entries" + sfx + ".json"));
        prev = new AtomicFile(new File(ctx.getFilesDir(), "entries" + sfx + ".prev.json"));
        tombs = new AtomicFile(new File(ctx.getFilesDir(), "deleted" + sfx + ".json"));
    }

    public List<Entry> load() {
        List<Entry> list = null;
        if (file.getBaseFile().exists()) list = read(file);
        if (list == null && prev.getBaseFile().exists()) list = read(prev);
        if (list == null && profile == 0) {
            // starsi verze (1.0.x do verze 6): SharedPreferences
            SharedPreferences old = ctx.getSharedPreferences("entries", Context.MODE_PRIVATE);
            String s = old.getString("list", null);
            if (s != null) list = parse(s);
            if (list != null && !list.isEmpty()) write(file, toJson(list));
        }
        if (list == null) {
            boolean anything = file.getBaseFile().exists() || prev.getBaseFile().exists();
            loadFailed = anything; // soubor existuje, ale nejde precist -> radeji nic neprepisovat
            list = new ArrayList<>();
        } else {
            loadFailed = false;
        }
        Collections.sort(list, (a, b) -> Long.compare(a.time, b.time));
        return list;
    }

    public void save(List<Entry> list) {
        synchronized (LOCK) {
            if (loadFailed && list.isEmpty()) return; // pojistka proti prepsani nectiteho souboru
            // kvuli synchronizaci: co zmizelo, je smazane; co se zmenilo, ma novy cas zmeny
            List<Entry> cur = file.getBaseFile().exists() ? read(file) : null;
            if (cur != null) {
                long now = System.currentTimeMillis();
                java.util.Map<String, Entry> old = new java.util.HashMap<>();
                for (Entry c : cur) old.put(c.key(), c);
                java.util.Set<String> keep = new java.util.HashSet<>();
                for (Entry e : list) {
                    keep.add(e.key());
                    Entry c = old.get(e.key());
                    if (c == null) e.mod = Math.max(e.mod, now);
                    else if (!c.text.equals(e.text) || c.plan != e.plan || c.rep != e.rep || c.end != e.end || c.from != e.from || c.pre != e.pre || c.gen != e.gen || c.quiet != e.quiet) e.mod = now;
                    else e.mod = Math.max(e.mod, c.mod);
                }
                java.util.Map<String, Long> dead = readTombs();
                boolean changed = false;
                for (Entry c : cur) if (!keep.contains(c.key())) { dead.put(c.key(), now); changed = true; }
                if (changed) writeTombs(dead);
            }
            writeEntries(list);
        }
    }

    private void writeEntries(List<Entry> list) {
        String json = toJson(list);
        // predchozi verze jako zaloha
        if (file.getBaseFile().exists()) {
            try {
                byte[] cur = file.readFully();
                write(prev, new String(cur, StandardCharsets.UTF_8));
            } catch (Exception ignored) { }
        }
        write(file, json);
        loadFailed = false;
        Backup.saveAsync(ctx, json, profile);
    }

    /** Prida zaznamy ze zalohy (bez duplicit). Vrati pocet pridanych. */
    public int merge(String json) {
        List<Entry> in = parse(json);
        if (in == null) return -1;
        return addAll(in);
    }

    // ---- synchronizace ----

    java.util.Map<String, Long> readTombs() {
        java.util.Map<String, Long> m = new java.util.HashMap<>();
        if (!tombs.getBaseFile().exists()) return m;
        try {
            JSONArray a = new JSONArray(new String(tombs.readFully(), StandardCharsets.UTF_8));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                m.put(o.getString("k"), o.getLong("d"));
            }
        } catch (Exception ignored) { }
        return m;
    }

    private void writeTombs(java.util.Map<String, Long> m) {
        JSONArray a = new JSONArray();
        try {
            for (java.util.Map.Entry<String, Long> x : m.entrySet()) {
                JSONObject o = new JSONObject();
                o.put("k", x.getKey());
                o.put("d", x.getValue());
                a.put(o);
            }
        } catch (Exception ignored) { }
        write(tombs, a.toString());
    }

    /** Vsechny zapisy a smazane klice jako JSON pro druhy telefon. */
    public String syncState() {
        synchronized (LOCK) {
            try {
                JSONObject o = new JSONObject();
                o.put("e", new JSONArray(toJson(load())));
                JSONArray d = new JSONArray();
                for (java.util.Map.Entry<String, Long> x : readTombs().entrySet())
                    d.put(new JSONObject().put("k", x.getKey()).put("d", x.getValue()));
                o.put("d", d);
                return o.toString();
            } catch (Exception e) {
                return "{}";
            }
        }
    }

    /**
     * Slouci stav z druheho telefonu: zapis se stejnym casem a typem vyhraje ten novejsi,
     * smazane zapisy se smazou i tady. Vrati pocet zmen (pridane + smazane + upravene), -1 pri chybe.
     */
    public int syncMerge(String json) { return syncMerge(json, null); }

    /** added: sem se pridaji zapisy, ktere prisly z druheho telefonu (pro shrnuti). */
    public int syncMerge(String json, List<Entry> added) {
        synchronized (LOCK) {
            try {
                JSONObject o = new JSONObject(json);
                List<Entry> remote = parse(o.getJSONArray("e").toString());
                if (remote == null) return -1;
                java.util.Map<String, Long> dead = readTombs();
                JSONArray d = o.optJSONArray("d");
                if (d != null) for (int i = 0; i < d.length(); i++) {
                    JSONObject x = d.getJSONObject(i);
                    String k = x.getString("k");
                    long t = x.getLong("d");
                    Long mine = dead.get(k);
                    if (mine == null || mine < t) dead.put(k, t);
                }
                List<Entry> local = load();
                java.util.LinkedHashMap<String, Entry> all = new java.util.LinkedHashMap<>();
                for (Entry e : local) all.put(e.key(), e);
                int changes = 0;
                for (Entry e : remote) {
                    Entry c = all.get(e.key());
                    if (c == null || e.mod > c.mod) {
                        Long t = dead.get(e.key());
                        if (t != null && t >= e.mod) continue;
                        if (c == null || !c.text.equals(e.text) || c.plan != e.plan) {
                            changes++;
                            if (added != null) added.add(e);
                        }
                        all.put(e.key(), e);
                    }
                }
                List<Entry> out = new ArrayList<>();
                for (Entry e : all.values()) {
                    Long t = dead.get(e.key());
                    if (t != null && t >= e.mod) { if (local.contains(e)) changes++; continue; }
                    out.add(e);
                }
                Collections.sort(out, (a, b) -> Long.compare(a.time, b.time));
                writeTombs(dead);
                if (changes > 0) writeEntries(out);
                return changes;
            } catch (Exception e) {
                return -1;
            }
        }
    }

    /** Smaze vsechny zapisy (predchozi stav zustane jen v entries.prev.json). */
    public void deleteAll() {
        load();
        loadFailed = false;
        save(new ArrayList<>());
    }

    /**
     * Nahradi dny, ktere zaloha obsahuje: zapisy v techto dnech se smazou a vlozi se zaloha.
     * Ostatni dny zustanou. Vrati pocet zapisu ze zalohy, -1 kdyz to neni zaloha.
     */
    public int replaceDays(String json) {
        List<Entry> in = parse(json);
        if (in == null || in.isEmpty()) return in == null ? -1 : 0;
        java.util.Set<String> days = new java.util.HashSet<>();
        for (Entry e : in) days.add(MainActivity.dayKey(e.time));
        List<Entry> cur = load();
        List<Entry> out = new ArrayList<>();
        for (Entry c : cur) if (!days.contains(MainActivity.dayKey(c.time))) out.add(c);
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (Entry e : in) if (seen.add(e.time + "|" + e.type + "|" + e.text)) out.add(e);
        Collections.sort(out, (a, b) -> Long.compare(a.time, b.time));
        save(out);
        return in.size();
    }

    /** Prida zaznamy, ktere jeste nejsou (stejny cas a typ). Nic nesmaze. */
    public int addAll(List<Entry> in) {
        List<Entry> cur = load();
        int added = 0;
        outer:
        for (Entry e : in) {
            for (Entry c : cur) if (c.time == e.time && c.type == e.type && (e.type != Entry.MED || c.text.equals(e.text))) continue outer;
            cur.add(e);
            added++;
        }
        if (added > 0) save(cur);
        return added;
    }

    private static List<Entry> read(AtomicFile f) {
        try {
            return parse(new String(f.readFully(), StandardCharsets.UTF_8));
        } catch (Exception e) {
            return null;
        }
    }

    static List<Entry> parse(String s) {
        try {
            JSONArray arr = new JSONArray(s);
            List<Entry> list = new ArrayList<>();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Entry e = new Entry(o.getLong("t"), o.getInt("k"), o.optString("x", ""));
                e.mod = o.optLong("m", e.time);
                e.plan = o.optInt("p", 0);
                e.rep = o.optInt("r", 0);
                e.dev = o.optString("d", "");
                e.end = o.optLong("e", 0);
                e.from = o.optLong("f", 0);
                e.pre = o.optInt("b", 0);
                e.gen = o.optLong("g", 0);
                e.quiet = o.optBoolean("q", false);
                list.add(e);
            }
            return list;
        } catch (Exception e) {
            return null;
        }
    }

    static String toJson(List<Entry> list) {
        JSONArray arr = new JSONArray();
        try {
            for (Entry e : list) {
                JSONObject o = new JSONObject();
                o.put("t", e.time);
                o.put("k", e.type);
                o.put("x", e.text);
                if (e.mod != e.time) o.put("m", e.mod);
                if (e.plan != 0) o.put("p", e.plan);
                if (e.rep != 0) o.put("r", e.rep);
                if (!e.dev.isEmpty()) o.put("d", e.dev);
                if (e.end != 0) o.put("e", e.end);
                if (e.from != 0) o.put("f", e.from);
                if (e.pre != 0) o.put("b", e.pre);
                if (e.gen != 0) o.put("g", e.gen);
                if (e.quiet) o.put("q", true);
                arr.put(o);
            }
        } catch (Exception ignored) { }
        return arr.toString();
    }

    private static void write(AtomicFile f, String s) {
        FileOutputStream out = null;
        try {
            out = f.startWrite();
            out.write(s.getBytes(StandardCharsets.UTF_8));
            f.finishWrite(out); // fsync + prejmenovani = atomicky zapis
        } catch (Exception e) {
            if (out != null) f.failWrite(out);
        }
    }
}
