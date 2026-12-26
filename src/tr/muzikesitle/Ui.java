package tr.muzikesitle;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Renkler ve ortak görünüm parçaları. Araçta her şey ekran boyutuna göre büyütülür. */
final class Ui {
    static final int BG = Color.rgb(13, 15, 18), PANEL = Color.rgb(27, 31, 38), PANEL_2 = Color.rgb(44, 50, 60),
            FG = Color.rgb(244, 244, 242), MUTED = Color.rgb(168, 174, 184),
            ACCENT = Color.rgb(214, 38, 60), ACCENT_DARK = Color.rgb(146, 18, 38), GREEN = Color.rgb(72, 187, 120);

    final Activity a;
    final boolean car;
    final boolean wide;
    private final float unit;

    Ui(Activity a, boolean car) {
        this.a = a;
        this.car = car;
        Configuration c = a.getResources().getConfiguration();
        wide = c.screenWidthDp > c.screenHeightDp;
        float scale = 1;
        if (car) {
            // Ünitelerin bildirdiği yoğunluk güvenilir değil; ölçü ekranın kendisinden alınır.
            float shortSide = Math.min(c.screenWidthDp, c.screenHeightDp), longSide = Math.max(c.screenWidthDp, c.screenHeightDp);
            scale = Math.max(0.7f, Math.min(2.6f, Math.min(shortSide / 430f, longSide / 760f)));
        }
        unit = a.getResources().getDisplayMetrics().density * scale;
    }

    int px(float v) {
        return Math.round(v * unit);
    }

    TextView text(String s, float size, int color, boolean bold) {
        TextView t = new TextView(a);
        t.setText(s);
        // Araçta ölçü ekrana bağlı; telefonda kullanıcının yazı boyutu ayarına uyulur.
        if (car) t.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * unit);
        else t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    ImageView icon(int res, int tint, float size) {
        ImageView v = new ImageView(a);
        v.setImageResource(res);
        v.setImageTintList(ColorStateList.valueOf(tint));
        v.setLayoutParams(new LinearLayout.LayoutParams(px(size), px(size)));
        return v;
    }

    RippleDrawable surface(int color, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(px(radius));
        return new RippleDrawable(ColorStateList.valueOf(Color.argb(60, 255, 255, 255)), g, null);
    }

    LinearLayout column() {
        LinearLayout l = new LinearLayout(a);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    LinearLayout row() {
        LinearLayout l = new LinearLayout(a);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    /** Simge + başlık + açıklama içeren dokunulabilir kart. */
    LinearLayout card(int iconRes, String title, String sub, int color, View.OnClickListener click) {
        LinearLayout r = row();
        r.setBackground(surface(color, 18));
        r.setMinimumHeight(px(car ? 90 : 76));
        r.setPadding(px(18), px(12), px(14), px(12));
        r.addView(icon(iconRes, color == ACCENT ? FG : ACCENT, car ? 62 : 32));
        LinearLayout texts = column();
        texts.setPadding(px(16), 0, px(8), 0);
        TextView t = text(title, car ? (title.length() > 20 ? 18 : 23) : 17, FG, true);
        t.setMaxLines(1);
        t.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(t);
        if (sub != null) {
            TextView s = text(sub, car ? 17 : 14, color == ACCENT ? FG : MUTED, false);
            s.setMaxLines(1);
            s.setEllipsize(TextUtils.TruncateAt.MIDDLE);
            s.setTag("sub");
            texts.addView(s);
        }
        r.addView(texts, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        if (color != ACCENT) r.addView(icon(R.drawable.ic_chevron, MUTED, car ? 40 : 24));
        r.setOnClickListener(click);
        r.setFocusable(true);
        return r;
    }

    LinearLayout.LayoutParams fill(float top) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = px(top);
        return lp;
    }
}
