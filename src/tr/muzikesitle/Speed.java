package tr.muzikesitle;

import android.content.Context;

import java.util.ArrayDeque;
import java.util.Locale;

/** Son birkaç saniyeye bakarak hızı ve kalan süreyi söyler. */
final class Speed {
    private final ArrayDeque<long[]> samples = new ArrayDeque<>();

    synchronized Lang.Say text(long done, long total) {
        long now = System.nanoTime() / 1_000_000;
        if (!samples.isEmpty() && done < samples.peekLast()[1]) samples.clear(); // yeniden bağlandı
        samples.add(new long[]{now, done});
        while (samples.size() > 2 && now - samples.peekFirst()[0] > 5000) samples.removeFirst();
        long ms = now - samples.peekFirst()[0], bytes = done - samples.peekFirst()[1];
        if (ms < 1000 || bytes <= 0) return c -> c.getString(R.string.left_only, size(c, total - done));
        final double perSecond = bytes * 1000.0 / ms;
        final int s = (int) Math.max(1, Math.round((total - done) / perSecond));
        return c -> c.getString(R.string.speed, size(c, (long) perSecond), s < 60 ? c.getString(R.string.t_s, s)
                : s < 3600 ? c.getString(R.string.t_m, (s + 30) / 60) : c.getString(R.string.t_h, s / 3600, s % 3600 / 60));
    }

    static String size(Context c, long b) {
        if (b < 1_000_000) return Math.max(1, b / 1000) + " KB";
        Locale tr = Lang.locale(c);
        if (b < 1_000_000_000) return String.format(tr, b < 10_000_000 ? "%.1f MB" : "%.0f MB", b / 1e6);
        return String.format(tr, "%.1f GB", b / 1e9);
    }
}
