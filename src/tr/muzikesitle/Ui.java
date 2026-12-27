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
            ACCENT = Color.rgb(214, 38, 60), ACCENT_DARK = Color.rgb(146, 18, 38), GREEN = Color.rgb(72, 187, 120),
            ACCENT_SOFT = Color.rgb(255, 128, 142), RED_DOT = Color.rgb(255, 69, 78), GRAY_DOT = Color.rgb(130, 137, 148);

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
        TextView t = text(title, car ? (title.length() > 20 ? 16 : 23) : 17, FG, true);
        t.setMaxLines(1);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setTag("title");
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

    /** Durum bildiren kart: başlığın yanında renkli daire, sağda isteğe bağlı düğme. Düğmesi yoksa dokunulmaz. */
    LinearLayout status(int iconRes, String title, String action, View.OnClickListener click) {
        LinearLayout r = card(iconRes, title, "", PANEL, click);
        r.removeViewAt(r.getChildCount() - 1);
        TextView t = r.findViewWithTag("title"), s = r.findViewWithTag("sub");
        t.setCompoundDrawablePadding(px(10));
        t.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        s.setMaxLines(2);
        s.setEllipsize(TextUtils.TruncateAt.END);
        if (action == null) {
            r.setClickable(false);
            r.setFocusable(false);
            return r;
        }
        TextView b = text(action, car ? 17 : 14, FG, true);
        b.setPadding(px(car ? 18 : 14), px(car ? 12 : 8), px(car ? 18 : 14), px(car ? 12 : 8));
        GradientDrawable g = new GradientDrawable();
        g.setColor(PANEL_2);
        g.setCornerRadius(px(24));
        b.setBackground(g);
        r.addView(b);
        return r;
    }

    void setStatus(View card, int dotColor, String sub) {
        TextView t = card.findViewWithTag("title"), s = card.findViewWithTag("sub");
        if (!sub.contentEquals(s.getText())) s.setText(sub);
        if (Integer.valueOf(dotColor).equals(card.getTag())) return;
        card.setTag(dotColor);
        GradientDrawable dot = new GradientDrawable();
        dot.setShape(GradientDrawable.OVAL);
        dot.setColor(dotColor);
        dot.setSize(px(car ? 14 : 10), px(car ? 14 : 10));
        t.setCompoundDrawablesWithIntrinsicBounds(null, null, dot, null);
    }

    /** İşaretlenebilir satır. */
    LinearLayout choice(String title, String sub, boolean on, View.OnClickListener click) {
        LinearLayout r = row();
        r.setMinimumHeight(px(car ? 84 : 68));
        r.setPadding(px(16), px(10), px(16), px(10));
        ImageView mark = icon(R.drawable.ic_check, FG, car ? 42 : 28);
        int pad = px(car ? 8 : 5);
        mark.setPadding(pad, pad, pad, pad);
        mark.setTag("mark");
        r.addView(mark);
        LinearLayout texts = column();
        texts.setPadding(px(16), 0, 0, 0);
        TextView t = text("", car ? 21 : 17, FG, true), s = text("", car ? 16 : 14, MUTED, false);
        t.setTag("title");
        t.setMaxLines(1);
        t.setEllipsize(TextUtils.TruncateAt.END);
        s.setTag("sub");
        s.setMaxLines(2);
        s.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(t);
        texts.addView(s);
        r.addView(texts, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        setChoice(r, title, sub, on);
        if (click != null) {
            r.setOnClickListener(click);
            r.setFocusable(true);
        }
        return r;
    }

    void setChoice(View r, String title, String sub, boolean on) {
        GradientDrawable box = new GradientDrawable();
        box.setColor(PANEL);
        box.setCornerRadius(px(18));
        if (on) box.setStroke(px(2), ACCENT);
        r.setBackground(new RippleDrawable(ColorStateList.valueOf(Color.argb(60, 255, 255, 255)), box, null));
        ImageView mark = r.findViewWithTag("mark");
        GradientDrawable dot = new GradientDrawable();
        dot.setShape(GradientDrawable.OVAL);
        dot.setColor(on ? ACCENT : Color.TRANSPARENT);
        dot.setStroke(px(2), on ? ACCENT : MUTED);
        mark.setBackground(dot);
        mark.setImageAlpha(on ? 255 : 0);
        ((TextView) r.findViewWithTag("title")).setText(title);
        TextView s = r.findViewWithTag("sub");
        s.setText(sub);
        s.setVisibility(sub.isEmpty() ? View.GONE : View.VISIBLE);
        r.setSelected(on);
    }

    LinearLayout toggle(String title, String sub, boolean on, View.OnClickListener click) {
        return choice(title, sub, on, click);
    }

    LinearLayout.LayoutParams fill(float top) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = px(top);
        return lp;
    }
}
