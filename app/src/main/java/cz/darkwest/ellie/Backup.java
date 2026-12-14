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

    public static void saveAsync(Context c, String json) {
        if (Build.VERSION.SDK_INT < 29) return;
        final Context app = c.getApplicationContext();
        new Thread(() -> {
            synchronized (Backup.class) { save(app, json); }
        }).start();
    }

    static void save(Context c, String json) {
        SharedPreferences p = c.getSharedPreferences("settings", Context.MODE_PRIVATE);
        ContentResolver cr = c.getContentResolver();
        byte[] data = json.getBytes(StandardCharsets.UTF_8);
        String saved = p.getString("backup_uri", null);
        if (saved != null) {
            try (OutputStream out = cr.openOutputStream(Uri.parse(saved), "wt")) {
                if (out != null) { out.write(data); return; }
            } catch (Exception ignored) { }
        }
        try {
            ContentValues v = new ContentValues();
            v.put(MediaStore.MediaColumns.DISPLAY_NAME, "ellie-zaloha.json");
            v.put(MediaStore.MediaColumns.MIME_TYPE, "application/json");
            v.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Ellie");
            Uri uri = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
            if (uri == null) return;
            try (OutputStream out = cr.openOutputStream(uri, "wt")) {
                if (out != null) out.write(data);
            }
            p.edit().putString("backup_uri", uri.toString()).commit();
        } catch (Exception ignored) { }
    }
}
