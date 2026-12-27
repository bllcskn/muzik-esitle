package tr.muzikesitle;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.wifi.WifiManager;

import java.util.List;
import java.util.Locale;

/** Bağlantı durumunu yalnızca okur; hiçbir ayarı değiştirmez, ekran açmaz. */
final class NetState {
    static final int UNKNOWN = -1, OFF = 0, ON = 1;

    private NetState() {}

    /**
     * Android erişim noktası durumu için uygulamalara resmî bir yol sunmaz. Sistemin sakladığı son
     * durum duyuruları okunur; hiçbiri yoksa tahmin yürütülmez.
     */
    static int hotspot(Context c) {
        try {
            Intent ap = c.registerReceiver(null, new IntentFilter("android.net.wifi.WIFI_AP_STATE_CHANGED"));
            if (ap != null) {
                int s = ap.getIntExtra("wifi_state", -1);
                if (s == 13) return ON; // açık
                if (s >= 10 && s <= 14) return OFF; // kapanıyor, kapalı, açılıyor, açılamadı
            }
        } catch (RuntimeException ignored) { }
        try {
            WifiManager w = (WifiManager) c.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            return (Boolean) WifiManager.class.getMethod("isWifiApEnabled").invoke(w) ? ON : OFF;
        } catch (ReflectiveOperationException | RuntimeException ignored) { }
        try {
            Intent t = c.registerReceiver(null, new IntentFilter("android.net.conn.TETHER_STATE_CHANGED"));
            List<String> active = t == null ? null : t.getStringArrayListExtra("tetherArray");
            if (active != null) {
                for (String s : active) {
                    String n = s.toLowerCase(Locale.ROOT);
                    if (n.contains("wlan") || n.contains("ap") || n.contains("wifi")) return ON;
                }
                return OFF;
            }
        } catch (RuntimeException ignored) { }
        return UNKNOWN;
    }

    static int wifi(Context c) {
        ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
        for (Network n : cm.getAllNetworks()) {
            NetworkCapabilities caps = cm.getNetworkCapabilities(n);
            if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return ON;
        }
        return OFF;
    }
}
