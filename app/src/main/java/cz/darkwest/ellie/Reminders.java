package cz.darkwest.ellie;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/** Upozorneni na naplanovane davky leku (vsechny profily). */
public class Reminders extends BroadcastReceiver {
    static final String CHANNEL = "leky";

    @Override
    public void onReceive(Context c, Intent i) {
        long now = System.currentTimeMillis();
        long seen = Look.prefs(c).getLong("remind_seen", 0);
        StringBuilder b = new StringBuilder();
        int n = 0;
        for (Object[] p : Profiles.all(c)) {
            int id = (Integer) p[0];
            for (Entry e : new Store(c, id).load()) {
                if (e.plan != 1 || e.time > now + 30000 || e.time <= seen) continue;
                if (n++ > 0) b.append(", ");
                b.append(e.text);
                if (Profiles.all(c).size() > 1) b.append(" (").append(p[1]).append(")");
            }
        }
        Look.prefs(c).edit().putLong("remind_seen", now + 30000).apply();
        if (n > 0) notify(c, b.toString());
        schedule(c);
    }

    static void notify(Context c, String text) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        if (Build.VERSION.SDK_INT >= 26)
            nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Léky", NotificationManager.IMPORTANCE_HIGH));
        Intent open = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(c, 0, open, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder nb = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, CHANNEL) : new Notification.Builder(c);
        nb.setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle("⚕️ Čas na lék")
                .setContentText(text)
                .setContentIntent(pi)
                .setAutoCancel(true);
        try { nm.notify(7, nb.build()); } catch (SecurityException ignored) { }
    }

    /** Nastavi budik na nejblizsi cekajici davku. Volat po kazde zmene zapisu. */
    static void schedule(Context c) {
        long now = System.currentTimeMillis(), next = Long.MAX_VALUE;
        long seen = Look.prefs(c).getLong("remind_seen", 0);
        for (Object[] p : Profiles.all(c))
            for (Entry e : new Store(c, (Integer) p[0]).load())
                if (e.plan == 1 && e.time > Math.max(now, seen)) next = Math.min(next, e.time);
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        PendingIntent pi = PendingIntent.getBroadcast(c, 0, new Intent(c, Reminders.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        if (am == null) return;
        am.cancel(pi);
        if (next == Long.MAX_VALUE) return;
        try {
            if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pi);
            else am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pi);
        } catch (SecurityException e) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pi);
        }
    }
}
