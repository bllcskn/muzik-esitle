package tr.muzikesitle;

import android.content.Context;
import android.content.res.Configuration;

import java.util.Locale;

/** Uygulama dili: sistem dili ya da kullanıcının seçtiği. Türkçe dışındaki sistemlerde İngilizce açılır. */
final class Lang {
    static final String SYSTEM = "", TURKISH = "tr", ENGLISH = "en";
    private static final String KEY = "dil";

    /** Dil sonradan değişse de doğru dilde gösterilebilen metin. */
    interface Say {
        String in(Context c);
    }

    private Lang() {}

    static String chosen(Context c) {
        return SyncService.prefs(c).getString(KEY, SYSTEM);
    }

    static void choose(Context c, String lang) {
        SyncService.prefs(c).edit().putString(KEY, lang).apply();
    }

    /** Yalnızca dili değiştiren ayar; sistem dili kullanılıyorsa null. */
    static Configuration override(Context c) {
        String l = chosen(c);
        if (l.isEmpty()) return null;
        Configuration o = new Configuration();
        o.fontScale = 0; // kullanıcının yazı boyutu korunur
        o.setLocale(new Locale(l));
        return o;
    }

    static Context wrap(Context c) {
        Configuration o = override(c);
        return o == null ? c : c.createConfigurationContext(o);
    }

    /** Ekranda kullanılan dile uygun sayı, tarih ve sıralama. */
    static Locale locale(Context c) {
        return new Locale(c.getString(R.string.app_name).equals("Music Sync") ? ENGLISH : TURKISH);
    }

    static String count(Context c, int plural, int n) {
        return c.getResources().getQuantityString(plural, n, n);
    }

    /** Çekirdeğin "@kod|değer" biçimindeki hata nedenini ekranda okunur hale getirir. */
    static String reason(Context c, String s) {
        if (s == null || !s.startsWith("@")) return s == null ? c.getString(R.string.e_other, "?") : s;
        int bar = s.indexOf('|');
        String code = bar < 0 ? s.substring(1) : s.substring(1, bar), value = bar < 0 ? "" : s.substring(bar + 1);
        switch (code) {
            case "phone_old": return c.getString(R.string.e_phone_old);
            case "version": return c.getString(R.string.e_version);
            case "car_folder": return c.getString(R.string.e_car_folder);
            case "name": return c.getString(R.string.e_name);
            case "mkdir": return c.getString(R.string.e_mkdir);
            case "exists": return c.getString(R.string.e_exists);
            case "move": return c.getString(R.string.e_move);
            case "write_dir": return c.getString(R.string.e_write_dir);
            case "no_space": return c.getString(R.string.e_no_space, value);
            case "gone": return c.getString(R.string.e_gone);
            case "write": return c.getString(R.string.e_write);
            case "partial": return c.getString(R.string.e_partial);
            case "folder": return c.getString(R.string.e_folder);
            case "stopped": return c.getString(R.string.s_stopped);
            case "lost": return c.getString(R.string.s_lost);
            default: return c.getString(R.string.e_other, code);
        }
    }
}
