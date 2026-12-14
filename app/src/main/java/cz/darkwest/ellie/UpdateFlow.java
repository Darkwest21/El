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
                .setPositiveButton("Aktualizovat", (d, w) -> backupFirst(a, r))
                .setNegativeButton("Později", null)
                .show();
    }

    /** Pred aktualizaci nabidne zalohu: ulozit do telefonu, vybrat misto, poslat, nebo nezalohovat. */
    static void backupFirst(Activity a, Updater.Release r) {
        if (a.isFinishing()) return;
        Look look = Look.get(a);
        float dens = a.getResources().getDisplayMetrics().density;
        int pad = (int) (20 * dens);
        android.widget.LinearLayout box = new android.widget.LinearLayout(a);
        box.setOrientation(android.widget.LinearLayout.VERTICAL);
        box.setPadding(pad, (int) (4 * dens), pad, 0);

        android.widget.TextView info = new android.widget.TextView(a);
        info.setText("Doporučuji si před aktualizací zálohovat zápisy.");
        info.setTextSize(15);
        info.setTextColor(look.text);
        info.setPadding(0, 0, 0, (int) (8 * dens));
        box.addView(info);

        android.widget.Button save = new android.widget.Button(a);
        save.setText("💾  Uložit do telefonu (Stažené → Ellie)");
        save.setAllCaps(false);
        box.addView(save);
        android.widget.CheckBox replace = new android.widget.CheckBox(a);
        replace.setText("Nahradit předchozí zálohu");
        replace.setChecked(true);
        replace.setTextColor(look.text);
        box.addView(replace);
        android.widget.Button pick = new android.widget.Button(a);
        pick.setText("📁  Vybrat, kam uložit");
        pick.setAllCaps(false);
        box.addView(pick);
        android.widget.Button share = new android.widget.Button(a);
        share.setText("📤  Poslat (e-mail, Disk, zpráva…)");
        share.setAllCaps(false);
        box.addView(share);

        android.widget.TextView status = new android.widget.TextView(a);
        status.setTextSize(15);
        status.setTextColor(0xFF66BB6A);
        status.setPadding(0, (int) (8 * dens), 0, 0);
        status.setVisibility(android.view.View.GONE);
        box.addView(status);

        final AlertDialog d = new AlertDialog.Builder(a)
                .setTitle("Zálohovat data před aktualizací?")
                .setView(box)
                .setPositiveButton("Spustit aktualizaci", null)
                .setNeutralButton("Nezálohovat", null)
                .setNegativeButton("Zrušit", null)
                .setCancelable(false)
                .create();
        final Runnable ok = () -> {
            status.setVisibility(android.view.View.VISIBLE);
            android.widget.Button go = d.getButton(AlertDialog.BUTTON_POSITIVE);
            go.setEnabled(true);
            go.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        };
        save.setOnClickListener(v -> {
            android.net.Uri u = Backup.saveCopy(a, replace.isChecked());
            if (u == null) { Toast.makeText(a, "Zálohu se nepodařilo uložit.", Toast.LENGTH_LONG).show(); return; }
            status.setText("✓ Záloha uložena do Stažené soubory → Ellie");
            ok.run();
        });
        pick.setOnClickListener(v -> {
            BackupPickActivity.callback = done -> {
                if (!done) return;
                status.setText("✓ Záloha uložena");
                ok.run();
            };
            a.startActivity(new android.content.Intent(a, BackupPickActivity.class));
        });
        share.setOnClickListener(v -> {
            android.net.Uri u = Backup.saveCopy(a, replace.isChecked());
            if (u == null) { Toast.makeText(a, "Zálohu se nepodařilo připravit.", Toast.LENGTH_LONG).show(); return; }
            android.content.Intent send = new android.content.Intent(android.content.Intent.ACTION_SEND);
            send.setType("application/json");
            send.putExtra(android.content.Intent.EXTRA_STREAM, u);
            send.putExtra(android.content.Intent.EXTRA_SUBJECT, "Ellie – záloha zápisů");
            send.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
            try {
                a.startActivity(android.content.Intent.createChooser(send, "Poslat zálohu"));
                status.setText("✓ Záloha připravena k odeslání (kopie je i ve Stažené → Ellie)");
                ok.run();
            } catch (Exception e) {
                Toast.makeText(a, "Nejde sdílet.", Toast.LENGTH_LONG).show();
            }
        });
        d.setOnShowListener(x -> {
            android.widget.Button go = d.getButton(AlertDialog.BUTTON_POSITIVE);
            go.setEnabled(false);
            go.setOnClickListener(v -> { d.dismiss(); start(a, r); });
            d.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> { d.dismiss(); start(a, r); });
        });
        d.show();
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
