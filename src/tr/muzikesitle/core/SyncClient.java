package tr.muzikesitle.core;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.Closeable;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.net.Socket;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;

/**
 * Araç tarafı: telefonda olup araçta olmayan müzikleri kopyalar.
 * Araçtaki hiçbir müziği silmez, hiçbirinin üzerine yazmaz.
 */
public final class SyncClient implements Closeable {
    /** Yarım kalan aktarımlar yalnızca burada durur; bu klasörden başka yerde silme yapılmaz. */
    static final String TEMP_DIR = ".muzikesitle";

    public interface Listener {
        void onComparing(int phoneSongs);
        void onPlan(int newFiles, int skipped, long bytes);
        void onProgress(int index, int total, String path, long doneBytes, long totalBytes);
        void onSaved(File file);
    }

    public static final class Result {
        public int copied, skipped, failed, phoneTotal;
    }

    /** Yeniden denemenin çözmeyeceği hata: yer yok, yazma izni yok vb. */
    public static final class LocalException extends IOException {
        public LocalException(String message) { super(message); }
    }

    private final File root;
    private final Library library;
    private final long reserveBytes;
    private final Listener listener;
    private volatile boolean closed;
    private volatile Socket socket;
    private int copied; // yeniden bağlanmalar boyunca toplam

    public SyncClient(File root, Library library, long reserveBytes, Listener listener) {
        this.root = root;
        this.library = library;
        this.reserveBytes = reserveBytes;
        this.listener = listener;
    }

    /** Bağlı bir soket üzerinden eşitler. Bağlantı koparsa IOException atar; yeni soketle tekrar çağrılabilir. */
    public Result sync(Socket s) throws IOException {
        socket = s;
        try {
            if (closed) throw new IOException("Durduruldu");
            s.setSoTimeout(20_000);
            s.setTcpNoDelay(true);
            DataInputStream in = new DataInputStream(new BufferedInputStream(s.getInputStream(), 1 << 16));
            DataOutputStream out = new DataOutputStream(new BufferedOutputStream(s.getOutputStream()));
            out.writeInt(SyncServer.MAGIC);
            out.flush();
            int magic;
            try {
                magic = in.readInt();
            } catch (EOFException e) { // eski sürüm yeni aracı tanımaz, bağlantıyı kapatır
                throw new LocalException("Telefondaki uygulama kapandı ya da eski sürüm. Telefona da yeni sürümü kurup yeniden dene.");
            }
            if (magic != SyncServer.MAGIC) throw new LocalException("İki cihaza da aynı sürümü kur.");

            // Büyük arşivde telefonun listeyi hazırlaması uzun sürebilir.
            s.setSoTimeout(120_000);
            out.writeByte(SyncServer.CMD_LIST);
            out.flush();
            int count = in.readInt();
            List<MusicFiles.Entry> phone = new ArrayList<>();
            for (int i = 0; i < count; i++)
                phone.add(new MusicFiles.Entry(in.readUTF(), in.readLong(), in.readLong(),
                        in.readUTF(), in.readUTF(), in.readLong()));
            s.setSoTimeout(20_000);
            listener.onComparing(count);

            List<MusicFiles.Entry> missing = missing(phone);
            Result r = new Result();
            r.phoneTotal = count;
            r.skipped = Math.max(0, count - missing.size() - copied);
            long total = 0, done = 0;
            for (MusicFiles.Entry e : missing) total += e.size;
            listener.onPlan(missing.size(), r.skipped, total);
            out.writeByte(SyncServer.CMD_BEGIN);
            out.writeInt(missing.size());
            out.flush();

            for (int i = 0; i < missing.size(); i++) {
                MusicFiles.Entry e = missing.get(i);
                listener.onProgress(i + 1, missing.size(), e.path, done, total);
                if (fetch(in, out, e, i + 1, missing.size(), done, total)) copied++;
                else r.failed++;
                done += e.size;
            }
            r.copied = copied;
            cleanTemp();
            // Dosyalar yerinde; telefona haber verirken kopan bağlantı sonucu bozmasın.
            try {
                out.writeByte(SyncServer.CMD_DONE);
                out.writeInt(r.copied);
                out.writeInt(r.skipped);
                out.writeInt(r.failed);
                out.flush();
                in.readByte();
            } catch (IOException ignored) { }
            return r;
        } finally {
            SyncServer.quietClose(s);
        }
    }

    private List<MusicFiles.Entry> scanLocal() throws LocalException {
        if (!root.isDirectory() && !root.mkdirs()) throw new LocalException("Araçtaki müzik klasörü açılamadı");
        try {
            return library.scan(root);
        } catch (IOException e) {
            throw new LocalException("Araçtaki müzik klasörü okunamadı");
        }
    }

    /** Kopyalama başlamadan önce araçta gerçekten olmayanları ayırır. */
    private List<MusicFiles.Entry> missing(List<MusicFiles.Entry> phone) throws LocalException {
        Matcher car = new Matcher();
        for (MusicFiles.Entry e : scanLocal()) car.addInFolder(e);
        for (MusicFiles.Entry e : library.elsewhere(root)) car.addElsewhere(e);
        List<MusicFiles.Entry> out = new ArrayList<>();
        for (MusicFiles.Entry e : phone) {
            if (car.has(e) || new File(root, e.path).exists()) continue;
            out.add(e);
            car.addInFolder(e); // telefonda iki kopyası varsa biri yeter
        }
        return out;
    }

    private boolean fetch(DataInputStream in, DataOutputStream out, MusicFiles.Entry e,
                          int index, int count, long doneBefore, long total) throws IOException {
        File target;
        try {
            target = MusicFiles.resolve(root, e.path);
        } catch (IOException bad) {
            return false;
        }
        File temp = new File(root, TEMP_DIR);
        if (!temp.isDirectory() && !temp.mkdirs()) throw new LocalException("Araçtaki müzik klasörüne yazılamıyor");
        File part = new File(temp, hash(e.path + "|" + e.size + "|" + e.modified) + ".part");
        long offset = part.length();
        if (offset > e.size) {
            part.delete();
            offset = 0;
        }
        if (root.getUsableSpace() < e.size - offset + reserveBytes)
            throw new LocalException("Araçta yer kalmadı. " + copied + " yeni şarkı kopyalandı.");

        out.writeByte(SyncServer.CMD_GET);
        out.writeUTF(e.path);
        out.writeLong(e.size);
        out.writeLong(e.modified);
        out.writeLong(offset);
        out.flush();
        if (!in.readBoolean()) return false; // telefonda bu arada silinmiş ya da değişmiş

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
                    listener.onProgress(index, count, e.path, doneBefore + pos, total);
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

        File dir = target.getParentFile();
        if (!dir.isDirectory() && !dir.mkdirs()) return false;
        if (target.exists()) { // son kontrol: asla üzerine yazma
            part.delete();
            return false;
        }
        if (part.length() != e.size || !part.renameTo(target)) return false;
        target.setLastModified(e.modified);
        listener.onSaved(target);
        return true;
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
