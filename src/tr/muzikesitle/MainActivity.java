package tr.muzikesitle;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

public class MainActivity extends Activity {
    private static final int BG = Color.rgb(16, 18, 22), FG = Color.rgb(240, 240, 238),
            MUTED = Color.rgb(165, 170, 178), RED = Color.rgb(176, 28, 46), PANEL = Color.rgb(38, 42, 50);

    private final Handler handler = new Handler(Looper.getMainLooper());
    private SharedPreferences prefs;
    private TextView title, detail;
    private ProgressBar bar;
    private Button main;

    private final Runnable refresh = new Runnable() {
        @Override public void run() {
            render();
            handler.postDelayed(this, 300);
        }
    };

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        prefs = getSharedPreferences("ayar", MODE_PRIVATE);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        if (!prefs.contains("car")) {
            showRoleChoice();
            return;
        }
        showMain();
        // Araçta uygulamayı açmak yeterli: telefonu beklemeye kendisi başlar.
        if (saved == null && isCar() && !SyncService.running) start();
    }

    private boolean isCar() {
        return prefs.getBoolean("car", false);
    }

    private void showRoleChoice() {
        handler.removeCallbacks(refresh);
        main = null;
        LinearLayout box = page();
        box.addView(text("Bu cihaz hangisi?", 30, FG, true));
        box.addView(text("Müzikler telefondan araca kopyalanır.", 18, MUTED, false));
        box.addView(button("TELEFONUM", RED, v -> choose(false)));
        box.addView(button("ARAÇ MULTİMEDYASI", PANEL, v -> choose(true)));
    }

    private void choose(boolean car) {
        prefs.edit().putBoolean("car", car).apply();
        SyncService.title = "";
        SyncService.detail = "";
        SyncService.percent = -1;
        showMain();
        if (!hasPermission()) askPermission();
        else if (car) start();
    }

    private void showMain() {
        LinearLayout box = page();
        title = text("", 30, FG, true);
        detail = text("", 18, MUTED, false);
        detail.setMinLines(2);
        bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        bar.setProgressTintList(ColorStateList.valueOf(RED));
        bar.setIndeterminateTintList(ColorStateList.valueOf(RED));
        box.addView(title);
        box.addView(detail);
        box.addView(bar, new LinearLayout.LayoutParams(dp(480), dp(28)));
        main = button("", RED, v -> {
            if (SyncService.running)
                startService(new Intent(this, SyncService.class).setAction(SyncService.ACTION_STOP));
            else start();
        });
        box.addView(main);
        box.addView(isCar() ? button("WI-FI AYARLARI", PANEL, v -> openFirst(new Intent(Settings.ACTION_WIFI_SETTINGS)))
                : button("HOTSPOT AYARLARI", PANEL, v -> openFirst(
                        new Intent("android.settings.TETHER_SETTINGS"),
                        new Intent().setClassName("com.android.settings", "com.android.settings.TetherSettings"),
                        new Intent(Settings.ACTION_WIRELESS_SETTINGS))));
        TextView role = text(isCar() ? "Bu cihaz: Araç (değiştir)" : "Bu cihaz: Telefon (değiştir)", 15, MUTED, false);
        role.setPadding(dp(16), dp(16), dp(16), dp(16));
        role.setOnClickListener(v -> { if (!SyncService.running) showRoleChoice(); });
        box.addView(role);
        handler.removeCallbacks(refresh);
        handler.post(refresh);
    }

    private void render() {
        if (main == null) return;
        boolean idle = SyncService.title.isEmpty();
        set(title, idle ? "Hazır" : SyncService.title);
        set(detail, !idle ? SyncService.detail
                : isCar() ? "Araçta olmayan şarkılar telefondan kopyalanır."
                : "Hotspot'u aç, aracı ona bağla, sonra EŞİTLE'ye dokun.");
        int p = SyncService.percent;
        bar.setVisibility(p == -1 ? View.INVISIBLE : View.VISIBLE);
        bar.setIndeterminate(p == -2);
        if (p >= 0) bar.setProgress(p);
        set(main, SyncService.running ? "DURDUR" : "EŞİTLE");
    }

    private static void set(TextView v, String s) {
        if (!s.contentEquals(v.getText())) v.setText(s);
    }

    private void start() {
        if (!hasPermission()) {
            askPermission();
            return;
        }
        startForegroundService(new Intent(this, SyncService.class).putExtra(SyncService.EXTRA_CAR, isCar()));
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
        if (hasPermission()) {
            SyncService.title = "";
            if (isCar()) start();
            return;
        }
        SyncService.title = "İzin gerekli";
        SyncService.detail = "Music klasörüne erişmek için depolama iznini ver.";
        if (!shouldShowRequestPermissionRationale(names[0]))
            openFirst(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", getPackageName(), null)));
    }

    private void openFirst(Intent... options) {
        for (Intent i : options) {
            try {
                startActivity(i);
                return;
            } catch (ActivityNotFoundException | SecurityException ignored) { }
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (main != null) {
            handler.removeCallbacks(refresh);
            handler.post(refresh);
        }
    }

    @Override
    protected void onStop() {
        handler.removeCallbacks(refresh);
        super.onStop();
    }

    // ---- Görünüm yardımcıları ----

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private LinearLayout page() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(24), dp(16), dp(24), dp(16));
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setFitsSystemWindows(true);
        scroll.setBackgroundColor(BG);
        scroll.addView(box, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);
        return box;
    }

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(6), 0, dp(6));
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private Button button(String s, int color, View.OnClickListener click) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(22);
        b.setTextColor(FG);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(14));
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(Color.argb(70, 255, 255, 255)), shape, null));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(320), dp(76));
        lp.topMargin = dp(14);
        b.setLayoutParams(lp);
        b.setOnClickListener(click);
        return b;
    }
}
