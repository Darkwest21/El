package cz.darkwest.ellie;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Cte rucne psane poznamky (cesky i rusky, latinka i azbuka, s preklepy), napr.
 * "P 5:15 писяла и очень мало какала ,температура 36,7" nebo "K 19:50 30 ml mléko , 60 ml Nutrilong".
 * Data v poznamkach nejsou: dny se poznaji podle prechodu casu pres pulnoc.
 * Vysledek: zaznamy s poradim dne (0 = prvni den) a minutou dne.
 */
public final class ImportParser {
    public static final class Item {
        public int day, minute, type;
        public String text;
        Item(long abs, int type, String text) {
            this.day = (int) Math.floorDiv(abs, 1440);
            this.minute = (int) Math.floorMod(abs, 1440);
            this.type = type; this.text = text;
        }
    }

    public static final class Result {
        public final List<Item> items = new ArrayList<>();
        public final List<String> skipped = new ArrayList<>();
        final java.util.Set<String> seen = new java.util.HashSet<>();
        void add(Item it, long abs) {
            if (seen.add(abs + "|" + it.type + "|" + it.text)) items.add(it);
        }
        public int days() { return items.isEmpty() ? 0 : items.get(items.size() - 1).day + 1; }
    }

    // cas: 3:05, 15 :20, 00:50 (dvojtecka nutna, aby se to nepletlo s teplotou 36,7)
    static final Pattern TIME = Pattern.compile("(\\d{1,2})\\s*:\\s*(\\d{2})");
    static final Pattern NUM = Pattern.compile("(\\d+(?:[.,]\\d+)?)\\s*([\\p{L}°]*)");

    enum Kind { FEED, DIAPER, POOP, PEE, BATH, TEMP, NONE }

    public static Result parse(String text) {
        Result r = new Result();
        long cur = Long.MIN_VALUE;          // posledni umisteny cas (minuty od pulnoci prvniho dne)
        long blockStart = Long.MIN_VALUE, blockMax = Long.MIN_VALUE;
        boolean inBlock = false;
        for (String raw : text.split("\\r?\\n")) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
            Matcher tm = TIME.matcher(line);
            List<int[]> times = new ArrayList<>(); // {start, end, minutes} pozice v textu
            while (tm.find()) {
                int h = Integer.parseInt(tm.group(1)), m = Integer.parseInt(tm.group(2));
                if (h > 24 || m > 59) continue;
                times.add(new int[]{tm.start(), tm.end(), (h % 24) * 60 + m});
            }
            if (times.isEmpty()) { r.skipped.add(line); continue; }
            String label = line.substring(0, times.get(0)[0]);
            Kind kind = labelKind(label);

            // spojit rozsahy "3:05 - 3:30" do jedne udalosti
            List<int[]> events = new ArrayList<>(); // {minuta, delka nebo -1, konec v textu}
            for (int i = 0; i < times.size(); i++) {
                int[] t = times.get(i);
                if (i + 1 < times.size()) {
                    String between = line.substring(t[1], times.get(i + 1)[0]);
                    if (between.trim().matches("[-–—]")) {
                        int dur = Math.floorMod(times.get(i + 1)[2] - t[2], 1440);
                        events.add(new int[]{t[2], dur, times.get(i + 1)[1]});
                        i++;
                        continue;
                    }
                }
                events.add(new int[]{t[2], -1, t[1]});
            }
            boolean multi = events.size() > 1;
            if (multi) {
                if (!inBlock) { blockStart = cur; blockMax = cur; inBlock = true; }
                cur = blockStart;
            } else if (inBlock) {
                inBlock = false;
                cur = blockMax;
            }
            for (int i = 0; i < events.size(); i++) {
                int[] ev = events.get(i);
                long at = place(cur, ev[0]);
                cur = Math.max(cur == Long.MIN_VALUE ? at : cur, at);
                if (inBlock) blockMax = Math.max(blockMax == Long.MIN_VALUE ? at : blockMax, at);
                // text za casem plati jen pro posledni (nebo jedinou) udalost na radku
                String rest = i == events.size() - 1 ? line.substring(ev[2]) : "";
                emit(r, at, kind, ev[1], rest, i);
            }
        }
        return r;
    }

    /** Umisti hodiny "clock" za posledni cas: dopredu, nebo kousek zpet (max 3 h). 12:xx po vecernim case = 0:xx. */
    static long place(long cur, int clock) {
        if (cur == Long.MIN_VALUE) return clock;
        int[] cands = clock >= 720 && clock < 780 ? new int[]{clock, clock - 720} : new int[]{clock};
        long best = 0; long bestCost = Long.MAX_VALUE;
        int now = (int) Math.floorMod(cur, 1440);
        for (int c : cands) {
            int fwd = Math.floorMod(c - now, 1440), back = Math.floorMod(now - c, 1440);
            if (fwd < bestCost) { bestCost = fwd; best = cur + fwd; }
            if (back > 0 && back <= 180 && back * 3L < bestCost) { bestCost = back * 3L; best = cur - back; }
        }
        return best;
    }

    private static void emit(Result r, long at, Kind kind, int dur, String rest, int seq) {
        Details d = details(rest);
        if (kind == Kind.NONE) kind = d.kindHint;
        String durText = dur >= 0 ? dur + " min" : d.minutes > 0 ? d.minutes + " min" : "";
        switch (kind) {
            case FEED:
                if (d.amounts.isEmpty()) add(r, at, new Item(at, Entry.MILK, durText)); // bez ml = lahvicka bez mnozstvi
                else for (Object[] a : d.amounts) add(r, at, new Item(at, (Integer) a[0], (String) a[1]));
                break;
            case DIAPER: case PEE: {
                List<String> what = new ArrayList<>();
                if (d.pee || kind == Kind.PEE) what.add("čůrání");
                if (d.poop) what.add("kakání");
                add(r, at, new Item(at, Entry.DIAPER, String.join(", ", what)));
                if (d.poop) add(r, at, new Item(at, Entry.POOP, ""));
                break;
            }
            case POOP: add(r, at, new Item(at, Entry.POOP, "")); break;
            case BATH: add(r, at, new Item(at, Entry.NOTE, "Koupání")); break;
            case TEMP: break; // teplota se prida nize
            default: add(r, at, new Item(at, Entry.NOTE, rest.trim())); break;
        }
        if (d.temp > 0) add(r, at, new Item(at, Entry.TEMP, fmt(d.temp) + " °C"));
    }

    private static void add(Result r, long at, Item it) { r.add(it, at); }

    static String fmt(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v).replace('.', ',');
    }

    static final class Details {
        double temp; int minutes; boolean pee, poop;
        Kind kindHint = Kind.NONE;
        final List<Object[]> amounts = new ArrayList<>(); // {typ, text}
    }

    static Details details(String rest) {
        Details d = new Details();
        String low = rest.toLowerCase();
        for (String w : words(low)) {
            String t = latin(w);
            if (is(t, "curani", "curat", "curala", "pisyala", "pisala", "pisyulki", "pisulki", "pisi")) d.pee = true;
            else if (is(t, "kakala", "kakani", "kakat", "kakal", "kazashki", "kakashki", "stolice")) d.poop = true;
            else if (is(t, "koupani", "kupanie", "koupel")) d.kindHint = Kind.BATH;
        }
        // cisla: ml = mnozstvi, min = delka, 34-43 bez jednotky = teplota
        for (String seg : low.split("(?<!\\d),|,(?!\\d)|;|\\s+a\\s+")) {
            Matcher m = NUM.matcher(seg);
            while (m.find()) {
                double v = Double.parseDouble(m.group(1).replace(',', '.'));
                String unit = latin(m.group(2));
                if (unit.startsWith("ml")) {
                    boolean formula = false;
                    for (String w : words(seg)) if (is(latin(w), "nutrilon", "umele", "formula", "sunar", "hami", "bebilon")) formula = true;
                    d.amounts.add(new Object[]{formula ? Entry.SOLID : Entry.MILK,
                            fmt(v) + " ml" + (formula ? " Nutrilon" : "")});
                } else if (unit.startsWith("min")) {
                    d.minutes = (int) v;
                } else if (v >= 34 && v <= 43) {
                    d.temp = v;
                }
            }
        }
        return d;
    }

    static Kind labelKind(String label) {
        String l = label.replaceAll("[^\\p{L}]", "").toLowerCase();
        if (l.isEmpty()) return Kind.NONE;
        if (l.equals("p") || l.equals("р") || l.equals("п")) return Kind.DIAPER;
        if (l.equals("k") || l.equals("к")) return Kind.FEED;
        String t = latin(l);
        if (is(t, "kushat", "krmeni", "jidlo", "kojeni", "eda", "pit")) return Kind.FEED;
        if (is(t, "prebaleni", "plenka", "pampers", "pleny")) return Kind.DIAPER;
        if (is(t, "kazashki", "kakashki", "kakani", "kakala", "stolice")) return Kind.POOP;
        if (is(t, "pisyulki", "pisulki", "curani", "pisyala", "pisala")) return Kind.PEE;
        if (is(t, "koupani", "kupanie", "koupel")) return Kind.BATH;
        if (is(t, "teplota", "temperatura")) return Kind.TEMP;
        return Kind.NONE;
    }

    static List<String> words(String s) {
        List<String> out = new ArrayList<>();
        Matcher m = Pattern.compile("\\p{L}+").matcher(s);
        while (m.find()) out.add(m.group());
        return out;
    }

    /** Shoda s preklepy: stejny zacatek (4+ pismena) nebo Levenshtein do 1-2 podle delky. */
    static boolean is(String w, String... keys) {
        if (w.length() < 3) return false;
        for (String k : keys) {
            if (w.equals(k)) return true;
            int p = Math.min(k.length(), 5);
            if (w.length() >= 4 && p >= 4 && w.startsWith(k.substring(0, p))) return true;
            int max = k.length() >= 7 ? 2 : k.length() >= 5 ? 1 : 0;
            if (max > 0 && Math.abs(w.length() - k.length()) <= max && lev(w, k) <= max) return true;
        }
        return false;
    }

    static int lev(String a, String b) {
        int[] prev = new int[b.length() + 1], cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++)
                cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
            int[] t = prev; prev = cur; cur = t;
        }
        return prev[b.length()];
    }

    static final String CYR = "абвгдеёжзийклмнопрстуфхцчшщъыьэюя";
    static final String[] LAT = {"a", "b", "v", "g", "d", "e", "e", "zh", "z", "i", "i", "k", "l", "m", "n", "o", "p", "r", "s", "t",
            "u", "f", "h", "c", "ch", "sh", "sh", "", "y", "", "e", "yu", "ya"};

    /** Azbuka -> latinka, bez diakritiky, mala pismena. */
    static String latin(String s) {
        StringBuilder b = new StringBuilder();
        for (char c : s.toLowerCase().toCharArray()) {
            int i = CYR.indexOf(c);
            if (i >= 0) { b.append(LAT[i]); continue; }
            b.append(c);
        }
        return java.text.Normalizer.normalize(b, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    }
}
