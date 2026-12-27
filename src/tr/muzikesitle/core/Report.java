package tr.muzikesitle.core;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Bir eşitlemenin sonucu: ne eklendi, ne değişti, ne neden kopyalanamadı. */
public final class Report {
    private static final int MAX = 5000;

    public long time = System.currentTimeMillis();
    public int skipped, declined, extras, phoneTotal;
    public String note = ""; // eşitleme yarıda kaldıysa nedeni
    public final List<String> added = new ArrayList<>();
    public final List<String> replaced = new ArrayList<>();
    public final List<String> failed = new ArrayList<>(); // "yol\n@neden"

    public int copied() {
        return added.size() + replaced.size();
    }

    public void write(DataOutputStream out) throws IOException {
        out.writeLong(time);
        out.writeInt(skipped);
        out.writeInt(declined);
        out.writeInt(extras);
        out.writeInt(phoneTotal);
        out.writeUTF(note);
        list(out, added);
        list(out, replaced);
        list(out, failed);
    }

    public static Report read(DataInputStream in) throws IOException {
        Report r = new Report();
        r.time = in.readLong();
        r.skipped = in.readInt();
        r.declined = in.readInt();
        r.extras = in.readInt();
        r.phoneTotal = in.readInt();
        r.note = in.readUTF();
        list(in, r.added);
        list(in, r.replaced);
        list(in, r.failed);
        return r;
    }

    private static void list(DataOutputStream out, List<String> l) throws IOException {
        int n = Math.min(MAX, l.size());
        out.writeInt(n);
        for (int i = 0; i < n; i++) out.writeUTF(l.get(i));
    }

    private static void list(DataInputStream in, List<String> l) throws IOException {
        int n = in.readInt();
        if (n < 0 || n > MAX) throw new IOException("Bozuk kayıt");
        for (int i = 0; i < n; i++) l.add(in.readUTF());
    }
}
