package cz.darkwest.ellie;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Opakovane leky. Serie = zapisy leku se stejnym textem a opakovanim (rep > 0).
 * Od posledni davky serie se doplni vsechny propadle davky (k odfajfkovani)
 * a jedna budouci. Casy jdou presne po rep minutach, takze oba telefony
 * vytvori stejne klice a synchronizace je slije.
 */
final class Meds {
    private Meds() {}

    /** Nejvic doplnenych davek najednou (pojistka proti zahlceni). */
    static final int MAX_FILL = 60;

    /**
     * Doplni davky, ktere uz nastaly (k odfajfkovani). Budouci radky nevytvari:
     * dalsi davka se objevi, az na ni prijde cas. Respektuje "opakovat do".
     */
    static boolean extend(List<Entry> list, long now) {
        boolean changed = false;
        // budouci cekajici davky (ze starsi verze) pryc: radek vznikne az v jeho case
        for (int i = list.size() - 1; i >= 0; i--) {
            Entry e = list.get(i);
            if (e.type == Entry.MED && e.rep > 0 && e.plan == 1 && e.time > now + 60000) { list.remove(i); changed = true; }
        }
        Set<String> keys = new HashSet<>();
        for (Entry e : list) keys.add(e.key());
        Map<String, Long> gens = gens(list);
        for (Entry l : lasts(list).values()) {
            long gen = gens.get(l.text);
            long step = l.rep * 60000L, t = slotAfter(l, Math.max(l.time, gen));
            if (t > now) continue;
            long stop = l.end > 0 ? Math.min(l.end, now) : now;
            if (t > stop) continue;
            long n = (stop - t) / step + 1;
            if (n > MAX_FILL) t += (n - MAX_FILL) * step; // jen poslednich MAX_FILL
            for (; t <= stop; t += step) {
                Entry x = new Entry(t, Entry.MED, l.text);
                x.plan = 1;
                x.rep = l.rep;
                x.dev = l.dev;
                x.end = l.end;
                x.from = l.from;
                x.pre = l.pre;
                x.gen = t;
                x.quiet = l.quiet;
                if (keys.add(x.key())) { list.add(x); changed = true; }
                gen = t;
            }
            for (Entry e : list) // zapamatovat: tyto davky uz vznikly (i kdyz je pak smazes)
                if (e.type == Entry.MED && e.rep > 0 && e.text.equals(l.text) && e.gen != gen) { e.gen = gen; changed = true; }
        }
        if (changed) Collections.sort(list, (a, b) -> Long.compare(a.time, b.time));
        return changed;
    }

    /** Prvni davka serie po case after (podle zacatku "from", jinak od posledniho zapisu). */
    static long slotAfter(Entry l, long after) {
        long step = Math.max(1, l.rep) * 60000L;
        long base = l.from > 0 ? l.from : l.time;
        if (base > after) return base;
        return base + ((after - base) / step + 1) * step;
    }

    /** Pristi davka kazde bezici serie (radek jeste neexistuje) – kvuli pripomenuti predem a budiku. */
    static List<Entry> upcoming(List<Entry> list, long now) {
        List<Entry> out = new ArrayList<>();
        for (Entry l : lasts(list).values()) {
            long t = slotAfter(l, Math.max(Math.max(now, l.time), gens(list).get(l.text)));
            if (l.end > 0 && t > l.end) continue;
            Entry x = new Entry(t, Entry.MED, l.text);
            x.plan = 1; x.rep = l.rep; x.dev = l.dev; x.end = l.end; x.from = l.from; x.pre = l.pre; x.quiet = l.quiet;
            out.add(x);
        }
        return out;
    }

    /** Zvuk serie zapnout/vypnout. */
    static void setQuiet(List<Entry> list, String text, boolean quiet) {
        for (Entry e : list) if (e.type == Entry.MED && e.rep > 0 && e.text.equals(text)) e.quiet = quiet;
    }

    /** Cas pristiho upozorneni serie (davka minus predem), nebo 0. */
    static long nextAlert(List<Entry> list, String text, long now) {
        for (Entry x : upcoming(list, now)) if (x.text.equals(text)) return x.time - x.pre * 60000L;
        return 0;
    }

    /** Do kdy uz byly davky kazde serie vytvoreny. */
    static Map<String, Long> gens(List<Entry> list) {
        Map<String, Long> g = new HashMap<>();
        for (Entry e : list) {
            if (e.type != Entry.MED || e.rep <= 0) continue;
            Long v = g.get(e.text);
            g.put(e.text, v == null ? e.gen : Math.max(v, e.gen));
        }
        return g;
    }

    /** Posledni zapis kazde serie (podle textu). */
    static Map<String, Entry> lasts(List<Entry> list) {
        Map<String, Entry> last = new HashMap<>();
        for (Entry e : list) {
            if (e.type != Entry.MED || e.rep <= 0) continue;
            Entry l = last.get(e.text);
            if (l == null || e.time > l.time) last.put(e.text, e);
        }
        return last;
    }

    /** Bezici serie: jeste maji pokracovani (bez konce, nebo konec v budoucnu). */
    static List<Entry> active(List<Entry> list, long now) {
        List<Entry> out = new ArrayList<>();
        for (Entry l : lasts(list).values())
            if (l.end == 0 || l.end > now) out.add(l);
        Collections.sort(out, (a, b) -> a.text.compareToIgnoreCase(b.text));
        return out;
    }

    /** Uprava serie: novy text, interval a konec pro vsechny jeji zapisy. */
    static void update(List<Entry> list, String text, String newText, int rep, long end, long from, int pre, boolean quiet) {
        for (Entry e : list)
            if (e.type == Entry.MED && e.rep > 0 && e.text.equals(text)) {
                e.text = newText;
                e.rep = rep;
                e.end = end;
                e.from = from;
                e.pre = pre;
                e.quiet = quiet;
            }
    }

    /** Rozdeli "Nazev · 1/2" na nazev a davku: {nazev, zlomek 0/1, cislo}. */
    static Object[] split(String text) {
        int i = text.lastIndexOf(" · ");
        String name = i >= 0 ? text.substring(0, i) : text, d = i >= 0 ? text.substring(i + 3).trim() : "";
        String[] uni = {"½", "⅓", "¼", "⅕", "⅙", "⅛"};
        int[] den = {2, 3, 4, 5, 6, 8};
        for (int k = 0; k < uni.length; k++) if (d.equals(uni[k])) return new Object[]{name, true, den[k]};
        try {
            if (d.startsWith("1/")) return new Object[]{name, true, Integer.parseInt(d.substring(2).trim())};
            String n = d.replace("ks", "").trim();
            if (!n.isEmpty()) return new Object[]{name, false, Integer.parseInt(n)};
        } catch (Exception ignored) { }
        return new Object[]{i >= 0 && !d.isEmpty() ? text : name, false, 1};
    }

    /** Posledni (nejnovejsi) zapis serie tohoto leku, nebo null. */
    static Entry latest(List<Entry> list, String text) {
        Entry l = null;
        for (Entry e : list)
            if (e.type == Entry.MED && e.rep > 0 && e.text.equals(text) && (l == null || e.time > l.time)) l = e;
        return l;
    }

    /** Ukonci opakovani: vytvorene zapisy zustanou, jen uz nevzniknou dalsi. */
    static void stop(List<Entry> list, String text) {
        for (Entry e : list)
            if (e.type == Entry.MED && e.rep > 0 && e.text.equals(text)) e.rep = 0;
    }

    /** Text davky: kusy ("1 ks") nebo zlomek ("1/4"). */
    static String dose(boolean fraction, String number) {
        String n = number == null ? "" : number.trim().replace(',', '.');
        if (n.isEmpty()) n = fraction ? "2" : "1";
        if (n.endsWith(".0")) n = n.substring(0, n.length() - 2);
        return fraction ? "1/" + n : n.replace('.', ',') + " ks";
    }

    /** Opakovani v minutach z dnu, hodin a minut. */
    static int minutes(int days, int hours, int mins) {
        long m = days * 1440L + hours * 60L + mins;
        return (int) Math.min(m, 365L * 1440);
    }

    /** Opakovani citelne: "1 d 8 h 30 min". */
    static String every(int rep) {
        int d = rep / 1440, h = rep % 1440 / 60, m = rep % 60;
        StringBuilder b = new StringBuilder();
        if (d > 0) b.append(d).append(" d ");
        if (h > 0) b.append(h).append(" h ");
        if (m > 0 || b.length() == 0) b.append(m).append(" min");
        return b.toString().trim();
    }
}
