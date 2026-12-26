package tr.muzikesitle;

import java.util.ArrayDeque;
import java.util.Locale;

/** Son birkaç saniyeye bakarak hızı ve kalan süreyi söyler. */
final class Speed {
    private final ArrayDeque<long[]> samples = new ArrayDeque<>();

    synchronized String text(long done, long total) {
        long now = System.nanoTime() / 1_000_000;
        if (!samples.isEmpty() && done < samples.peekLast()[1]) samples.clear(); // yeniden bağlandı
        samples.add(new long[]{now, done});
        while (samples.size() > 2 && now - samples.peekFirst()[0] > 5000) samples.removeFirst();
        long ms = now - samples.peekFirst()[0], bytes = done - samples.peekFirst()[1];
        if (ms < 1000 || bytes <= 0) return size(total - done) + " kaldı";
        double perSecond = bytes * 1000.0 / ms;
        long s = Math.round((total - done) / perSecond);
        String left = s < 60 ? Math.max(1, s) + " sn" : s < 3600 ? (s + 30) / 60 + " dk"
                : s / 3600 + " sa " + s % 3600 / 60 + " dk";
        return size((long) perSecond) + "/sn · " + left + " kaldı";
    }

    static String size(long b) {
        if (b < 1_000_000) return Math.max(1, b / 1000) + " KB";
        Locale tr = new Locale("tr");
        if (b < 1_000_000_000) return String.format(tr, b < 10_000_000 ? "%.1f MB" : "%.0f MB", b / 1e6);
        return String.format(tr, "%.1f GB", b / 1e9);
    }
}
