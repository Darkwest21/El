package cz.darkwest.ellie;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Synchronizace zapisu mezi dvema telefony na stejne Wi-Fi, bez internetu a bez uctu.
 * - Telefony se najdou pres mDNS (NsdManager, sluzba _ellie._tcp).
 * - Spoji se jen telefony se stejnym parovacim kodem: kod se nikam neposila, obe strany dokazou,
 *   ze ho znaji (HMAC vyzva-odpoved), a data jdou sifrovane (AES-GCM, klic z kodu a nahodnych cisel).
 * - Slouceni: Store.syncMerge (novejsi zmena vyhrava, smazane se smazou i na druhem telefonu).
 */
public final class Sync {
    static final String TYPE = "_ellie._tcp.";
    static final int PORT = 47321; // pevny port: zalozni hledani, kdyz router blokuje mDNS
    static final String MAGIC = "ELLIE-SYNC-3";
    static final String CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"; // bez 0/O a 1/I

    public interface Listener { void done(int changes, String error); }

    private static Sync inst;

    public static synchronized Sync get(Context c) {
        if (inst == null) inst = new Sync(c.getApplicationContext());
        return inst;
    }

    private final Context ctx;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final SecureRandom rnd = new SecureRandom();
    private NsdManager nsd;
    private ServerSocket server;
    private NsdManager.RegistrationListener reg;
    private NsdManager.DiscoveryListener disc;
    private String myName;
    private Runnable onChanged;
    private Listener pending;
    private boolean resolving;
    private final ArrayDeque<NsdServiceInfo> queue = new ArrayDeque<>();
    private final Map<String, Long> lastSync = new HashMap<>();
    private int found, scanned;

    private Sync(Context c) { ctx = c; }

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("sync", Context.MODE_PRIVATE); }

    public static boolean paired(Context c) { return prefs(c).getString("key", null) != null; }

    /** Novy nahodny kod pro sparovani, napr. "K7QM-3WZD". */
    public static String newCode() {
        SecureRandom r = new SecureRandom();
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 8; i++) {
            if (i == 4) b.append('-');
            b.append(CODE_CHARS.charAt(r.nextInt(CODE_CHARS.length())));
        }
        return b.toString();
    }

    /** Ulozi kod (z tohoto nebo druheho telefonu). Vrati false, kdyz kod nema spravny tvar. */
    public static boolean pair(Context c, String code) {
        String norm = code == null ? "" : code.toUpperCase(java.util.Locale.ROOT).replaceAll("[^A-Z0-9]", "");
        if (norm.length() != 8) return false;
        try {
            // klic z kodu (pomale odvozeni, aby se kod nedal snadno uhodnout zkousenim)
            PBEKeySpec spec = new PBEKeySpec(norm.toCharArray(), "ellie-sync-v1".getBytes(StandardCharsets.UTF_8), 20000, 256);
            byte[] key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(spec).getEncoded();
            prefs(c).edit().putString("key", Base64.encodeToString(key, Base64.NO_WRAP))
                    .putString("code", norm.substring(0, 4) + "-" + norm.substring(4)).commit();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static void unpair(Context c) {
        prefs(c).edit().remove("key").remove("code").commit();
        get(c).stop();
    }

    public static String code(Context c) { return prefs(c).getString("code", null); }

    /** Posledni chyba (pro hlaseni chyby a okno synchronizace). */
    void note(String m) {
        prefs(ctx).edit().putString("err", new java.text.SimpleDateFormat("d. M. HH:mm", MainActivity.CS)
                .format(new java.util.Date()) + " " + m).apply();
    }

    public static String lastError(Context c) { return prefs(c).getString("err", null); }

    private String diag() {
        InetAddress me = myAddress();
        return "(mDNS: " + found + ", síť: " + scanned + ", IP " + (me == null ? "?" : me.getHostAddress()) + ")";
    }

    /** Vlastni IPv4 adresa ve Wi-Fi siti. */
    static InetAddress myAddress() {
        try {
            for (java.net.NetworkInterface ni : java.util.Collections.list(java.net.NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback()) continue;
                for (InetAddress a : java.util.Collections.list(ni.getInetAddresses()))
                    if (a instanceof java.net.Inet4Address && a.isSiteLocalAddress()) {
                        if (ni.getName().startsWith("wlan")) return a;
                    }
            }
            for (java.net.NetworkInterface ni : java.util.Collections.list(java.net.NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback()) continue;
                for (InetAddress a : java.util.Collections.list(ni.getInetAddresses()))
                    if (a instanceof java.net.Inet4Address && a.isSiteLocalAddress()) return a;
            }
        } catch (Exception ignored) { }
        return null;
    }

    /** Zalozni hledani: zkusi pevny port na vsech adresach site /24 (kdyz router blokuje mDNS). */
    private void scan() {
        synchronized (this) { if (pending == null) return; }
        final InetAddress me = myAddress();
        if (me == null) return;
        new Thread(() -> {
            byte[] b = me.getAddress();
            java.util.concurrent.ExecutorService ex = java.util.concurrent.Executors.newFixedThreadPool(48);
            for (int i = 1; i < 255; i++) {
                if (i == (b[3] & 0xff)) continue;
                final byte[] t = b.clone();
                t[3] = (byte) i;
                ex.execute(() -> {
                    try (Socket s = new Socket()) {
                        InetAddress a = InetAddress.getByAddress(t);
                        s.connect(new InetSocketAddress(a, PORT), 600);
                        s.close();
                        synchronized (Sync.this) { scanned++; if (pending == null) return; }
                        connect("ip-" + a.getHostAddress(), a, PORT);
                    } catch (Exception ignored) { }
                });
            }
            ex.shutdown();
        }, "ellie-sync-scan").start();
    }

    public static String status(Context c) {
        long t = prefs(c).getLong("last", 0);
        if (t == 0) return paired(c) ? "spárováno, zatím nesynchronizováno" : "nespárováno";
        return "naposledy " + new java.text.SimpleDateFormat("d. M. HH:mm", MainActivity.CS).format(new java.util.Date(t));
    }

    private byte[] key() {
        String k = prefs(ctx).getString("key", null);
        return k == null ? null : Base64.decode(k, Base64.NO_WRAP);
    }

    /** Zapnout (pri otevreni aplikace): server, ohlaseni na siti a hledani druheho telefonu. */
    public synchronized void start(Runnable onChanged) {
        if (onChanged != null) this.onChanged = onChanged;
        if (key() == null) return;
        try {
            if (nsd == null) nsd = (NsdManager) ctx.getSystemService(Context.NSD_SERVICE);
            if (server == null) startServer();
            if (reg == null) register();
            discover();
        } catch (Exception ignored) { }
    }

    /** Jen poslouchat (otevrena aplikace): druhy telefon nas najde, kdyz sam synchronizuje. Nic se nehleda. */
    public synchronized void listen(Runnable onChanged) {
        if (onChanged != null) this.onChanged = onChanged;
        if (key() == null) return;
        try {
            if (nsd == null) nsd = (NsdManager) ctx.getSystemService(Context.NSD_SERVICE);
            if (server == null) startServer();
            if (reg == null) register();
        } catch (Exception ignored) { }
    }

    private boolean untilSuccess;

    /** Denni synchronizace: hledat a cekat na druhy telefon az do timeoutu, chyby spojeni ignorovat. */
    public synchronized void syncDaily(Listener l, long timeoutMs) {
        if (key() == null) { l.done(-1, "Telefony nejsou spárované."); return; }
        pending = l;
        untilSuccess = true;
        found = 0; scanned = 0;
        lastSync.clear();
        stopDiscovery();
        start(null);
        final Listener mine = l;
        main.postDelayed(() -> {
            Listener p;
            synchronized (this) { p = pending == mine ? pending : null; if (p != null) { pending = null; untilSuccess = false; stopDiscovery(); } }
            if (p != null) { note("Denní synchronizace: druhý telefon nenalezen. " + diag()); p.done(-1, "Druhý telefon jsem nenašel."); }
        }, timeoutMs);
        main.postDelayed(this::scan, 3000);
        // obcas hledat znovu (druhy telefon se mohl probudit pozdeji)
        main.postDelayed(new Runnable() {
            @Override public void run() {
                synchronized (Sync.this) {
                    if (pending != mine) return;
                    lastSync.clear();
                    stopDiscovery();
                    discover();
                }
                scan();
                main.postDelayed(this, 40000);
            }
        }, 40000);
    }

    /** Synchronizovat hned (tlacitko v nastaveni). */
    public synchronized void syncNow(Listener l) {
        if (key() == null) { l.done(-1, "Telefony nejsou spárované."); return; }
        pending = l;
        untilSuccess = false;
        found = 0; scanned = 0;
        lastSync.clear();
        stopDiscovery();
        start(null);
        main.postDelayed(() -> {
            Listener p;
            synchronized (this) { p = pending; pending = null; }
            if (p != null) {
                String m = "Druhý telefon jsem nenašel. Je na stejné Wi-Fi a má otevřenou Ellie? " + diag();
                note(m);
                p.done(-1, m);
            }
        }, 20000);
        main.postDelayed(this::scan, 3000);
    }

    /** Pri odchodu z aplikace prestat hledat (server bezi dal, dokud system aplikaci nezastavi). */
    public synchronized void pause() { stopDiscovery(); }

    public synchronized void stop() {
        stopDiscovery();
        try { if (reg != null && nsd != null) nsd.unregisterService(reg); } catch (Exception ignored) { }
        reg = null;
        try { if (server != null) server.close(); } catch (Exception ignored) { }
        server = null;
    }

    // ---------- sit ----------

    private void startServer() throws IOException {
        try {
            server = new ServerSocket();
            server.setReuseAddress(true);
            server.bind(new InetSocketAddress(PORT));
        } catch (IOException e) {
            server = new ServerSocket(0);
        }
        final ServerSocket s = server;
        new Thread(() -> {
            while (!s.isClosed()) {
                try {
                    Socket c = s.accept();
                    new Thread(() -> serve(c)).start();
                } catch (IOException e) {
                    break;
                }
            }
        }, "ellie-sync-server").start();
    }

    private void register() {
        if (myName == null) {
            String id = prefs(ctx).getString("id", null);
            if (id == null) { id = Long.toHexString(rnd.nextLong()); prefs(ctx).edit().putString("id", id).apply(); }
            myName = "Ellie-" + id;
        }
        NsdServiceInfo info = new NsdServiceInfo();
        info.setServiceName(myName);
        info.setServiceType(TYPE);
        info.setPort(server.getLocalPort());
        reg = new NsdManager.RegistrationListener() {
            public void onServiceRegistered(NsdServiceInfo i) { myName = i.getServiceName(); }
            public void onRegistrationFailed(NsdServiceInfo i, int e) { synchronized (Sync.this) { reg = null; } }
            public void onServiceUnregistered(NsdServiceInfo i) { }
            public void onUnregistrationFailed(NsdServiceInfo i, int e) { }
        };
        nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, reg);
    }

    private void discover() {
        if (disc != null) return;
        disc = new NsdManager.DiscoveryListener() {
            public void onDiscoveryStarted(String t) { }
            public void onDiscoveryStopped(String t) { }
            public void onStartDiscoveryFailed(String t, int e) { synchronized (Sync.this) { disc = null; } }
            public void onStopDiscoveryFailed(String t, int e) { }
            public void onServiceLost(NsdServiceInfo i) { }
            public void onServiceFound(NsdServiceInfo i) {
                String n = i.getServiceName();
                if (n == null || !n.startsWith("Ellie-") || n.equals(myName)) return;
                found++;
                synchronized (Sync.this) { queue.add(i); }
                resolveNext();
            }
        };
        nsd.discoverServices(TYPE, NsdManager.PROTOCOL_DNS_SD, disc);
    }

    private void stopDiscovery() {
        try { if (disc != null && nsd != null) nsd.stopServiceDiscovery(disc); } catch (Exception ignored) { }
        disc = null;
        queue.clear();
    }

    /** NsdManager umi resolvovat jen jednu sluzbu naraz. */
    private void resolveNext() {
        NsdServiceInfo next;
        synchronized (this) {
            if (resolving || queue.isEmpty() || nsd == null) return;
            next = queue.poll();
            resolving = true;
        }
        nsd.resolveService(next, new NsdManager.ResolveListener() {
            public void onResolveFailed(NsdServiceInfo i, int e) {
                synchronized (Sync.this) { resolving = false; }
                resolveNext();
            }
            public void onServiceResolved(NsdServiceInfo i) {
                synchronized (Sync.this) { resolving = false; }
                connect(i.getServiceName(), i.getHost(), i.getPort());
                resolveNext();
            }
        });
    }

    private void connect(String name, InetAddress host, int port) {
        synchronized (this) {
            Long last = lastSync.get(name);
            if (last != null && System.currentTimeMillis() - last < 30000) return;
            lastSync.put(name, System.currentTimeMillis());
        }
        new Thread(() -> {
            int changes = -1;
            String err = null;
            try (Socket s = new Socket()) {
                s.connect(new InetSocketAddress(host, port), 5000);
                s.setSoTimeout(20000);
                changes = client(s);
            } catch (SecurityException e) {
                err = "Druhý telefon má jiný kód. Spáruj je znovu.";
            } catch (Exception e) {
                err = "Spojení se nepovedlo (" + e.getClass().getSimpleName() + ").";
            }
            if (err != null) note(err + " [" + host.getHostAddress() + ":" + port + "]");
            finish(changes, err);
        }, "ellie-sync-client").start();
    }

    private void finish(int changes, String err) {
        if (changes >= 0) prefs(ctx).edit().putLong("last", System.currentTimeMillis()).apply();
        main.post(() -> {
            if (changes > 0 && onChanged != null) onChanged.run();
            Listener p;
            synchronized (this) {
                if (changes < 0 && untilSuccess) return; // denni sync: cekat dal
                p = pending;
                if (changes >= 0 || err != null) { pending = null; untilSuccess = false; }
            }
            if (p != null) p.done(changes, err);
        });
    }

    // ---------- protokol ----------
    // klient: MAGIC, nC(16)  server: nS(16), mac("S"|nC|nS)  klient: mac("C"|nC|nS)
    // pak klient -> server: sifrovany stav, server slouci a vrati sifrovany stav, klient slouci.

    private int client(Socket s) throws Exception {
        byte[] key = key();
        if (key == null) throw new IOException("nesparovano");
        DataInputStream in = new DataInputStream(s.getInputStream());
        DataOutputStream out = new DataOutputStream(s.getOutputStream());
        byte[] nC = random(16);
        out.writeUTF(MAGIC);
        out.write(nC);
        out.flush();
        byte[] nS = new byte[16];
        in.readFully(nS);
        byte[] macS = new byte[32];
        in.readFully(macS);
        if (!MessageDigest.isEqual(macS, mac(key, "S", nC, nS))) throw new SecurityException();
        out.write(mac(key, "C", nC, nS));
        byte[] k = mac(key, "K", nC, nS);
        send(out, k, allState());
        String theirs = receive(in, k);
        return mergeAll(theirs);
    }

    private void serve(Socket s) {
        int changes = -1;
        try (Socket sock = s) {
            byte[] key = key();
            if (key == null) return;
            sock.setSoTimeout(20000);
            DataInputStream in = new DataInputStream(sock.getInputStream());
            DataOutputStream out = new DataOutputStream(sock.getOutputStream());
            if (!MAGIC.equals(in.readUTF())) return;
            byte[] nC = new byte[16];
            in.readFully(nC);
            byte[] nS = random(16);
            out.write(nS);
            out.write(mac(key, "S", nC, nS));
            out.flush();
            byte[] macC = new byte[32];
            in.readFully(macC);
            if (!MessageDigest.isEqual(macC, mac(key, "C", nC, nS))) return;
            byte[] k = mac(key, "K", nC, nS);
            String theirs = receive(in, k);
            changes = mergeAll(theirs);
            send(out, k, allState());
        } catch (Exception ignored) {
            return;
        }
        if (changes >= 0) finish(changes, null);
    }

    /** Vsechny profily: [{"id":0,"n":"Ellie","i":"👶","s":{stav}}, ...] */
    private String allState() throws Exception {
        org.json.JSONArray a = new org.json.JSONArray();
        for (Object[] p : Profiles.all(ctx)) {
            int id = (Integer) p[0];
            org.json.JSONObject o = new org.json.JSONObject();
            o.put("id", id).put("n", p[1]).put("i", p[2]);
            o.put("s", new org.json.JSONObject(new Store(ctx, id).syncState()));
            a.put(o);
        }
        return a.toString();
    }

    /** Slouci vsechny profily z druheho telefonu a ulozi kratke shrnuti. Vrati pocet zmen. */
    private int mergeAll(String json) throws Exception {
        org.json.JSONArray a = new org.json.JSONArray(json);
        int total = 0;
        StringBuilder sum = new StringBuilder();
        for (int i = 0; i < a.length(); i++) {
            org.json.JSONObject o = a.getJSONObject(i);
            int id = o.getInt("id");
            Profiles.ensure(ctx, id, o.optString("n"), o.optString("i"));
            java.util.List<Entry> added = new java.util.ArrayList<>();
            int n = new Store(ctx, id).syncMerge(o.getJSONObject("s").toString(), added);
            if (n <= 0) continue;
            total += n;
            int[] cnt = new int[Entry.ICONS.length];
            for (Entry e : added) if (e.type >= 0 && e.type < cnt.length) cnt[e.type]++;
            if (sum.length() > 0) sum.append("\n");
            sum.append(Profiles.label(ctx, id)).append(": ");
            boolean any = false;
            for (int t = 0; t < cnt.length; t++) if (cnt[t] > 0) {
                sum.append(any ? ", " : "").append(Entry.ICONS[t]).append(" ").append(cnt[t]).append("×");
                any = true;
            }
            int other = n - added.size();
            if (other > 0) sum.append(any ? ", " : "").append(other).append("× změna/smazání");
        }
        if (total > 0) {
            String old = prefs(ctx).getString("summary", "");
            String time = new java.text.SimpleDateFormat("HH:mm", MainActivity.CS).format(new java.util.Date());
            String text = "Synchronizováno " + time + "\n" + sum;
            prefs(ctx).edit().putString("summary", old.isEmpty() ? text : old + "\n\n" + text).apply();
        }
        return total;
    }

    /** Shrnuti od posledniho zobrazeni (a smaze ho), nebo null. */
    public static String takeSummary(Context c) {
        String s = prefs(c).getString("summary", "");
        if (s.isEmpty()) return null;
        prefs(c).edit().remove("summary").apply();
        return s;
    }

    private byte[] random(int n) { byte[] b = new byte[n]; rnd.nextBytes(b); return b; }

    static byte[] mac(byte[] key, String tag, byte[] a, byte[] b) throws Exception {
        Mac m = Mac.getInstance("HmacSHA256");
        m.init(new SecretKeySpec(key, "HmacSHA256"));
        m.update(tag.getBytes(StandardCharsets.UTF_8));
        m.update(a);
        m.update(b);
        return m.doFinal();
    }

    private void send(DataOutputStream out, byte[] k, String text) throws Exception {
        byte[] iv = random(12);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(k, "AES"), new GCMParameterSpec(128, iv));
        byte[] enc = c.doFinal(text.getBytes(StandardCharsets.UTF_8));
        out.writeInt(iv.length + enc.length);
        out.write(iv);
        out.write(enc);
        out.flush();
    }

    private String receive(DataInputStream in, byte[] k) throws Exception {
        int n = in.readInt();
        if (n < 28 || n > 32 * 1024 * 1024) throw new IOException("spatna delka");
        byte[] all = new byte[n];
        in.readFully(all);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE, new SecretKeySpec(k, "AES"), new GCMParameterSpec(128, all, 0, 12));
        return new String(c.doFinal(all, 12, n - 12), StandardCharsets.UTF_8);
    }
}
