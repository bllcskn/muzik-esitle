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
    static volatile boolean waited;
    static volatile long lastDone, lastTotal;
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

    static Options opts = new Options(Options.KEEP, false, false, 0);
    static final Options.Store STORE = new Options.Store() {
        public Options get() { return opts; }
        public void set(Options o) { }
    };
    static final Map<String, String[]> TAGS = new TreeMap<>(); // dosya adı -> parça, sanatçı, süre
    static final Library TAGGED = new Library() {
        public java.util.List<MusicFiles.Entry> scan(File root) throws IOException {
            java.util.List<MusicFiles.Entry> out = new java.util.ArrayList<>();
            for (MusicFiles.Entry e : MusicFiles.scan(root)) {
                String[] t = TAGS.get(e.name());
                out.add(t == null ? e : new MusicFiles.Entry(e.path, e.size, e.modified, t[0], t[1], Long.parseLong(t[2])));
            }
            return out;
        }
        public java.util.List<MusicFiles.Entry> elsewhere(File root) { return new java.util.ArrayList<>(); }
    };
    static String decline = "\0";

    static SyncClient client(Path car, long reserve) {
        return new SyncClient(car.toFile(), TAGGED, STORE, reserve, new SyncClient.Listener() {
            int polls;
            public void onComparing(int n) {}
            public java.util.Set<Plan.Item> choose(Plan p, Options o) {
                if (polls++ < 2) return null; // kullanıcı listeye bakıyor
                java.util.Set<Plan.Item> out = new java.util.HashSet<>();
                for (Plan.Item i : p.items) if (!i.song.path.contains(decline)) out.add(i);
                return out;
            }
            public void onProgress(int i, int t, String p, long d, long tb) { if (d > tb) throw new AssertionError("ilerleme"); }
            public void onExtras() {}
            public void onSaved(File f) {}
            public void onRemoved(File f) {}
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

        server = new SyncServer(phone.toFile(), TAGGED, STORE, 0, new SyncServer.Listener() {
            public void onConnected() {}
            public void onOldCar() {}
            public void onWaiting() { waited = true; }
            public void onProgress(int i, int n, String p, long d, long t) { lastDone = d; lastTotal = t; }
            public void onDisconnected() {}
            public void onDone(Report r) { phoneDone = new int[]{r.copied(), r.skipped, r.failed.size()}; }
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
        Report r = c.sync(cutAfter(5_300_000 - part + 50_000));
        check(r.copied() == 2 && r.skipped == 3 && r.failed.isEmpty(),
                "kaldığı yerden bitti: 2 yeni, 3 atlandı (" + r.copied() + "/" + r.skipped + "/" + r.failed + ")");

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
        check(waited, "telefon onay beklendiğini öğrendi");
        check(lastDone == lastTotal && lastTotal > 0, "telefondaki ilerleme %100 bitti");

        System.out.println("Tekrar ve silme:");
        r = client(car, 0).sync(direct());
        check(r.copied() == 0 && r.skipped == 5, "ikinci eşitleme hiçbir şey kopyalamadı");
        Files.delete(phone.resolve("yeni.flac"));
        r = client(car, 0).sync(direct());
        check(r.copied() == 0 && snap(car).equals(after), "telefondan silinen şarkı araçta kaldı");

        System.out.println("Hatalar ve güvenlik:");
        put(phone, "sigmaz.mp3", 5000);
        String msg = null;
        try { client(car, Long.MAX_VALUE / 2).sync(direct()); } catch (SyncClient.LocalException e) { msg = e.getMessage(); }
        check(msg != null && msg.contains("yer kalmadı"), "yer yoksa durdu: " + msg);
        for (String bad : new String[]{"../a.mp3", "/etc/a.mp3", "a/../../b.mp3", ".gizli/a.mp3", "foto.jpg", ""}) {
            boolean refused = false;
            try { MusicFiles.resolve(phone.toFile(), bad); } catch (IOException e) { refused = true; }
            check(refused, "reddedildi: '" + bad + "'");
        }
        check(SyncServer.samePrefix(new byte[]{10, 1, 2, 3}, new byte[]{10, 1, 2, 9}, 24)
                && !SyncServer.samePrefix(new byte[]{10, 1, 2, 3}, new byte[]{10, 1, 3, 9}, 24), "yalnızca aynı ağ");
        Files.delete(phone.resolve("sigmaz.mp3"));

        System.out.println("Öncelik:");
        TAGS.put("yol.mp3", new String[]{"Uzun Yol", "Grup", "200000"});
        TAGS.put("Uzun Yol.flac", new String[]{"Uzun Yol", "Grup", "200500"});
        byte[] low = put(car, "Rock/yol.mp3", 4000), high = put(phone, "Uzun Yol.flac", 30000);
        r = client(car, 0).sync(direct());
        check(r.copied() == 0 && Files.exists(car.resolve("Rock/yol.mp3")), "koru: araçtaki MP3 kaldı");
        opts = new Options(Options.HIGH, true, false, 1);
        decline = "Uzun Yol";
        r = client(car, 0).sync(direct());
        check(r.declined == 1 && Files.exists(car.resolve("Rock/yol.mp3")), "işareti kaldırılan değişiklik yapılmadı");
        decline = "\0";
        c = client(car, 0);
        broke = false;
        try { c.sync(cutAfter(3000)); } catch (IOException e) { broke = true; }
        check(broke && Arrays.equals(Files.readAllBytes(car.resolve("Rock/yol.mp3")), low), "yarıda koptu: eski dosya duruyor");
        r = c.sync(direct());
        check(r.replaced.size() == 1 && !Files.exists(car.resolve("Rock/yol.mp3"))
                && Arrays.equals(Files.readAllBytes(car.resolve("Rock/Uzun Yol.flac")), high), "yüksek kalite: FLAC geldi, MP3 silindi");
        Files.move(phone.resolve("Uzun Yol.flac"), phone.resolve("yedek.x"));
        byte[] small = put(phone, "yol.mp3", 4000);
        r = client(car, 0).sync(direct());
        check(r.copied() == 0 && Files.exists(car.resolve("Rock/Uzun Yol.flac")), "yüksek kalite: FLAC'ın yerine MP3 gelmez");
        opts = new Options(Options.SMALL, true, false, 2);
        r = client(car, 0).sync(direct());
        check(r.replaced.size() == 1 && !Files.exists(car.resolve("Rock/Uzun Yol.flac"))
                && Arrays.equals(Files.readAllBytes(car.resolve("Rock/yol.mp3")), small), "düşük boyut: MP3 geldi, FLAC silindi");
        opts = new Options(Options.HIGH, true, false, 3);
        byte[] better = put(phone, "yol.mp3", 9000);
        r = client(car, 0).sync(direct());
        check(r.replaced.size() == 1 && Arrays.equals(Files.readAllBytes(car.resolve("Rock/yol.mp3")), better), "aynı adlı dosyanın iyisi yerine geçti");
        r = client(car, 0).sync(direct());
        check(r.copied() == 0, "sonraki eşitleme bir şey yapmadı");
        check(Options.newer(new Options(1, true, true, 2), new Options(2, true, true, 3)).priority == 2
                && Options.newer(new Options(1, true, true, 3), new Options(2, true, true, 3)).priority == 1, "son değişen ayar geçerli, eşitlikte telefon");

        System.out.println("Liste, söz, kapak:");
        opts = new Options(Options.KEEP, false, true, 4);
        put(phone, "Album/bir.mp3", 100);
        put(phone, "Album/cover.jpg", 60);
        put(phone, "Album/baska.jpg", 60);
        put(phone, "yol.lrc", 30);
        put(phone, "yetim.lrc", 30);
        Files.write(phone.resolve("Listem.m3u8"), ("#EXTM3U\n" + phone + "/yol.mp3\r\nAlbum\\bir.mp3\nyok.mp3\n").getBytes("UTF-8"));
        put(car, "Album/cover.png", 5);
        r = client(car, 0).sync(direct());
        check(r.added.size() == 1 && r.extras == 4 && r.failed.isEmpty(), "1 şarkı, 4 ek dosya: " + r.added + " " + r.extras + " " + r.failed);
        check(Files.exists(car.resolve("Rock/yol.lrc")) && !Files.exists(car.resolve("yetim.lrc")), "söz, araçtaki şarkının yanına kondu");
        check(Files.exists(car.resolve("Album/cover.jpg")) && !Files.exists(car.resolve("Album/baska.jpg")), "yalnızca kapak görseli");
        check(new String(Files.readAllBytes(car.resolve("Listem.m3u8")), "UTF-8").equals("#EXTM3U\nRock/yol.mp3\nAlbum/bir.mp3\nyok.mp3\n"), "liste araçtaki yerlere çevrildi");
        r = client(car, 0).sync(direct());
        check(r.copied() == 0 && r.extras == 0, "değişmeyen ekler yeniden yazılmadı");
        check(Playlist.relative("Listeler/", "Rock/a.mp3").equals("../Rock/a.mp3"), "alt klasördeki liste");
        check(Playlist.decode(new byte[]{(byte) 0xDE, 'a'}).equals("Şa"), "eski Türkçe kodlama");
        java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
        Report w = new Report();
        w.added.add("ş.mp3");
        w.failed.add("x\nneden");
        w.write(new java.io.DataOutputStream(bo));
        Report rd = Report.read(new java.io.DataInputStream(new java.io.ByteArrayInputStream(bo.toByteArray())));
        check(rd.added.equals(w.added) && rd.failed.equals(w.failed) && rd.time == w.time, "kayıt yazılıp okundu");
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
