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

    /** Doplni propadle davky a jednu budouci. Vraci true, kdyz se seznam zmenil. */
    static boolean extend(List<Entry> list, long now) {
        Map<String, Entry> last = new HashMap<>();
        Set<String> keys = new HashSet<>();
        for (Entry e : list) {
            keys.add(e.key());
            if (e.type != Entry.MED || e.rep <= 0) continue;
            Entry l = last.get(e.text);
            if (l == null || e.time > l.time) last.put(e.text, e);
        }
        boolean changed = false;
        for (Entry l : last.values()) {
            if (l.plan == 1 && l.time > now) continue; // budouci davka uz ceka
            long step = l.rep * 60000L, t = l.time;
            int n = 0;
            do {
                t += step;
                Entry x = new Entry(t, Entry.MED, l.text);
                x.plan = 1;
                x.rep = l.rep;
                x.dev = l.dev;
                if (keys.add(x.key())) { list.add(x); changed = true; }
            } while (t <= now && ++n < MAX_FILL);
            if (t <= now) { // prilis mnoho propadlych: preskocit na nejblizsi budouci
                t += ((now - t) / step + 1) * step;
                Entry x = new Entry(t, Entry.MED, l.text);
                x.plan = 1; x.rep = l.rep; x.dev = l.dev;
                if (keys.add(x.key())) { list.add(x); changed = true; }
            }
        }
        if (changed) Collections.sort(list, (a, b) -> Long.compare(a.time, b.time));
        return changed;
    }

    /** Posledni (nejnovejsi) zapis serie tohoto leku, nebo null. */
    static Entry latest(List<Entry> list, String text) {
        Entry l = null;
        for (Entry e : list)
            if (e.type == Entry.MED && e.rep > 0 && e.text.equals(text) && (l == null || e.time > l.time)) l = e;
        return l;
    }

    /** Ukonci opakovani: smaze necekane davky serie a zrusi opakovani u ostatnich. */
    static void stop(List<Entry> list, String text) {
        List<Entry> out = new ArrayList<>();
        for (Entry e : list) {
            if (e.type == Entry.MED && e.rep > 0 && e.text.equals(text)) {
                if (e.plan == 1) continue;
                e.rep = 0;
            }
            out.add(e);
        }
        list.clear();
        list.addAll(out);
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
