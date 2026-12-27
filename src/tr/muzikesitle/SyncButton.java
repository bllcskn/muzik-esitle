package tr.muzikesitle;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.View;

/** Ortadaki büyük düğme: çevresindeki halka ilerlemeyi gösterir. */
class SyncButton extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();
    private final Drawable sync, check;
    private boolean running, success;
    private int percent = -1;
    private final String syncText, stopText;

    SyncButton(Context c) {
        super(c);
        syncText = c.getString(R.string.sync);
        stopText = c.getString(R.string.stop);
        sync = c.getDrawable(R.drawable.ic_sync);
        check = c.getDrawable(R.drawable.ic_check);
        setClickable(true);
        setFocusable(true);
        setContentDescription(syncText);
    }

    void setState(boolean running, boolean success, int percent) {
        if (this.running == running && this.success == success && this.percent == percent) return;
        this.running = running;
        this.success = success;
        this.percent = percent;
        setContentDescription(running ? stopText : syncText);
        invalidate();
    }

    @Override
    protected void drawableStateChanged() {
        super.drawableStateChanged();
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = Math.min(getWidth(), getHeight()), cx = getWidth() / 2f, cy = getHeight() / 2f;
        float stroke = w * 0.035f, r = w / 2 - stroke;

        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(stroke);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(isFocused() ? Ui.MUTED : Ui.PANEL_2);
        c.drawCircle(cx, cy, r, paint);
        oval.set(cx - r, cy - r, cx + r, cy + r);
        if (running && percent < 0) {
            paint.setColor(Ui.ACCENT);
            c.drawArc(oval, (SystemClock.uptimeMillis() % 1600) * 360f / 1600, 80, false, paint);
            postInvalidateOnAnimation();
        } else if (running) {
            paint.setColor(Ui.ACCENT);
            c.drawArc(oval, -90, Math.max(2, percent * 3.6f), false, paint);
        } else if (success) {
            paint.setColor(Ui.GREEN);
            c.drawCircle(cx, cy, r, paint);
        }

        float inner = w * 0.405f;
        paint.setStyle(Paint.Style.FILL);
        if (running) paint.setColor(isPressed() ? Ui.PANEL_2 : Ui.PANEL);
        else {
            paint.setColor(Ui.ACCENT);
            paint.setShader(new LinearGradient(0, cy - inner, 0, cy + inner,
                    isPressed() ? Ui.ACCENT_DARK : Ui.ACCENT, Ui.ACCENT_DARK, Shader.TileMode.CLAMP));
        }
        c.drawCircle(cx, cy, inner, paint);
        paint.setShader(null);

        paint.setColor(Ui.FG);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        if (running && percent >= 0) {
            paint.setTextSize(w * 0.19f);
            c.drawText(getContext().getString(R.string.percent, percent), cx, cy + w * 0.04f, paint);
        } else {
            Drawable d = success && !running ? check : sync;
            int half = Math.round(w * 0.145f), dy = Math.round(cy - w * 0.06f);
            d.setBounds(Math.round(cx) - half, dy - half, Math.round(cx) + half, dy + half);
            d.draw(c);
        }
        paint.setTextSize(w * (running ? 0.062f : 0.085f));
        if (running) paint.setColor(Ui.MUTED);
        c.drawText(running ? stopText : syncText, cx, cy + w * 0.2f, paint);
    }
}
