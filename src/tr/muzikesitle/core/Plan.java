package tr.muzikesitle.core;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Kopyalamadan önce çıkarılan liste. */
public final class Plan {
    public static final class Item {
        public final MusicFiles.Entry song;
        public final List<MusicFiles.Entry> replaces; // yenisi yerine konunca silinecekler; genelde boş
        final String target;

        Item(MusicFiles.Entry song, String target, List<MusicFiles.Entry> replaces) {
            this.song = song;
            this.target = target;
            this.replaces = replaces;
        }

        /** Kullanıcının istemediği şarkıyı sonraki eşitlemede tanımak için. */
        public String id() {
            return MusicFiles.key(song.path) + "|" + song.size;
        }

        /** Araçtaki kayıpsız dosyanın yerine sıkıştırılmışı mı gelecek? */
        public boolean losesQuality() {
            for (MusicFiles.Entry e : replaces) if (lossless(e) && !lossless(song)) return true;
            return false;
        }
    }

    public final List<Item> items = new ArrayList<>();
    public int existing;

    static Plan make(List<MusicFiles.Entry> phone, List<MusicFiles.Entry> car, List<MusicFiles.Entry> elsewhere,
                     final int priority, File root) {
        Matcher m = new Matcher();
        for (MusicFiles.Entry e : car) m.addInFolder(e);
        for (MusicFiles.Entry e : elsewhere) m.addElsewhere(e);
        // Telefonda bir şarkının iki kopyası varsa önceliğe uyanı öne gelsin.
        List<MusicFiles.Entry> order = new ArrayList<>(phone);
        Collections.sort(order, (a, b) -> {
            boolean x = lossless(a), y = lossless(b);
            if (priority == Options.SMALL) return x != y ? (x ? 1 : -1) : Long.compare(a.size, b.size);
            return x != y ? (x ? -1 : 1) : Long.compare(b.size, a.size);
        });
        Plan p = new Plan();
        for (MusicFiles.Entry e : order) {
            List<MusicFiles.Entry> found = m.find(e);
            Item item = null;
            if (found.isEmpty()) {
                if (!new File(root, e.path).exists()) item = new Item(e, e.path, new ArrayList<>());
            } else {
                List<MusicFiles.Entry> old = new ArrayList<>();
                boolean all = true;
                for (MusicFiles.Entry c : found) {
                    all &= better(e, c, priority);
                    if (!c.path.startsWith("/")) old.add(c); // seçili klasörün dışındakine dokunulmaz
                }
                if (all && !old.isEmpty()) {
                    String first = old.get(0).path;
                    item = new Item(e, first.substring(0, first.lastIndexOf('/') + 1) + e.name(), old);
                }
            }
            if (item == null) {
                p.existing++;
                continue;
            }
            p.items.add(item);
            m.addInFolder(e);
        }
        Collections.sort(p.items, (a, b) -> a.song.path.compareTo(b.song.path));
        return p;
    }

    /** Aynı şarkının iki dosyasından telefondaki, seçilen önceliğe açıkça daha mı uygun? */
    static boolean better(MusicFiles.Entry phone, MusicFiles.Entry car, int priority) {
        if (priority == Options.KEEP || !Matcher.sameLength(phone, car)) return false;
        boolean p = lossless(phone), c = lossless(car);
        if (p != c) return priority == Options.HIGH ? p : !p && phone.size < car.size;
        // Farklı biçimlerin boyutu kaliteyi göstermez; yalnızca aynı biçim karşılaştırılır.
        if (p || !ext(phone).equals(ext(car))) return false;
        return priority == Options.HIGH ? phone.size > car.size * 3 / 2 : phone.size * 3 / 2 < car.size;
    }

    public static boolean lossless(MusicFiles.Entry e) {
        String x = ext(e);
        if ("flac wav aif aiff alac ape wv dsf dff".contains(x)) return true;
        // m4a hem AAC hem ALAC olabilir; saniyedeki veri miktarı ayırt eder.
        return x.equals("m4a") && e.duration > 0 && e.size * 8 / e.duration > 500;
    }

    public static String ext(MusicFiles.Entry e) {
        return MusicFiles.key(e.path.substring(e.path.lastIndexOf('.') + 1));
    }
}
