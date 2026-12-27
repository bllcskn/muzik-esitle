package tr.muzikesitle;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;

/** GitHub'daki sürüm bilgisine bakar; kullanıcı isterse yeni APK'yı indirip Android'in kurulum ekranını açar. */
final class Updater {
    private static final String BASE = "https://github.com/bllcskn/muzik-esitle/releases/latest/download/";
    private static final int MAX_APK = 50_000_000;

    static final int IDLE = 0, CHECKING = 1, CURRENT = 2, AVAILABLE = 3, DOWNLOADING = 4, INSTALLING = 5, ERROR = 6;
    static volatile int state = IDLE;
    static volatile String version = "", notes = "", notesEn = "";
    static volatile Lang.Say error = c -> "";
    static volatile int percent;
    private static volatile String apk, sha256;

    private Updater() {}

    static boolean busy() {
        return state == CHECKING || state == DOWNLOADING;
    }

    static PackageInfo installed(Context c) {
        try {
            return c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
        } catch (PackageManager.NameNotFoundException e) {
            throw new IllegalStateException(e);
        }
    }

    /** quiet: açılıştaki denetim; internet yoksa hata göstermez. */
    static void check(Context context, boolean quiet) {
        if (busy()) return;
        final int current = installed(context).versionCode;
        state = CHECKING;
        new Thread(() -> {
            try {
                HttpURLConnection h = open("surum.json");
                JSONObject j;
                try (InputStream in = h.getInputStream()) {
                    ByteArrayOutputStream b = new ByteArrayOutputStream();
                    byte[] buf = new byte[4096];
                    for (int n; (n = in.read(buf)) > 0 && b.size() < 65536; ) b.write(buf, 0, n);
                    j = new JSONObject(b.toString("UTF-8"));
                } finally {
                    h.disconnect();
                }
                String file = j.getString("apk");
                if (!file.matches("[A-Za-z0-9._-]+\\.apk")) throw new JSONException("apk");
                version = j.getString("versionName");
                notes = j.optString("notes");
                notesEn = j.optString("notesEn", notes);
                apk = file;
                sha256 = j.getString("sha256");
                state = j.getInt("versionCode") > current ? AVAILABLE : CURRENT;
            } catch (IOException | JSONException | RuntimeException e) {
                error = c -> c.getString(R.string.up_e_info);
                state = quiet ? IDLE : ERROR;
            }
        }, "guncelleme").start();
    }

    static void download(Context context) {
        if (busy() || apk == null) return;
        final Context app = context.getApplicationContext();
        percent = 0;
        state = DOWNLOADING;
        new Thread(() -> {
            File f = new File(app.getCacheDir(), "guncelleme.apk");
            try {
                MessageDigest md = MessageDigest.getInstance("SHA-256");
                HttpURLConnection h = open(apk);
                try (InputStream in = h.getInputStream(); OutputStream out = new FileOutputStream(f)) {
                    int all = h.getContentLength(), done = 0;
                    byte[] buf = new byte[16384];
                    for (int n; (n = in.read(buf)) > 0; ) {
                        out.write(buf, 0, n);
                        md.update(buf, 0, n);
                        done += n;
                        if (done > MAX_APK) throw new IOException("büyük");
                        if (all > 0) percent = (int) (done * 100L / all);
                    }
                } finally {
                    h.disconnect();
                }
                StringBuilder hex = new StringBuilder();
                for (byte b : md.digest()) hex.append(String.format("%02x", b));
                if (!hex.toString().equalsIgnoreCase(sha256)) {
                    fail(c -> c.getString(R.string.up_e_check));
                    return;
                }
                state = INSTALLING;
                install(app, f);
            } catch (Exception e) {
                fail(c -> c.getString(R.string.up_e_download));
            } finally {
                f.delete();
            }
        }, "guncelleme").start();
    }

    static void fail(Lang.Say message) {
        error = message;
        state = ERROR;
    }

    private static HttpURLConnection open(String name) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL(BASE + name).openConnection();
        h.setConnectTimeout(10_000);
        h.setReadTimeout(20_000);
        h.setUseCaches(false);
        if (h.getResponseCode() != 200) throw new IOException("HTTP " + h.getResponseCode());
        return h;
    }

    /** İmza aynı değilse Android kurulumu zaten reddeder. */
    private static void install(Context c, File f) throws IOException {
        PackageInstaller pi = c.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams p = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        p.setAppPackageName(c.getPackageName());
        int id = pi.createSession(p);
        try (PackageInstaller.Session s = pi.openSession(id)) {
            try (InputStream in = new FileInputStream(f); OutputStream out = s.openWrite("app", 0, f.length())) {
                byte[] buf = new byte[16384];
                for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
                s.fsync(out);
            }
            s.commit(PendingIntent.getBroadcast(c, id, new Intent(c, Result.class),
                    PendingIntent.FLAG_UPDATE_CURRENT).getIntentSender());
        }
    }

    /** Android'in kurulum yanıtı. */
    public static class Result extends BroadcastReceiver {
        @Override
        public void onReceive(Context c, Intent i) {
            int status = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
            if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                Intent confirm = i.getParcelableExtra(Intent.EXTRA_INTENT);
                try {
                    c.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                } catch (RuntimeException e) {
                    fail(x -> x.getString(R.string.up_e_open));
                }
            } else if (status == PackageInstaller.STATUS_FAILURE_ABORTED) {
                state = AVAILABLE;
            } else if (status != PackageInstaller.STATUS_SUCCESS) {
                fail(x -> x.getString(R.string.up_e_install, status));
            }
        }
    }
}
