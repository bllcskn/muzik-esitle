package tr.muzikesitle.core;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Bir şarkının araçta olup olmadığına karar verir. Var sayılması için:
 * aynı klasörde aynı ad; ya da aynı ad ve boyut; ya da adı veya künyesi
 * (sanatçı + parça) aynı ve süresi en çok 2 saniye farklı olması gerekir.
 * Süre bilinmiyorsa benzerliğe güvenilmez: yanlışlıkla atlamaktansa kopyalamak yeğdir.
 */
final class Matcher {
    private static final long TOLERANCE_MS = 2000;

    private final Map<String, MusicFiles.Entry> paths = new HashMap<>(), exact = new HashMap<>();
    private final Map<String, List<MusicFiles.Entry>> byKey = new HashMap<>();

    void addInFolder(MusicFiles.Entry e) {
        paths.put(MusicFiles.key(e.path), e);
        addElsewhere(e);
    }

    void addElsewhere(MusicFiles.Entry e) {
        exact.put(MusicFiles.key(e.name()) + "/" + e.size, e);
        for (String k : keys(e)) {
            List<MusicFiles.Entry> l = byKey.get(k);
            if (l == null) byKey.put(k, l = new ArrayList<>());
            l.add(e);
        }
    }

    boolean has(MusicFiles.Entry e) {
        return !find(e).isEmpty();
    }

    /** Araçta aynı şarkı sayılan dosyalar; en kesin eşleşme başta. */
    List<MusicFiles.Entry> find(MusicFiles.Entry e) {
        Set<MusicFiles.Entry> out = new LinkedHashSet<>();
        MusicFiles.Entry p = paths.get(MusicFiles.key(e.path)), x = exact.get(MusicFiles.key(e.name()) + "/" + e.size);
        if (p != null) out.add(p);
        if (x != null) out.add(x);
        for (String k : keys(e)) {
            List<MusicFiles.Entry> l = byKey.get(k);
            if (l != null) for (MusicFiles.Entry c : l) if (sameLength(e, c) && artistsAgree(e, c)) out.add(c);
        }
        return new ArrayList<>(out);
    }

    static boolean sameLength(MusicFiles.Entry a, MusicFiles.Entry b) {
        return a.duration > 0 && b.duration > 0 && Math.abs(a.duration - b.duration) <= TOLERANCE_MS;
    }

    private static boolean artistsAgree(MusicFiles.Entry a, MusicFiles.Entry b) {
        String x = plain(a.artist), y = plain(b.artist);
        return x.isEmpty() || y.isEmpty() || x.contains(y) || y.contains(x);
    }

    private static Set<String> keys(MusicFiles.Entry e) {
        Set<String> out = new HashSet<>();
        String name = e.name(), stem = name.substring(0, name.lastIndexOf('.') < 0 ? name.length() : name.lastIndexOf('.'));
        String full = plain(stem);
        // "01 - Şarkı", "01. Şarkı" ve "Şarkı (1)" aynı addır.
        String bare = plain(stem.replaceFirst("^\\s*\\d{1,3}[\\s._-]+", "").replaceFirst("\\s*\\(\\d\\)\\s*$", ""));
        if (!full.isEmpty()) out.add(full);
        if (bare.length() >= 3) out.add(bare);
        String title = plain(e.title), artist = plain(e.artist);
        if (!title.isEmpty() && !artist.isEmpty()) {
            out.add(artist + title); // "Sanatçı - Parça.mp3" adlı dosyayla da eşleşir
            out.add(title + artist);
        }
        return out;
    }

    /** Harf büyüklüğünü, aksanları, boşluk ve noktalamayı yok sayar. */
    static String plain(String s) {
        String d = Normalizer.normalize(s.toLowerCase(Locale.ROOT).replace('ı', 'i'), Normalizer.Form.NFD);
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < d.length(); ) {
            int c = d.codePointAt(i);
            if (Character.isLetterOrDigit(c)) b.appendCodePoint(c);
            i += Character.charCount(c);
        }
        return b.toString();
    }
}
