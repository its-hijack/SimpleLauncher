package com.simplehome.tv;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.provider.Settings;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Finding, opening and describing installed apps. */
final class Apps {

    static final String AMAZON_LAUNCHER = "com.amazon.tv.launcher";
    static final String FIRE_SETTINGS = "com.amazon.tv.settings.v2";
    /** Launcher Updater: not a real app, it opens SimpleLauncher's Software update page. */
    static final String UPDATER = "simplelauncher.updater";

    /** Google TV and Android TV's own home screens, which ignore the home app setting. */
    static final Set<String> GOOGLE_LAUNCHERS = new HashSet<>(Arrays.asList(
            "com.google.android.apps.tv.launcherx",   // Google TV
            "com.google.android.tvlauncher",          // Android TV 8+
            "com.google.android.leanbacklauncher"     // older Android TV
    ));

    /** Never shown as tiles. */
    private static final Set<String> EXCLUDED = new HashSet<>(Arrays.asList(
            AMAZON_LAUNCHER,
            "com.amazon.firehomestarter"
    ));

    static final class Entry {
        String pkg;
        String activity;
        boolean leanback;
        String label;
        String ownLabel;   // the app's own name, when you've given it another (Artwork)
        Drawable banner;
        Drawable icon;
    }

    private Apps() {
    }

    /** Every app you can open, A–Z. Slow-ish: call off the main thread. */
    static List<Entry> load(Context c) {
        PackageManager pm = c.getPackageManager();
        Map<String, Entry> found = new LinkedHashMap<>();
        collect(c, pm, Intent.CATEGORY_LEANBACK_LAUNCHER, true, found);
        collect(c, pm, Intent.CATEGORY_LAUNCHER, false, found);
        Entry updater = new Entry();
        updater.pkg = UPDATER;
        updater.label = "Launcher Updater";
        updater.leanback = true;
        updater.banner = new UpdaterBanner(c);
        found.put(UPDATER, updater);
        List<Entry> list = new ArrayList<>(found.values());
        Artwork.apply(c, list);   // your own names and pictures, if that's switched on
        Collections.sort(list, (a, b) -> a.label.compareToIgnoreCase(b.label));
        return list;
    }

    private static void collect(Context c, PackageManager pm, String category, boolean leanback, Map<String, Entry> out) {
        List<ResolveInfo> results;
        try {
            results = pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(category), 0);
        } catch (RuntimeException e) {
            return;
        }
        for (ResolveInfo ri : results) {
            ActivityInfo ai = ri.activityInfo;
            if (ai == null) continue;
            String pkg = ai.packageName;
            if (pkg.equals(c.getPackageName()) || EXCLUDED.contains(pkg) || out.containsKey(pkg)) continue;
            Entry e = new Entry();
            e.pkg = pkg;
            e.activity = ai.name;
            e.leanback = leanback;
            CharSequence label = ri.loadLabel(pm);
            e.label = label != null ? label.toString() : pkg;
            try {
                e.banner = ai.loadBanner(pm);
                if (e.banner == null) e.banner = ai.applicationInfo.loadBanner(pm);
            } catch (RuntimeException ignored) {
            }
            if (e.banner == null) e.icon = ri.loadIcon(pm);
            out.put(pkg, e);
        }
    }

    private static final String RECENTS = "recent_apps";

    /** Apps opened from SimpleLauncher, newest first (Car mode's Recent apps). */
    static List<String> recent(Context c) {
        String saved = Prefs.get(c).getString(RECENTS, "");
        List<String> out = new ArrayList<>();
        for (String p : saved.split(",")) if (!p.isEmpty()) out.add(p);
        return out;
    }

    private static void remember(Context c, String pkg) {
        List<String> list = recent(c);
        list.remove(pkg);
        list.add(0, pkg);
        while (list.size() > 20) list.remove(list.size() - 1);
        StringBuilder sb = new StringBuilder();
        for (String p : list) sb.append(sb.length() > 0 ? "," : "").append(p);
        Prefs.get(c).edit().putString(RECENTS, sb.toString()).apply();
    }

    static void launch(Context c, Entry e) {
        if (!UPDATER.equals(e.pkg)) remember(c, e.pkg);
        if (UPDATER.equals(e.pkg)) {
            Intent u = new Intent(c, UpdateActivity.class).putExtra(UpdateActivity.EXTRA_FROM_HOME, true);
            if (c instanceof android.app.Activity) {
                Screen.open((android.app.Activity) c, u);
            } else {
                c.startActivity(u.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            }
            return;
        }
        Intent intent = new Intent(Intent.ACTION_MAIN);
        intent.addCategory(e.leanback ? Intent.CATEGORY_LEANBACK_LAUNCHER : Intent.CATEGORY_LAUNCHER);
        intent.setClassName(e.pkg, e.activity);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        if (tryStart(c, intent)) return;
        if (!launchPackage(c, e.pkg)) toast(c, "Couldn't open " + e.label);
    }

    static boolean launchPackage(Context c, String pkg) {
        Intent intent = c.getPackageManager().getLaunchIntentForPackage(pkg);
        if (intent == null) intent = c.getPackageManager().getLeanbackLaunchIntentForPackage(pkg);
        if (intent == null) return false;
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return tryStart(c, intent);
    }

    /** The "Amazon Home" button: Amazon's normal home screen (with its Settings, Appstore and so on). */
    static void openAmazonHome(Context c) {
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage(AMAZON_LAUNCHER);
        home.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (tryStart(c, home)) return;
        if (launchPackage(c, AMAZON_LAUNCHER)) return;
        openFireSettings(c);
    }

    /** Fire TV's settings. */
    static void openFireSettings(Context c) {
        if (launchPackage(c, FIRE_SETTINGS)) return;
        if (!tryStart(c, new Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))) {
            toast(c, "Couldn't open Fire TV settings");
        }
    }

    static void openAppInfo(Context c, String pkg) {
        if (UPDATER.equals(pkg)) {
            toast(c, "Launcher Updater is part of SimpleLauncher");
            return;
        }
        Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", pkg, null));
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (!tryStart(c, intent)) toast(c, "Couldn't open app info");
    }

    static boolean tryStart(Context c, Intent intent) {
        try {
            c.startActivity(intent);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    static void toast(Context c, String message) {
        Toast.makeText(c, message, Toast.LENGTH_SHORT).show();
    }
}
