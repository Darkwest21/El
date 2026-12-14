package cz.darkwest.ellie;

/** Jeden zaznam: kdy, jaka ikonka a co bylo napsano. */
public class Entry {
    // 0-3 zakladni (poradi se nesmi menit, je ulozene v zapisech), 4-7 volitelne
    public static final String[] ICONS = {"🍼", "💩", "🌡️", "📝", "😴", "🤱", "💊", "⚖️"};
    public static final String[] NAMES = {"Lahvička", "Hovínko", "Teplota", "Poznámka", "Spánek", "Kojení", "Lék", "Váha"};
    public static final String[] HINTS = {"např. 120 ml", "poznámka (nepovinné)", "např. 37,2 °C", "poznámka",
            "např. 1 h 30 min", "např. levý, 15 min", "např. Nurofen 2,5 ml", "např. 5,2 kg"};
    /** Volitelne ikonky, ktere jdou zapnout v nastaveni. */
    public static final int[] EXTRAS = {4, 5, 6, 7};

    public long time;
    public int type;
    public String text;

    public Entry(long time, int type, String text) {
        this.time = time;
        this.type = type;
        this.text = text;
    }

    public String icon() {
        return type >= 0 && type < ICONS.length ? ICONS[type] : "•";
    }

    /** Krmeni = lahvicka nebo kojeni. */
    public boolean isFeeding() { return type == 0 || type == 5; }
}
