package ag.b;
import android.app.Activity; import android.net.*; import android.os.Bundle; import android.util.Log;
import java.io.*; import java.net.*; import java.util.*;
/** Bizim uygulamamızın rolü: ağı kendisi istemedi, yalnızca kullanmayı dener. */
public class Main extends Activity {
    static void log(String s) { Log.i("AGTEST", "B " + s); }
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        final String ip = getIntent().getStringExtra("ip");
        new Thread(() -> { try { run(ip); } catch (Exception e) { log("HATA " + e); } }).start();
        new Thread(() -> {
            try (ServerSocket ss = new ServerSocket(47321)) {
                log("dinliyor");
                while (true) try (Socket s = ss.accept()) {
                    s.setSoTimeout(5000);
                    s.getOutputStream().write("TELEFONDAN\n".getBytes()); s.getOutputStream().flush();
                    log("GELEN baglanti " + s.getInetAddress() + " veri=" + new BufferedReader(new InputStreamReader(s.getInputStream())).readLine());
                } catch (IOException e) { log("GELEN hata " + e); }
            } catch (IOException e) { log("dinleme hata " + e); }
        }).start();
    }
    void run(String ip) throws Exception {
        ConnectivityManager cm = getSystemService(ConnectivityManager.class);
        log("varsayilan ag " + cm.getActiveNetwork());
        List<Network> wifi = new ArrayList<>();
        for (Network n : cm.getAllNetworks()) {
            NetworkCapabilities c = cm.getNetworkCapabilities(n); LinkProperties l = cm.getLinkProperties(n);
            log("ag " + n + " " + (l == null ? "?" : l.getInterfaceName() + " " + l.getLinkAddresses()) + " " + c);
            if (c != null && c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) wifi.add(n);
        }
        attempt("1 duz", ip, new Socket());
        for (NetworkInterface i : Collections.list(NetworkInterface.getNetworkInterfaces()))
            for (InetAddress a : Collections.list(i.getInetAddresses())) if (a instanceof Inet4Address && i.getName().startsWith("wlan")) {
                Socket s = new Socket(); s.bind(new InetSocketAddress(a, 0)); attempt("2 kaynak-adres " + i.getName() + " " + a, ip, s);
            }
        for (Network n : wifi) { Socket s = new Socket(); try { n.bindSocket(s); attempt("3 aga-bagli " + n, ip, s); } catch (IOException e) { log("GIDEN 3 aga-bagli " + n + " REDDEDILDI " + e); } }
        log("bitti");
    }
    void attempt(String name, String ip, Socket s) {
        try { long t = System.nanoTime(); s.connect(new InetSocketAddress(ip, 47400), 4000); s.setSoTimeout(5000);
            byte[] buf = new byte[1 << 16]; long total = 0; int n; InputStream in = s.getInputStream();
            while ((n = in.read(buf)) > 0) total += n;
            log("GIDEN " + name + " OLDU " + total + " bayt " + (System.nanoTime() - t) / 1000000 + " ms");
        } catch (IOException e) { log("GIDEN " + name + " OLMADI " + e); } finally { try { s.close(); } catch (IOException x) { } }
    }
}
