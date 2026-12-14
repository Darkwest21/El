package cz.darkwest.ellie;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

/** Neviditelna pomocna obrazovka: necha vybrat, kam ulozit zalohu, ulozi ji a vrati vysledek. */
public class BackupPickActivity extends Activity {
    interface Done { void done(boolean ok); }
    static Done callback;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null) return;
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("application/json");
        i.putExtra(Intent.EXTRA_TITLE, Backup.datedName());
        try { startActivityForResult(i, 1); } catch (Exception e) { finishWith(false); }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null) { finishWith(false); return; }
        boolean ok = false;
        try (java.io.OutputStream out = getContentResolver().openOutputStream(data.getData(), "wt")) {
            out.write(Store.toJson(new Store(this).load()).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            ok = true;
        } catch (Exception ignored) { }
        finishWith(ok);
    }

    private void finishWith(boolean ok) {
        Done d = callback;
        callback = null;
        if (d != null) d.done(ok);
        finish();
    }
}
