package com.simplehome.tv;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.storage.StorageManager;
import android.os.storage.StorageVolume;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * SimpleLauncher's own picture browser: USB sticks, the device's storage and pictures already
 * saved. Big tiles for touch, focusable for the remote. The chosen picture is copied into
 * SimpleLauncher (see Wallpapers), then used as the background.
 *
 * Extra "usb": start on the first USB stick or SD card if one is plugged in (Car mode).
 */
public class PictureBrowserActivity extends Screen {

    static final String EXTRA_USB = "usb";
    private static final int REQUEST_STORAGE = 41;
    private static final List<String> PICTURES = Arrays.asList("jpg", "jpeg", "png", "webp", "bmp", "gif");

    private static final class Source {
        String name, sub;
        File root;
        boolean usb, saved;
    }

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService thumbs = Executors.newFixedThreadPool(2);
    private final List<Source> sources = new ArrayList<>();
    private boolean car;
    private Source source;
    private File folder;
    private File chosen;

    private LinearLayout sourceList;
    private TextView crumb;
    private ScrollView scroll;
    private LinearLayout grid;
    private TextView useButton;
    private TextView pageLabel;
    private View pageUp, pageDown;
    private int generation;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        car = Mode.car(this);
        buildLayout();
        if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            showMessage("SimpleLauncher needs your OK to look at pictures on this device and on USB sticks.");
            requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE}, REQUEST_STORAGE);
        } else {
            start();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode != REQUEST_STORAGE) return;
        if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
            start();
        } else {
            findSources(false);   // saved pictures still work without the permission
            showMessage("Without that, only pictures already saved in SimpleLauncher can be shown.");
        }
    }

    @Override
    protected void onDestroy() {
        thumbs.shutdownNow();
        super.onDestroy();
    }

    private void start() {
        findSources(true);
        Source first = null;
        if (getIntent().getBooleanExtra(EXTRA_USB, false)) {
            for (Source s : sources) if (s.usb) { first = s; break; }
        }
        if (first == null) for (Source s : sources) if (!s.saved) { first = s; break; }
        if (first == null && !sources.isEmpty()) first = sources.get(0);
        if (first != null) open(first, startFolder(first));
    }

    private File startFolder(Source s) {
        if (s.usb || s.saved) return s.root;
        File pics = new File(s.root, Environment.DIRECTORY_PICTURES);
        return pics.isDirectory() ? pics : s.root;
    }

    // ------------------------------------------------------------------ where to look

    private void findSources(boolean storage) {
        sources.clear();
        if (storage) {
            List<String> seen = new ArrayList<>();
            try {
                StorageManager sm = (StorageManager) getSystemService(Context.STORAGE_SERVICE);
                if (sm != null && Build.VERSION.SDK_INT >= 24) {
                    for (StorageVolume v : sm.getStorageVolumes()) {
                        String state = v.getState();
                        if (state != null && !state.startsWith(Environment.MEDIA_MOUNTED)) continue;
                        File root = v.isPrimary() ? Environment.getExternalStorageDirectory()
                                : v.getUuid() != null ? new File("/storage/" + v.getUuid()) : null;
                        if (root == null || !root.isDirectory()) continue;
                        Source s = new Source();
                        s.usb = v.isRemovable();
                        s.root = root;
                        s.name = v.isPrimary() ? "Internal storage" : nonEmpty(v.getDescription(this), "USB stick");
                        s.sub = v.isPrimary() ? "This device" : "USB or SD card";
                        sources.add(s);
                        seen.add(root.getAbsolutePath());
                    }
                }
            } catch (RuntimeException ignored) {
            }
            // Anything else mounted under /storage that the list above missed (some head units).
            File[] others = new File("/storage").listFiles();
            if (others != null) {
                for (File f : others) {
                    String n = f.getName();
                    if (!f.isDirectory() || n.equals("emulated") || n.equals("self") || seen.contains(f.getAbsolutePath())) continue;
                    if (f.list() == null) continue;   // can't read it
                    Source s = new Source();
                    s.usb = true;
                    s.root = f;
                    s.name = "USB · " + n;
                    s.sub = "USB or SD card";
                    sources.add(s);
                }
            }
            if (sources.isEmpty() || !seen.contains(Environment.getExternalStorageDirectory().getAbsolutePath())) {
                File primary = Environment.getExternalStorageDirectory();
                if (primary != null && primary.isDirectory()) {
                    Source s = new Source();
                    s.root = primary;
                    s.name = "Internal storage";
                    s.sub = "This device";
                    sources.add(0, s);
                }
            }
        }
        Source saved = new Source();
        saved.saved = true;
        saved.root = Wallpapers.folder(this);
        saved.name = "Saved pictures";
        saved.sub = "Already in SimpleLauncher";
        sources.add(saved);
        drawSources();
        if (!storage) open(saved, saved.root);
    }

    private static String nonEmpty(String s, String fallback) {
        return s != null && !s.trim().isEmpty() ? s : fallback;
    }

    // ------------------------------------------------------------------ layout

    private void buildLayout() {
        FrameLayout frame = new FrameLayout(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(car ? 30 : 42), dp(car ? 20 : 28), dp(car ? 30 : 42), dp(car ? 16 : 22));
        Ui.applyBackground(this, root);
        frame.addView(root);

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        if (car) {
            TextView back = pill("‹  Back", false);
            back.setOnClickListener(v -> finish());
            header.addView(back);
        } else {
            ImageView logo = new ImageView(this);
            logo.setImageResource(R.drawable.logo);
            logo.setAdjustViewBounds(true);
            header.addView(logo, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(30)));
        }
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(dp(14), 0, 0, 0);
        texts.addView(text("Choose a picture", car ? 26 : 22, Color.WHITE));
        crumb = text("", car ? 14 : 13, Ui.TEXT_DIM);
        crumb.setSingleLine(true);
        texts.addView(crumb);
        header.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(header);

        LinearLayout body = new LinearLayout(this);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        blp.setMargins(0, dp(car ? 14 : 18), 0, 0);
        root.addView(body, blp);

        sourceList = new LinearLayout(this);
        sourceList.setOrientation(LinearLayout.VERTICAL);
        body.addView(sourceList, new LinearLayout.LayoutParams(dp(car ? 230 : 220), ViewGroup.LayoutParams.MATCH_PARENT));

        scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(!car);
        scroll.setClipChildren(true);
        scroll.setClipToPadding(true);
        grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        grid.setPadding(dp(6), dp(6), dp(6), dp(6));
        scroll.addView(grid);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        slp.setMargins(dp(16), 0, 0, 0);
        body.addView(scroll, slp);

        if (car) {
            LinearLayout arrows = new LinearLayout(this);
            arrows.setOrientation(LinearLayout.VERTICAL);
            arrows.setGravity(Gravity.CENTER);
            pageUp = arrow("▲", -1);
            pageLabel = text("", 14, 0xFF8A93A6);
            pageLabel.setGravity(Gravity.CENTER);
            pageLabel.setPadding(0, dp(12), 0, dp(12));
            pageDown = arrow("▼", 1);
            arrows.addView(pageUp);
            arrows.addView(pageLabel);
            arrows.addView(pageDown);
            LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT);
            alp.setMargins(dp(14), 0, 0, 0);
            body.addView(arrows, alp);
            scroll.setOnScrollChangeListener((v, x, y, ox, oy) -> updateArrows());
            grid.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> scroll.post(this::updateArrows));
        }

        LinearLayout foot = new LinearLayout(this);
        foot.setGravity(Gravity.CENTER_VERTICAL);
        TextView note = text("SimpleLauncher keeps its own copy, so it stays after the USB stick comes out. Clear saved pictures in Settings › Danger Zone.",
                car ? 14 : 13, 0xFF8A93A6);
        foot.addView(note, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        useButton = pill("Use this picture", true);
        useButton.setAlpha(0.4f);
        useButton.setOnClickListener(v -> useChosen());
        LinearLayout.LayoutParams ulp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ulp.setMargins(dp(16), 0, 0, 0);
        foot.addView(useButton, ulp);
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        flp.setMargins(0, dp(12), 0, 0);
        root.addView(foot, flp);
        setContentView(frame);
    }

    private void drawSources() {
        sourceList.removeAllViews();
        for (final Source s : sources) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(dp(car ? 66 : 52));
            row.setPadding(dp(16), dp(6), dp(12), dp(6));
            row.setFocusable(true);
            row.setClickable(true);
            row.setActivated(s == source);
            row.setBackground(sourceBackground());
            TextView n = text(s.name, car ? 17 : 15, 0);
            n.setTextColor(Ui.focusColors(0xFF0C0F15, Color.WHITE));
            n.setDuplicateParentStateEnabled(true);
            n.setSingleLine(true);
            row.addView(n);
            TextView sub = text(s.sub, 12, 0);
            sub.setTextColor(Ui.focusColors(0xFF4A5160, Ui.TEXT_DIM));
            sub.setDuplicateParentStateEnabled(true);
            row.addView(sub);
            row.setOnClickListener(v -> open(s, startFolder(s)));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, 0, dp(8));
            sourceList.addView(row, lp);
        }
    }

    private android.graphics.drawable.StateListDrawable sourceBackground() {
        android.graphics.drawable.StateListDrawable s = new android.graphics.drawable.StateListDrawable();
        int r = car ? 14 : 8;
        s.addState(new int[]{android.R.attr.state_focused}, Ui.rounded(this, Color.WHITE, r, 0, 0));
        s.addState(new int[]{android.R.attr.state_activated}, Ui.rounded(this, 0xFF1E2430, r, 0, 0));
        s.addState(new int[]{}, Ui.rounded(this, 0xFF151922, r, 0, 0));
        return s;
    }

    // ------------------------------------------------------------------ a folder

    private void open(Source s, File dir) {
        source = s;
        folder = dir;
        chosen = null;
        useButton.setAlpha(0.4f);
        drawSources();
        String path = dir.getAbsolutePath().substring(Math.min(dir.getAbsolutePath().length(), s.root.getAbsolutePath().length()));
        crumb.setText(s.name + path.replace("/", " › "));
        final int gen = ++generation;
        grid.removeAllViews();

        List<File> folders = new ArrayList<>();
        List<File> pictures = new ArrayList<>();
        File[] all = dir.listFiles();
        if (all != null) {
            Arrays.sort(all, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
            for (File f : all) {
                if (f.getName().startsWith(".")) continue;
                if (f.isDirectory()) folders.add(f);
                else if (isPicture(f)) pictures.add(f);
            }
        }

        int across = car ? 3 : 5;
        int widthDp = (int) (getResources().getDisplayMetrics().widthPixels / getResources().getDisplayMetrics().density);
        int avail = widthDp - (car ? 60 : 84) - (car ? 230 : 220) - 16 - 12 - (car ? 70 : 0);
        int gap = car ? 12 : 10;
        int tileW = Math.max(90, (avail - (across - 1) * gap) / across);
        int tileH = Math.round(tileW * 0.62f);

        List<View> tiles = new ArrayList<>();
        if (!dir.equals(s.root) && dir.getParentFile() != null) {
            tiles.add(folderTile("‹ Up a folder", tileW, tileH, () -> open(s, dir.getParentFile())));
        }
        for (final File f : folders) tiles.add(folderTile(f.getName(), tileW, tileH, () -> open(s, f)));
        for (final File f : pictures) tiles.add(pictureTile(f, tileW, tileH, gen));

        if (tiles.isEmpty()) {
            TextView none = text(s.saved ? "No saved pictures yet." : "No pictures or folders here.", 15, Ui.TEXT_DIM);
            none.setPadding(dp(4), dp(10), 0, 0);
            grid.addView(none);
        }
        LinearLayout line = null;
        for (int i = 0; i < tiles.size(); i++) {
            if (i % across == 0) {
                line = new LinearLayout(this);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.setMargins(0, i == 0 ? 0 : dp(gap), 0, 0);
                grid.addView(line, lp);
            }
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(dp(tileW), dp(tileH));
            tp.setMargins(i % across == 0 ? 0 : dp(gap), 0, 0, 0);
            line.addView(tiles.get(i), tp);
        }
        scroll.scrollTo(0, 0);
        if (!car && !tiles.isEmpty()) tiles.get(0).requestFocus();
    }

    private static boolean isPicture(File f) {
        String n = f.getName();
        int dot = n.lastIndexOf('.');
        return dot > 0 && PICTURES.contains(n.substring(dot + 1).toLowerCase(Locale.ROOT));
    }

    private View folderTile(String name, int w, int h, Runnable onClick) {
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setGravity(Gravity.CENTER);
        t.setFocusable(true);
        t.setClickable(true);
        t.setBackground(tileBackground(false));
        TextView icon = text("🗀", 1, 0);   // replaced below by a drawn folder
        icon.setVisibility(View.GONE);
        View folderShape = new View(this);
        folderShape.setBackground(Ui.rounded(this, 0xFF5A6275, 5, 0, 0));
        t.addView(folderShape, new LinearLayout.LayoutParams(dp(36), dp(26)));
        TextView n = text(name, car ? 15 : 13, 0);
        n.setTextColor(Ui.focusColors(0xFF0C0F15, Color.WHITE));
        n.setDuplicateParentStateEnabled(true);
        n.setSingleLine(true);
        n.setEllipsize(android.text.TextUtils.TruncateAt.END);
        n.setGravity(Gravity.CENTER);
        n.setPadding(dp(8), dp(8), dp(8), 0);
        t.addView(n, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        t.setOnClickListener(v -> onClick.run());
        return t;
    }

    private View pictureTile(final File f, int w, int h, final int gen) {
        final FrameLayout t = new FrameLayout(this);
        t.setFocusable(true);
        t.setClickable(true);
        t.setTag(f);
        int pad = dp(3);
        t.setPadding(pad, pad, pad, pad);
        t.setBackground(tileBackground(false));
        final ImageView img = new ImageView(this);
        img.setScaleType(ImageView.ScaleType.CENTER_CROP);
        img.setBackgroundColor(0xFF1E2430);
        t.addView(img, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        TextView name = text(f.getName(), 11, Color.WHITE);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        name.setBackgroundColor(0x99000000);
        name.setPadding(dp(6), dp(3), dp(6), dp(3));
        t.addView(name, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));
        t.setOnClickListener(v -> choose(f));
        final int px = dp(w);
        thumbs.execute(() -> {
            Bitmap b = thumbnail(f, px);
            main.post(() -> {
                if (gen == generation && b != null) img.setImageBitmap(b);
            });
        });
        return t;
    }

    private android.graphics.drawable.StateListDrawable tileBackground(boolean chosenRing) {
        android.graphics.drawable.StateListDrawable s = new android.graphics.drawable.StateListDrawable();
        int r = car ? 12 : 8;
        s.addState(new int[]{android.R.attr.state_focused}, Ui.rounded(this, Color.WHITE, r, 0, 0));
        s.addState(new int[]{android.R.attr.state_selected}, Ui.rounded(this, Ui.accent(this), r, 0, 0));
        s.addState(new int[]{}, Ui.rounded(this, 0xFF151922, r, 0, 0));
        return s;
    }

    private static Bitmap thumbnail(File f, int px) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(f.getAbsolutePath(), o);
            int sample = 1;
            while (o.outWidth / (sample * 2) >= px) sample *= 2;
            BitmapFactory.Options d = new BitmapFactory.Options();
            d.inSampleSize = sample;
            return BitmapFactory.decodeFile(f.getAbsolutePath(), d);
        } catch (RuntimeException | OutOfMemoryError e) {
            return null;
        }
    }

    private void choose(File f) {
        chosen = f;
        useButton.setAlpha(1f);
        for (int i = 0; i < grid.getChildCount(); i++) {
            View line = grid.getChildAt(i);
            if (!(line instanceof ViewGroup)) continue;
            for (int j = 0; j < ((ViewGroup) line).getChildCount(); j++) {
                View t = ((ViewGroup) line).getChildAt(j);
                t.setSelected(f.equals(t.getTag()));
            }
        }
        if (!car) useButton.requestFocus();
    }

    private void useChosen() {
        if (chosen == null) {
            Apps.toast(this, car ? "Tap a picture first" : "Select a picture first");
            return;
        }
        final File f = chosen;
        useButton.setText("Saving…");
        new Thread(() -> {
            String saved = null;
            try {
                // Already one of ours: use it as it is.
                saved = f.getAbsolutePath().startsWith(Wallpapers.folder(this).getAbsolutePath())
                        ? f.getAbsolutePath() : Wallpapers.importFile(this, f);
            } catch (Exception ignored) {
            }
            final String path = saved;
            main.post(() -> {
                if (isDestroyed()) return;
                if (path == null) {
                    useButton.setText("Use this picture");
                    Apps.toast(this, "That picture couldn't be used");
                    return;
                }
                Wallpapers.use(this, path);
                setResult(RESULT_OK);
                finish();
            });
        }, "wallpaper-import").start();
    }

    private void showMessage(String message) {
        grid.removeAllViews();
        TextView t = text(message, 15, Ui.TEXT_DIM);
        t.setPadding(dp(4), dp(10), 0, 0);
        grid.addView(t);
    }

    // ------------------------------------------------------------------ car page arrows

    private TextView arrow(String glyph, final int dir) {
        TextView t = text(glyph, 18, Color.WHITE);
        t.setGravity(Gravity.CENTER);
        t.setBackground(Ui.rounded(this, 0x24FFFFFF, 28, 0, 0));
        t.setClickable(true);
        t.setOnClickListener(v -> scroll.smoothScrollBy(0, dir * (int) (scroll.getHeight() * 0.9f)));
        t.setLayoutParams(new LinearLayout.LayoutParams(dp(56), dp(56)));
        return t;
    }

    private void updateArrows() {
        if (pageLabel == null) return;
        int vp = scroll.getHeight(), all = grid.getHeight();
        boolean more = vp > 0 && all > vp + dp(2);
        int vis = more ? View.VISIBLE : View.INVISIBLE;
        pageUp.setVisibility(vis);
        pageDown.setVisibility(vis);
        pageLabel.setVisibility(vis);
        if (!more) return;
        int sy = scroll.getScrollY();
        pageUp.setAlpha(sy > 2 ? 1f : 0.3f);
        pageDown.setAlpha(sy < all - vp - 2 ? 1f : 0.3f);
        int pages = (int) Math.ceil(all / (float) vp);
        pageLabel.setText(Math.min(pages, Math.round(sy / (float) vp) + 1) + "/" + pages);
    }

    // ------------------------------------------------------------------ bits

    private TextView pill(String label, boolean primary) {
        TextView b = text(label, car ? 17 : 15, 0);
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(car ? 54 : 40));
        b.setPadding(dp(car ? 26 : 22), dp(car ? 12 : 8), dp(car ? 26 : 22), dp(car ? 12 : 8));
        b.setBackgroundResource(R.drawable.pill_bg);
        b.setTextColor(getResources().getColorStateList(R.color.pill_text, getTheme()));
        if (primary) b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        b.setFocusable(true);
        b.setClickable(true);
        return b;
    }

    private TextView text(String s, int sp, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        if (color != 0) t.setTextColor(color);
        return t;
    }

    private int dp(float v) {
        return Ui.dp(this, v);
    }
}
