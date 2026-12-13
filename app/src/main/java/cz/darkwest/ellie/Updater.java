package cz.darkwest.ellie;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Vestavene aktualizace z GitHub Releases (Darkwest21/El).
 * - stahuje jen z https://github.com/Darkwest21/El/releases/download/
 * - APK se ulozi do soukrome slozky aplikace, preda se systemovemu instalatoru a hned se smaze
 * - Android sam overi, ze nova verze je podepsana stejnym klicem (jinak ji odmitne)
 */
public final class Updater {
    static final String API = "https://api.github.com/repos/Darkwest21/El/releases/latest";
    static final String ALLOWED = "https://github.com/Darkwest21/El/releases/download/";

    public interface Msg { void show(String text); }

    /** Vysledek kontroly. */
    public static final class Release {
        public final int version;
        public final String url;
        Release(int version, String url) { this.version = version; this.url = url; }
    }

    private Updater() {}

    /** Vrati novejsi verzi, nebo null. Volat mimo hlavni vlakno. */
    public static Release check() throws Exception {
        HttpURLConnection con = (HttpURLConnection) new URL(API).openConnection();
        con.setConnectTimeout(15000);
        con.setReadTimeout(15000);
        con.setRequestProperty("Accept", "application/vnd.github+json");
        if (con.getResponseCode() == 404) return null; // zatim zadna verze
        if (con.getResponseCode() != 200) throw new Exception("HTTP " + con.getResponseCode());
        String body = readAll(con.getInputStream());
        con.disconnect();
        JSONObject o = new JSONObject(body);
        String tag = o.optString("tag_name", ""); // napr. apk-12
        int v;
        try { v = Integer.parseInt(tag.replaceAll("[^0-9]", "")); } catch (Exception e) { return null; }
        if (v <= BuildConfig.VERSION_CODE) return null;
        JSONArray assets = o.optJSONArray("assets");
        if (assets == null) return null;
        for (int i = 0; i < assets.length(); i++) {
            String url = assets.getJSONObject(i).optString("browser_download_url", "");
            if (url.startsWith(ALLOWED) && url.endsWith(".apk")) return new Release(v, url);
        }
        return null;
    }

    public static boolean canInstall(Activity a) {
        return a.getPackageManager().canRequestPackageInstalls();
    }

    public static void openPermission(Activity a) {
        a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:" + a.getPackageName())));
    }

    /** Stahne a preda k instalaci. Volat mimo hlavni vlakno. */
    public static void install(Activity a, String url, Msg msg) {
        if (!url.startsWith(ALLOWED)) { msg.show("Neplatná adresa aktualizace."); return; }
        File f = new File(a.getCacheDir(), "update.apk");
        try {
            HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
            con.setConnectTimeout(15000);
            con.setReadTimeout(30000);
            int hops = 0;
            // GitHub presmeruje na svuj server se soubory (objects.githubusercontent.com)
            while (con.getResponseCode() >= 300 && con.getResponseCode() < 400 && hops < 5) {
                String loc = con.getHeaderField("Location");
                if (loc == null) break;
                URL next = new URL(new URL(url), loc);
                con.disconnect();
                if (!"https".equals(next.getProtocol())) throw new Exception("nezabezpečené přesměrování");
                con = (HttpURLConnection) next.openConnection();
                hops++;
            }
            if (con.getResponseCode() < 200 || con.getResponseCode() > 299)
                throw new Exception("HTTP " + con.getResponseCode());
            long total = con.getContentLengthLong();
            long done = 0;
            int last = -1;
            try (InputStream in = con.getInputStream(); OutputStream out = new FileOutputStream(f)) {
                byte[] buf = new byte[64 * 1024];
                int n;
                while ((n = in.read(buf)) >= 0) {
                    out.write(buf, 0, n);
                    done += n;
                    if (total > 0) {
                        int p = (int) (done * 100 / total);
                        if (p / 10 != last / 10) { last = p; msg.show("Stahuji novou verzi… " + p + " %"); }
                    }
                }
            }
            con.disconnect();

            msg.show("Připravuji instalaci…");
            PackageInstaller pi = a.getPackageManager().getPackageInstaller();
            PackageInstaller.SessionParams params =
                    new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
            params.setAppPackageName(a.getPackageName());
            if (Build.VERSION.SDK_INT >= 31) {
                params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
            }
            int sid = pi.createSession(params);
            try (PackageInstaller.Session s = pi.openSession(sid)) {
                try (OutputStream out = s.openWrite("ellie.apk", 0, f.length());
                     InputStream in = new FileInputStream(f)) {
                    byte[] buf = new byte[64 * 1024];
                    int n;
                    while ((n = in.read(buf)) >= 0) out.write(buf, 0, n);
                    s.fsync(out);
                }
                int flags = PendingIntent.FLAG_UPDATE_CURRENT
                        | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
                PendingIntent pend = PendingIntent.getBroadcast(a, sid,
                        new Intent(a, InstallReceiver.class).setPackage(a.getPackageName()), flags);
                s.commit(pend.getIntentSender());
            }
            msg.show("Potvrď v okně Androidu „Aktualizovat“. Záznamy zůstanou.");
        } catch (Exception e) {
            msg.show("Aktualizace se nepovedla (" + e.getMessage() + "). Zkus to znovu.");
        } finally {
            //noinspection ResultOfMethodCallIgnored
            f.delete();
        }
    }

    static String readAll(InputStream in) throws Exception {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) >= 0) bo.write(buf, 0, n);
        in.close();
        return bo.toString("UTF-8");
    }
}
