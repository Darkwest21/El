package cz.darkwest.ellie;

/** Jeden zaznam: kdy, jaka ikonka a co bylo napsano. */
public class Entry {
    // 0-3 zakladni (poradi se nesmi menit, je ulozene v zapisech), 4-7 volitelne, 8 prikrm (vybira se pod lahvickou)
    public static final String[] ICONS = {"🍼", "💩", "🌡️", "📝", "😴", "🤱", "💊", "⚖️", "🥣", "🩲"};
    public static final String[] NAMES = {"Lahvička", "Hovínko", "Teplota", "Poznámka", "Spánek", "Kojení", "Lék", "Váha", "Příkrm", "Přebalení"};
    public static final String[] HINTS = {"např. 120 ml", "poznámka (nepovinné)", "např. 37,2 °C", "poznámka",
            "např. 1 h 30 min", "např. levý, 15 min", "např. Nurofen, BioGaia, Oko", "např. 5,2 kg", "např. 80 g", "např. čůrání"};
    /** Volitelne ikonky, ktere jdou zapnout v nastaveni. */
    public static final int[] EXTRAS = {9, 4, 5, 6, 7};

    public long time;
    public int type;
    public String text;
    /** Kdy byl zapis naposledy zmenen (kvuli synchronizaci); u starych zapisu = time. */
    public long mod;
    /** Lek s pripominkou: 0 = bezny zapis, 1 = naplanovana davka (ceka), 2 = naplanovana a podana. */
    public int plan;
    /** Opakovat po tolika minutach (0 = neopakovat). */
    public int rep;
    /** Telefon, ktery pripominku vytvoril (na ostatnich je ticha). */
    public String dev = "";
    /** Opakovat jen do tohoto casu (0 = bez konce). */
    public long end;
    /** Zacatek opakovani (davky jdou od from po rep minutach; 0 = od casu zapisu). */
    public long from;
    /** Pripomenout tolik minut pred davkou. */
    public int pre;
    /** Do kdy uz byly davky serie vytvoreny (smazane ani posunute se znovu nevytvori). */
    public long gen;
    /** Toto upozorneni bez zvuku (🔇). */
    public boolean quiet;

    public Entry(long time, int type, String text) {
        this.time = time;
        this.type = type;
        this.text = text;
        this.mod = time;
    }

    /** Totoznost zapisu pro synchronizaci: cas + typ. */
    public String key() { return time + "|" + type; }

    public String icon() {
        return type >= 0 && type < ICONS.length ? ICONS[type] : "•";
    }

    /** Krmeni = lahvicka (mleko), kojeni nebo prikrm. */
    public boolean isFeeding() { return type == 0 || type == 5 || type == 8; }

    public static final int MILK = 0, POOP = 1, TEMP = 2, NOTE = 3, BREAST = 5, MED = 6, SOLID = 8, DIAPER = 9;
}
