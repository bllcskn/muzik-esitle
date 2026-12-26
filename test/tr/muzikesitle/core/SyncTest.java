package tr.muzikesitle.core;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.stream.Stream;

public class SyncTest {
    static int checks;
    static SyncServer server;
    static volatile int[] phoneDone;
    static final Random RND = new Random(7);

    static void check(boolean ok, String what) {
        checks++;
        if (!ok) throw new AssertionError(what);
        System.out.println("  ok  " + what);
    }

    static byte[] put(Path root, String rel, int size) throws IOException {
        byte[] b = new byte[size];
        RND.nextBytes(b);
        Path p = root.resolve(rel);
        Files.createDirectories(p.getParent());
        Files.write(p, b);
        return b;
    }

    static Map<String, Integer> snap(Path root) throws IOException {
        Map<String, Integer> m = new TreeMap<>();
        try (Stream<Path> s = Files.walk(root)) {
            for (Path p : (Iterable<Path>) s.filter(Files::isRegularFile)::iterator)
                m.put(root.relativize(p).toString(), Arrays.hashCode(Files.readAllBytes(p)));
        }
        return m;
    }

    static SyncClient client(Path car, long reserve) {
        return new SyncClient(car.toFile(), Library.PLAIN, reserve, new SyncClient.Listener() {
            public void onComparing(int n) {}
            public void onPlan(int n, int s, long b) {}
            public void onProgress(int i, int t, String p, long d, long tb) {}
            public void onSaved(File f) {}
        });
    }

    static Socket direct() throws IOException {
        return new Socket(InetAddress.getLoopbackAddress(), server.port());
    }

    /** Telefondan gelen veriyi verilen bayttan sonra kesen ara bağlantı. */
    static Socket cutAfter(long limit) throws IOException {
        ServerSocket ss = new ServerSocket(0, 1, InetAddress.getLoopbackAddress());
        Socket c = new Socket(InetAddress.getLoopbackAddress(), ss.getLocalPort());
        Socket a = ss.accept(), b = direct();
        new Thread(() -> pump(a, b, Long.MAX_VALUE)).start();
        new Thread(() -> pump(b, a, limit)).start();
        return c;
    }

    static void pump(Socket from, Socket to, long limit) {
        try {
            InputStream in = from.getInputStream();
            OutputStream out = to.getOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while (limit > 0 && (n = in.read(buf, 0, (int) Math.min(buf.length, limit))) > 0) {
                out.write(buf, 0, n);
                limit -= n;
            }
        } catch (IOException ignored) {
        } finally {
            SyncServer.quietClose(from);
            SyncServer.quietClose(to);
        }
    }

    static MusicFiles.Entry song(String path, long size, String title, String artist, long ms) {
        return new MusicFiles.Entry(path, size, 0, title, artist, ms);
    }

    static void same(MusicFiles.Entry phone, MusicFiles.Entry car, boolean expected, String what) {
        Matcher m = new Matcher(), r = new Matcher();
        m.addInFolder(car);
        r.addInFolder(phone);
        check(m.has(phone) == expected && r.has(car) == expected, what + (expected ? ": aynı" : ": ayrı"));
    }

    public static void main(String[] x) throws Exception {
        Path tmp = Files.createTempDirectory("esitle"), phone = tmp.resolve("phone"), car = tmp.resolve("car");
        put(phone, "Şebnem Ferah/Çığlık - ığüşöç.mp3", 300_000);
        put(phone, "yeni.flac", 5_000_000);
        put(phone, "ortak.mp3", 1000);
        byte[] moved = put(phone, "tasinmis.mp3", 2222);
        put(phone, "BUYUK.MP3", 900);
        put(phone, "kapak.jpg", 50);
        put(phone, ".gizli/a.mp3", 50);
        put(car, "ortak.mp3", 777);
        put(car, "sadece-arac.mp3", 1234);
        put(car, "Baska Klasor/x.mp3", 1);
        Files.write(car.resolve("Baska Klasor/tasinmis.mp3"), moved);
        put(car, "buyuk.mp3", 901);
        put(car, "notlar.txt", 10);
        Map<String, Integer> carBefore = snap(car), phoneBefore = snap(phone);

        server = new SyncServer(phone.toFile(), Library.PLAIN, 0, new SyncServer.Listener() {
            public void onConnected() {}
            public void onOldCar() {}
            public void onBegin(int n) {}
            public void onSending(int i, String p) {}
            public void onDisconnected() {}
            public void onDone(int c, int s, int f) { phoneDone = new int[]{c, s, f}; }
        });
        Thread t = new Thread(() -> { try { server.run(); } catch (IOException e) { e.printStackTrace(); } });
        t.setDaemon(true);
        t.start();

        System.out.println("Kopma ve devam:");
        SyncClient c = client(car, 0);
        boolean broke = false;
        try { c.sync(cutAfter(2_000_000)); } catch (IOException e) { broke = true; }
        check(broke, "yarıda kopan bağlantı hata olarak bildirildi");
        check(!Files.exists(car.resolve("yeni.flac")), "yarım dosya müzik listesine düşmedi");
        long part = 0;
        for (File f : car.resolve(".muzikesitle").toFile().listFiles()) part = Math.max(part, f.length());
        check(part > 1_000_000, "yarım veri saklandı (" + part + " bayt)");
        // Kalan: FLAC'ın geri kalanı + 300.000 baytlık diğer şarkı; FLAC baştan gelseydi bu sınıra takılırdı.
        SyncClient.Result r = c.sync(cutAfter(5_300_000 - part + 50_000));
        check(r.copied == 2 && r.skipped == 3 && r.failed == 0,
                "kaldığı yerden bitti: 2 yeni, 3 atlandı (" + r.copied + "/" + r.skipped + "/" + r.failed + ")");

        System.out.println("İçerik ve koruma:");
        Map<String, Integer> after = snap(car);
        check(after.get("yeni.flac").equals(phoneBefore.get("yeni.flac")), "FLAC birebir aynı");
        String tr = "Şebnem Ferah/Çığlık - ığüşöç.mp3";
        check(after.get(tr).equals(phoneBefore.get(tr)), "Türkçe adlı dosya birebir aynı");
        for (String k : carBefore.keySet()) check(carBefore.get(k).equals(after.get(k)), "araçta değişmedi: " + k);
        check(after.size() == carBefore.size() + 2, "fazladan dosya ya da geçici klasör kalmadı");
        check(snap(phone).equals(phoneBefore), "telefonda hiçbir şey değişmedi");
        Thread.sleep(100);
        check(phoneDone != null && phoneDone[0] == 2, "telefon sonucu öğrendi");

        System.out.println("Tekrar ve silme:");
        r = client(car, 0).sync(direct());
        check(r.copied == 0 && r.skipped == 5, "ikinci eşitleme hiçbir şey kopyalamadı");
        Files.delete(phone.resolve("yeni.flac"));
        r = client(car, 0).sync(direct());
        check(r.copied == 0 && snap(car).equals(after), "telefondan silinen şarkı araçta kaldı");

        System.out.println("Hatalar ve güvenlik:");
        put(phone, "sigmaz.mp3", 5000);
        String msg = null;
        try { client(car, Long.MAX_VALUE / 2).sync(direct()); } catch (SyncClient.LocalException e) { msg = e.getMessage(); }
        check(msg != null && msg.contains("yer kalmadı"), "yer yoksa durdu: " + msg);
        for (String bad : new String[]{"../a.mp3", "/etc/a.mp3", "a/../../b.mp3", ".gizli/a.mp3", "kapak.jpg", ""}) {
            boolean refused = false;
            try { MusicFiles.resolve(phone.toFile(), bad); } catch (IOException e) { refused = true; }
            check(refused, "reddedildi: '" + bad + "'");
        }
        check(SyncServer.samePrefix(new byte[]{10, 1, 2, 3}, new byte[]{10, 1, 2, 9}, 24)
                && !SyncServer.samePrefix(new byte[]{10, 1, 2, 3}, new byte[]{10, 1, 3, 9}, 24), "yalnızca aynı ağ");
        server.close();

        System.out.println("Künye karşılaştırma:");
        MusicFiles.Entry song = song("01 - Bu Akşam Ölürüm.mp3", 5000, "Bu Akşam Ölürüm", "Murat Kekilli", 250_000);
        same(song, song("Murat Kekilli - Bu Aksam Olurum.mp3", 9000, "", "", 251_000), true, "künye ile dosya adı");
        same(song, song("x/parca7.flac", 9000, "BU AKŞAM ÖLÜRÜM", "murat kekilli", 249_500), true, "farklı ad ve biçim, aynı künye");
        same(song, song("Bu Akşam Ölürüm (1).mp3", 7000, "", "", 250_000), true, "parça numarası ve (1) eki");
        same(song, song("Bu Akşam Ölürüm.mp3", 7000, "Bu Akşam Ölürüm", "Murat Kekilli", 310_000), false, "aynı ad, farklı süre (konser kaydı)");
        same(song, song("Bu Akşam Ölürüm.mp3", 7000, "Bu Akşam Ölürüm", "Başka Biri", 250_000), false, "aynı ad ve süre, farklı sanatçı");
        same(song, song("Bu Akşam Ölürüm.mp3", 7000, "", "", 0), false, "süre bilinmiyorsa atlamaz");
        same(song("a/Track 01.mp3", 1, "", "", 200_000), song("b/Track 01.mp3", 2, "", "", 260_000), false, "Track 01'ler karışmaz");
        same(song("夜.mp3", 1, "", "", 200_000), song("朝.mp3", 2, "", "", 200_000), false, "Latin dışı adlar karışmaz");
        System.out.println("TAMAM: " + checks + " kontrol geçti");
    }
}
