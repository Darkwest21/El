package cz.darkwest.ellie;

import android.app.Activity;
import android.app.AlertDialog;
import android.widget.Toast;

/** Spolecny postup aktualizace pro hlavni obrazovku i „O aplikaci“. */
public final class UpdateFlow {
    private UpdateFlow() {}

    /** Pri spusteni: kdyz je nova verze, nabidne ji. Kdyz neni nebo neni internet, nic nerika. */
    public static void checkQuietly(Activity a) {
        new Thread(() -> {
            try {
                Updater.Release r = Updater.check();
                if (r != null) a.runOnUiThread(() -> offer(a, r));
            } catch (Exception ignored) { }
        }).start();
    }

    /** Rucni kontrola z obrazovky „O aplikaci“. */
    public static void checkLoud(Activity a) {
        Toast.makeText(a, "Hledám novou verzi…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            try {
                Updater.Release r = Updater.check();
                a.runOnUiThread(() -> {
                    if (r != null) offer(a, r);
                    else Toast.makeText(a, "Máš nejnovější verzi.", Toast.LENGTH_LONG).show();
                });
            } catch (Exception e) {
                a.runOnUiThread(() -> Toast.makeText(a,
                        "Nepodařilo se ověřit (internet?): " + e.getMessage(), Toast.LENGTH_LONG).show());
            }
        }).start();
    }

    static void offer(Activity a, Updater.Release r) {
        if (a.isFinishing()) return;
        new AlertDialog.Builder(a)
                .setTitle("Nová verze 1.0." + r.version)
                .setMessage("Máš verzi " + BuildConfig.VERSION_NAME + ". Aktualizovat teď? Záznamy zůstanou.")
                .setPositiveButton("Aktualizovat", (d, w) -> start(a, r))
                .setNegativeButton("Později", null)
                .show();
    }

    static void start(Activity a, Updater.Release r) {
        if (!Updater.canInstall(a)) {
            new AlertDialog.Builder(a)
                    .setMessage("Jednou je potřeba povolit Ellie instalovat aktualizace. "
                            + "Zapni přepínač, vrať se zpět a klepni znovu na Aktualizovat.")
                    .setPositiveButton("Otevřít nastavení", (d, w) -> Updater.openPermission(a))
                    .setNegativeButton("Zrušit", null)
                    .show();
            return;
        }
        final AlertDialog progress = new AlertDialog.Builder(a)
                .setTitle("Aktualizace")
                .setMessage("Stahuji novou verzi…")
                .setCancelable(false)
                .show();
        new Thread(() -> {
            Updater.install(a, r.url, text -> a.runOnUiThread(() -> progress.setMessage(text)));
            a.runOnUiThread(() -> progress.setCancelable(true));
            a.runOnUiThread(() -> progress.setButton(AlertDialog.BUTTON_NEUTRAL, "Zavřít",
                    (d, w) -> d.dismiss()));
        }).start();
    }
}
