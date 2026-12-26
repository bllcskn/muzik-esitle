package tr.muzikesitle.core;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.Socket;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Araç tarafı: telefonda olup araçta olmayan müzikleri kopyalar.
 * Araçtaki bir müzik yalnızca öncelik ayarı gereği yerine aynı şarkının diğer hali
 * gelecekse, o da yenisi eksiksiz yerine konduktan sonra silinir.
 */
public final class SyncClient implements Closeable {
    /** Yarım kalan aktarımlar burada durur. */
    static final String TEMP_DIR = ".muzikesitle";
    private static final int MAX_PLAYLIST = 4_000_000;

    public interface Listener {
        void onComparing(int phoneSongs);
        /** Kopyalanacakları seçer; karar verilene kadar null döner ve yeniden sorulur. */
        Set<Plan.Item> choose(Plan plan, Options options);
        void onProgress(int index, int total, String path, long doneBytes, long totalBytes);
        void onExtras();
        void onSaved(File file);
        void onRemoved(File file);
    }

    /** Yeniden denemenin çözmeyeceği hata: yer yok, yazma izni yok vb. */
    public static final class LocalException extends IOException {
        public LocalException(String message) { super(message); }
    }

    /** Tek bir dosya atlandı; eşitleme sürer. */
    private static final class Refused extends Exception {
        Refused(String reason) { super(reason); }
    }

    private final File root;
    private final Library library;
    private final Options.Store options;
    private final long reserveBytes;
    private final Listener listener;
    private volatile boolean closed;
    private volatile Socket socket;
    private Set<String> declined; // onaydan önce null
    private final Report report = new Report(); // yeniden bağlanmalar boyunca toplam

    public SyncClient(File root, Library library, Options.Store options, long reserveBytes, Listener listener) {
        this.root = root;
        this.library = library;
        this.options = options;
        this.reserveBytes = reserveBytes;
        this.listener = listener;
    }

    /** O ana kadarki sonuç; eşitleme yarıda kalsa da geçerlidir. */
    public Report report() {
        return report;
    }

    /** Bağlı bir soket üzerinden eşitler. Bağlantı koparsa IOException atar; yeni soketle tekrar çağrılabilir. */
    public Report sync(Socket s) throws IOException {
        socket = s;
        try {
            if (closed) throw new IOException("Durduruldu");
            s.setSoTimeout(20_000);
            s.setTcpNoDelay(true);
            DataInputStream in = new DataInputStream(new BufferedInputStream(s.getInputStream(), 1 << 16));
            DataOutputStream out = new DataOutputStream(new BufferedOutputStream(s.getOutputStream()));
            Options mine = options.get();
            out.writeInt(SyncServer.MAGIC);
            mine.write(out);
            out.flush();
            int magic;
            try {
                magic = in.readInt();
            } catch (EOFException e) { // eski sürüm yeni aracı tanımaz, bağlantıyı kapatır
                throw new LocalException("Telefondaki uygulama kapandı ya da eski sürüm. Telefona da yeni sürümü kurup yeniden dene.");
            }
            if (magic != SyncServer.MAGIC) throw new LocalException("İki cihaza da aynı sürümü kur.");
            Options chosen = Options.read(in);
            if (!chosen.same(mine)) options.set(chosen);

            // Büyük arşivde telefonun listeyi hazırlaması uzun sürebilir.
            s.setSoTimeout(120_000);
            out.writeByte(SyncServer.CMD_LIST);
            out.flush();
            int count = in.readInt();
            List<MusicFiles.Entry> phone = new ArrayList<>(), extras = new ArrayList<>();
            for (int i = 0; i < count; i++)
                phone.add(new MusicFiles.Entry(in.readUTF(), in.readLong(), in.readLong(),
                        in.readUTF(), in.readUTF(), in.readLong()));
            String phoneRoot = in.readUTF();
            int extraCount = in.readInt();
            for (int i = 0; i < extraCount; i++)
                extras.add(new MusicFiles.Entry(in.readUTF(), in.readLong(), in.readLong()));
            s.setSoTimeout(20_000);
            report.phoneTotal = count;
            listener.onComparing(count);

            List<MusicFiles.Entry> car = scanLocal(), elsewhere = library.elsewhere(root);
            Plan plan = Plan.make(phone, car, elsewhere, chosen.priority, root);
            List<Plan.Item> todo = select(plan, chosen, in, out);
            report.skipped = Math.max(0, plan.existing - report.copied());
            report.declined = plan.items.size() - todo.size();
            report.failed.clear();

            long total = 0, done = 0;
            for (Plan.Item i : todo) total += i.song.size;
            out.writeByte(SyncServer.CMD_BEGIN);
            out.writeInt(todo.size());
            out.writeLong(total);
            out.flush();
            for (int i = 0; i < todo.size(); i++) {
                Plan.Item item = todo.get(i);
                listener.onProgress(i + 1, todo.size(), item.song.path, done, total);
                try {
                    copy(in, out, item, i + 1, todo.size(), done, total, car);
                    (item.replaces.isEmpty() ? report.added : report.replaced).add(item.target);
                } catch (Refused e) {
                    report.failed.add(item.song.path + "\n" + e.getMessage());
                }
                done += item.song.size;
            }
            if (!extras.isEmpty()) {
                listener.onExtras();
                copyExtras(in, out, extras, phone, phoneRoot, car, elsewhere);
            }
            cleanTemp();
            report.time = System.currentTimeMillis();
            // Dosyalar yerinde; telefona haber verirken kopan bağlantı sonucu bozmasın.
            try {
                out.writeByte(SyncServer.CMD_DONE);
                report.write(out);
                out.flush();
                in.readByte();
            } catch (IOException ignored) { }
            return report;
        } finally {
            SyncServer.quietClose(s);
        }
    }

    private List<Plan.Item> select(Plan plan, Options chosen, DataInputStream in, DataOutputStream out) throws IOException {
        if (declined == null) {
            Set<Plan.Item> selected;
            long lastPing = 0;
            while ((selected = listener.choose(plan, chosen)) == null) {
                if (closed) throw new IOException("Durduruldu");
                long now = System.nanoTime();
                if (lastPing == 0 || now - lastPing > 5_000_000_000L) {
                    lastPing = now;
                    out.writeByte(SyncServer.CMD_WAIT);
                    out.flush();
                    in.readByte();
                }
                try {
                    Thread.sleep(200);
                } catch (InterruptedException e) {
                    throw new IOException("Durduruldu");
                }
            }
            declined = new HashSet<>();
            for (Plan.Item i : plan.items) if (!selected.contains(i)) declined.add(i.id());
        }
        List<Plan.Item> todo = new ArrayList<>();
        for (Plan.Item i : plan.items) if (!declined.contains(i.id())) todo.add(i);
        return todo;
    }

    private List<MusicFiles.Entry> scanLocal() throws LocalException {
        if (!root.isDirectory() && !root.mkdirs()) throw new LocalException("Araçtaki müzik klasörü açılamadı");
        try {
            return new ArrayList<>(library.scan(root));
        } catch (IOException e) {
            throw new LocalException("Araçtaki müzik klasörü okunamadı");
        }
    }

    private File target(String path) throws Refused {
        try {
            return MusicFiles.resolve(root, path);
        } catch (IOException e) {
            throw new Refused("Dosya adı araçta kullanılamıyor");
        }
    }

    private void copy(DataInputStream in, DataOutputStream out, Plan.Item item, int index, int count,
                      long doneBefore, long total, List<MusicFiles.Entry> car) throws IOException, Refused {
        MusicFiles.Entry e = item.song;
        File target = target(item.target);
        File part = receive(in, out, e, pos -> listener.onProgress(index, count, e.path, doneBefore + pos, total));
        boolean own = false; // hedefteki dosya, zaten yerine geçilecek olan mı?
        for (MusicFiles.Entry old : item.replaces) own |= MusicFiles.key(old.path).equals(MusicFiles.key(item.target));
        place(part, target, e, own);
        car.add(new MusicFiles.Entry(item.target, e.size, e.modified, e.title, e.artist, e.duration));
        // Yenisi eksiksiz yerinde; eskisi ancak şimdi silinir.
        for (MusicFiles.Entry old : item.replaces) {
            File f = new File(root, old.path);
            if (!MusicFiles.key(old.path).equals(MusicFiles.key(item.target))) {
                if (!f.delete()) continue;
                listener.onRemoved(f);
            }
            car.remove(old);
        }
    }

    private void place(File part, File target, MusicFiles.Entry e, boolean overwrite) throws Refused {
        File dir = target.getParentFile();
        if (!dir.isDirectory() && !dir.mkdirs()) throw new Refused("Araçta klasör oluşturulamadı");
        if (!overwrite && target.exists()) {
            part.delete();
            throw new Refused("Araçta aynı adlı başka bir dosya var");
        }
        if (!part.renameTo(target)) throw new Refused("Araçta yerine taşınamadı");
        target.setLastModified(e.modified);
        listener.onSaved(target);
    }

    private interface Progress {
        void at(long bytes);
    }

    /** Dosyayı geçici klasöre indirir; yarım kalmışsa devam eder. */
    private File receive(DataInputStream in, DataOutputStream out, MusicFiles.Entry e, Progress progress) throws IOException, Refused {
        File temp = new File(root, TEMP_DIR);
        if (!temp.isDirectory() && !temp.mkdirs()) throw new LocalException("Araçtaki müzik klasörüne yazılamıyor");
        File part = new File(temp, hash(e.path + "|" + e.size + "|" + e.modified) + ".part");
        long offset = part.length();
        if (offset > e.size) {
            part.delete();
            offset = 0;
        }
        if (root.getUsableSpace() < e.size - offset + reserveBytes)
            throw new LocalException("Araçta yer kalmadı. " + report.copied() + " şarkı kopyalandı.");

        out.writeByte(SyncServer.CMD_GET);
        out.writeUTF(e.path);
        out.writeLong(e.size);
        out.writeLong(e.modified);
        out.writeLong(offset);
        out.flush();
        if (!in.readBoolean()) throw new Refused("Telefonda bulunamadı ya da o sırada değişti");

        FileOutputStream f;
        try {
            f = new FileOutputStream(part, true);
        } catch (IOException x) {
            throw new LocalException("Araçtaki müzik klasörüne yazılamıyor");
        }
        try {
            byte[] buf = new byte[1 << 16];
            long pos = offset, lastReport = 0;
            while (pos < e.size) {
                int n = in.read(buf, 0, (int) Math.min(buf.length, e.size - pos));
                if (n < 0) throw new EOFException();
                try {
                    f.write(buf, 0, n);
                } catch (IOException x) {
                    throw new LocalException("Dosya yazılamadı: araçta yer kalmamış olabilir");
                }
                pos += n;
                long now = System.nanoTime();
                if (now - lastReport > 200_000_000L) {
                    lastReport = now;
                    progress.at(pos);
                }
            }
            try {
                f.getFD().sync(); // kontak kapanırsa bozuk dosya kalmasın
            } catch (IOException x) {
                throw new LocalException("Dosya yazılamadı");
            }
        } finally {
            SyncServer.quietClose(f);
        }
        if (part.length() != e.size) throw new Refused("Dosya eksik indi");
        return part;
    }

    // ---- Çalma listeleri, sözler, kapaklar ----

    private void copyExtras(DataInputStream in, DataOutputStream out, List<MusicFiles.Entry> extras, List<MusicFiles.Entry> phone,
                            String phoneRoot, List<MusicFiles.Entry> car, List<MusicFiles.Entry> elsewhere) throws IOException {
        Matcher m = new Matcher();
        Set<String> carDirs = new HashSet<>();
        for (MusicFiles.Entry e : car) {
            m.addInFolder(e);
            carDirs.add(dir(MusicFiles.key(e.path)));
        }
        for (MusicFiles.Entry e : elsewhere) m.addElsewhere(e);
        Map<String, String> where = new HashMap<>(), byName = new HashMap<>(), byStem = new HashMap<>();
        for (MusicFiles.Entry e : phone) {
            String k = MusicFiles.key(e.path), name = MusicFiles.key(e.name());
            byName.put(name, byName.containsKey(name) ? "" : k);
            List<MusicFiles.Entry> found = m.find(e);
            if (found.isEmpty()) continue;
            where.put(k, found.get(0).path);
            byStem.put(stem(k), found.get(0).path);
        }
        for (MusicFiles.Entry e : extras) {
            try {
                String name = e.name();
                if (MusicFiles.isPlaylist(name)) {
                    if (e.size <= MAX_PLAYLIST && playlist(in, out, e, phoneRoot, where, byName)) report.extras++;
                    continue;
                }
                String path = e.path;
                if (MusicFiles.isLyrics(name)) {
                    String song = byStem.get(stem(MusicFiles.key(e.path)));
                    if (song == null || song.startsWith("/")) continue; // şarkısı bu klasörde yok
                    path = stem(song) + ".lrc";
                } else if (!carDirs.contains(dir(MusicFiles.key(e.path)))) continue;
                File target = target(path);
                if (target.exists()) continue;
                place(receive(in, out, e, pos -> { }), target, e, false);
                report.extras++;
            } catch (Refused x) {
                report.failed.add(e.path + "\n" + x.getMessage());
            }
        }
    }

    /** Listedeki yollar araçtakilere çevrilir. Telefondaki değiştiyse araçtaki liste yenilenir. */
    private boolean playlist(DataInputStream in, DataOutputStream out, MusicFiles.Entry e, String phoneRoot,
                             Map<String, String> where, Map<String, String> byName) throws IOException, Refused {
        File target = target(e.path);
        File part = receive(in, out, e, pos -> { });
        String text = Playlist.rewrite(Playlist.decode(bytes(part)), e.path, phoneRoot, where, byName);
        part.delete();
        if (text == null) return false;
        byte[] data = text.getBytes("UTF-8");
        if (target.isFile() && target.length() == data.length && Arrays.equals(bytes(target), data)) return false;
        try (FileOutputStream f = new FileOutputStream(part)) {
            f.write(data);
            f.getFD().sync();
        } catch (IOException x) {
            throw new LocalException("Dosya yazılamadı");
        }
        place(part, target, e, true);
        return true;
    }

    private static byte[] bytes(File f) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        try (InputStream in = new FileInputStream(f)) {
            byte[] buf = new byte[8192];
            for (int n; (n = in.read(buf)) > 0; ) b.write(buf, 0, n);
        } catch (IOException e) {
            throw new LocalException("Araçtaki dosya okunamadı");
        }
        return b.toByteArray();
    }

    private static String dir(String path) {
        return path.substring(0, path.lastIndexOf('/') + 1);
    }

    private static String stem(String path) {
        return path.substring(0, path.lastIndexOf('.'));
    }

    private void cleanTemp() {
        File temp = new File(root, TEMP_DIR);
        File[] parts = temp.listFiles();
        if (parts != null) for (File p : parts) if (p.getName().endsWith(".part")) p.delete();
        temp.delete();
    }

    private static String hash(String s) {
        try {
            StringBuilder b = new StringBuilder();
            for (byte x : MessageDigest.getInstance("SHA-256").digest(s.getBytes("UTF-8")))
                b.append(String.format("%02x", x));
            return b.substring(0, 32);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public void close() {
        closed = true;
        SyncServer.quietClose(socket);
    }
}
