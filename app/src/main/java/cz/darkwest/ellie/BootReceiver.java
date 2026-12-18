package cz.darkwest.ellie;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Po restartu telefonu znovu nastavi upozorneni na leky. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        if (Intent.ACTION_BOOT_COMPLETED.equals(i.getAction())) { Reminders.schedule(c); DailySync.schedule(c); }
    }
}
