package tr.muzikesitle.core;

import java.io.File;
import java.io.IOException;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Müzik klasörünü tarar. Yalnızca okur, hiçbir şeyi değiştirmez. */
public final class MusicFiles {

    public static final class Entry {
        public final String path; // Music klasörüne göre, "/" ile ayrılmış
        public final long size;
        public final long modified;
        public final String title, artist; // künye; bilinmiyorsa boş
        public final long duration; // milisaniye; bilinmiyorsa 0

        public Entry(String path, long size, long modified) {
            this(path, size, modified, "", "", 0);
        }

        public Entry(String path, long size, long modified, String title, String artist, long duration) {
            this.path = path;
            this.size = size;
            this.modified = modified;
            this.title = clean(title);
            this.artist = clean(artist);
            this.duration = duration;
        }

        private static String clean(String s) {
            if (s == null || s.equals("<unknown>")) return "";
            return s.length() > 300 ? s.substring(0, 300) : s;
        }

        String name() {
            return path.substring(path.lastIndexOf('/') + 1);
        }
    }

    private static final Set<String> AUDIO = new HashSet<>(Arrays.asList(
            "mp3", "flac", "m4a", "m4b", "aac", "ogg", "oga", "opus", "wav", "wma",
            "alac", "aif", "aiff", "ape", "wv", "dsf", "dff", "mka", "mp2"));

    private MusicFiles() {}

    public static boolean isAudio(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 && !name.startsWith(".")
                && AUDIO.contains(name.substring(dot + 1).toLowerCase(Locale.ROOT));
    }

    private static final Set<String> COVERS = new HashSet<>(Arrays.asList("cover", "folder", "front", "album", "albumart", "kapak"));

    static boolean isPlaylist(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        return !n.startsWith(".") && (n.endsWith(".m3u") || n.endsWith(".m3u8"));
    }

    static boolean isLyrics(String name) {
        return !name.startsWith(".") && name.toLowerCase(Locale.ROOT).endsWith(".lrc");
    }

    static boolean isCover(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        int dot = n.lastIndexOf('.');
        return dot > 0 && COVERS.contains(n.substring(0, dot)) && n.substring(dot).matches("\\.(jpe?g|png)");
    }

    static boolean isExtra(String name) {
        return isPlaylist(name) || isLyrics(name) || isCover(name);
    }

    public static List<Entry> scan(File root) throws IOException {
        List<Entry> out = new ArrayList<>();
        if (root.exists()) walk(root, "", out, false);
        return out;
    }

    /** Çalma listeleri, şarkı sözleri ve kapaklar. */
    static List<Entry> extras(File root) throws IOException {
        List<Entry> out = new ArrayList<>();
        if (root.exists()) walk(root, "", out, true);
        return out;
    }

    private static void walk(File dir, String prefix, List<Entry> out, boolean extras) throws IOException {
        File[] children = dir.listFiles();
        if (children == null) {
            if (prefix.isEmpty()) throw new IOException("Müzik klasörü okunamadı");
            return;
        }
        Arrays.sort(children);
        for (File f : children) {
            String name = f.getName();
            if (name.startsWith(".")) continue;
            // Depolama kökü seçilirse uygulamaların kendi ses dosyaları karışmasın.
            if (prefix.isEmpty() && name.equals("Android")) continue;
            if (f.isDirectory()) {
                walk(f, prefix + name + "/", out, extras);
            } else if ((extras ? isExtra(name) : isAudio(name)) && f.length() > 0) {
                out.add(new Entry(prefix + name, f.length(), f.lastModified()));
            }
        }
    }

    /** Büyük/küçük harf ve "ş" gibi harflerin farklı kodlanması aynı dosyayı farklı göstermesin. */
    static String key(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
    }

    /** Karşı taraftan gelen yolun Music klasörünün dışına çıkmasını engeller. */
    static File resolve(File root, String path) throws IOException {
        if (path.isEmpty() || path.startsWith("/") || path.indexOf('\0') >= 0 || path.indexOf('\\') >= 0)
            throw new IOException("Geçersiz yol");
        for (String part : path.split("/", -1)) {
            if (part.isEmpty() || part.startsWith(".")) throw new IOException("Geçersiz yol");
        }
        String name = path.substring(path.lastIndexOf('/') + 1);
        if (!isAudio(name) && !isExtra(name)) throw new IOException("Müzik dosyası değil");
        File f = new File(root, path);
        if (!f.getCanonicalPath().startsWith(root.getCanonicalPath() + File.separator))
            throw new IOException("Geçersiz yol");
        return f;
    }
}
