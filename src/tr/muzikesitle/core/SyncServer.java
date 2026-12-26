package tr.muzikesitle.core;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.Closeable;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Telefon tarafı: müzik listesini ve istenen dosyaları verir. Telefonda hiçbir şeyi değiştirmez. */
public final class SyncServer implements Closeable {
    public static final int PORT = 47321;
    static final int MAGIC = 0x4D5A4533; // "MZE3"
    private static final int OLD_MAGIC_1 = 0x4D5A4531, OLD_MAGIC_2 = 0x4D5A4532; // 1.6 ve öncesi
    static final int CMD_LIST = 1, CMD_BEGIN = 2, CMD_GET = 3, CMD_DONE = 4, CMD_WAIT = 5;

    public interface Listener {
        void onConnected();
        void onOldCar();
        /** Araçta listenin onaylanması bekleniyor. */
        void onWaiting();
        void onProgress(int index, int count, String path, long done, long total);
        void onDisconnected();
        void onDone(Report report);
    }

    private final File root;
    private final Library library;
    private final Options.Store options;
    private final Listener listener;
    private final ServerSocket server;
    private volatile boolean closed;
    private volatile Socket current;

    public SyncServer(File root, Library library, Options.Store options, int port, Listener listener) throws IOException {
        this.root = root;
        this.library = library;
        this.options = options;
        this.listener = listener;
        server = new ServerSocket();
        server.setReuseAddress(true);
        server.bind(new InetSocketAddress(port));
    }

    public int port() {
        return server.getLocalPort();
    }

    /** close() çağrılana kadar bağlantı kabul eder. */
    public void run() throws IOException {
        while (!closed) {
            final Socket s;
            try {
                s = server.accept();
            } catch (IOException e) {
                if (closed) return;
                throw e;
            }
            if (!isLocalNeighbour(s)) {
                quietClose(s);
                continue;
            }
            // Araç bağlantısı kopup yeniden geldiyse eski yarım bağlantıyı bırak.
            quietClose(current);
            current = s;
            new Thread(() -> handle(s), "esitle-baglanti").start();
        }
    }

    private void handle(Socket s) {
        boolean greeted = false;
        try {
            s.setSoTimeout(60_000);
            s.setTcpNoDelay(true);
            DataInputStream in = new DataInputStream(new BufferedInputStream(s.getInputStream()));
            DataOutputStream out = new DataOutputStream(new BufferedOutputStream(s.getOutputStream(), 1 << 16));
            int magic = in.readInt();
            if (magic == OLD_MAGIC_1 || magic == OLD_MAGIC_2) listener.onOldCar();
            if (magic != MAGIC) return;
            out.writeInt(MAGIC);
            Options mine = options.get(), chosen = Options.newer(mine, Options.read(in));
            chosen.write(out);
            out.flush();
            if (!chosen.same(mine)) options.set(chosen);
            greeted = true;
            listener.onConnected();
            int index = 0, count = 0;
            long total = 0, done = 0;
            while (!closed) {
                int cmd = in.readUnsignedByte();
                if (cmd == CMD_LIST) {
                    List<MusicFiles.Entry> files = library.scan(root);
                    out.writeInt(files.size());
                    for (MusicFiles.Entry e : files) {
                        out.writeUTF(e.path);
                        out.writeLong(e.size);
                        out.writeLong(e.modified);
                        out.writeUTF(e.title);
                        out.writeUTF(e.artist);
                        out.writeLong(e.duration);
                    }
                    List<MusicFiles.Entry> extras = chosen.extras ? MusicFiles.extras(root) : new ArrayList<>();
                    out.writeUTF(root.getPath());
                    out.writeInt(extras.size());
                    for (MusicFiles.Entry e : extras) {
                        out.writeUTF(e.path);
                        out.writeLong(e.size);
                        out.writeLong(e.modified);
                    }
                    out.flush();
                } else if (cmd == CMD_BEGIN) {
                    count = in.readInt();
                    total = in.readLong();
                    done = 0;
                    index = 0;
                } else if (cmd == CMD_WAIT) {
                    listener.onWaiting();
                    out.writeByte(1);
                    out.flush();
                } else if (cmd == CMD_GET) {
                    String path = in.readUTF();
                    long size = in.readLong(), modified = in.readLong(), offset = in.readLong();
                    boolean song = MusicFiles.isAudio(path.substring(path.lastIndexOf('/') + 1));
                    if (song) index++;
                    send(out, path, size, modified, offset, song ? new long[]{index, count, done, total} : null);
                    if (song) done += size;
                } else if (cmd == CMD_DONE) {
                    Report report = Report.read(in);
                    out.writeByte(1);
                    out.flush();
                    listener.onDone(report);
                    return;
                } else {
                    return;
                }
            }
        } catch (IOException e) {
            // Bağlantı koptu; araç yeniden bağlanıp kaldığı yerden sürdürür.
        } finally {
            quietClose(s);
            if (greeted && current == s && !closed) listener.onDisconnected();
        }
    }

    private void send(DataOutputStream out, String path, long size, long modified, long offset, long[] progress) throws IOException {
        RandomAccessFile f = null;
        try {
            try {
                File file = MusicFiles.resolve(root, path);
                if (file.length() == size && file.lastModified() == modified && offset >= 0 && offset <= size) {
                    f = new RandomAccessFile(file, "r");
                    f.seek(offset);
                }
            } catch (IOException e) {
                quietClose(f);
                f = null;
            }
            if (f == null) {
                out.writeBoolean(false);
                out.flush();
                return;
            }
            out.writeBoolean(true);
            byte[] buf = new byte[1 << 16];
            long left = size - offset, last = 0;
            while (left > 0) {
                int n = f.read(buf, 0, (int) Math.min(buf.length, left));
                if (n < 0) throw new EOFException();
                out.write(buf, 0, n);
                left -= n;
                long now = System.nanoTime();
                if (progress != null && (now - last > 200_000_000L || left == 0)) {
                    last = now;
                    listener.onProgress((int) progress[0], (int) progress[1], path, progress[2] + size - left, progress[3]);
                }
            }
            out.flush();
        } finally {
            quietClose(f);
        }
    }

    /** Yalnızca aynı yerel ağdaki cihazlara izin verir; mobil veri tarafından gelenleri reddeder. */
    private static boolean isLocalNeighbour(Socket s) {
        try {
            InetAddress local = s.getLocalAddress(), remote = s.getInetAddress();
            if (remote.isLoopbackAddress()) return true;
            NetworkInterface nif = NetworkInterface.getByInetAddress(local);
            if (nif == null) return false;
            String name = nif.getName().toLowerCase(Locale.ROOT);
            for (String mobile : new String[]{"rmnet", "ccmni", "pdp", "tun", "ppp", "v4-", "clat"})
                if (name.startsWith(mobile)) return false;
            byte[] r = remote.getAddress();
            for (InterfaceAddress a : nif.getInterfaceAddresses())
                if (a.getAddress().equals(local)) return samePrefix(local.getAddress(), r, a.getNetworkPrefixLength());
        } catch (IOException e) {
            return false;
        }
        return false;
    }

    static boolean samePrefix(byte[] a, byte[] b, int bits) {
        if (a.length != b.length || bits <= 0) return false;
        for (int i = 0; i < bits; i++) {
            int mask = 0x80 >> (i % 8);
            if ((a[i / 8] & mask) != (b[i / 8] & mask)) return false;
        }
        return true;
    }

    @Override
    public void close() {
        closed = true;
        quietClose(server);
        quietClose(current);
    }

    static void quietClose(Closeable c) {
        if (c != null) try { c.close(); } catch (IOException ignored) { }
    }
}
