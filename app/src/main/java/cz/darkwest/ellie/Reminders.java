package cz.darkwest.ellie;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;

import org.json.JSONObject;

import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

/**
 * Upozorneni na cekajici davky leku (vsechny profily). Kazda davka ma vlastni
 * upozorneni s tlacitky Podano / Odlozit. Dokud neni potvrzena, upozorneni se
 * podle nastaveni opakuje. Davky z druheho telefonu prijdou potichu.
 */
public class Reminders extends BroadcastReceiver {
    static final String CH = "leky2", CH_QUIET = "leky_ticho";
    static final String DONE = "cz.darkwest.ellie.DONE", SNOOZE = "cz.darkwest.ellie.SNOOZE";
    /** Starsi propadle davky bez upozorneni uz nezvoni (napr. zpetne zadane). */
    static final long LATE = 15 * 60000L;
    static final long NEVER = Long.MAX_VALUE;

    @Override
    public void onReceive(Context c, Intent i) {
        String a = i.getAction();
        if (DONE.equals(a) || SNOOZE.equals(a)) {
            int profile = i.getIntExtra("profile", 0);
            String key = i.getStringExtra("key");
            if (key == null) return;
            if (DONE.equals(a)) {
                Store st = new Store(c, profile);
                List<Entry> list = st.load();
                long slot = System.currentTimeMillis();
                try { slot = Math.max(slot, Long.parseLong(key.substring(0, key.indexOf('|')))); } catch (Exception ignored) { }
                Meds.extend(list, slot); // podano predem: radek davky vznikne hned
                for (Entry e : list)
                    if (e.key().equals(key) && e.plan == 1) { e.plan = 2; e.mod = System.currentTimeMillis(); }
                st.save(list);
            } else {
                setNext(c, profile, key, System.currentTimeMillis() + snoozeMin(c) * 60000L);
            }
            cancel(c, profile, key);
            schedule(c);
            return;
        }
        final PendingResult pr = goAsync();
        boolean loud = fire(c);
        schedule(c);
        if (loud) alert(c, pr::finish);
        else pr.finish();
    }

    // ---------- nastaveni ----------

    static SharedPreferences prefs(Context c) { return Look.prefs(c); }

    static String soundUri(Context c) {
        return prefs(c).getString("n_sound", RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION).toString());
    }

    static int volume(Context c) { return prefs(c).getInt("n_vol", 80); }

    /** Zvuk upozorneni vypnuty (reproduktor nahore preskrtnuty). */
    static boolean muted(Context c) { return prefs(c).getBoolean("n_mute", false); }

    static boolean vibrate(Context c) { return prefs(c).getBoolean("n_vib", true); }

    static boolean repeat(Context c) { return prefs(c).getBoolean("n_rep", true); }

    static int repeatMin(Context c) { return Math.max(1, prefs(c).getInt("n_rep_min", 5)); }

    static int snoozeMin(Context c) { return Math.max(1, prefs(c).getInt("n_snooze", 10)); }

    /** Nazev zvuku pro zobrazeni. */
    static String soundName(Context c) {
        String u = soundUri(c);
        if (u.isEmpty()) return "bez zvuku";
        try {
            android.media.Ringtone r = RingtoneManager.getRingtone(c, Uri.parse(u));
            if (r != null) return r.getTitle(c);
        } catch (Exception ignored) { }
        return "výchozí";
    }

    // ---------- id telefonu ----------

    /** Nahodne id tohoto telefonu (kvuli tichym pripominkam z druheho telefonu). */
    static String dev(Context c) {
        String d = prefs(c).getString("device", "");
        if (d.isEmpty()) {
            d = Long.toHexString(new java.security.SecureRandom().nextLong());
            prefs(c).edit().putString("device", d).apply();
        }
        return d;
    }

    /** Pripominka z tohoto telefonu (nebo stara bez id) = se zvukem. */
    static boolean mine(Context c, Entry e) {
        return e.dev.isEmpty() || e.dev.equals(dev(c));
    }

    /** Ikonka u cekajici davky: zvoni / prijde potichu. */
    static String bell(Context c, Entry e) {
        return mine(c, e) && !muted(c) && !e.quiet ? "🔊" : "🔇";
    }

    // ---------- stav upozorneni (kdy se ma ktera davka znovu ozvat) ----------

    private static synchronized JSONObject state(Context c) {
        try { return new JSONObject(prefs(c).getString("n_state", "{}")); } catch (Exception e) { return new JSONObject(); }
    }

    private static synchronized void saveState(Context c, JSONObject o) {
        prefs(c).edit().putString("n_state", o.toString()).apply();
    }

    private static String id(int profile, String key) { return profile + "/" + key; }

    private static void setNext(Context c, int profile, String key, long t) {
        JSONObject o = state(c);
        try { o.put(id(profile, key), t); } catch (Exception ignored) { }
        saveState(c, o);
    }

    /** Kdy se ma davka ozvat: ulozeny cas, jinak cas davky (stare propadle = nikdy). */
    private static long next(JSONObject o, int profile, Entry e, long now) {
        String k = id(profile, e.key());
        if (o.has(k)) return o.optLong(k, NEVER);
        return e.time < now - LATE ? NEVER : e.time - e.pre * 60000L;
    }

    /** Ukaze upozorneni na davky, ktere jsou na rade. Vraci true, kdyz ma zaznit zvuk. */
    static boolean fire(Context c) {
        long now = System.currentTimeMillis();
        JSONObject o = state(c);
        boolean loud = false;
        boolean many = Profiles.all(c).size() > 1;
        for (Object[] p : Profiles.all(c)) {
            int profile = (Integer) p[0];
            Store st = new Store(c, profile);
            List<Entry> list = st.load();
            if (Meds.extend(list, now + 30000)) st.save(list);
            List<Entry> all = new java.util.ArrayList<>(list);
            all.addAll(Meds.upcoming(list, now + 30000)); // pripomenuti predem (radek jeste neni)
            for (Entry e : all) {
                if (e.plan != 1) continue;
                long t = next(o, profile, e, now);
                if (t == NEVER || t > now + 30000) continue;
                boolean quiet = !mine(c, e) || muted(c) || e.quiet;
                show(c, profile, many ? (String) p[1] : null, e, quiet);
                if (!quiet) loud = true;
                try { o.put(id(profile, e.key()), !quiet && repeat(c) ? now + repeatMin(c) * 60000L : NEVER); } catch (Exception ignored) { }
            }
        }
        saveState(c, o);
        return loud;
    }

    /** Nastavi budik na nejblizsi upozorneni; zrusi upozorneni uz podanych davek. */
    static void schedule(Context c) {
        long now = System.currentTimeMillis(), soonest = NEVER;
        JSONObject o = state(c);
        Set<String> alive = new HashSet<>();
        for (Object[] p : Profiles.all(c)) {
            int profile = (Integer) p[0];
            List<Entry> list = new Store(c, profile).load();
            List<Entry> all = new java.util.ArrayList<>(list);
            all.addAll(Meds.upcoming(list, now)); // dalsi davky opakovani (radek jeste neexistuje)
            for (Entry e : all) {
                if (e.plan != 1) continue;
                alive.add(id(profile, e.key()));
                long t = next(o, profile, e, now);
                if (t != NEVER) soonest = Math.min(soonest, Math.max(t, now + 1000));
            }
        }
        java.util.List<String> gone = new java.util.ArrayList<>();
        for (Iterator<String> it = o.keys(); it.hasNext(); ) {
            String k = it.next();
            if (!alive.contains(k)) gone.add(k);
        }
        boolean dirty = !gone.isEmpty();
        for (String k : gone) {
            o.remove(k);
            int s = k.indexOf('/');
            try { cancel(c, Integer.parseInt(k.substring(0, s)), k.substring(s + 1)); } catch (Exception ignored) { }
        }
        if (dirty) saveState(c, o);

        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        PendingIntent pi = PendingIntent.getBroadcast(c, 0, new Intent(c, Reminders.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        if (am == null) return;
        am.cancel(pi);
        if (soonest == NEVER) return;
        try {
            if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, soonest, pi);
            else am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, soonest, pi);
        } catch (SecurityException e) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, soonest, pi);
        }
    }

    // ---------- upozorneni ----------

    private static int notifId(int profile, String key) { return 1000 + (id(profile, key).hashCode() & 0x3fffffff); }

    static void cancel(Context c, int profile, String key) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) nm.cancel(notifId(profile, key));
    }

    private static void channels(NotificationManager nm) {
        if (Build.VERSION.SDK_INT < 26) return;
        nm.deleteNotificationChannel("leky"); // stary kanal se zvukem systemu
        NotificationChannel loud = new NotificationChannel(CH, "Léky", NotificationManager.IMPORTANCE_HIGH);
        loud.setSound(null, null); // zvuk a vibraci hraje aplikace podle nastaveni
        loud.enableVibration(false);
        nm.createNotificationChannel(loud);
        NotificationChannel q = new NotificationChannel(CH_QUIET, "Léky z druhého telefonu (tiché)", NotificationManager.IMPORTANCE_LOW);
        q.setSound(null, null);
        q.enableVibration(false);
        nm.createNotificationChannel(q);
    }

    @SuppressWarnings("deprecation")
    static void show(Context c, int profile, String profileName, Entry e, boolean quiet) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        channels(nm);
        int nid = notifId(profile, e.key());
        Intent open = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(c, 0, open, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Intent done = new Intent(c, Reminders.class).setAction(DONE).putExtra("profile", profile).putExtra("key", e.key());
        Intent snooze = new Intent(c, Reminders.class).setAction(SNOOZE).putExtra("profile", profile).putExtra("key", e.key());
        PendingIntent pd = PendingIntent.getBroadcast(c, nid * 2, done, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent ps = PendingIntent.getBroadcast(c, nid * 2 + 1, snooze, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        String when = new java.text.SimpleDateFormat("HH:mm", MainActivity.CS).format(new java.util.Date(e.time));
        Notification.Builder nb = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, quiet ? CH_QUIET : CH) : new Notification.Builder(c);
        nb.setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle((quiet ? "🔇 " : "💊 ") + (e.time > System.currentTimeMillis() + 60000 ? "Za chvíli lék" : "Čas na lék") + (profileName != null ? " · " + profileName : ""))
                .setContentText(e.text + "  (" + when + ")")
                .setContentIntent(pi)
                .setOnlyAlertOnce(false)
                .setAutoCancel(false)
                .addAction(new Notification.Action.Builder(0, "✓ Podáno", pd).build())
                .addAction(new Notification.Action.Builder(0, "Odložit o " + snoozeMin(c) + " min", ps).build());
        if (Build.VERSION.SDK_INT < 26) nb.setPriority(quiet ? Notification.PRIORITY_LOW : Notification.PRIORITY_HIGH);
        try { nm.notify(nid, nb.build()); } catch (SecurityException ignored) { }
    }

    private static MediaPlayer player;

    /** Zahraje zvolenym zvukem a hlasitosti (a zavibruje). done se zavola po dohrani. */
    static void alert(Context c, Runnable done) {
        Handler h = new Handler(Looper.getMainLooper());
        final boolean[] finished = {false};
        final Runnable end = () -> {
            if (finished[0]) return;
            finished[0] = true;
            if (done != null) done.run();
        };
        h.postDelayed(end, 9000);
        if (vibrate(c)) {
            Vibrator v = (Vibrator) c.getSystemService(Context.VIBRATOR_SERVICE);
            if (v != null && v.hasVibrator())
                try { v.vibrate(VibrationEffect.createWaveform(new long[]{0, 400, 200, 400}, -1)); } catch (Exception ignored) { }
        }
        String u = soundUri(c);
        if (u.isEmpty() || volume(c) == 0) { h.postDelayed(end, 1200); return; }
        try {
            if (player != null) { try { player.release(); } catch (Exception ignored) { } }
            MediaPlayer mp = new MediaPlayer();
            player = mp;
            mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
            mp.setDataSource(c, Uri.parse(u));
            float vol = volume(c) / 100f;
            mp.setVolume(vol, vol);
            mp.setOnCompletionListener(m -> { m.release(); if (player == m) player = null; end.run(); });
            mp.setOnErrorListener((m, w, x) -> { m.release(); if (player == m) player = null; end.run(); return true; });
            mp.prepare();
            mp.start();
            h.postDelayed(() -> { // dlouhe zvuky (vyzvaneni) utnout
                try { if (mp.isPlaying()) mp.stop(); mp.release(); } catch (Exception ignored) { }
                if (player == mp) player = null;
            }, 8000);
        } catch (Exception ex) {
            end.run();
        }
    }
}
