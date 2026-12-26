package tr.muzikesitle;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Build;
import android.provider.Settings;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Kişisel erişim noktası ekranının adı markaya göre değişir. Ayar ekranları önce telefonda
 * görünen başlıklarına, sonra sınıf adlarına göre sıralanır; kullanıcının doğruladığı hatırlanır.
 */
final class Hotspot {
    static final class Screen implements Comparable<Screen> {
        final ComponentName name;
        final String label;
        final int score; // küçük olan daha olası

        Screen(ComponentName name, String label, int score) {
            this.name = name;
            this.label = label;
            this.score = score;
        }

        @Override public int compareTo(Screen o) {
            return Integer.compare(score, o.score);
        }

        @Override public String toString() {
            return label + "\n" + name.getClassName().substring(name.getClassName().lastIndexOf('.') + 1);
        }
    }

    private static final String KEY = "hotspot_ekrani_2";
    private static final String[] TITLES = {"erişim noktası", "hotspot", "точка доступа"};
    private static final String[] NAMES = {"wifitethersettings", "miuiwifiapsettings", "wifiapsettings",
            "mobilehotspot", "personalhotspot", "hotspotsettings", "mobileap", "tethersettings",
            "tetherandhotspot", "tetherwifi", "hotspot", "tether", "wifiap", "softap"};
    private static final String[] SKIP = {"dialog", "widget", "share", "qr", "provision", "help", "warning",
            "connected", "device", "blocked", "allowed", "password", "timeout", "edit", "test"};
    private static final String[] PACKAGES = {"settings", "wireless", "hotspot", "tether", "android.phone", "wifi", "network"};

    private Hotspot() {}

    static ComponentName saved(Context c) {
        String s = SyncService.prefs(c).getString(KEY, null);
        return s == null ? null : ComponentName.unflattenFromString(s);
    }

    static void save(Context c, ComponentName n) {
        SyncService.prefs(c).edit().putString(KEY, n == null ? null : n.flattenToString()).apply();
    }

    static List<Screen> candidates(Context c) {
        PackageManager pm = c.getPackageManager();
        String maker = (Build.MANUFACTURER + " " + Build.BRAND).toLowerCase(Locale.ROOT);
        boolean honor = maker.contains("honor") || maker.contains("huawei");
        List<Screen> out = new ArrayList<>();
        addAction(pm, "com.android.settings.WIFI_TETHER_SETTINGS", honor ? 300 : 0, out);
        for (ApplicationInfo app : pm.getInstalledApplications(0)) {
            if ((app.flags & ApplicationInfo.FLAG_SYSTEM) == 0 || !containsAny(app.packageName, PACKAGES)) continue;
            try {
                ActivityInfo[] all = pm.getPackageInfo(app.packageName, PackageManager.GET_ACTIVITIES).activities;
                if (all != null) for (ActivityInfo i : all) if (usable(c, i)) {
                    String label = String.valueOf(i.loadLabel(pm)), simple = simple(i.name);
                    int score = score(label, simple);
                    // Honor ve Huawei'de Android'in bu iki standart ekranı "Diğer" alt menüsüne çıkıyor.
                    if (honor && (simple.contains("wifitethersettings") || simple.contains("$tethersettings"))) score = 300;
                    if (score >= 0) add(out, new Screen(new ComponentName(i.packageName, i.name), label, score));
                }
            } catch (PackageManager.NameNotFoundException | RuntimeException ignored) { }
        }
        addAction(pm, "android.settings.TETHER_SETTINGS", honor ? 300 : 200, out);
        // Son çare: içinden erişim noktasına geçilen mobil ağ ekranı.
        addAction(pm, Settings.ACTION_DATA_ROAMING_SETTINGS, 250, out);
        addAction(pm, Settings.ACTION_NETWORK_OPERATOR_SETTINGS, 251, out);
        addAction(pm, Settings.ACTION_WIRELESS_SETTINGS, 252, out);
        Collections.sort(out);
        return out;
    }

    private static int score(String label, String simple) {
        String l = label.toLowerCase(new Locale("tr"));
        for (int i = 0; i < TITLES.length; i++) if (l.contains(TITLES[i])) return 10 + i;
        for (int i = 0; i < NAMES.length; i++) if (simple.contains(NAMES[i])) return 100 + i;
        return -1;
    }

    private static void addAction(PackageManager pm, String action, int score, List<Screen> out) {
        ResolveInfo r = pm.resolveActivity(new Intent(action), 0);
        if (r != null) add(out, new Screen(new ComponentName(r.activityInfo.packageName, r.activityInfo.name),
                String.valueOf(r.loadLabel(pm)), score));
    }

    private static void add(List<Screen> out, Screen s) {
        for (Screen o : out) if (o.name.equals(s.name)) return;
        out.add(s);
    }

    private static boolean usable(Context c, ActivityInfo i) {
        if (!i.exported || !i.enabled) return false;
        if (i.permission != null && c.checkSelfPermission(i.permission) != PackageManager.PERMISSION_GRANTED) return false;
        return !containsAny(simple(i.name), SKIP);
    }

    private static boolean containsAny(String s, String[] parts) {
        for (String p : parts) if (s.contains(p)) return true;
        return false;
    }

    private static String simple(String name) {
        return name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
    }
}
