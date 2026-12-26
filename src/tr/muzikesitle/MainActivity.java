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
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.IOException;
import java.text.Collator;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import tr.muzikesitle.core.MusicFiles;

public class MainActivity extends Activity {
    private static final int ROLE = 0, PERMISSION = 1, PICKER = 2, HOME = 3, UPDATES = 4;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private SharedPreferences prefs;
    private Ui ui;
    private int screen;
    private File browsing; // klasör seçiminde açık olan yer; null ise depolama listesi

    private SyncButton button;
    private TextView title, detail, songCount;
    private boolean wasRunning;

    private LinearLayout updateCard;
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
        updateCard = ui.card(R.drawable.ic_update, "Uygulama güncellemeleri", "", Ui.PANEL, v -> show(UPDATES));

        TextView role = ui.text(isCar() ? "Araç multimedyası · değiştir" : "Telefon · değiştir", 14, Ui.MUTED, false);
        role.setGravity(Gravity.CENTER);
        role.setPadding(ui.px(12), ui.px(14), ui.px(12), ui.px(14));
        role.setOnClickListener(v -> { if (!busy()) show(ROLE); });

        LinearLayout root = page(ui.wide);
        if (ui.wide) {
            FrameLayout left = new FrameLayout(this);
            int size = Math.min(ui.px(340), Math.round(getResources().getDisplayMetrics().widthPixels * 0.42f));
            left.addView(button, new FrameLayout.LayoutParams(size, size, Gravity.CENTER));
            left.addView(role, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));
            root.addView(left, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 45));
            LinearLayout right = ui.column();
            right.setGravity(Gravity.CENTER_VERTICAL);
            right.addView(title);
            right.addView(detail);
            right.addView(folderCard, ui.fill(12));
            right.addView(netCard, ui.fill(8));
            right.addView(updateCard, ui.fill(8));
            ScrollView s = new ScrollView(this);
            s.setFillViewport(true);
            s.addView(right);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 55);
            lp.leftMargin = ui.px(20);
            root.addView(s, lp);
        } else {
            LinearLayout col = ui.column();
            col.setGravity(Gravity.CENTER_HORIZONTAL);
            col.addView(center(ui.text("Müzik Eşitle", 18, Ui.MUTED, true)));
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
            col.addView(updateCard, ui.fill(10));
            col.addView(role, ui.fill(4));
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
        box.addView(ui.card(R.drawable.ic_back, "Geri", null, Ui.PANEL, v -> show(HOME)), ui.fill(10));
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
        if (button == null) return;
        boolean fresh = Updater.state == Updater.AVAILABLE;
        TextView sub = updateCard.findViewWithTag("sub");
        set(sub, fresh ? "Yeni sürüm hazır: " + Updater.version : "Sürüm " + Updater.installed(this).versionName);
        sub.setTextColor(fresh ? Ui.GREEN : Ui.MUTED);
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
        if (screen == UPDATES) {
            show(HOME);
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
