package ag.a;
import android.app.Activity; import android.net.*; import android.net.wifi.*; import android.os.Bundle; import android.util.Log;
/** Android Auto rolü: aracın ağına uygulama isteğiyle katılır. */
public class Main extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        String ssid = getIntent().getStringExtra("ssid"), pass = getIntent().getStringExtra("pass");
        WifiNetworkSpecifier.Builder w = new WifiNetworkSpecifier.Builder().setSsid(ssid);
        if (pass != null) w.setWpa2Passphrase(pass);
        ConnectivityManager cm = getSystemService(ConnectivityManager.class);
        cm.requestNetwork(new NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).setNetworkSpecifier(w.build()).build(),
            new ConnectivityManager.NetworkCallback() {
                @Override public void onAvailable(Network n) { Log.i("AGTEST", "A bagli " + n); }
                @Override public void onUnavailable() { Log.i("AGTEST", "A baglanamadi"); }
                @Override public void onLost(Network n) { Log.i("AGTEST", "A koptu"); }
                @Override public void onLinkPropertiesChanged(Network n, LinkProperties l) { Log.i("AGTEST", "A link " + l.getInterfaceName() + " " + l.getLinkAddresses() + " dhcp " + l.getDhcpServerAddress()); }
            });
    }
}
