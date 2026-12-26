package tr.muzikesitle.core;

import java.io.File;
import java.net.Socket;

/** Emülatör denemesinde karşı tarafı bilgisayardan oynatır: "serve KLASÖR" ya da "pull KLASÖR". */
public class Cli {
    public static void main(String[] a) throws Exception {
        if (a[0].equals("serve")) {
            new SyncServer(new File(a[1]), SyncServer.PORT, new SyncServer.Listener() {
                public void onConnected() { System.out.println("baglandi"); }
                public void onBegin(int n) { System.out.println("yeni " + n); }
                public void onSending(int i, String p) { }
                public void onDisconnected() { System.out.println("koptu"); }
                public void onDone(int c, int s, int f) { System.out.println("bitti " + c + " " + s + " " + f); System.exit(0); }
            }).run();
        } else {
            SyncClient.Result r = new SyncClient(new File(a[1]), 0, new SyncClient.Listener() {
                public void onPlan(int n, int s, long b) { }
                public void onProgress(int i, int t, String p, long d, long tb) { }
                public void onSaved(File f) { }
            }).sync(new Socket("127.0.0.1", SyncServer.PORT));
            System.out.println("bitti " + r.copied + " " + r.skipped + " " + r.failed);
        }
    }
}
