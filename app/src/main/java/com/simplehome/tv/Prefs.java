package com.simplehome.tv;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;
import android.text.format.DateFormat;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Everything the launcher remembers. */
final class Prefs {

    static final String FAVOURITES = "favourites";
    static final String SHOW_APPS = "show_apps_row";
    static final String SHOW_PLEX = "show_plex_row";
    static final String CLOCK_24 = "clock_24";
    static final String BACKGROUND = "background";
    static final String HOOK = "hook_home_button";
    static final String PLEX_TOKEN = "plex_token";
    static final String PLEX_USER = "plex_user";
    static final String PLEX_CLIENT_ID = "plex_client_id";
    static final String PLEX_SERVERS = "plex_servers";
    static final String PLEX_ITEMS = "plex_items";
    static final String PLEX_OPEN_DETAILS = "plex_open_details";
    static final String SHOW_AMPM = "show_ampm";
    static final String SHOW_WEEKDAY = "show_weekday";
    static final String SHOW_DAYMONTH = "show_daymonth";
    static final String SHOW_YEAR = "show_year";
    static final String ACCENT = "accent";
    static final String PASS_UNTIL_HOME = "amazon_pass_until_home";
    static final String SETUP_DONE = "setup_done";
    static final String MODE_OVERRIDE = "mode_override";
    static final String LAYOUT_GRID = "home_layout_grid";
    static final String APP_SIZE = "home_app_size";
    static final String CARD_SIZE = "home_card_size";
    static final String PLEX_IN_ROW = "plex_in_row";
    static final String JELLYFIN_IN_ROW = "jellyfin_in_row";
    static final String SETUP_PLEX = "setup_connect_plex";
    static final String SETUP_JELLYFIN = "setup_connect_jellyfin";
    static final String ARROWS_LEFT = "car_arrows_left";   // Car mode: page arrows on the left (default right)
    // V1.1
    static final String SHOW_HOME_BUTTON = "show_home_button";   // the Return home / Amazon Home / Google Home button
    static final String SHOW_LOGO = "show_logo";                 // the SimpleLauncher logo on the home screen
    static final String STATUS_BAR = "show_status_bar";          // Android's status bar along the top
    static final String BG_IMAGE = "background_image";           // path of the saved wallpaper in use, or none
    static final String CUSTOM_ACCENT = "custom_accent";         // the colour chosen on the spectrum, or 0
    static final String AUTO_UPDATE = "auto_update_check";       // check GitHub every few hours, show green dots
    static final String SEEN_BUILD = "whats_new_seen_build";     // last build whose What's new was shown
    static final String RECENTS_BUTTON = "car_recents_button";   // Car mode: Recent apps button on the home screen
    // V1.2
    static final String APP_SCALE = "app_scale";                 // app size, 0-14 (replaces app_size's 0-4)
    static final String CAR_SIZE = "car_size";                   // Car mode app size, 0-9 = 10 across down to 1
    static final String SHOW_RECENT = "show_recently_used";      // the Recently used row (off unless switched on)
    static final String RECENT_COUNT = "recently_used_count";    // how many apps in it: 4, 6 or 8
    static final String CUSTOM_BG = "custom_background";         // the background colour made on the spectrum, or 0
    static final String SHOW_NAMES = "show_app_names";           // names under the tiles on the home screen
    static final String WATCH_PLACE = "watching_place";          // Continue Watching: 0 above your apps, 1 below, -1 as the layout has it
    static final String BG_DIM = "background_dim";               // picture background: 0 none, 1 a little, 2 more, 3 a lot
    static final String BG_FIT = "background_fit";               // picture background: 0 fill, 1 fit with blurred edges, 2 fit with plain edges
    static final String CUSTOM_ART = "custom_artwork";           // your own artwork and names for apps (off unless switched on)
    static final String SGDB_KEY = "steamgriddb_key";            // your own SteamGridDB key, or none (the built-in one)
    static final String APP_NAME = "app_name:";                  // + package: your own name for an app
    static final String APP_ART = "app_art:";                    // + package: path of your own artwork for an app

    static final int DEFAULT_BACKGROUND = 0xFF0C0F15;

    private Prefs() {
    }

    static SharedPreferences get(Context c) {
        return c.getApplicationContext().getSharedPreferences("simplehome", Context.MODE_PRIVATE);
    }

    // ---- home screen apps, in order
    static List<String> favourites(Context c) {
        List<String> list = new ArrayList<>();
        for (String s : get(c).getString(FAVOURITES, "").split(",")) {
            if (!s.isEmpty() && !list.contains(s)) list.add(s);
        }
        return list;
    }

    static void setFavourites(Context c, List<String> favs) {
        get(c).edit().putString(FAVOURITES, TextUtils.join(",", favs)).apply();
    }

    // ---- switches
    static boolean showApps(Context c) {
        return get(c).getBoolean(SHOW_APPS, true);
    }

    static boolean showPlex(Context c) {
        return get(c).getBoolean(SHOW_PLEX, true);
    }

    static boolean clock24(Context c) {
        return get(c).getBoolean(CLOCK_24, DateFormat.is24HourFormat(c));
    }

    static boolean showAmPm(Context c) {
        return get(c).getBoolean(SHOW_AMPM, true);
    }

    static boolean showWeekday(Context c) {
        return get(c).getBoolean(SHOW_WEEKDAY, true);
    }

    static boolean showDayMonth(Context c) {
        return get(c).getBoolean(SHOW_DAYMONTH, true);
    }

    static boolean showYear(Context c) {
        return get(c).getBoolean(SHOW_YEAR, false);
    }

    static int accent(Context c) {
        return get(c).getInt(ACCENT, 0xFF2F8CFF);
    }

    static void setAccent(Context c, int color) {
        get(c).edit().putInt(ACCENT, color).apply();
    }

    /** True: Amazon Home pauses the catcher until you open SimpleLauncher again. */
    static boolean passUntilHome(Context c) {
        return get(c).getBoolean(PASS_UNTIL_HOME, false);
    }

    // ---- home screen layout and sizes (0 = smallest … 4 = largest)
    static boolean gridLayout(Context c) {
        return get(c).getBoolean(LAYOUT_GRID, Mode.car(c));   // grid is the default in Car mode
    }

    /**
     * App size on the 15-step scale (0 tiny … 14 huge). Builds before V1.2 had 5 sizes (0-4):
     * those sit at 5-9 on the new scale, so nobody's tiles change size when they update.
     */
    static int appSize(Context c) {
        android.content.SharedPreferences p = get(c);
        if (p.contains(APP_SCALE)) return Watching.clampApp(p.getInt(APP_SCALE, Watching.APP_DEFAULT));
        return Watching.clampApp(5 + Watching.clamp(p.getInt(APP_SIZE, 2)));
    }

    /**
     * Car mode's app size, 0-9: 10 tiles across down to 1. Before V1.2 Car mode had four sizes
     * (5 to 2 across) taken from the app size; those carry over.
     */
    static int carSize(Context c) {
        android.content.SharedPreferences p = get(c);
        if (p.contains(CAR_SIZE)) return Math.max(0, Math.min(9, p.getInt(CAR_SIZE, 7)));
        int across = 5 - Math.max(0, Math.min(3, p.getInt(APP_SIZE, 2)));
        return 10 - across;
    }

    static boolean showRecent(Context c) {
        return get(c).getBoolean(SHOW_RECENT, false);
    }

    static int recentCount(Context c) {
        int n = get(c).getInt(RECENT_COUNT, 6);
        return n == 4 || n == 8 ? n : 6;
    }

    static boolean showNames(Context c) {
        return get(c).getBoolean(SHOW_NAMES, true);
    }

    /** Continue Watching above your apps (as the grid has it unless you choose) or below (as the row has it). */
    static boolean watchingAbove(Context c) {
        int place = get(c).getInt(WATCH_PLACE, -1);
        return place < 0 ? gridLayout(c) : place == 0;
    }

    static int bgDim(Context c) {
        return Math.max(0, Math.min(3, get(c).getInt(BG_DIM, 1)));
    }

    static int bgFit(Context c) {
        return Math.max(0, Math.min(2, get(c).getInt(BG_FIT, 0)));
    }

    static boolean customArt(Context c) {
        return get(c).getBoolean(CUSTOM_ART, false);
    }

    /** The SteamGridDB key to use: yours, or the one built into this copy (may be empty). */
    static String sgdbKey(Context c) {
        String own = get(c).getString(SGDB_KEY, null);
        return own != null && !own.trim().isEmpty() ? own.trim() : BuildConfig.SGDB_KEY;
    }

    static String appName(Context c, String pkg) {
        return get(c).getString(APP_NAME + pkg, null);
    }

    static String appArt(Context c, String pkg) {
        return get(c).getString(APP_ART + pkg, null);
    }

    static void setString(Context c, String key, String value) {
        if (value == null) get(c).edit().remove(key).apply();
        else get(c).edit().putString(key, value).apply();
    }

    static int customBackground(Context c) {
        return get(c).getInt(CUSTOM_BG, 0);
    }

    static int cardSize(Context c) {
        return get(c).getInt(CARD_SIZE, 2);
    }

    /** Car mode: true = page arrows on the left of the grid, false = right (default). */
    static boolean arrowsLeft(Context c) {
        return get(c).getBoolean(ARROWS_LEFT, false);
    }

    static boolean showHomeButton(Context c) {
        return get(c).getBoolean(SHOW_HOME_BUTTON, true);
    }

    static boolean showLogo(Context c) {
        return get(c).getBoolean(SHOW_LOGO, true);
    }

    static boolean recentsButton(Context c) {
        return get(c).getBoolean(RECENTS_BUTTON, true);
    }

    static boolean statusBar(Context c) {
        return get(c).getBoolean(STATUS_BAR, false);
    }

    /** The saved wallpaper in use, or null for a plain colour. */
    static String backgroundImage(Context c) {
        String p = get(c).getString(BG_IMAGE, null);
        return p != null && new java.io.File(p).isFile() ? p : null;
    }

    static void setBackgroundImage(Context c, String path) {
        get(c).edit().putString(BG_IMAGE, path).apply();
    }

    static int customAccent(Context c) {
        return get(c).getInt(CUSTOM_ACCENT, 0);
    }

    static boolean autoUpdate(Context c) {
        return get(c).getBoolean(AUTO_UPDATE, true);
    }

    static void setInt(Context c, String key, int value) {
        get(c).edit().putInt(key, value).apply();
    }

    // ---- which services fill Continue Watching
    static boolean plexInRow(Context c) {
        return get(c).getBoolean(PLEX_IN_ROW, true);
    }

    static boolean jellyfinInRow(Context c) {
        return get(c).getBoolean(JELLYFIN_IN_ROW, true);
    }

    static boolean setupDone(Context c) {
        return get(c).getBoolean(SETUP_DONE, false);
    }

    static boolean hook(Context c) {
        return get(c).getBoolean(HOOK, true);
    }

    static void setBool(Context c, String key, boolean value) {
        get(c).edit().putBoolean(key, value).apply();
    }

    // ---- background colour
    static int background(Context c) {
        return get(c).getInt(BACKGROUND, DEFAULT_BACKGROUND);
    }

    /** Choosing a colour also stops using a wallpaper picture. */
    static void setBackground(Context c, int color) {
        get(c).edit().putInt(BACKGROUND, color).remove(BG_IMAGE).apply();
    }

    // ---- Plex
    static String plexToken(Context c) {
        return get(c).getString(PLEX_TOKEN, null);
    }

    static String plexUser(Context c) {
        return get(c).getString(PLEX_USER, null);
    }

    static void setPlex(Context c, String token, String user) {
        SharedPreferences.Editor e = get(c).edit().putString(PLEX_TOKEN, token).putString(PLEX_USER, user);
        // A new sign-in (or signing out) forgets the old servers and row.
        e.remove(PLEX_SERVERS).remove(PLEX_ITEMS);
        e.apply();
    }

    /** False: selecting a show plays it. True: opens its page in Plex. */
    static boolean plexOpenDetails(Context c) {
        return get(c).getBoolean(PLEX_OPEN_DETAILS, false);
    }

    static String plexClientId(Context c) {
        String id = get(c).getString(PLEX_CLIENT_ID, null);
        if (id == null) {
            id = "simplehome-" + UUID.randomUUID();
            get(c).edit().putString(PLEX_CLIENT_ID, id).apply();
        }
        return id;
    }

    /** Remembered working address for a Plex server, so we try it first next time. */
    static String plexServerUri(Context c, String machineId) {
        return get(c).getString("plex_uri_" + machineId, null);
    }

    static void setPlexServerUri(Context c, String machineId, String uri) {
        get(c).edit().putString("plex_uri_" + machineId, uri).apply();
    }
}
