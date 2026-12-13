package cz.darkwest.ellie;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.os.Build;

/** Kdyz instalator potrebuje potvrzeni, zobrazi systemove okno „Aktualizovat“. */
public class InstallReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        if (i.getIntExtra(PackageInstaller.EXTRA_STATUS, -999) != PackageInstaller.STATUS_PENDING_USER_ACTION) return;
        Intent confirm;
        if (Build.VERSION.SDK_INT >= 33) {
            confirm = i.getParcelableExtra(Intent.EXTRA_INTENT, Intent.class);
        } else {
            confirm = i.getParcelableExtra(Intent.EXTRA_INTENT);
        }
        if (confirm == null) return;
        confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { c.startActivity(confirm); } catch (Exception ignored) { }
    }
}
