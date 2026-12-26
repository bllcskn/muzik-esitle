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
import java.util.List;
import java.util.Locale;

/**
 * Kişisel erişim noktası ekranının adı markaya göre değişir. Telefondaki ayar ekranlarından
 * uygun olanları olasılık sırasıyla verir; kullanıcının doğruladığı ekran hatırlanır.
 */
final class Hotspot {
    private static final String KEY = "hotspot_ekrani";
    // Önce doğrudan erişim noktası, sonra onu içeren genel paylaşım ekranı.
    private static final String[] USUAL = {"wifitethersettings", "miuiwifiapsettings", "wifiapsettings",
            "mobilehotspot", "personalhotspot", "hotspotsettings", "mobileap", "tethersettings",
            "tetherandhotspot", "tetherwifi", "hotspot", "tether", "wifiap", "softap"};
    // Honor ve Huawei'de wifitethersettings, erişim noktasının "Diğer" alt menüsüne çıkıyor.
    private static final String[] HONOR = {"settings$tethersettingsactivity", "personalhotspot", "mobilehotspot",
            "hotspotsettings", "wifiapsettings", "mobileap", "tethersettings", "hotspot", "wifiap", "softap", "tether"};
    private static final String[] SKIP = {"dialog", "widget", "share", "qr", "provision", "help", "warning",
            "connected", "device", "blocked", "allowed", "password", "timeout", "edit"};

    private Hotspot() {}

    static ComponentName saved(Context c) {
        String s = SyncService.prefs(c).getString(KEY, null);
        return s == null ? null : ComponentName.unflattenFromString(s);
    }

    static void save(Context c, ComponentName n) {
        SyncService.prefs(c).edit().putString(KEY, n == null ? null : n.flattenToString()).apply();
    }

    static List<ComponentName> candidates(Context c) {
        PackageManager pm = c.getPackageManager();
        List<ComponentName> all = new ArrayList<>(), out = new ArrayList<>();
        for (ApplicationInfo app : pm.getInstalledApplications(0)) {
            String p = app.packageName;
            if ((app.flags & ApplicationInfo.FLAG_SYSTEM) == 0
                    || !(p.contains("settings") || p.contains("wireless") || p.contains("hotspot") || p.contains("tether"))) continue;
            try {
                ActivityInfo[] a = pm.getPackageInfo(p, PackageManager.GET_ACTIVITIES).activities;
                if (a != null) for (ActivityInfo i : a) if (usable(c, i)) all.add(new ComponentName(i.packageName, i.name));
            } catch (PackageManager.NameNotFoundException | RuntimeException ignored) { }
        }
        String maker = (Build.MANUFACTURER + " " + Build.BRAND).toLowerCase(Locale.ROOT);
        boolean honor = maker.contains("honor") || maker.contains("huawei");
        if (!honor) addAction(pm, "com.android.settings.WIFI_TETHER_SETTINGS", out);
        for (String w : honor ? HONOR : USUAL)
            for (ComponentName n : all) if (simple(n.getClassName()).contains(w)) add(out, n);
        addAction(pm, "android.settings.TETHER_SETTINGS", out);
        addAction(pm, "com.android.settings.WIFI_TETHER_SETTINGS", out);
        addAction(pm, Settings.ACTION_WIRELESS_SETTINGS, out);
        return out;
    }

    private static void addAction(PackageManager pm, String action, List<ComponentName> out) {
        ResolveInfo r = pm.resolveActivity(new Intent(action), 0);
        if (r != null) add(out, new ComponentName(r.activityInfo.packageName, r.activityInfo.name));
    }

    private static void add(List<ComponentName> out, ComponentName n) {
        if (!out.contains(n)) out.add(n);
    }

    private static boolean usable(Context c, ActivityInfo i) {
        if (!i.exported || !i.enabled) return false;
        if (i.permission != null && c.checkSelfPermission(i.permission) != PackageManager.PERMISSION_GRANTED) return false;
        for (String s : SKIP) if (simple(i.name).contains(s)) return false;
        return true;
    }

    private static String simple(String name) {
        return name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
    }
}
