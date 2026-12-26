package tr.muzikesitle.core;

import java.io.File;
import java.net.Socket;

/** Emülatör denemesinde karşı tarafı bilgisayardan oynatır: "serve KLASÖR" ya da "pull KLASÖR". */
public class Cli {
    /** Künyeleri "yol, parça, sanatçı, süre" satırlarından okur. */
    static class Tsv implements Library {
        final java.util.Map<String, String[]> tags = new java.util.HashMap<>();
        Tsv(String file) throws java.io.IOException {
            for (String l : java.nio.file.Files.readAllLines(new File(file).toPath())) tags.put(l.split("\t")[0], l.split("\t"));
        }
        public java.util.List<MusicFiles.Entry> scan(File root) throws java.io.IOException {
            java.util.List<MusicFiles.Entry> out = new java.util.ArrayList<>();
            for (MusicFiles.Entry e : MusicFiles.scan(root)) {
                String[] t = tags.get(e.path);
                out.add(t == null ? e : new MusicFiles.Entry(e.path, e.size, e.modified, t[1], t[2], Long.parseLong(t[3])));
            }
            return out;
        }
        public java.util.List<MusicFiles.Entry> elsewhere(File root) { return new java.util.ArrayList<>(); }
    }

    public static void main(String[] a) throws Exception {
        if (a[0].equals("serve")) {
            new SyncServer(new File(a[1]), new Tsv(a[2]), SyncServer.PORT, new SyncServer.Listener() {
                public void onConnected() { System.out.println("baglandi"); }
                public void onOldCar() { }
                public void onBegin(int n) { System.out.println("yeni " + n); }
                public void onSending(int i, String p) { }
                public void onDisconnected() { System.out.println("koptu"); }
                public void onDone(int c, int s, int f) { System.out.println("bitti " + c + " " + s + " " + f); System.exit(0); }
            }).run();
        } else {
            SyncClient.Result r = new SyncClient(new File(a[1]), Library.PLAIN, 0, new SyncClient.Listener() {
                public void onComparing(int n) { System.out.println("telefonda " + n); }
                public void onPlan(int n, int s, long b) { }
                public void onProgress(int i, int t, String p, long d, long tb) { }
                public void onSaved(File f) { }
            }).sync(new Socket("127.0.0.1", SyncServer.PORT));
            System.out.println("bitti " + r.copied + " " + r.skipped + " " + r.failed);
        }
    }
}
