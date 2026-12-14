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
    private final AtomicFile file, prev;
    private static boolean loadFailed = false;

    public Store(Context context) {
        ctx = context.getApplicationContext();
        file = new AtomicFile(new File(ctx.getFilesDir(), "entries.json"));
        prev = new AtomicFile(new File(ctx.getFilesDir(), "entries.prev.json"));
    }

    public List<Entry> load() {
        List<Entry> list = null;
        if (file.getBaseFile().exists()) list = read(file);
        if (list == null && prev.getBaseFile().exists()) list = read(prev);
        if (list == null) {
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
        if (loadFailed && list.isEmpty()) return; // pojistka proti prepsani nectiteho souboru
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
        Backup.saveAsync(ctx, json);
    }

    /** Prida zaznamy ze zalohy (bez duplicit). Vrati pocet pridanych. */
    public int merge(String json) {
        List<Entry> in = parse(json);
        if (in == null) return -1;
        return addAll(in);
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
                list.add(new Entry(o.getLong("t"), o.getInt("k"), o.optString("x", "")));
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
