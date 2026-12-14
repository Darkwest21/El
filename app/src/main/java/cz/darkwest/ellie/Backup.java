package cz.darkwest.ellie;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/**
 * Zaloha zapisu do Download/Ellie/ellie-zaloha.json (Android 10+ bez zvlastniho opravneni).
 * Soubor zustane i po odinstalovani aplikace a jde z nej zapisy obnovit v ⚙.
 */
public final class Backup {
    private Backup() {}

    public static void saveAsync(Context c, String json) { saveAsync(c, json, 0); }

    public static void saveAsync(Context c, String json, int profile) {
        if (Build.VERSION.SDK_INT < 29) return;
        final Context app = c.getApplicationContext();
        new Thread(() -> {
            synchronized (Backup.class) { save(app, json, profile); }
        }).start();
    }

    static void save(Context c, String json, int profile) {
        String sfx = profile == 0 ? "" : "-" + profile;
        SharedPreferences p = c.getSharedPreferences("settings", Context.MODE_PRIVATE);
        ContentResolver cr = c.getContentResolver();
        byte[] data = json.getBytes(StandardCharsets.UTF_8);
        String saved = p.getString("backup_uri" + sfx, null);
        if (saved != null) {
            try (OutputStream out = cr.openOutputStream(Uri.parse(saved), "wt")) {
                if (out != null) { out.write(data); return; }
            } catch (Exception ignored) { }
        }
        try {
            ContentValues v = new ContentValues();
            v.put(MediaStore.MediaColumns.DISPLAY_NAME, profile == 0 ? "ellie-zaloha.json" : "ellie-zaloha-" + Profiles.fileName(c, profile) + ".json");
            v.put(MediaStore.MediaColumns.MIME_TYPE, "application/json");
            v.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Ellie");
            Uri uri = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
            if (uri == null) return;
            try (OutputStream out = cr.openOutputStream(uri, "wt")) {
                if (out != null) out.write(data);
            }
            p.edit().putString("backup_uri" + sfx, uri.toString()).commit();
        } catch (Exception ignored) { }
    }

    static String datedName() {
        return "ellie-zaloha-" + new java.text.SimpleDateFormat("yyyy-MM-dd-HHmm", java.util.Locale.ROOT).format(new java.util.Date()) + ".json";
    }

    /**
     * Zaloha pred aktualizaci do Stazenych souboru (Download/Ellie).
     * replace = prepise predchozi zalohu pred aktualizaci, jinak vytvori novy soubor s datem.
     * Vrati adresu souboru (jde i sdilet), nebo null.
     */
    static Uri saveCopy(Context c, boolean replace) {
        if (Build.VERSION.SDK_INT < 29) return null;
        byte[] data = Store.toJson(new Store(c).load()).getBytes(StandardCharsets.UTF_8);
        SharedPreferences p = c.getSharedPreferences("settings", Context.MODE_PRIVATE);
        ContentResolver cr = c.getContentResolver();
        if (replace) {
            String saved = p.getString("preupdate_uri", null);
            if (saved != null) {
                try (OutputStream out = cr.openOutputStream(Uri.parse(saved), "wt")) {
                    if (out != null) { out.write(data); return Uri.parse(saved); }
                } catch (Exception ignored) { }
            }
        }
        try {
            ContentValues v = new ContentValues();
            v.put(MediaStore.MediaColumns.DISPLAY_NAME, replace ? "ellie-zaloha-pred-aktualizaci.json" : datedName());
            v.put(MediaStore.MediaColumns.MIME_TYPE, "application/json");
            v.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Ellie");
            Uri uri = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
            if (uri == null) return null;
            try (OutputStream out = cr.openOutputStream(uri, "wt")) {
                if (out != null) out.write(data);
            }
            if (replace) p.edit().putString("preupdate_uri", uri.toString()).commit();
            return uri;
        } catch (Exception e) {
            return null;
        }
    }
}
