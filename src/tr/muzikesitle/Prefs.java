package tr.muzikesitle;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import tr.muzikesitle.core.Options;
import tr.muzikesitle.core.Plan;
import tr.muzikesitle.core.Report;

/** Eşitleme tercihleri, işareti kaldırılan şarkılar ve son eşitlemelerin kaydı. */
final class Prefs implements Options.Store {
    private static final String DECLINED = "istenmeyen";
    private static final int KEEP_REPORTS = 20;
    private final Context context;
    private final SharedPreferences p;

    Prefs(Context c) {
        context = c.getApplicationContext();
        p = SyncService.prefs(context);
    }

    @Override public Options get() {
        return new Options(p.getInt("oncelik", Options.KEEP), p.getBoolean("onizleme", true),
                p.getBoolean("ekler", true), p.getInt("ayar_no", 0));
    }

    @Override public void set(Options o) {
        p.edit().putInt("oncelik", o.priority).putBoolean("onizleme", o.preview)
                .putBoolean("ekler", o.extras).putInt("ayar_no", o.revision).apply();
    }

    void change(int priority, boolean preview, boolean extras) {
        set(new Options(priority, preview, extras, get().revision + 1));
    }

    Set<String> declined() {
        return new HashSet<>(p.getStringSet(DECLINED, new HashSet<>()));
    }

    void clearDeclined() {
        p.edit().remove(DECLINED).apply();
    }

    void remember(Plan plan, Set<Plan.Item> selected) {
        Set<String> d = declined();
        for (Plan.Item i : plan.items) if (selected.contains(i)) d.remove(i.id()); else d.add(i.id());
        p.edit().putStringSet(DECLINED, d).apply();
    }

    private File[] files() {
        File[] f = new File(context.getFilesDir(), "gecmis").listFiles();
        if (f == null) return new File[0];
        Arrays.sort(f, Collections.reverseOrder());
        return f;
    }

    void save(Report r) {
        File dir = new File(context.getFilesDir(), "gecmis");
        dir.mkdirs();
        try (DataOutputStream out = new DataOutputStream(new FileOutputStream(
                new File(dir, String.format(java.util.Locale.ROOT, "%015d", System.currentTimeMillis()))))) {
            r.write(out);
        } catch (IOException ignored) { }
        File[] all = files();
        for (int i = KEEP_REPORTS; i < all.length; i++) all[i].delete();
    }

    List<Report> reports() {
        List<Report> out = new ArrayList<>();
        for (File f : files()) {
            try (DataInputStream in = new DataInputStream(new java.io.BufferedInputStream(new FileInputStream(f)))) {
                out.add(Report.read(in));
            } catch (IOException ignored) { }
        }
        return out;
    }
}
