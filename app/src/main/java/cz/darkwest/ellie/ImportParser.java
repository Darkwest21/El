package cz.darkwest.ellie;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Cte rucne psane poznamky (cesky i rusky, latinka i azbuka, s preklepy), napr.
 * "P 5:15 писяла и очень мало какала ,температура 36,7", "K 19:50 30 ml mléko , 60 ml Nutrilong",
 * "T 18:15 39,8 Paralen", "Oko 10:20", "💩 12:30", radek s datem "24.09".
 * Dny se poznaji podle radku s datem a podle prechodu casu pres pulnoc ("12:20" po vecernim case = 0:20).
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

    /** Radek s datem: den v poradi -> den a mesic. */
    public static final class Anchor {
        public final int day, dom, month;
        Anchor(int day, int dom, int month) { this.day = day; this.dom = dom; this.month = month; }
    }

    public static final class Result {
        public final List<Item> items = new ArrayList<>();
        public final List<Anchor> anchors = new ArrayList<>();
        public final List<String> skipped = new ArrayList<>();
        final java.util.Set<String> seen = new java.util.HashSet<>();
        void add(Item it, long abs) {
            if (seen.add(abs + "|" + it.type + "|" + it.text)) items.add(it);
        }
        public int firstDay() { int m = Integer.MAX_VALUE; for (Item i : items) m = Math.min(m, i.day); return items.isEmpty() ? 0 : m; }
        public int lastDay() { int m = Integer.MIN_VALUE; for (Item i : items) m = Math.max(m, i.day); return items.isEmpty() ? 0 : m; }
        public int days() { return items.isEmpty() ? 0 : lastDay() - firstDay() + 1; }
    }

    // cas: 3:05, 15 :20, 13: 20 (dvojtecka nutna, aby se to nepletlo s teplotou 36,7)
    static final Pattern TIME = Pattern.compile("(?<![\\d,.])(\\d{1,2})\\s*:\\s*(\\d{2})(?!\\d)");
    // radek jen s datem: 24.09, 13 12, 18.11., 13.11 .
    static final Pattern DATE = Pattern.compile("^\\s*(\\d{1,2})\\s*[. ]\\s*(\\d{1,2})\\s*[.\\s]*$");
    static final Pattern NUM = Pattern.compile("(\\d+(?:[.,]\\d+)?)");
    static final String POOP_EMOJI = "💩";

    enum Kind { FEED, DIAPER, POOP, PEE, BATH, TEMP, MED, NONE }

    public static Result parse(String text) {
        Result r = new Result();
        long cur = Long.MIN_VALUE;          // posledni umisteny cas (minuty od pulnoci prvniho dne)
        long blockStart = Long.MIN_VALUE, blockMax = Long.MIN_VALUE;
        boolean inBlock = false, newDay = false;
        int[] pendingDate = null;
        for (String raw : text.split("\\r?\\n")) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
            Matcher dm = DATE.matcher(line);
            if (dm.matches()) {
                int dom = Integer.parseInt(dm.group(1)), mon = Integer.parseInt(dm.group(2));
                if (dom >= 1 && dom <= 31 && mon >= 1 && mon <= 12) { pendingDate = new int[]{dom, mon}; newDay = true; continue; }
            }
            Matcher tm = TIME.matcher(line);
            List<int[]> times = new ArrayList<>(); // {start, end, minutes} pozice v textu
            while (tm.find()) {
                int h = Integer.parseInt(tm.group(1)), m = Integer.parseInt(tm.group(2));
                if (h > 24 || m > 59) continue;
                times.add(new int[]{tm.start(), tm.end(), (h % 24) * 60 + m});
            }
            if (times.isEmpty()) {
                // bez casu: "💩", "Teplota 38,5", "T 37,1" -> k poslednimu casu
                Details d = details(line);
                boolean poop = line.contains(POOP_EMOJI) || d.poop;
                Kind k = labelKind(line);
                if (cur == Long.MIN_VALUE || (!poop && d.temp == 0 && d.meds.isEmpty())) { r.skipped.add(line); continue; }
                if (poop) add(r, cur, new Item(cur, Entry.POOP, ""));
                if (d.temp > 0 && (k == Kind.TEMP || k == Kind.NONE)) add(r, cur, new Item(cur, Entry.TEMP, fmt(d.temp) + " °C"));
                for (String med : d.meds) add(r, cur, new Item(cur, Entry.MED, med));
                continue;
            }
            String label = line.substring(0, times.get(0)[0]);
            Kind kind = labelKind(label);
            boolean labelPoop = label.contains(POOP_EMOJI);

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
                if (newDay && cur != Long.MIN_VALUE && Math.floorDiv(at, 1440) <= Math.floorDiv(cur, 1440)) {
                    // za radkem s datem zacina novy den
                    at = (Math.floorDiv(cur, 1440) + 1) * 1440 + (ev[0] >= 720 && ev[0] < 780 && Math.floorMod(cur, 1440) >= 18 * 60 ? ev[0] - 720 : ev[0]);
                }
                if (pendingDate != null) {
                    r.anchors.add(new Anchor((int) Math.floorDiv(at, 1440), pendingDate[0], pendingDate[1]));
                    pendingDate = null;
                }
                newDay = false;
                cur = Math.max(cur == Long.MIN_VALUE ? at : cur, at);
                if (inBlock) blockMax = Math.max(blockMax == Long.MIN_VALUE ? at : blockMax, at);
                // text za casem plati jen pro posledni (nebo jedinou) udalost na radku
                String rest = i == events.size() - 1 ? line.substring(ev[2]) : "";
                emit(r, at, kind, ev[1], rest, labelPoop, label);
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

    private static void emit(Result r, long at, Kind kind, int dur, String rest, boolean labelPoop, String label) {
        Details d = details(rest);
        if (kind == Kind.NONE) kind = d.kindHint;
        if (kind == Kind.MED && d.meds.isEmpty()) d.meds.add(medName(label));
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
                break;
            }
            case POOP: d.poop = true; break;
            case BATH: add(r, at, new Item(at, Entry.NOTE, "Koupání")); break;
            case TEMP: case MED: break; // teplota a leky se pridaji nize
            default:
                if (!labelPoop && !d.poop && d.temp == 0 && d.meds.isEmpty())
                    add(r, at, new Item(at, Entry.NOTE, rest.trim()));
                break;
        }
        if (d.poop || labelPoop) add(r, at, new Item(at, Entry.POOP, ""));
        if (d.temp > 0) add(r, at, new Item(at, Entry.TEMP, fmt(d.temp) + " °C"));
        for (String med : d.meds) add(r, at, new Item(at, Entry.MED, med));
    }

    private static void add(Result r, long at, Item it) { r.add(it, at); }

    static String fmt(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v).replace('.', ',');
    }

    static final class Details {
        double temp; int minutes; boolean pee, poop;
        Kind kindHint = Kind.NONE;
        final List<Object[]> amounts = new ArrayList<>(); // {typ, text}
        final List<String> meds = new ArrayList<>();
    }

    static Details details(String rest) {
        Details d = new Details();
        String low = rest.toLowerCase();
        if (low.contains(POOP_EMOJI)) d.poop = true;
        // zavorky: "( BioGaia 23 den )" -> lek, cisla v nich se nepocitaji
        Matcher pm = Pattern.compile("\\(([^)]*)\\)?").matcher(low);
        StringBuilder outside = new StringBuilder();
        int last = 0;
        while (pm.find()) {
            outside.append(low, last, pm.start()).append(' ');
            String in = pm.group(1);
            String med = medIn(in);
            if (med != null) d.meds.add(med);
            last = pm.end();
        }
        outside.append(low.substring(last));
        low = outside.toString();

        for (String w : words(low)) {
            String t = latin(w);
            if (is(t, "curani", "curat", "curala", "pisyala", "pisala", "pisyulki", "pisulki", "pisi")) d.pee = true;
            else if (is(t, "kakala", "kakani", "kakat", "kakal", "kazashki", "kakashki", "stolice")) d.poop = true;
            else if (is(t, "koupani", "kupanie", "koupel")) d.kindHint = Kind.BATH;
        }
        String med = medIn(low);
        if (med != null && !d.meds.contains(med)) { d.meds.add(med); if (d.kindHint == Kind.NONE) d.kindHint = Kind.MED; }

        // cisla: "60 ml mléko", "80 mléko", "10 Nutrilon" = mnozstvi; "5 minut" = delka; 34-43 = teplota
        Matcher m = NUM.matcher(low);
        List<int[]> nums = new ArrayList<>();
        while (m.find()) nums.add(new int[]{m.start(), m.end()});
        for (int i = 0; i < nums.size(); i++) {
            int[] n = nums.get(i);
            double v = Double.parseDouble(low.substring(n[0], n[1]).replace(',', '.'));
            String after = low.substring(n[1], i + 1 < nums.size() ? nums.get(i + 1)[0] : low.length());
            List<String> ws = words(after);
            String unit = ws.isEmpty() ? "" : latin(ws.get(0));
            boolean formula = false, milk = false;
            for (String w : ws) {
                String t = latin(w);
                if (is(t, "nutrilon", "umele", "formula", "sunar", "hami", "bebilon")) formula = true;
                if (is(t, "mleko", "mleka", "moloko", "mlicko")) milk = true;
            }
            if (unit.startsWith("ml") || formula || milk) {
                d.amounts.add(new Object[]{formula ? Entry.SOLID : Entry.MILK, fmt(v) + " ml" + (formula ? " Nutrilon" : "")});
            } else if (unit.startsWith("min")) {
                d.minutes = (int) v;
            } else if (unit.startsWith("den") || unit.startsWith("chas") || unit.startsWith("hod") || unit.startsWith("za")) {
                // "780 za den", "1.5 часа" - nic
            } else if (v >= 34 && v <= 43) {
                d.temp = v;
            }
        }
        return d;
    }

    /** Lek nebo doplnek v textu -> jednotny nazev, jinak null. */
    static String medIn(String s) {
        String day = null;
        Matcher dm = Pattern.compile("(\\d+)\\s*\\.?\\s*(?:den|dn)").matcher(s);
        if (dm.find()) day = dm.group(1);
        for (String w : words(s)) {
            String t = latin(w);
            if (is(t, "biogaia", "biogaya", "biogaja")) return "BioGaia" + (day != null ? " (" + day + ". den)" : "");
            if (is(t, "paralen")) return "Paralen";
            if (is(t, "paracetamol")) return "Paracetamol";
            if (is(t, "nurofen", "ibuprofen")) return "Nurofen";
            if (t.equals("oko") || t.equals("oci") || is(t, "kapky")) return "Oko (kapky)";
            if (is(t, "vitamin", "vigantol", "vigantolvit", "espumisan", "sab")) return Character.toUpperCase(w.charAt(0)) + w.substring(1);
        }
        return null;
    }

    static String medName(String label) {
        String m = medIn(label.toLowerCase());
        return m != null ? m : label.trim();
    }

    static Kind labelKind(String label) {
        String l = label.replaceAll("[^\\p{L}]", "").toLowerCase();
        if (l.isEmpty()) return label.contains(POOP_EMOJI) ? Kind.POOP : Kind.NONE;
        if (l.equals("p") || l.equals("р") || l.equals("п")) return Kind.DIAPER;
        if (l.equals("k") || l.equals("к")) return Kind.FEED;
        if (l.equals("t") || l.equals("т")) return Kind.TEMP;
        String t = latin(l);
        if (is(t, "kushat", "krmeni", "jidlo", "kojeni", "eda", "pit")) return Kind.FEED;
        if (is(t, "prebaleni", "plenka", "pampers", "pleny")) return Kind.DIAPER;
        if (is(t, "kazashki", "kakashki", "kakani", "kakala", "stolice")) return Kind.POOP;
        if (is(t, "pisyulki", "pisulki", "curani", "pisyala", "pisala")) return Kind.PEE;
        if (is(t, "koupani", "kupanie", "koupel")) return Kind.BATH;
        if (is(t, "teplota", "temperatura")) return Kind.TEMP;
        if (medIn(label.toLowerCase()) != null) return Kind.MED;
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
