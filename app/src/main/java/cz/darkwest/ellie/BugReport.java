package cz.darkwest.ellie;

import android.content.Context;
import android.os.Build;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Text hlaseni chyby, ktery jde jednim klepnutim zkopirovat. */
public final class BugReport {
    private BugReport() {}

    public static String build(Context c) {
        SimpleDateFormat f = new SimpleDateFormat("d. M. yyyy HH:mm", new Locale("cs"));
        StringBuilder sb = new StringBuilder();
        sb.append("Ellie – hlášení chyby\n");
        sb.append("Verze: ").append(BuildConfig.VERSION_NAME).append(" (").append(BuildConfig.VERSION_CODE).append(")\n");
        sb.append("Zařízení: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
          .append(" (").append(Build.DEVICE).append(")\n");
        sb.append("Android: ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT).append(")\n");
        sb.append("Počet záznamů: ").append(new Store(c).load().size()).append('\n');
        sb.append("Synchronizace: ").append(Sync.status(c)).append('\n');
        String se = Sync.lastError(c);
        if (se != null) sb.append("Chyba synchronizace: ").append(se).append('\n');
        sb.append("Čas hlášení: ").append(f.format(new Date())).append('\n');
        String crash = c.getSharedPreferences("crash", Context.MODE_PRIVATE).getString("last", null);
        if (crash != null) {
            int nl = crash.indexOf('\n');
            String when = crash.substring(0, nl);
            try { when = f.format(new Date(Long.parseLong(when))); } catch (Exception ignored) { }
            sb.append("\nPoslední pád (").append(when).append("):\n").append(crash.substring(nl + 1));
        }
        sb.append("\nCo se stalo:\n");
        return sb.toString();
    }
}
