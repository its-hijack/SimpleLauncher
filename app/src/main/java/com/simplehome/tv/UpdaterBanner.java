package com.simplehome.tv;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;

/**
 * The Launcher Updater tile (design E1): a white app icon with two turning arrows on a deep blue
 * banner, "Launcher" above "Updater" beside it, and a small green dot on the icon when a newer
 * build is waiting (and automatic checks are on).
 */
final class UpdaterBanner extends Drawable {

    private final Context context;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path arrows = new Path();
    private final RectF rect = new RectF();

    UpdaterBanner(Context c) {
        context = c.getApplicationContext();
    }

    static boolean updateWaiting(Context c) {
        return Prefs.autoUpdate(c) && Updater.knownUpdate(c) != null;
    }

    @Override
    public void draw(Canvas canvas) {
        Rect b = getBounds();
        float w = b.width(), h = b.height();
        if (w <= 0 || h <= 0) return;
        canvas.save();
        canvas.translate(b.left, b.top);

        paint.setShader(new LinearGradient(0, 0, w, h, 0xFF0F1A2E, 0xFF12284A, Shader.TileMode.CLAMP));
        rect.set(0, 0, w, h);
        canvas.drawRect(rect, paint);
        paint.setShader(null);

        // The white icon
        float size = h * 0.52f;
        float x = w * 0.09f, y = (h - size) / 2f;
        float r = size * 0.26f;
        paint.setColor(0x66000000);
        rect.set(x, y + size * 0.06f, x + size, y + size * 1.06f);
        canvas.drawRoundRect(rect, r, r, paint);
        paint.setShader(new LinearGradient(x, y, x + size, y + size, Color.WHITE, 0xFFDCE6F5, Shader.TileMode.CLAMP));
        rect.set(x, y, x + size, y + size);
        canvas.drawRoundRect(rect, r, r, paint);
        paint.setShader(null);

        // Two turning arrows, drawn on a 24-unit grid like the line icons
        float u = size * 0.62f / 24f;
        float ox = x + (size - 24 * u) / 2f, oy = y + (size - 24 * u) / 2f;
        arrows.reset();
        RectF arc = new RectF(ox + 4 * u, oy + 4 * u, ox + 20 * u, oy + 20 * u);
        arrows.arcTo(arc, -7f, -130f, true);
        arrows.lineTo(ox + 4 * u, oy + 8 * u);
        arrows.moveTo(ox + 4 * u, oy + 4 * u);
        arrows.lineTo(ox + 4 * u, oy + 8 * u);
        arrows.lineTo(ox + 8 * u, oy + 8 * u);
        arrows.arcTo(arc, 173f, -130f, true);
        arrows.lineTo(ox + 20 * u, oy + 16 * u);
        arrows.moveTo(ox + 20 * u, oy + 20 * u);
        arrows.lineTo(ox + 20 * u, oy + 16 * u);
        arrows.lineTo(ox + 16 * u, oy + 16 * u);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2.4f * u);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setColor(Ui.accent(context) == 0xFFF2F4F7 ? 0xFF2F8CFF : Ui.accent(context));
        canvas.drawPath(arrows, paint);
        paint.setStyle(Paint.Style.FILL);

        // Green dot when an update is waiting
        if (updateWaiting(context)) {
            float d = size * 0.15f;
            float cx = x + size - d * 0.3f, cy = y + d * 0.3f;
            paint.setColor(0xFF0F1A2E);
            canvas.drawCircle(cx, cy, d + size * 0.04f, paint);
            paint.setColor(0xFF22C55E);
            canvas.drawCircle(cx, cy, d, paint);
        }

        // "Launcher" / "Updater"
        float tx = x + size + w * 0.06f;
        paint.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        paint.setTextSize(h * 0.135f);
        paint.setColor(0xFFB9C8E3);
        canvas.drawText("Launcher", tx, h * 0.47f, paint);
        paint.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        paint.setTextSize(h * 0.22f);
        paint.setColor(Color.WHITE);
        canvas.drawText("Updater", tx, h * 0.47f + h * 0.22f, paint);

        canvas.restore();
    }

    @Override
    public void setAlpha(int alpha) {
        paint.setAlpha(alpha);
    }

    @Override
    public void setColorFilter(ColorFilter cf) {
        paint.setColorFilter(cf);
    }

    @Override
    public int getOpacity() {
        return PixelFormat.OPAQUE;
    }

    /** Each tile gets its own copy (see Ui.copyOf). */
    @Override
    public ConstantState getConstantState() {
        return new ConstantState() {
            @Override
            public Drawable newDrawable() {
                return new UpdaterBanner(context);
            }

            @Override
            public int getChangingConfigurations() {
                return 0;
            }
        };
    }
}
