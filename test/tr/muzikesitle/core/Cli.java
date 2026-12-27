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

    static Options opts = new Options(Options.KEEP, false, true, 0);
    static final Options.Store STORE = new Options.Store() {
        public Options get() { return opts; }
        public void set(Options o) { opts = o; System.out.println("ayar " + o.priority + " " + o.preview); }
    };

    static String line(Report r) {
        return "bitti " + r.added.size() + " " + r.replaced.size() + " " + r.skipped + " " + r.failed.size() + " " + r.extras + " " + r.failed;
    }

    public static void main(String[] a) throws Exception {
        if (a[0].equals("serve")) {
            opts = new Options(Options.HIGH, true, true, 1); // tercih telefonda yapılmış gibi
            new SyncServer(new File(a[1]), new Tsv(a[2]), STORE, SyncServer.PORT, new SyncServer.Listener() {
                public void onConnected() { System.out.println("baglandi"); }
                public void onOldCar() { }
                public void onWaiting() { System.out.println("onay bekleniyor"); }
                public void onProgress(int i, int n, String p, long d, long t) { }
                public void onDisconnected() { System.out.println("koptu"); }
                public void onDone(Report r) { System.out.println(line(r)); System.exit(0); }
            }).run();
        } else {
            System.out.println(line(new SyncClient(new File(a[1]), Library.PLAIN, STORE, 0, new SyncClient.Listener() {
                public void onComparing(int n) { System.out.println("telefonda " + n); }
                public java.util.Set<Plan.Item> choose(Plan p, Options o) { return new java.util.HashSet<>(p.items); }
                public void onProgress(int i, int t, String p, long d, long tb) { }
                public void onExtras() { }
                public void onSaved(File f) { }
                public void onRemoved(File f) { }
            }).sync(new Socket("127.0.0.1", SyncServer.PORT))));
        }
    }
}
