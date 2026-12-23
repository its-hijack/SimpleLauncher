package com.simplehome.tv;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.BitmapDrawable;
import android.util.LruCache;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;

/**
 * Your own artwork and names for apps (Settings › Customisation › Your own artwork, off unless switched on),
 * as on SimpleLauncher for Windows. Pictures are searched by name on SteamGridDB, saved on the device and
 * shown in place of the app's own banner; names replace the app's own name. Network calls: off the main thread.
 */
final class Artwork {

    private static final String API = "https://www.steamgriddb.com/api/v2";

    private Artwork() {
    }

    static final class Option {
        String thumb;
        String url;
        String game;
    }

    static boolean hasKey(Context c) {
        String k = Prefs.sgdbKey(c);
        return k != null && !k.trim().isEmpty();
    }

    // ------------------------------------------------------------------ on the tiles

    private static final LruCache<String, Bitmap> pictures = new LruCache<>(24);

    /** Puts your names and pictures on the apps (when the option is on). Called as the app list loads. */
    static void apply(Context c, List<Apps.Entry> list) {
        if (!Prefs.customArt(c)) return;
        for (Apps.Entry e : list) {
            if (Apps.UPDATER.equals(e.pkg)) continue;
            String name = Prefs.appName(c, e.pkg);
            if (name != null && !name.trim().isEmpty()) {
                e.ownLabel = e.label;
                e.label = name.trim();
            }
            String art = Prefs.appArt(c, e.pkg);
            if (art == null) continue;
            Bitmap b = picture(art);
            if (b != null) {
                e.banner = new BitmapDrawable(c.getResources(), b);
                e.icon = null;
            }
        }
    }

    static Bitmap picture(String path) {
        Bitmap b = pictures.get(path);
        if (b != null) return b;
        if (!new File(path).exists()) return null;
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(path, o);
        int sample = 1;
        while (o.outWidth / (sample * 2) >= 640) sample *= 2;   // tiles never need more than ~640px across
        o = new BitmapFactory.Options();
        o.inSampleSize = sample;
        b = BitmapFactory.decodeFile(path, o);
        if (b != null) pictures.put(path, b);
        return b;
    }

    /** Back to the app's own banner (and name, if nameToo). */
    static void clear(Context c, String pkg, boolean nameToo) {
        String art = Prefs.appArt(c, pkg);
        if (art != null) {
            pictures.remove(art);
            //noinspection ResultOfMethodCallIgnored
            new File(art).delete();
        }
        Prefs.setString(c, Prefs.APP_ART + pkg, null);
        if (nameToo) Prefs.setString(c, Prefs.APP_NAME + pkg, null);
    }

    // ------------------------------------------------------------------ SteamGridDB

    /** Banner-shaped pictures for a name, best matches first. Empty if nothing was found (or no key). */
    static List<Option> search(Context c, String name, int max) {
        List<Option> results = new ArrayList<>();
        String key = Prefs.sgdbKey(c);
        if (key == null || key.trim().isEmpty() || name == null || name.trim().isEmpty()) return results;
        try {
            JSONObject found = new JSONObject(get(API + "/search/autocomplete/" + URLEncoder.encode(name.trim(), "UTF-8").replace("+", "%20"), key));
            JSONArray games = found.optJSONArray("data");
            for (int g = 0; games != null && g < Math.min(3, games.length()) && results.size() < max; g++) {
                JSONObject game = games.getJSONObject(g);
                int id = game.getInt("id");
                String gameName = game.optString("name", name);
                for (String path : new String[]{"/grids/game/" + id + "?dimensions=460x215,920x430", "/heroes/game/" + id}) {
                    if (results.size() >= max) break;
                    try {
                        JSONArray data = new JSONObject(get(API + path, key)).optJSONArray("data");
                        for (int i = 0; data != null && i < data.length() && results.size() < max; i++) {
                            JSONObject img = data.getJSONObject(i);
                            String url = img.optString("url", null);
                            if (url == null || url.endsWith(".webm") || url.endsWith(".webp")) continue;
                            Option o = new Option();
                            o.url = url;
                            o.thumb = img.optString("thumb", url);
                            o.game = gameName;
                            results.add(o);
                        }
                    } catch (Exception ignored) {
                        // that kind of picture isn't available for this game
                    }
                }
            }
        } catch (Exception ignored) {
            // no connection or a bad key: no results
        }
        return results;
    }

    /** Downloads a picture and makes it the app's artwork. */
    static boolean save(Context c, String pkg, String url) {
        try {
            byte[] bytes = download(url, null);
            File dir = new File(c.getFilesDir(), "art");
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
            File out = new File(dir, pkg.replaceAll("[^A-Za-z0-9._-]", "_") + "-" + System.currentTimeMillis() + ".img");
            try (FileOutputStream f = new FileOutputStream(out)) {
                f.write(bytes);
            }
            if (BitmapFactory.decodeFile(out.getPath()) == null) {
                //noinspection ResultOfMethodCallIgnored
                out.delete();
                return false;
            }
            clear(c, pkg, false);
            Prefs.setString(c, Prefs.APP_ART + pkg, out.getPath());
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** A thumbnail for the search results. */
    static Bitmap thumb(String url) {
        try {
            byte[] bytes = download(url, null);
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(bytes, 0, bytes.length, o);
            int sample = 1;
            while (o.outWidth / (sample * 2) >= 360) sample *= 2;
            o = new BitmapFactory.Options();
            o.inSampleSize = sample;
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.length, o);
        } catch (Exception e) {
            return null;
        }
    }

    /** Finds a picture for each of these apps that has no artwork of its own yet. Returns how many it found. */
    static int fillIn(Context c, List<Apps.Entry> apps) {
        int found = 0;
        for (Apps.Entry e : apps) {
            if (Apps.UPDATER.equals(e.pkg) || Prefs.appArt(c, e.pkg) != null) continue;
            String name = Prefs.appName(c, e.pkg);
            List<Option> o = search(c, name != null ? name : e.label, 1);
            if (!o.isEmpty() && save(c, e.pkg, o.get(0).url)) found++;
        }
        return found;
    }

    private static String get(String url, String key) throws Exception {
        return new String(download(url, key), "UTF-8");
    }

    private static byte[] download(String url, String key) throws Exception {
        HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
        con.setConnectTimeout(8000);
        con.setReadTimeout(15000);
        con.setRequestProperty("User-Agent", "SimpleLauncher");
        if (key != null) con.setRequestProperty("Authorization", "Bearer " + key);
        try {
            if (con.getResponseCode() / 100 != 2) throw new java.io.IOException("HTTP " + con.getResponseCode());
            try (InputStream in = con.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                    if (out.size() > 12 * 1024 * 1024) throw new java.io.IOException("too big");
                }
                return out.toByteArray();
            }
        } finally {
            con.disconnect();
        }
    }
}
