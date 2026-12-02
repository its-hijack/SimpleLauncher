package com.simplehome.tv;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Build;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Fire TV mode, Google TV mode or generic mode.
 *
 * Fire TV mode: HomeCatch (the Home-button catcher), the "Amazon Home" button, Fire OS details.
 * Google TV mode (Google TV / Android TV, which ignore the home app setting): HomeCatch, switched
 * on in Accessibility, and a "Google Home" button.
 * Generic mode (any other Android device): no catcher, "Return home" opens the
 * device's original home screen, and Settings offers Android's home-app picker.
 *
 * Detected automatically; Settings → Information → Choose mode can override it.
 */
final class Mode {

    static final int AUTO = 0;
    static final int FIRE_TV = 1;
    static final int GENERIC = 2;
    static final int GOOGLE_TV = 3;   // added later, so the saved numbers above stay the same
    static final int CAR = 4;         // car head units: big, touch-first UI

    private Mode() {
    }

    /** True on Amazon Fire TV hardware. */
    static boolean isFireTvDevice(Context c) {
        PackageManager pm = c.getPackageManager();
        try {
            if (pm.hasSystemFeature("amazon.hardware.fire_tv")) return true;
        } catch (RuntimeException ignored) {
        }
        if ("Amazon".equalsIgnoreCase(Build.MANUFACTURER) && Build.MODEL != null && Build.MODEL.startsWith("AFT")) return true;
        return isInstalled(c, Apps.AMAZON_LAUNCHER);
    }

    static int override(Context c) {
        return Prefs.get(c).getInt(Prefs.MODE_OVERRIDE, AUTO);
    }

    static void setOverride(Context c, int mode) {
        Prefs.get(c).edit().putInt(Prefs.MODE_OVERRIDE, mode).apply();
    }

    /** The mode SimpleLauncher is actually running in. */
    static boolean fireTv(Context c) {
        int o = override(c);
        if (o == FIRE_TV) return true;
        if (o != AUTO) return false;
        return isFireTvDevice(c);
    }

    /**
     * True on a Google TV or Android TV: Google's own home screen is installed, or the device
     * is an Android TV (leanback) set with its maker's home screen instead, e.g. some Sony,
     * TCL or Hisense TVs.
     */
    static boolean isGoogleTvDevice(Context c) {
        if (hasGoogleLauncher(c)) return true;
        try {
            return c.getPackageManager().hasSystemFeature("android.software.leanback");
        } catch (RuntimeException e) {
            return false;
        }
    }

    static boolean hasGoogleLauncher(Context c) {
        for (String pkg : Apps.GOOGLE_LAUNCHERS) if (isInstalled(c, pkg)) return true;
        return false;
    }

    /**
     * The device's built-in home screens: Google's, or the TV maker's own. Leaves out Android's stand-in "fallback" home screens, which only show
     * while the device is starting up.
     */
    static Set<String> otherHomes(Context c) {
        Set<String> homes = new HashSet<>();
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        List<ResolveInfo> found;
        try {
            found = c.getPackageManager().queryIntentActivities(home, 0);
        } catch (RuntimeException e) {
            return homes;
        }
        for (ResolveInfo ri : found) {
            if (ri.activityInfo == null || ri.priority < 0) continue;
            // Only the TV's built-in home screens, not other launchers someone has installed.
            android.content.pm.ApplicationInfo app = ri.activityInfo.applicationInfo;
            if (app != null && (app.flags & android.content.pm.ApplicationInfo.FLAG_SYSTEM) == 0) continue;
            String pkg = ri.activityInfo.packageName;
            if (pkg == null || pkg.equals(c.getPackageName()) || pkg.endsWith(".settings")
                    || pkg.contains("setupwizard") || pkg.contains("setupwraith") || pkg.contains("provision")) continue;
            homes.add(pkg);
        }
        return homes;
    }

    /** True when running in Google TV mode. */
    static boolean googleTv(Context c) {
        int o = override(c);
        if (o == GOOGLE_TV) return true;
        if (o != AUTO) return false;
        return !isFireTvDevice(c) && isGoogleTvDevice(c);
    }

    /** True when running in Car mode (big, touch-first UI for head units). */
    static boolean car(Context c) {
        int o = override(c);
        if (o == CAR) return true;
        if (o != AUTO) return false;
        return isAutomotive(c);   // auto-detect only the reliable case; setup sets the rest
    }

    /** True when the system actually reports a car UI (real Android Automotive). Rare on rebadged units. */
    static boolean isAutomotive(Context c) {
        try {
            int ui = c.getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_TYPE_MASK;
            return ui == android.content.res.Configuration.UI_MODE_TYPE_CAR;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** True if the screen is a touchscreen (TVs report false; head units, tablets and phones report true). */
    static boolean hasTouchscreen(Context c) {
        try {
            return c.getPackageManager().hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN);
        } catch (RuntimeException e) {
            return true;
        }
    }

    /**
     * A best guess that a touch device is a car head unit rather than a phone or tablet:
     * a landscape screen with no phone radio. Only a hint for setup's default; the user decides.
     */
    static boolean looksLikeHeadUnit(Context c) {
        if (isAutomotive(c)) return true;
        try {
            PackageManager pm = c.getPackageManager();
            boolean phone = pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY);
            boolean landscape = c.getResources().getConfiguration().orientation
                    == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
            return landscape && !phone;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** A touch device that isn't a TV — the case where setup asks "phone/tablet or head unit?". */
    static boolean isTouchNonTv(Context c) {
        return hasTouchscreen(c) && !isFireTvDevice(c) && !isGoogleTvDevice(c);
    }

    static String name(int mode) {
        switch (mode) {
            case FIRE_TV: return "Fire TV mode";
            case GOOGLE_TV: return "Google TV mode";
            case CAR: return "Car mode";
            default: return "Generic mode";
        }
    }

    /** The mode automatic detection picks on this device. */
    static int detectedMode(Context c) {
        if (isFireTvDevice(c)) return FIRE_TV;
        if (isGoogleTvDevice(c)) return GOOGLE_TV;
        if (isAutomotive(c)) return CAR;
        return GENERIC;
    }

    static String name(Context c) {
        return fireTv(c) ? name(FIRE_TV) : googleTv(c) ? name(GOOGLE_TV) : car(c) ? name(CAR) : name(GENERIC);
    }

    /** What the device looks like, e.g. "Fire TV Stick HD / Lite (AFTSS)" or "Samsung SM-X200". */
    static String detected(Context c) {
        if (isFireTvDevice(c)) return DeviceInfo.model();
        String maker = Build.MANUFACTURER != null ? Build.MANUFACTURER : "";
        String model = Build.MODEL != null ? Build.MODEL : "";
        if (!maker.isEmpty()) maker = Character.toUpperCase(maker.charAt(0)) + maker.substring(1);
        return (maker + " " + model).trim();
    }

    /** The label for the top-right button on the home screen. */
    static String homeButtonLabel(Context c) {
        if (fireTv(c)) return "Amazon Home";
        if (googleTv(c)) return hasGoogleLauncher(c) ? "Google Home" : "TV Home";
        return "Return home";
    }

    static boolean isInstalled(Context c, String pkg) {
        try {
            c.getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    // ------------------------------------------------------------------ generic mode: home apps

    /** True if Android currently uses SimpleLauncher as the home screen. */
    static boolean isDefaultHome(Context c) {
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        ResolveInfo ri = c.getPackageManager().resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY);
        return ri != null && ri.activityInfo != null && c.getPackageName().equals(ri.activityInfo.packageName);
    }

    /** Opens Android's "choose your home app" screen. */
    static void openHomeAppPicker(Context c) {
        Intent picker = new Intent(android.provider.Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (Apps.tryStart(c, picker)) return;
        if (!Apps.tryStart(c, new Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))) {
            Apps.toast(c, "Couldn't open the home app settings");
        }
    }

    /** "Return home": opens the device's original home screen (any home app that isn't SimpleLauncher). */
    static void openOriginalHome(Context c) {
        if (googleTv(c)) {   // straight to Google's (or the TV maker's) home screen
            List<String> order = new java.util.ArrayList<>(Apps.GOOGLE_LAUNCHERS);
            order.addAll(otherHomes(c));
            for (String pkg : order) {
                if (!isInstalled(c, pkg)) continue;
                Intent g = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage(pkg)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                if (Apps.tryStart(c, g)) return;
            }
        }
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        List<ResolveInfo> homes = c.getPackageManager().queryIntentActivities(home, 0);
        for (ResolveInfo ri : homes) {
            if (ri.activityInfo == null || ri.priority < 0 || c.getPackageName().equals(ri.activityInfo.packageName)) continue;
            Intent open = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
            open.setComponent(new ComponentName(ri.activityInfo.packageName, ri.activityInfo.name));
            open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (Apps.tryStart(c, open)) return;
        }
        Apps.toast(c, "No other home screen found on this device");
    }
}
