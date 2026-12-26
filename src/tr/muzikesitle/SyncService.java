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

import java.io.File;
import java.io.IOException;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;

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
        final int[] total = {0};
        final SyncServer s = new SyncServer(chosenFolder(), new MediaLibrary(this), SyncServer.PORT, new SyncServer.Listener() {
            @Override public void onConnected() {
                show("Araç bağlandı", "Müzikler karşılaştırılıyor…", -2);
            }
            @Override public void onOldCar() {
                show("Araçtaki uygulama eski", "Multimedyaya da yeni sürümü kur.", -2);
            }
            @Override public void onBegin(int newFiles) {
                total[0] = newFiles;
            }
            @Override public void onSending(int index, String path) {
                show("Gönderiliyor: " + index + " / " + total[0], fileName(path),
                        total[0] == 0 ? -2 : (index - 1) * 100 / total[0]);
            }
            @Override public void onDisconnected() {
                show("Bağlantı koptu", "Araç yeniden bağlanınca kaldığı yerden devam eder.", -2);
            }
            @Override public void onDone(int copied, int skipped, int failed) {
                showResult(copied, skipped, failed);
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
        final SyncClient c = new SyncClient(chosenFolder(), new MediaLibrary(this), RESERVE, new SyncClient.Listener() {
            @Override public void onComparing(int phoneSongs) {
                show("Karşılaştırılıyor", "Telefondaki " + phoneSongs + " şarkıdan eksik olanlar bulunuyor…", -2);
            }
            @Override public void onPlan(int newFiles, int skipped, long bytes) {
                show(newFiles + " yeni şarkı", (bytes / 1_000_000) + " MB kopyalanacak", 0);
            }
            @Override public void onProgress(int index, int count, String path, long done, long all) {
                show("Kopyalanıyor: " + index + " / " + count, fileName(path),
                        all == 0 ? 0 : (int) (done * 100 / all));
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
                    SyncClient.Result r = c.sync(s);
                    if (r.phoneTotal == 0) show("Telefonda müzik bulunamadı", "Telefonda seçtiğin klasör boş görünüyor.", -1);
                    else showResult(r.copied, r.skipped, r.failed);
                    return;
                } catch (SyncClient.LocalException e) {
                    throw e;
                } catch (IOException e) {
                    if (stopped) return;
                    show("Bağlantı koptu", "Yeniden deneniyor…", -2);
                }
            }
            if (System.currentTimeMillis() - lastActivity > WAIT_MS) {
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

    private void showResult(int copied, int skipped, int failed) {
        String d = skipped + " şarkı zaten vardı, atlandı.";
        if (failed > 0) d += "\n" + failed + " şarkı kopyalanamadı; yeniden eşitlemeyi dene.";
        show(copied == 0 ? "Her şey güncel" : copied + " yeni şarkı eklendi", d, -1);
        success = failed == 0;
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
