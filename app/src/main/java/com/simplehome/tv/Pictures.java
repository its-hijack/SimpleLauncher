package com.simplehome.tv;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

import java.util.List;

/**
 * "Choose a picture" for the background, shared by setup and Settings.
 *
 * Car mode goes straight to SimpleLauncher's own browser, starting on the USB stick.
 * Elsewhere, if the device has a file manager that can hand over a picture, the person can pick
 * that or our own browser; with no file manager (most Fire TVs) our own browser opens directly.
 * Either way the picture is copied into SimpleLauncher (Wallpapers).
 *
 * The calling activity forwards onActivityResult to {@link #handle}.
 */
final class Pictures {

    static final int REQUEST_FILES = 7101;
    static final int REQUEST_BROWSER = 7102;

    private Pictures() {
    }

    /** True if something other than SimpleLauncher can hand us a picture. */
    static boolean hasFileManager(Activity a) {
        try {
            List<ResolveInfo> found = a.getPackageManager().queryIntentActivities(filesIntent(), 0);
            for (ResolveInfo ri : found) {
                if (ri.activityInfo != null && !a.getPackageName().equals(ri.activityInfo.packageName)) return true;
            }
        } catch (RuntimeException ignored) {
        }
        return false;
    }

    private static Intent filesIntent() {
        return new Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE);
    }

    static void choose(final Activity a) {
        if (Mode.car(a) || !hasFileManager(a)) {
            openBrowser(a);
            return;
        }
        String[] options = {"Open with your file manager", "Browse in SimpleLauncher"};
        new AlertDialog.Builder(a, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Choose a background picture")
                .setItems(options, (d, which) -> {
                    if (which == 0) {
                        try {
                            a.startActivityForResult(filesIntent(), REQUEST_FILES);
                        } catch (RuntimeException e) {
                            openBrowser(a);
                        }
                    } else {
                        openBrowser(a);
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private static void openBrowser(Activity a) {
        Intent i = new Intent(a, PictureBrowserActivity.class).putExtra(PictureBrowserActivity.EXTRA_USB, Mode.car(a));
        a.startActivityForResult(i, REQUEST_BROWSER);
        a.overridePendingTransition(R.anim.screen_in, R.anim.screen_push);
    }

    /**
     * Call from onActivityResult. Returns true if it was ours; onDone runs (on the main thread)
     * once a new background picture is in use.
     */
    static boolean handle(final Activity a, int requestCode, int resultCode, Intent data, final Runnable onDone) {
        if (requestCode == REQUEST_BROWSER) {
            if (resultCode == Activity.RESULT_OK && onDone != null) onDone.run();
            return true;
        }
        if (requestCode != REQUEST_FILES) return false;
        final Uri uri = data != null ? data.getData() : null;
        if (resultCode != Activity.RESULT_OK || uri == null) return true;
        Apps.toast(a, "Saving the picture…");
        final Handler main = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            String path = null;
            try {
                path = Wallpapers.importUri(a, uri);
            } catch (Exception ignored) {
            }
            final String saved = path;
            main.post(() -> {
                if (a.isDestroyed()) return;
                if (saved == null) {
                    Apps.toast(a, "That picture couldn't be used");
                    return;
                }
                Wallpapers.use(a, saved);
                if (onDone != null) onDone.run();
            });
        }, "wallpaper-import").start();
        return true;
    }
}
