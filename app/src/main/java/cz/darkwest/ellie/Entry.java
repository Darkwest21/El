package cz.darkwest.ellie;

/** Jeden zaznam: kdy, jaka ikonka a co bylo napsano. */
public class Entry {
    // lahvicka, hovinko, teplomer, poznamka (blocek s tuzkou)
    public static final String[] ICONS = {"🍼", "💩", "🌡️", "📝"};
    public static final String[] NAMES = {"Lahvička", "Hovínko", "Teplota", "Poznámka"};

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
}
