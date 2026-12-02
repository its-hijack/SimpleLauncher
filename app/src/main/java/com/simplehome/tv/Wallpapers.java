package com.simplehome.tv;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.util.DisplayMetrics;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * Background pictures. A chosen picture is copied into SimpleLauncher's own storage (shrunk to
 * the screen size), so it keeps working after the USB stick comes out or the original is deleted.
 */
final class Wallpapers {

    private static String cachedPath;
    private static Bitmap cachedBitmap;

    private Wallpapers() {
    }

    static File folder(Context c) {
        File dir = new File(c.getFilesDir(), "wallpapers");
        if (!dir.isDirectory()) dir.mkdirs();
        return dir;
    }

    interface Opener {
        InputStream open() throws IOException;
    }

    /** Copies a picture from a content Uri (a file manager's answer). Call off the main thread. */
    static String importUri(final Context c, final Uri uri) throws IOException {
        return importFrom(c, () -> c.getContentResolver().openInputStream(uri));
    }

    /** Copies a picture from a file (the built-in browser). Call off the main thread. */
    static String importFile(Context c, final File file) throws IOException {
        return importFrom(c, () -> new FileInputStream(file));
    }

    private static String importFrom(Context c, Opener opener) throws IOException {
        // First pass: just the size, so a huge photo is decoded at a sensible scale.
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream in = opener.open()) {
            if (in == null) throw new IOException("Couldn't open the picture");
            BitmapFactory.decodeStream(in, null, bounds);
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw new IOException("That file isn't a picture");
        DisplayMetrics dm = c.getResources().getDisplayMetrics();
        int target = Math.max(dm.widthPixels, dm.heightPixels);
        int longest = Math.max(bounds.outWidth, bounds.outHeight);
        int sample = 1;
        while (longest / (sample * 2) >= target) sample *= 2;
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = sample;
        Bitmap bmp;
        try (InputStream in = opener.open()) {
            bmp = BitmapFactory.decodeStream(in, null, opts);
        }
        if (bmp == null) throw new IOException("That picture couldn't be read");
        File out = new File(folder(c), "wp_" + System.currentTimeMillis() + ".jpg");
        try (FileOutputStream fos = new FileOutputStream(out)) {
            bmp.compress(Bitmap.CompressFormat.JPEG, 90, fos);
        }
        bmp.recycle();
        return out.getAbsolutePath();
    }

    /** Uses a saved picture as the background. */
    static void use(Context c, String path) {
        Prefs.setBackgroundImage(c, path);
        cachedPath = null;
        cachedBitmap = null;
    }

    /** The background picture, loaded once and kept while it's in use. */
    static Bitmap current(Context c) {
        String path = Prefs.backgroundImage(c);
        if (path == null) return null;
        if (path.equals(cachedPath) && cachedBitmap != null) return cachedBitmap;
        Bitmap b = BitmapFactory.decodeFile(path);
        cachedPath = path;
        cachedBitmap = b;
        return b;
    }

    /** Saved pictures other than the one in use. */
    static File[] spare(Context c) {
        final String inUse = Prefs.backgroundImage(c);
        File[] files = folder(c).listFiles(f -> f.isFile() && (inUse == null || !f.getAbsolutePath().equals(inUse)));
        return files != null ? files : new File[0];
    }

    /** e.g. "3 pictures · 4.2 MB", or null when there are none to clear. */
    static String spareSummary(Context c) {
        File[] files = spare(c);
        if (files.length == 0) return null;
        long bytes = 0;
        for (File f : files) bytes += f.length();
        String size = Updater.size(bytes);
        return files.length + (files.length == 1 ? " picture" : " pictures") + (size != null ? " · " + size : "");
    }

    /** Deletes every saved picture except the one in use. Returns how many went. */
    static int clearSpare(Context c) {
        int n = 0;
        for (File f : spare(c)) if (f.delete()) n++;
        return n;
    }

    /** Deletes everything, the picture in use too (Reset SimpleLauncher). */
    static void clearAll(Context c) {
        File[] files = folder(c).listFiles();
        if (files != null) for (File f : files) f.delete();
        Prefs.setBackgroundImage(c, null);
        cachedPath = null;
        cachedBitmap = null;
    }

    /** Draws a picture filling its bounds, cropped from the middle rather than stretched. */
    static final class CropDrawable extends Drawable {
        private final Bitmap bitmap;
        private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
        private final Matrix matrix = new Matrix();
        private final int dim;   // darkening, 0-255, so text stays readable

        CropDrawable(Bitmap bitmap, int dim) {
            this.bitmap = bitmap;
            this.dim = dim;
        }

        @Override
        public void draw(Canvas canvas) {
            android.graphics.Rect b = getBounds();
            if (b.width() <= 0 || b.height() <= 0) return;
            float scale = Math.max(b.width() / (float) bitmap.getWidth(), b.height() / (float) bitmap.getHeight());
            float dx = b.left + (b.width() - bitmap.getWidth() * scale) / 2f;
            float dy = b.top + (b.height() - bitmap.getHeight() * scale) / 2f;
            matrix.reset();
            matrix.setScale(scale, scale);
            matrix.postTranslate(dx, dy);
            canvas.save();
            canvas.clipRect(b);
            canvas.drawBitmap(bitmap, matrix, paint);
            canvas.drawColor(dim << 24);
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
    }
}
