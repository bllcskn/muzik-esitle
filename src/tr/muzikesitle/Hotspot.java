package tr.muzikesitle;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.provider.Settings;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Kişisel erişim noktası ekranının adı markaya göre değişir; telefondaki ayar ekranları arasından bulunur. */
final class Hotspot {
    private static final String[] PACKAGES = {"com.android.settings",
            "com.oplus.wirelesssettings", "com.coloros.wirelesssettings", "com.oneplus.wirelesssettings"};
    // Önce doğrudan erişim noktası, sonra onu içeren genel paylaşım ekranı.
    private static final String[] WANTED = {"wifitethersettings", "miuiwifiapsettings", "wifiapsettings",
            "mobilehotspot", "personalhotspot", "hotspotsettings", "mobileap", "tethersettings", "tetherandhotspot", "tetherwifi"};
    private static final String[] SKIP = {"dialog", "widget", "share", "qr", "provision", "help", "warning",
            "connected", "device", "blocked", "allowed", "password", "timeout", "edit"};

    private Hotspot() {}

    static Intent[] intents(Context c) {
        List<Intent> out = new ArrayList<>();
        out.add(new Intent("com.android.settings.WIFI_TETHER_SETTINGS"));
        List<ActivityInfo> all = new ArrayList<>();
        for (String p : PACKAGES) {
            try {
                ActivityInfo[] a = c.getPackageManager().getPackageInfo(p, PackageManager.GET_ACTIVITIES).activities;
                if (a != null) for (ActivityInfo i : a) if (usable(c, i)) all.add(i);
            } catch (PackageManager.NameNotFoundException | RuntimeException ignored) { }
        }
        for (String w : WANTED)
            for (ActivityInfo i : all)
                if (simple(i).contains(w)) out.add(new Intent().setClassName(i.packageName, i.name));
        out.add(new Intent("android.settings.TETHER_SETTINGS"));
        out.add(new Intent(Settings.ACTION_WIRELESS_SETTINGS));
        return out.toArray(new Intent[0]);
    }

    private static boolean usable(Context c, ActivityInfo i) {
        if (!i.exported || !i.enabled) return false;
        if (i.permission != null && c.checkSelfPermission(i.permission) != PackageManager.PERMISSION_GRANTED) return false;
        for (String s : SKIP) if (simple(i).contains(s)) return false;
        return true;
    }

    private static String simple(ActivityInfo i) {
        return i.name.substring(i.name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
    }
}
