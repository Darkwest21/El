package cz.darkwest.ellie;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;

/** Kratka sluzba pro denni synchronizaci: nejdele 5 minut ceka na druhy telefon na stejne Wi-Fi. */
public class SyncService extends Service {
    static final long WINDOW = 5 * 60 * 1000L;
    private boolean running;
    private PowerManager.WakeLock wake;
    private WifiManager.MulticastLock multicast;

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && nm != null) {
            NotificationChannel ch = new NotificationChannel("sync", "Synchronizace", NotificationManager.IMPORTANCE_MIN);
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        }
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, "sync") : new Notification.Builder(this);
        Notification n = b.setSmallIcon(android.R.drawable.stat_notify_sync)
                .setContentTitle("Ellie synchronizuje")
                .setContentText("Hledám druhý telefon na Wi-Fi…")
                .setOngoing(true)
                .build();
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(3, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
            else startForeground(3, n);
        } catch (Exception e) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (running) return START_NOT_STICKY;
        running = true;
        try {
            PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
            wake = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ellie:sync");
            wake.acquire(WINDOW + 30000);
            WifiManager wm = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            multicast = wm.createMulticastLock("ellie-sync");
            multicast.acquire();
        } catch (Exception ignored) { }
        Sync.get(this).syncDaily((changes, err) -> {
            if (changes > 0) Reminders.schedule(getApplicationContext());
            done();
        }, WINDOW);
        return START_NOT_STICKY;
    }

    private void done() {
        try { if (multicast != null && multicast.isHeld()) multicast.release(); } catch (Exception ignored) { }
        try { if (wake != null && wake.isHeld()) wake.release(); } catch (Exception ignored) { }
        Sync.get(this).pause();
        stopForeground(true);
        stopSelf();
    }

    @Override
    public void onDestroy() {
        try { if (multicast != null && multicast.isHeld()) multicast.release(); } catch (Exception ignored) { }
        try { if (wake != null && wake.isHeld()) wake.release(); } catch (Exception ignored) { }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent i) { return null; }
}
