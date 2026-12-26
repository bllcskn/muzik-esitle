package tr.muzikesitle;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.IOException;
import java.text.Collator;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import tr.muzikesitle.core.MusicFiles;
import tr.muzikesitle.core.Options;
import tr.muzikesitle.core.Plan;
import tr.muzikesitle.core.Report;

public class MainActivity extends Activity {
    private static final int ROLE = 0, PERMISSION = 1, PICKER = 2, HOME = 3, UPDATES = 4, SETTINGS = 5, PREVIEW = 6, HISTORY = 7;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private SharedPreferences prefs;
    private Ui ui;
    private int screen;
    private File browsing; // klasör seçiminde açık olan yer; null ise depolama listesi

    private SyncButton button;
    private TextView title, detail, songCount;
    private boolean wasRunning;

    private TextView updateBadge;
    private Set<Plan.Item> checked; // önizlemede işaretli olanlar
    private Plan checkedPlan;
    private TextView updateTitle, updateDetail;
    private LinearLayout updateAction;
    private int shownUpdate;

    private final Set<ComponentName> hotspotTried = new HashSet<>();
    private ComponentName hotspotOpened; // doğruluğu henüz sorulmamış ekran

    private final Runnable refresh = new Runnable() {
        @Override public void run() {
            render();
            handler.postDelayed(this, 300);
        }
    };

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        prefs = SyncService.prefs(this);
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().setNavigationBarColor(Ui.BG);
        if (saved == null) Updater.check(this, true);
        next();
        // Araçta uygulamayı açmak yeterli: telefonu beklemeye kendisi başlar.
        if (saved == null && screen == HOME && isCar() && !SyncService.running) start();
    }

    private boolean isCar() {
        return prefs.getBoolean("car", false);
    }

    /** Eksik olan ilk adımı gösterir: cihaz, izin, klasör, ana ekran. */
    private void next() {
        if (!prefs.contains("car")) show(ROLE);
        else if (!hasPermission()) show(PERMISSION);
        else if (SyncService.folder(this) == null) openPicker();
        else show(HOME);
    }

    private void show(int s) {
        screen = s;
        handler.removeCallbacks(refresh);
        button = null;
        updateTitle = null;
        ui = new Ui(this, prefs.contains("car") ? isCar() : looksLikeCar());
        if (s == ROLE) buildRole();
        else if (s == PERMISSION) buildPermission();
        else if (s == PICKER) buildPicker();
        else if (s == UPDATES) buildUpdates();
        else if (s == SETTINGS) buildSettings();
        else if (s == PREVIEW) buildPreview();
        else if (s == HISTORY) buildHistory();
        else buildHome();
    }

    private boolean looksLikeCar() {
        Configuration c = getResources().getConfiguration();
        return c.screenWidthDp > c.screenHeightDp;
    }

    @Override
    public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        show(screen);
    }

    // ---- 1. Cihaz seçimi ----

    private void buildRole() {
        LinearLayout box = centered();
        box.addView(center(ui.text("Bu cihaz hangisi?", 30, Ui.FG, true)));
        box.addView(center(ui.text("Şarkılar telefondan araca kopyalanır.", 17, Ui.MUTED, false)));
        LinearLayout tiles = ui.wide ? ui.row() : ui.column();
        box.addView(tiles, ui.fill(24));
        addTile(tiles, R.drawable.ic_phone, "Telefon", v -> choose(false));
        addTile(tiles, R.drawable.ic_car, "Araç multimedyası", v -> choose(true));
    }

    private void addTile(LinearLayout parent, int icon, String label, View.OnClickListener click) {
        LinearLayout t = ui.column();
        t.setGravity(Gravity.CENTER);
        t.setBackground(ui.surface(Ui.PANEL, 24));
        t.setPadding(ui.px(16), ui.px(24), ui.px(16), ui.px(24));
        ImageView i = ui.icon(icon, Ui.ACCENT, 84);
        t.addView(i);
        TextView l = ui.text(label, 21, Ui.FG, true);
        l.setGravity(Gravity.CENTER);
        l.setPadding(0, ui.px(12), 0, 0);
        t.addView(l);
        t.setOnClickListener(click);
        t.setFocusable(true);
        LinearLayout.LayoutParams lp = ui.wide
                ? new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1) : ui.fill(0);
        lp.setMargins(ui.px(8), ui.px(8), ui.px(8), ui.px(8));
        parent.addView(t, lp);
    }

    private void choose(boolean car) {
        prefs.edit().putBoolean("car", car).apply();
        SyncService.clear();
        next();
        if (screen == PERMISSION) askPermission();
    }

    // ---- 2. İzin ----

    private void buildPermission() {
        LinearLayout box = centered();
        LinearLayout holder = ui.column();
        holder.setGravity(Gravity.CENTER);
        holder.addView(ui.icon(R.drawable.ic_folder, Ui.ACCENT, 84));
        box.addView(holder, ui.fill(0));
        box.addView(center(ui.text("Depolama izni gerekli", 28, Ui.FG, true)));
        box.addView(center(ui.text(isCar() ? "Şarkıları araca kaydedebilmek için gerekiyor."
                : "Şarkılarını okuyabilmek için gerekiyor.", 17, Ui.MUTED, false)));
        box.addView(ui.card(R.drawable.ic_check, "İzin ver", null, Ui.ACCENT, v -> askPermission()), ui.fill(24));
    }

    private boolean hasPermission() {
        // Telefonda okumak yeter; araçta yazmak da gerekir.
        return checkSelfPermission(isCar() ? Manifest.permission.WRITE_EXTERNAL_STORAGE
                : Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
    }

    private void askPermission() {
        requestPermissions(isCar()
                ? new String[]{Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE}
                : new String[]{Manifest.permission.READ_EXTERNAL_STORAGE}, 1);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] names, int[] results) {
        if (results.length == 0) return;
        if (hasPermission()) next();
        else if (!shouldShowRequestPermissionRationale(names[0]))
            openFirst(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", getPackageName(), null)));
    }

    // ---- 3. Klasör seçimi ----

    private void openPicker() {
        File f = SyncService.folder(this);
        if (f == null || !f.isDirectory()) {
            f = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC);
            if (isCar() && !f.isDirectory()) f.mkdirs();
            if (!f.isDirectory()) f = Environment.getExternalStorageDirectory();
        }
        browsing = f;
        show(PICKER);
    }

    /** Dahili bellek ile takılı USB/SD kartların kök klasörleri. */
    private List<File> volumes() {
        List<File> out = new ArrayList<>();
        out.add(Environment.getExternalStorageDirectory());
        for (File f : getExternalFilesDirs(null)) {
            if (f == null) continue;
            int cut = f.getAbsolutePath().indexOf("/Android/");
            if (cut <= 0) continue;
            File root = new File(f.getAbsolutePath().substring(0, cut));
            if (!out.contains(root)) out.add(root);
        }
        return out;
    }

    private String label(File f) {
        int i = volumes().indexOf(f);
        return i == 0 ? "Dahili bellek" : i > 0 ? "USB / SD kart (" + f.getName() + ")" : f.getName();
    }

    private boolean goUp() {
        if (browsing == null) return false;
        browsing = volumes().contains(browsing) ? null : browsing.getParentFile();
        show(PICKER);
        return true;
    }

    private void buildPicker() {
        List<File> dirs = new ArrayList<>();
        int songs = 0;
        if (browsing == null) dirs = volumes();
        else {
            File[] all = browsing.listFiles();
            if (all != null) for (File f : all) {
                if (f.isDirectory()) {
                    if (!f.getName().startsWith(".")) dirs.add(f);
                } else if (MusicFiles.isAudio(f.getName())) songs++;
            }
            Collator tr = Collator.getInstance(new Locale("tr"));
            dirs.sort((x, y) -> tr.compare(x.getName(), y.getName()));
        }

        LinearLayout head = ui.column();
        head.addView(ui.text(isCar() ? "Şarkılar nereye kaydedilsin?" : "Hangi klasör eşitlensin?", 25, Ui.FG, true));
        TextView info = ui.text(isCar() ? "Yeni şarkılar bu klasöre eklenir." : "Alt klasörler de eşitlenir.", 16, Ui.MUTED, false);
        info.setPadding(0, ui.px(4), 0, 0);
        head.addView(info);

        LinearLayout here = ui.row();
        if (browsing != null) {
            ImageView back = ui.icon(R.drawable.ic_back, Ui.FG, ui.car ? 72 : 52);
            int pad = ui.px(ui.car ? 14 : 12);
            back.setPadding(pad, pad, pad, pad);
            back.setBackground(ui.surface(Ui.PANEL, 16));
            back.setContentDescription("Üst klasör");
            back.setOnClickListener(v -> goUp());
            back.setFocusable(true);
            here.addView(back);
        }
        LinearLayout names = ui.column();
        names.setPadding(ui.px(browsing == null ? 0 : 14), 0, 0, 0);
        TextView name = ui.text(browsing == null ? "Depolama seç" : label(browsing), 21, Ui.FG, true);
        name.setMaxLines(2);
        name.setEllipsize(TextUtils.TruncateAt.END);
        names.addView(name);
        if (browsing != null)
            names.addView(ui.text(dirs.size() + " klasör · " + songs + " şarkı", 15, Ui.MUTED, false));
        here.addView(names, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        head.addView(here, ui.fill(18));

        LinearLayout list = ui.column();
        for (File d : dirs)
            list.addView(ui.card(browsing == null ? R.drawable.ic_storage : R.drawable.ic_folder,
                    label(d), null, Ui.PANEL, v -> {
                        browsing = d;
                        show(PICKER);
                    }), ui.fill(8));
        if (dirs.isEmpty()) {
            TextView none = ui.text("Alt klasör yok. Bu klasörü seçebilirsin.", 16, Ui.MUTED, false);
            none.setPadding(ui.px(4), ui.px(20), 0, 0);
            list.addView(none);
        }
        ScrollView scroll = new ScrollView(this);
        scroll.addView(list);

        View pick = browsing == null ? null
                : ui.card(R.drawable.ic_check, "Bu klasörü seç", null, Ui.ACCENT, v -> pick());

        LinearLayout root = page(ui.wide);
        if (ui.wide) {
            if (pick != null) head.addView(pick, ui.fill(24));
            ScrollView left = new ScrollView(this);
            left.addView(head);
            root.setGravity(Gravity.TOP);
            root.addView(left, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1);
            lp.leftMargin = ui.px(24);
            root.addView(scroll, lp);
        } else {
            root.addView(head);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1);
            lp.topMargin = ui.px(10);
            root.addView(scroll, lp);
            if (pick != null) root.addView(pick, ui.fill(12));
        }
    }

    private void pick() {
        if (isCar() && !writable(browsing)) {
            Toast.makeText(this, "Bu klasöre yazılamıyor, başka bir klasör seç.", Toast.LENGTH_LONG).show();
            return;
        }
        prefs.edit().putString(SyncService.folderKey(isCar()), browsing.getAbsolutePath()).apply();
        SyncService.clear();
        show(HOME);
        if (isCar()) start();
    }

    /** Bazı ünitelerde USB belleğe yazma kapalıdır; bunu eşitlemeden önce anlamak gerekir. */
    private static boolean writable(File dir) {
        File probe = new File(dir, ".muzikesitle-" + System.nanoTime());
        try {
            return probe.createNewFile() && probe.delete();
        } catch (IOException e) {
            return false;
        }
    }

    // ---- 4. Ana ekran ----

    private void buildHome() {
        File folder = SyncService.folder(this);
        button = new SyncButton(this);
        button.setOnClickListener(v -> {
            if (SyncService.running)
                startService(new Intent(this, SyncService.class).setAction(SyncService.ACTION_STOP));
            else start();
        });
        title = ui.text("", 27, Ui.FG, true);
        detail = ui.text("", 17, Ui.MUTED, false);
        detail.setMinLines(2);
        detail.setMaxLines(3);
        detail.setEllipsize(TextUtils.TruncateAt.END);
        detail.setPadding(0, ui.px(6), 0, 0);

        LinearLayout folderCard = ui.card(R.drawable.ic_folder, folder.getName(), "", Ui.PANEL, v -> {
            if (!busy()) openPicker();
        });
        songCount = folderCard.findViewWithTag("sub");
        LinearLayout netCard = isCar()
                ? ui.card(R.drawable.ic_wifi, "Wi-Fi", "Telefonun hotspot'una bağlan", Ui.PANEL,
                        v -> openFirst(new Intent(Settings.ACTION_WIFI_SETTINGS)))
                : ui.card(R.drawable.ic_hotspot, "Hotspot", "Aç, araç buna bağlansın", Ui.PANEL,
                        v -> openHotspot());
        if (!isCar()) netCard.setOnLongClickListener(v -> {
            Hotspot.save(this, null);
            listHotspot();
            return true;
        });
        ImageView gear = ui.icon(R.drawable.ic_settings, Ui.FG, ui.car ? 68 : 48);
        int gearPad = ui.px(ui.car ? 13 : 11);
        gear.setPadding(gearPad, gearPad, gearPad, gearPad);
        gear.setBackground(ui.surface(Ui.PANEL, ui.car ? 34 : 24));
        gear.setContentDescription("Ayarlar");
        gear.setOnClickListener(v -> show(SETTINGS));
        gear.setFocusable(true);
        updateBadge = ui.text("", ui.car ? 17 : 14, Ui.GREEN, true);
        updateBadge.setPadding(ui.px(8), ui.px(8), ui.px(14), ui.px(8));
        updateBadge.setOnClickListener(v -> show(UPDATES));
        LinearLayout top = ui.row();
        top.addView(ui.text(ui.wide ? "" : "Müzik Eşitle", 18, Ui.MUTED, true),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        top.addView(updateBadge);
        top.addView(gear);

        LinearLayout root = page(ui.wide);
        if (ui.wide) {
            FrameLayout left = new FrameLayout(this);
            int size = Math.min(ui.px(340), Math.round(getResources().getDisplayMetrics().widthPixels * 0.42f));
            left.addView(button, new FrameLayout.LayoutParams(size, size, Gravity.CENTER));
            root.addView(left, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 45));
            LinearLayout right = ui.column();
            right.setGravity(Gravity.CENTER_VERTICAL);
            right.addView(title);
            right.addView(detail);
            right.addView(folderCard, ui.fill(16));
            right.addView(netCard, ui.fill(10));
            ScrollView s = new ScrollView(this);
            s.setFillViewport(true);
            s.addView(right);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 55);
            lp.leftMargin = ui.px(20);
            LinearLayout side = ui.column();
            side.addView(top);
            side.addView(s, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));
            root.addView(side, lp);
        } else {
            LinearLayout col = ui.column();
            col.setGravity(Gravity.CENTER_HORIZONTAL);
            col.addView(top, ui.fill(0));
            View gap1 = new View(this), gap2 = new View(this);
            col.addView(gap1, new LinearLayout.LayoutParams(1, 0, 1));
            LinearLayout.LayoutParams b = new LinearLayout.LayoutParams(ui.px(250), ui.px(250));
            b.topMargin = ui.px(16);
            col.addView(button, b);
            title.setGravity(Gravity.CENTER);
            detail.setGravity(Gravity.CENTER);
            col.addView(title, ui.fill(24));
            col.addView(detail, ui.fill(0));
            col.addView(gap2, new LinearLayout.LayoutParams(1, 0, 1));
            col.addView(folderCard, ui.fill(16));
            col.addView(netCard, ui.fill(10));
            ScrollView s = new ScrollView(this);
            s.setFillViewport(true);
            s.addView(col);
            root.addView(s, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));
        }
        wasRunning = SyncService.running;
        countSongs();
        handler.post(refresh);
    }

    private boolean busy() {
        if (SyncService.running) Toast.makeText(this, "Önce eşitlemeyi durdur.", Toast.LENGTH_SHORT).show();
        return SyncService.running;
    }

    private void countSongs() {
        final File folder = SyncService.folder(this);
        final TextView target = songCount;
        new Thread(() -> {
            String s;
            if (!folder.isDirectory()) s = "Klasör bulunamadı, yeniden seç";
            else try {
                s = MusicFiles.scan(folder).size() + " şarkı";
            } catch (IOException e) {
                s = "Klasör okunamadı";
            }
            final String text = s;
            handler.post(() -> target.setText(text));
        }).start();
    }

    // ---- Kişisel erişim noktası ----

    private void openHotspot() {
        ComponentName known = Hotspot.saved(this);
        if (known != null && launch(known)) return;
        for (Hotspot.Screen screen : Hotspot.candidates(this)) if (tryHotspot(screen.name)) return;
        Toast.makeText(this, "Ekran bulunamadı; hotspot'u telefonun ayarlarından aç.", Toast.LENGTH_LONG).show();
    }

    private boolean tryHotspot(ComponentName n) {
        if (!launch(n)) return false;
        hotspotOpened = n;
        hotspotTried.add(n);
        return true;
    }

    /** Uygun olabilecek bütün ayar ekranlarını gösterir; denenenler işaretlidir. */
    private void listHotspot() {
        final List<Hotspot.Screen> all = Hotspot.candidates(this);
        String[] items = new String[all.size()];
        for (int k = 0; k < items.length; k++)
            items[k] = (hotspotTried.contains(all.get(k).name) ? "✗ " : "") + all.get(k);
        new AlertDialog.Builder(this).setTitle("Hangi ekranı açayım?")
                .setItems(items, (d, w) -> {
                    if (!tryHotspot(all.get(w).name))
                        Toast.makeText(this, "Bu ekran açılamadı, başka birini seç.", Toast.LENGTH_LONG).show();
                })
                .setNegativeButton("Vazgeç", null).show();
    }

    private boolean launch(ComponentName n) {
        try {
            startActivity(new Intent().setComponent(n));
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            return false;
        }
    }

    /** Ayarlardan dönünce bir kez sorar; doğru ekran bundan sonra hep açılır. */
    private void askHotspot() {
        final ComponentName opened = hotspotOpened;
        hotspotOpened = null;
        new AlertDialog.Builder(this).setTitle("Doğru ekran açıldı mı?")
                .setMessage("Hotspot'u açıp kapattığın ekran geldiyse bundan sonra hep o açılacak.")
                .setPositiveButton("Evet", (d, w) -> Hotspot.save(this, opened))
                .setNegativeButton("Hayır, listeden seç", (d, w) -> listHotspot()).show();
    }

    // ---- Ayarlar ----

    /** Geri düğmeli başlık. */
    private LinearLayout header(String text, Runnable back) {
        LinearLayout h = ui.row();
        ImageView b = ui.icon(R.drawable.ic_back, Ui.FG, ui.car ? 68 : 48);
        int pad = ui.px(ui.car ? 14 : 11);
        b.setPadding(pad, pad, pad, pad);
        b.setBackground(ui.surface(Ui.PANEL, 16));
        b.setContentDescription("Geri");
        b.setOnClickListener(v -> back.run());
        b.setFocusable(true);
        h.addView(b);
        TextView t = ui.text(text, 25, Ui.FG, true);
        t.setPadding(ui.px(16), 0, 0, 0);
        h.addView(t, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        return h;
    }

    private void section(LinearLayout parent, String text) {
        TextView t = ui.text(text, 16, Ui.MUTED, true);
        t.setPadding(ui.px(4), ui.px(18), 0, 0);
        parent.addView(t);
    }

    private void buildSettings() {
        final Prefs p = new Prefs(this);
        final Options o = p.get();
        LinearLayout sync = ui.column(), app = ui.column();

        section(sync, "Şarkı iki tarafta da varsa");
        priority(sync, p, Options.KEEP, "Araçtakini koru", "Hiçbir şey değişmez");
        priority(sync, p, Options.HIGH, "Yüksek kalite", "FLAC, WAV gelir; araçtaki düşük kaliteli silinir");
        priority(sync, p, Options.SMALL, "Düşük boyut", "MP3 gelir; araçtaki büyük dosya silinir");
        section(sync, "Eşitlerken");
        sync.addView(ui.toggle("Önce listeyi göster", "Şarkıları araç ekranında sen onaylarsın", o.preview,
                v -> { p.change(o.priority, !o.preview, o.extras); show(SETTINGS); }), ui.fill(8));
        sync.addView(ui.toggle("Çalma listesi, söz ve kapak", "M3U, LRC ve albüm kapağı da kopyalanır", o.extras,
                v -> { p.change(o.priority, o.preview, !o.extras); show(SETTINGS); }), ui.fill(8));
        TextView shared = ui.text("Bu ayarlar bağlanınca diğer cihaza da geçer.", 14, Ui.MUTED, false);
        shared.setPadding(ui.px(4), ui.px(8), 0, 0);
        sync.addView(shared);

        section(app, "Uygulama");
        app.addView(ui.card(R.drawable.ic_history, "Son eşitlemeler", "Eklenenler ve hatalar", Ui.PANEL,
                v -> show(HISTORY)), ui.fill(8));
        app.addView(ui.card(R.drawable.ic_update, "Uygulama güncellemeleri", Updater.state == Updater.AVAILABLE
                ? "Yeni sürüm hazır: " + Updater.version : "Sürüm " + Updater.installed(this).versionName, Ui.PANEL,
                v -> show(UPDATES)), ui.fill(8));
        int declined = p.declined().size();
        if (isCar() && declined > 0)
            app.addView(ui.card(R.drawable.ic_sync, "Seçilmeyen şarkılar", declined + " şarkı · yeniden sorulsun", Ui.PANEL, v -> {
                p.clearDeclined();
                show(SETTINGS);
            }), ui.fill(8));
        if (!isCar())
            app.addView(ui.card(R.drawable.ic_hotspot, "Hotspot ekranını seç", "Yanlış ekran açılıyorsa", Ui.PANEL, v -> {
                Hotspot.save(this, null);
                listHotspot();
            }), ui.fill(8));
        app.addView(ui.card(isCar() ? R.drawable.ic_car : R.drawable.ic_phone, isCar() ? "Araç multimedyası" : "Telefon",
                "Cihaz türünü değiştir", Ui.PANEL, v -> { if (!busy()) show(ROLE); }), ui.fill(8));

        LinearLayout root = page(false);
        root.addView(header("Ayarlar", () -> show(HOME)));
        ScrollView s = new ScrollView(this);
        LinearLayout body = ui.wide ? ui.row() : ui.column();
        if (ui.wide) {
            body.setGravity(Gravity.TOP);
            body.addView(sync, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1);
            lp.leftMargin = ui.px(20);
            body.addView(app, lp);
        } else {
            body.addView(sync);
            body.addView(app);
        }
        s.addView(body);
        s.setTag("scroll");
        root.addView(s, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));
        final int y = settingsScroll;
        s.post(() -> s.scrollTo(0, y));
        s.setOnScrollChangeListener((v, x, now, ox, old) -> settingsScroll = now);
    }

    private int settingsScroll;

    private void priority(LinearLayout parent, Prefs p, int value, String title, String sub) {
        Options o = p.get();
        parent.addView(ui.choice(title, sub, o.priority == value, v -> {
            p.change(value, o.preview, o.extras);
            show(SETTINGS);
        }), ui.fill(8));
    }

    // ---- Önizleme ----

    private void buildPreview() {
        final Plan plan = SyncService.preview;
        if (plan == null) {
            show(HOME);
            return;
        }
        if (checkedPlan != plan) {
            checkedPlan = plan;
            checked = new HashSet<>();
            Set<String> declined = new Prefs(this).declined();
            for (Plan.Item i : plan.items) if (!declined.contains(i.id())) checked.add(i);
        }
        final List<Plan.Item> items = new ArrayList<>();
        int changes = 0;
        for (Plan.Item i : plan.items) if (!i.replaces.isEmpty()) {
            items.add(i);
            changes++;
        }
        for (Plan.Item i : plan.items) if (i.replaces.isEmpty()) items.add(i);

        int fresh = items.size() - changes;
        LinearLayout head = ui.column();
        head.addView(header(fresh == 0 ? changes + " şarkı değişecek" : fresh + " yeni şarkı", this::cancelPreview));
        TextView info = ui.text((fresh > 0 && changes > 0 ? changes + " şarkı da değişecek. " : "")
                + (changes > 0 ? "Değişenlerin araçtaki eski dosyası silinir. " : "")
                + "İstemediğinin işaretini kaldır.", 16, Ui.MUTED, false);
        info.setPadding(ui.px(4), ui.px(12), 0, 0);
        head.addView(info);

        final LinearLayout go = ui.card(R.drawable.ic_check, "", "", Ui.ACCENT, v -> {
            SyncService.choice = new HashSet<>(checked);
            SyncService.title = "Başlıyor";
            SyncService.detail = "";
            show(HOME);
        });
        final LinearLayout all = ui.card(R.drawable.ic_check, "", null, Ui.PANEL, null);
        final TextView goTitle = go.findViewWithTag("title"), goSub = go.findViewWithTag("sub"), allTitle = all.findViewWithTag("title");
        final ListView list = new ListView(this);
        list.setDivider(null);
        list.setDividerHeight(ui.px(8));
        final Runnable totals = () -> {
            long size = 0;
            for (Plan.Item i : checked) size += i.song.size;
            goTitle.setText(checked.isEmpty() ? "Hiçbirini kopyalama" : checked.size() + " şarkıyı kopyala");
            goSub.setText(checked.isEmpty() ? "Seçili şarkı yok" : Speed.size(size));
            allTitle.setText(checked.size() == items.size() ? "Hiçbiri" : "Tümü");
        };
        final BaseAdapter adapter = new BaseAdapter() {
            @Override public int getCount() { return items.size(); }
            @Override public Object getItem(int i) { return items.get(i); }
            @Override public long getItemId(int i) { return i; }
            @Override public View getView(int i, View old, ViewGroup parent) {
                Plan.Item item = items.get(i);
                View v = old != null ? old : ui.choice("", "", false, null);
                ui.setChoice(v, item.song.title.isEmpty() ? item.song.path.substring(item.song.path.lastIndexOf('/') + 1) : item.song.title,
                        describe(item), checked.contains(item));
                return v;
            }
        };
        list.setAdapter(adapter);
        list.setSelector(android.R.color.transparent);
        list.setOnItemClickListener((parent, v, i, id) -> {
            Plan.Item item = items.get(i);
            if (!checked.remove(item)) checked.add(item);
            totals.run();
            adapter.notifyDataSetChanged();
        });
        all.setOnClickListener(v -> {
            if (checked.size() == items.size()) checked.clear();
            else checked.addAll(items);
            totals.run();
            adapter.notifyDataSetChanged();
        });
        totals.run();

        LinearLayout root = page(ui.wide);
        if (ui.wide) {
            head.addView(go, ui.fill(18));
            head.addView(all, ui.fill(10));
            root.setGravity(Gravity.TOP);
            ScrollView left = new ScrollView(this);
            left.addView(head);
            root.addView(left, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 45));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 55);
            lp.leftMargin = ui.px(20);
            root.addView(list, lp);
        } else {
            root.addView(head);
            root.addView(all, ui.fill(12));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1);
            lp.topMargin = ui.px(8);
            root.addView(list, lp);
            root.addView(go, ui.fill(12));
        }
        handler.post(refresh);
    }

    private static String describe(Plan.Item i) {
        StringBuilder b = new StringBuilder(i.replaces.isEmpty() ? "" : "Değişecek: ");
        for (MusicFiles.Entry e : i.replaces)
            b.append(Plan.ext(e).toUpperCase(Locale.ROOT)).append(' ').append(Speed.size(e.size)).append(" → ");
        b.append(Plan.ext(i.song).toUpperCase(Locale.ROOT)).append(' ').append(Speed.size(i.song.size));
        if (!i.song.artist.isEmpty()) b.append(" · ").append(i.song.artist);
        return b.toString();
    }

    private void cancelPreview() {
        startService(new Intent(this, SyncService.class).setAction(SyncService.ACTION_STOP));
        SyncService.preview = null;
        show(HOME);
    }

    // ---- Son eşitlemeler ----

    private void buildHistory() {
        LinearLayout root = page(false);
        root.addView(header("Son eşitlemeler", () -> show(SETTINGS)));
        LinearLayout list = ui.column();
        List<Report> reports = new Prefs(this).reports();
        if (reports.isEmpty()) section(list, "Henüz kayıt yok. İlk eşitlemeden sonra burada görünür.");
        for (Report r : reports) {
            String when = new SimpleDateFormat("d MMMM, HH:mm", new Locale("tr")).format(new Date(r.time));
            LinearLayout box = ui.column();
            box.setBackground(ui.surface(Ui.PANEL, 18));
            box.setPadding(ui.px(18), ui.px(14), ui.px(18), ui.px(14));
            box.addView(ui.text(when, ui.car ? 21 : 17, Ui.FG, true));
            List<String> sum = new ArrayList<>();
            if (!r.added.isEmpty()) sum.add(r.added.size() + " eklendi");
            if (!r.replaced.isEmpty()) sum.add(r.replaced.size() + " değişti");
            if (!r.failed.isEmpty()) sum.add(r.failed.size() + " kopyalanamadı");
            if (r.extras > 0) sum.add(r.extras + " ek dosya");
            if (sum.isEmpty()) sum.add("Yeni şarkı yoktu");
            box.addView(ui.text(TextUtils.join(" · ", sum), ui.car ? 17 : 14, Ui.MUTED, false));
            if (!r.note.isEmpty()) box.addView(ui.text("Yarıda kaldı: " + r.note, ui.car ? 17 : 14, Ui.ACCENT_SOFT, false));
            if (r.copied() + r.failed.size() > 0) box.setOnClickListener(v -> {
                if (box.findViewWithTag("ayrinti") != null) box.removeView(box.findViewWithTag("ayrinti"));
                else box.addView(details(r));
            });
            box.setFocusable(true);
            list.addView(box, ui.fill(10));
        }
        ScrollView s = new ScrollView(this);
        s.addView(list);
        root.addView(s, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));
    }

    private View details(Report r) {
        LinearLayout d = ui.column();
        d.setTag("ayrinti");
        lines(d, "Kopyalanamayanlar", r.failed);
        lines(d, "Eklenenler", r.added);
        lines(d, "Değişenler", r.replaced);
        return d;
    }

    private void lines(LinearLayout parent, String title, List<String> items) {
        if (items.isEmpty()) return;
        section(parent, title);
        StringBuilder b = new StringBuilder();
        int n = Math.min(items.size(), 300);
        for (int i = 0; i < n; i++) {
            String[] x = items.get(i).split("\n", 2);
            b.append(i == 0 ? "" : "\n").append("• ").append(x[0].substring(x[0].lastIndexOf('/') + 1));
            if (x.length > 1) b.append("\n   ").append(x[1]);
        }
        if (items.size() > n) b.append("\n… ve ").append(items.size() - n).append(" dosya daha");
        TextView t = ui.text(b.toString(), ui.car ? 17 : 15, Ui.FG, false);
        t.setPadding(ui.px(4), ui.px(6), 0, 0);
        parent.addView(t);
    }

    // ---- 5. Uygulama güncellemeleri ----

    private void buildUpdates() {
        LinearLayout box = centered();
        LinearLayout holder = ui.column();
        holder.setGravity(Gravity.CENTER);
        holder.addView(ui.icon(R.drawable.ic_update, Ui.ACCENT, 84));
        box.addView(holder, ui.fill(0));
        updateTitle = center(ui.text("", 27, Ui.FG, true));
        updateDetail = center(ui.text("", 17, Ui.MUTED, false));
        box.addView(updateTitle);
        box.addView(updateDetail);
        updateAction = ui.column();
        box.addView(updateAction, ui.fill(20));
        box.addView(ui.card(R.drawable.ic_back, "Geri", null, Ui.PANEL, v -> show(SETTINGS)), ui.fill(10));
        shownUpdate = -1;
        if (Updater.state == Updater.IDLE || Updater.state == Updater.ERROR || Updater.state == Updater.CURRENT)
            Updater.check(this, false);
        handler.post(refresh);
    }

    private void renderUpdates() {
        int s = Updater.state;
        String current = "Kurulu sürüm: " + Updater.installed(this).versionName;
        set(updateTitle, s == Updater.AVAILABLE ? "Yeni sürüm hazır: " + Updater.version
                : s == Updater.DOWNLOADING ? "İndiriliyor: %" + Updater.percent
                : s == Updater.INSTALLING ? "Kurulum açılıyor"
                : s == Updater.CURRENT ? "Uygulama güncel"
                : s == Updater.ERROR ? "Güncelleme yapılamadı" : "Denetleniyor…");
        set(updateDetail, s == Updater.AVAILABLE && !Updater.notes.isEmpty() ? Updater.notes + "\n" + current
                : s == Updater.INSTALLING ? "Açılan pencerede kurulumu onayla."
                : s == Updater.ERROR ? Updater.error + "\n" + current : current);
        if (s == shownUpdate) return;
        shownUpdate = s;
        updateAction.removeAllViews();
        if (s == Updater.AVAILABLE || s == Updater.INSTALLING)
            updateAction.addView(ui.card(R.drawable.ic_update, "İndir ve kur", null, Ui.ACCENT, v -> update()), ui.fill(0));
        else if (s == Updater.CURRENT || s == Updater.ERROR)
            updateAction.addView(ui.card(R.drawable.ic_sync, "Yeniden denetle", null, Ui.ACCENT,
                    v -> Updater.check(this, false)), ui.fill(0));
    }

    private void update() {
        if (busy()) return;
        if (!getPackageManager().canRequestPackageInstalls()) {
            Intent i = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.fromParts("package", getPackageName(), null));
            if (i.resolveActivity(getPackageManager()) != null) {
                Toast.makeText(this, "Önce bu izni aç, sonra geri dönüp yeniden dokun.", Toast.LENGTH_LONG).show();
                openFirst(i);
                return;
            }
        }
        Updater.download(this);
    }

    private void render() {
        if (updateTitle != null) renderUpdates();
        if (screen == PREVIEW && SyncService.preview != checkedPlan) {
            show(SyncService.preview == null ? HOME : PREVIEW);
            return;
        }
        if (button == null) return;
        if (SyncService.preview != null && SyncService.choice == null && isCar()) {
            show(PREVIEW);
            return;
        }
        set(updateBadge, Updater.state == Updater.AVAILABLE ? "Yeni sürüm: " + Updater.version : "");
        boolean running = SyncService.running, idle = SyncService.title.isEmpty();
        set(title, idle ? "Hazır" : SyncService.title);
        set(detail, !idle ? SyncService.detail
                : isCar() ? "Araçta olmayan şarkılar telefondan kopyalanır."
                : "Hotspot'u aç, aracı ona bağla, sonra EŞİTLE'ye dokun.");
        button.setState(running, SyncService.success, SyncService.percent);
        if (wasRunning && !running) countSongs();
        if (running) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        wasRunning = running;
    }

    private static void set(TextView v, String s) {
        if (!s.contentEquals(v.getText())) v.setText(s);
    }

    private void start() {
        if (!hasPermission()) {
            show(PERMISSION);
            return;
        }
        startForegroundService(new Intent(this, SyncService.class).putExtra(SyncService.EXTRA_CAR, isCar()));
    }

    // ---- Ortak ----

    private void openFirst(Intent... options) {
        for (Intent i : options) {
            try {
                startActivity(i);
                return;
            } catch (ActivityNotFoundException | SecurityException ignored) { }
        }
        Toast.makeText(this, "Ayar ekranı açılamadı; cihaz ayarlarından aç.", Toast.LENGTH_LONG).show();
    }

    private LinearLayout page(boolean horizontal) {
        LinearLayout root = horizontal ? ui.row() : ui.column();
        root.setPadding(ui.px(20), ui.px(16), ui.px(20), ui.px(16));
        FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundColor(Ui.BG);
        frame.setFitsSystemWindows(true);
        frame.addView(root, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        setContentView(frame);
        return root;
    }

    private LinearLayout centered() {
        LinearLayout root = page(false);
        LinearLayout box = ui.column();
        box.setGravity(Gravity.CENTER);
        ScrollView s = new ScrollView(this);
        s.setFillViewport(true);
        s.addView(box);
        root.addView(s, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));
        return box;
    }

    private TextView center(TextView t) {
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, ui.px(6), 0, 0);
        t.setLayoutParams(ui.fill(0));
        return t;
    }

    @Override
    public void onBackPressed() {
        if (screen == UPDATES || screen == HISTORY) {
            show(SETTINGS);
            return;
        }
        if (screen == SETTINGS) {
            show(HOME);
            return;
        }
        if (screen == PREVIEW) {
            cancelPreview();
            return;
        }
        if (screen == PICKER) {
            if (goUp()) return;
            if (SyncService.folder(this) != null) {
                show(HOME);
                return;
            }
        }
        super.onBackPressed();
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (hotspotOpened != null) askHotspot();
        if (screen == PERMISSION && hasPermission()) next(); // izin ayarlardan verilmiş olabilir
        if (button != null || updateTitle != null) {
            handler.removeCallbacks(refresh);
            handler.post(refresh);
        }
    }

    @Override
    protected void onStop() {
        handler.removeCallbacks(refresh);
        super.onStop();
    }
}
