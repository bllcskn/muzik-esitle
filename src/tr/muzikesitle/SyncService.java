package tr.muzikesitle;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.MediaScannerConnection;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.RouteInfo;
import android.net.wifi.WifiManager;
import android.os.IBinder;
import android.os.PowerManager;
import android.text.TextUtils;

import java.io.File;
import java.io.IOException;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import tr.muzikesitle.core.Options;
import tr.muzikesitle.core.Plan;
import tr.muzikesitle.core.Report;
import tr.muzikesitle.core.SyncClient;
import tr.muzikesitle.core.SyncServer;

/** Ekran kapansa ya da navigasyona geçilse de eşitlemeyi sürdürür. */
public class SyncService extends Service {
    static final String EXTRA_CAR = "car";
    static final String ACTION_STOP = "tr.muzikesitle.STOP";
    private static final String CHANNEL = "esitleme";
    private static final long WAIT_MS = 10 * 60_000L;
    private static final long RESERVE = 200L * 1024 * 1024; // araçta boş bırakılacak yer

    /** Ekranın gösterdiği durum. */
    static volatile boolean running;
    static volatile String title = "";
    static volatile String detail = "";
    static volatile int percent = -1; // -1: çubuk yok, -2: belirsiz

    private volatile boolean stopped;
    private volatile long lastActivity;
    private SyncServer server;
    private SyncClient client;
    private PowerManager.WakeLock wake;
    private WifiManager.WifiLock wifi;

    static volatile boolean success;

    /** Araçta onay bekleyen liste ve kullanıcının kararı. */
    static volatile Plan preview;
    static volatile Set<Plan.Item> choice;
    private static final long PREVIEW_MS = 30 * 60_000L;

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("ayar", MODE_PRIVATE);
    }

    static String folderKey(boolean car) {
        return car ? "folder_car" : "folder_phone";
    }

    /** Kullanıcının seçtiği klasör; henüz seçilmediyse null. */
    static File folder(Context c) {
        SharedPreferences p = prefs(c);
        String path = p.getString(folderKey(p.getBoolean("car", false)), null);
        return path == null ? null : new File(path);
    }

    static void clear() {
        title = "";
        detail = "";
        percent = -1;
        success = false;
    }

    private File chosenFolder() throws IOException {
        File f = folder(this);
        if (f == null || !f.isDirectory()) throw new IOException("Seçili klasör bulunamadı. Klasörü yeniden seç.");
        return f;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null || ACTION_STOP.equals(intent.getAction())) {
            if (running) show("Durduruldu", "Yarım kalan şarkı sonraki seferde devam eder.", -1);
            stopSelf();
            return START_NOT_STICKY;
        }
        if (running) return START_NOT_STICKY;
        running = true;
        lastActivity = System.currentTimeMillis();
        final boolean car = intent.getBooleanExtra(EXTRA_CAR, false);
        show(car ? "Telefon bekleniyor" : "Araç bekleniyor",
                car ? "Telefonda hotspot'u aç, uygulamada EŞİTLE'ye dokun."
                    : "Multimedyada Müzik Eşitle'yi aç.", -2);
        startForeground(1, notification());

        wake = ((PowerManager) getSystemService(POWER_SERVICE))
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "muzikesitle:aktarim");
        wake.acquire(3 * 60 * 60_000L);
        wifi = ((WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE))
                .createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "muzikesitle:wifi");
        wifi.acquire();

        new Thread(() -> {
            try {
                if (car) runCar(); else runPhone();
            } catch (IOException | RuntimeException e) {
                if (!stopped) show("Eşitleme durdu", String.valueOf(e.getMessage()), -1);
            }
            stopSelf();
        }, "esitleme").start();
        return START_NOT_STICKY;
    }

    // ---- Telefon: müziği sunar ----

    private void runPhone() throws IOException {
        final Speed speed = new Speed();
        final SyncServer s = new SyncServer(chosenFolder(), new MediaLibrary(this), new Prefs(this), SyncServer.PORT, new SyncServer.Listener() {
            @Override public void onConnected() {
                show("Araç bağlandı", "Müzikler karşılaştırılıyor…", -2);
            }
            @Override public void onOldCar() {
                show("Araçtaki uygulama eski", "Multimedyaya da yeni sürümü kur.", -2);
            }
            @Override public void onWaiting() {
                show("Araçta onay bekleniyor", "Kopyalanacak şarkılar araç ekranında listelendi.", -2);
            }
            @Override public void onProgress(int index, int count, String path, long done, long total) {
                show("Gönderiliyor: " + index + " / " + count, speed.text(done, total) + "\n" + fileName(path),
                        total == 0 ? 0 : (int) (done * 100 / total));
            }
            @Override public void onDisconnected() {
                show("Bağlantı koptu", "Araç yeniden bağlanınca kaldığı yerden devam eder.", -2);
            }
            @Override public void onDone(Report report) {
                new Prefs(SyncService.this).save(report);
                showResult(report);
                server.close();
            }
        });
        server = s;
        if (stopped) s.close();
        Thread watchdog = new Thread(() -> {
            try {
                while (!stopped) {
                    Thread.sleep(5000);
                    // Büyük bir dosya sürerken durum değişmez; süreyi yalnızca beklerken işlet.
                    if (percent == -2 && System.currentTimeMillis() - lastActivity > WAIT_MS) {
                        show("Araç bulunamadı", "Hotspot açık mı ve araç ona bağlı mı, kontrol et.", -1);
                        s.close();
                        return;
                    }
                }
            } catch (InterruptedException ignored) { }
        }, "bekleme");
        watchdog.start();
        try {
            s.run();
        } finally {
            watchdog.interrupt();
        }
    }

    // ---- Araç: eksikleri alır ----

    private void runCar() throws IOException {
        final Speed speed = new Speed();
        final Prefs store = new Prefs(this);
        preview = null;
        choice = null;
        final SyncClient c = new SyncClient(chosenFolder(), new MediaLibrary(this), store, RESERVE, new SyncClient.Listener() {
            private long asked;
            private Plan shown;
            @Override public void onComparing(int phoneSongs) {
                show("Karşılaştırılıyor", "Telefondaki " + phoneSongs + " şarkıdan eksik olanlar bulunuyor…", -2);
            }
            @Override public Set<Plan.Item> choose(Plan plan, Options options) {
                if (shown != plan) {
                    shown = plan;
                    Set<String> declined = store.declined();
                    Set<Plan.Item> all = new HashSet<>();
                    boolean risky = false;
                    for (Plan.Item i : plan.items) if (!declined.contains(i.id())) {
                        all.add(i);
                        risky |= i.losesQuality();
                    }
                    // Kayıpsız dosya silinecekse liste kapalı olsa da sorulur: araçtaki tek kopya olabilir.
                    if (all.isEmpty() || !options.preview && !risky) return all;
                    choice = null;
                    preview = plan;
                    asked = System.currentTimeMillis();
                    show("Onayını bekliyor", plan.items.size() + " şarkı listelendi.", -2);
                }
                Set<Plan.Item> selected = choice;
                if (selected != null) {
                    preview = null;
                    store.remember(plan, selected);
                } else if (System.currentTimeMillis() - asked > PREVIEW_MS) {
                    c().close();
                }
                return selected;
            }
            private SyncClient c() {
                return client;
            }
            @Override public void onProgress(int index, int count, String path, long done, long all) {
                show("Kopyalanıyor: " + index + " / " + count, speed.text(done, all) + "\n" + fileName(path),
                        all == 0 ? 0 : (int) (done * 100 / all));
            }
            @Override public void onExtras() {
                show("Son dosyalar", "Çalma listeleri, sözler ve kapaklar…", -2);
            }
            @Override public void onRemoved(File file) {
                onSaved(file); // silinen dosya taranınca kitaplıktan düşer
            }
            @Override public void onSaved(File file) {
                // Müzik çalar yeni şarkıyı görsün.
                MediaScannerConnection.scanFile(getApplicationContext(),
                        new String[]{file.getAbsolutePath()}, null, null);
            }
        });
        client = c;
        while (!stopped) {
            Socket s = connect();
            if (s != null) {
                try {
                    Report r = c.sync(s);
                    store.save(r);
                    if (r.phoneTotal == 0) show("Telefonda müzik bulunamadı", "Telefonda seçtiğin klasör boş görünüyor.", -1);
                    else showResult(r);
                    return;
                } catch (SyncClient.LocalException e) {
                    saveUnfinished(c, e.getMessage());
                    throw e;
                } catch (IOException e) {
                    boolean waiting = preview != null;
                    preview = null;
                    if (stopped) {
                        saveUnfinished(c, "Eşitleme durduruldu.");
                        return;
                    }
                    if (waiting && "Durduruldu".equals(e.getMessage())) {
                        show("Onay verilmedi", "Hazır olunca yeniden eşitle.", -1);
                        return;
                    }
                    show("Bağlantı koptu", "Yeniden deneniyor…", -2);
                }
            }
            if (System.currentTimeMillis() - lastActivity > WAIT_MS) {
                saveUnfinished(c, "Bağlantı koptu.");
                show("Telefon bulunamadı", "Araç, telefonun hotspot'una bağlı mı, kontrol et.", -1);
                return;
            }
            try {
                Thread.sleep(1500);
            } catch (InterruptedException e) {
                return;
            }
        }
    }

    /** Hotspot'ta telefon ağ geçididir; adres girmeye gerek kalmaz. */
    private Socket connect() {
        ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        for (Network n : cm.getAllNetworks()) {
            NetworkCapabilities caps = cm.getNetworkCapabilities(n);
            LinkProperties lp = cm.getLinkProperties(n);
            if (caps == null || lp == null || !caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) continue;
            for (RouteInfo route : lp.getRoutes()) {
                InetAddress gw = route.getGateway();
                if (!route.isDefaultRoute() || !(gw instanceof Inet4Address) || gw.isAnyLocalAddress()) continue;
                Socket s = null;
                try {
                    s = n.getSocketFactory().createSocket();
                    s.connect(new InetSocketAddress(gw, SyncServer.PORT), 2000);
                    return s;
                } catch (IOException e) {
                    if (s != null) try { s.close(); } catch (IOException ignored) { }
                }
            }
        }
        return null;
    }

    // ---- Durum ----

    /** Yarıda kalan eşitlemede de nelerin eklendiği görülebilsin. */
    private void saveUnfinished(SyncClient c, String why) {
        Report r = c.report();
        if (r.copied() == 0 && r.failed.isEmpty()) return;
        r.note = why;
        r.time = System.currentTimeMillis();
        new Prefs(this).save(r);
    }

    private void showResult(Report r) {
        String t = r.copied() == 0 ? r.failed.isEmpty() ? "Her şey güncel" : "Bazı dosyalar kopyalanamadı"
                : r.added.isEmpty() ? r.replaced.size() + " şarkı değiştirildi" : r.added.size() + " yeni şarkı eklendi";
        List<String> d = new ArrayList<>();
        if (!r.added.isEmpty() && !r.replaced.isEmpty()) d.add(r.replaced.size() + " şarkı değiştirildi.");
        if (r.skipped > 0) d.add(r.skipped + " şarkı zaten vardı, atlandı.");
        if (r.declined > 0) d.add(r.declined + " şarkı seçilmedi.");
        if (r.extras > 0) d.add(r.extras + " liste, söz veya kapak eklendi.");
        if (!r.failed.isEmpty()) d.add(r.failed.size() + " dosya kopyalanamadı; nedeni Ayarlar > Son eşitlemeler'de.");
        show(t, TextUtils.join(" ", d), -1);
        success = r.failed.isEmpty();
    }

    private static String fileName(String path) {
        return path.substring(path.lastIndexOf('/') + 1);
    }

    private long lastNotified;

    private synchronized void show(String t, String d, int p) {
        if (stopped) return;
        boolean changed = !t.equals(title);
        title = t;
        detail = d;
        percent = p;
        success = false;
        lastActivity = System.currentTimeMillis();
        if (changed && lastActivity - lastNotified > 1000) {
            lastNotified = lastActivity;
            ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).notify(1, notification());
        }
    }

    private Notification notification() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Eşitleme", NotificationManager.IMPORTANCE_LOW));
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_note)
                .setContentTitle(title)
                .setContentText(detail)
                .setContentIntent(open)
                .setOngoing(true)
                .build();
    }

    @Override
    public void onDestroy() {
        stopped = true;
        preview = null;
        final SyncServer s = server;
        final SyncClient c = client;
        // Soket kapatma ana iş parçacığında yapılmasın.
        new Thread(() -> {
            if (s != null) s.close();
            if (c != null) c.close();
        }).start();
        if (wake != null && wake.isHeld()) wake.release();
        if (wifi != null && wifi.isHeld()) wifi.release();
        stopForeground(true);
        running = false;
        super.onDestroy();
    }
}
