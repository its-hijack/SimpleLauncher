package com.simplehome.tv;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/**
 * "Change its artwork or name" for one app (Settings › Customisation › Your own artwork must be on):
 * your own name for it, and a picture from SteamGridDB, as on SimpleLauncher for Windows.
 */
public class ArtworkActivity extends Screen {

    static final String EXTRA_PKG = "pkg";
    static final String EXTRA_LABEL = "label";

    private String pkg, ownLabel;
    private EditText nameBox, searchBox;
    private GridLayout results;
    private TextView status;
    private FrameLayout previewHolder;
    private final Handler main = new Handler(Looper.getMainLooper());
    private int searchId;

    static void open(android.app.Activity from, Apps.Entry e) {
        Screen.open(from, new Intent(from, ArtworkActivity.class)
                .putExtra(EXTRA_PKG, e.pkg).putExtra(EXTRA_LABEL, e.ownLabel != null ? e.ownLabel : e.label));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        pkg = getIntent().getStringExtra(EXTRA_PKG);
        ownLabel = getIntent().getStringExtra(EXTRA_LABEL);
        if (pkg == null) {
            finish();
            return;
        }
        boolean car = Mode.car(this);
        String custom = Prefs.appName(this, pkg);
        String shown = custom != null ? custom : ownLabel;

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(car ? 32 : 48), dp(car ? 22 : 30), dp(car ? 32 : 48), dp(car ? 18 : 24));
        Ui.applyBackground(this, root);

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.logo);
        logo.setAdjustViewBounds(true);
        header.addView(logo, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(car ? 38 : 30)));
        TextView title = text("Artwork and name \u00B7 " + shown, car ? 24 : 22, Color.WHITE);
        title.setPadding(dp(12), 0, 0, 0);
        header.addView(title);
        root.addView(header);

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        blp.setMargins(0, dp(20), 0, 0);
        root.addView(body, blp);

        // Left: how it looks, its name, and going back to the app's own.
        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.addView(label("HOW IT LOOKS"));
        previewHolder = new FrameLayout(this);
        left.addView(previewHolder);
        left.addView(label("NAME"), gapAbove(18));
        nameBox = input(shown, "The app's name");
        nameBox.setOnEditorActionListener((v, actionId, ev) -> {
            saveName();
            return false;
        });
        nameBox.setOnFocusChangeListener((v, has) -> {
            if (!has) saveName();
        });
        left.addView(nameBox);
        left.addView(button("Use the app's own picture", false, () -> {
            Artwork.clear(this, pkg, false);
            refreshPreview();
            Apps.toast(this, "Back to the app's own picture");
        }), gapAbove(16));
        left.addView(button("Use the app's own name", false, () -> {
            Prefs.setString(this, Prefs.APP_NAME + pkg, null);
            nameBox.setText(ownLabel);
            refreshPreview();
        }), gapAbove(8));
        left.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1f));
        View done = button("Done", true, () -> {
            saveName();
            finish();
        });
        left.addView(done);
        body.addView(left, new LinearLayout.LayoutParams(dp(car ? 300 : 280), ViewGroup.LayoutParams.MATCH_PARENT));

        // Right: search SteamGridDB and pick a picture.
        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.addView(label("PICTURES FROM STEAMGRIDDB"));
        LinearLayout searchRow = new LinearLayout(this);
        searchRow.setGravity(Gravity.CENTER_VERTICAL);
        searchBox = input(shown, "Search for…");
        searchBox.setOnEditorActionListener((v, actionId, ev) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE
                    || (ev != null && ev.getKeyCode() == KeyEvent.KEYCODE_ENTER)) {
                search();
                return true;
            }
            return false;
        });
        searchRow.addView(searchBox, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        View go = button("Search", false, this::search);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        glp.setMargins(dp(10), 0, 0, 0);
        go.setLayoutParams(glp);
        go.setPadding(dp(22), 0, dp(22), 0);
        searchRow.addView(go);
        right.addView(searchRow);
        status = text("", 13, Ui.TEXT_DIM);
        status.setPadding(0, dp(10), 0, dp(6));
        right.addView(status);
        ScrollView scroll = new ScrollView(this);
        scroll.setClipToPadding(false);
        scroll.setPadding(dp(6), dp(6), dp(6), dp(6));
        results = new GridLayout(this);
        results.setColumnCount(3);
        scroll.addView(results);
        right.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        rlp.setMargins(dp(car ? 28 : 36), 0, 0, 0);
        body.addView(right, rlp);

        setContentView(root);
        refreshPreview();
        if (!Artwork.hasKey(this)) {
            status.setText("Add your SteamGridDB key in Settings \u203A Customisation \u203A Your own artwork to search for pictures.");
        } else {
            search();
        }
        done.requestFocus();
    }

    @Override
    protected void onPause() {
        super.onPause();
        saveName();
    }

    private void saveName() {
        if (nameBox == null) return;
        String n = nameBox.getText().toString().trim();
        Prefs.setString(this, Prefs.APP_NAME + pkg, n.isEmpty() || n.equals(ownLabel) ? null : n);
    }

    /** The tile as it'll look on the home screen. */
    private void refreshPreview() {
        previewHolder.removeAllViews();
        Apps.Entry e = new Apps.Entry();
        e.pkg = pkg;
        e.label = nameBox != null && nameBox.getText().length() > 0 ? nameBox.getText().toString() : ownLabel;
        String art = Prefs.appArt(this, pkg);
        Bitmap b = art != null ? Artwork.picture(art) : null;
        if (b != null) {
            e.banner = new android.graphics.drawable.BitmapDrawable(getResources(), b);
        } else {
            try {
                Intent launch = getPackageManager().getLeanbackLaunchIntentForPackage(pkg);
                if (launch == null) launch = getPackageManager().getLaunchIntentForPackage(pkg);
                e.banner = getPackageManager().getApplicationBanner(pkg);
                if (e.banner == null) e.icon = getPackageManager().getApplicationIcon(pkg);
            } catch (Exception ignored) {
            }
        }
        Ui.Tile t = Ui.appTile(this, e, 220);
        t.root.setFocusable(false);
        t.root.setClickable(false);
        previewHolder.addView(t.root);
    }

    private void search() {
        final String q = searchBox.getText().toString().trim();
        if (q.isEmpty()) return;
        if (!Artwork.hasKey(this)) {
            status.setText("Add your SteamGridDB key in Settings \u203A Customisation \u203A Your own artwork first.");
            return;
        }
        final int id = ++searchId;
        status.setText("Looking for \u201C" + q + "\u201D\u2026");
        results.removeAllViews();
        final android.content.Context app = getApplicationContext();
        new Thread(() -> {
            final List<Artwork.Option> found = Artwork.search(app, q, 12);
            main.post(() -> {
                if (id != searchId || isDestroyed()) return;
                status.setText(found.isEmpty() ? "Nothing found. Try a shorter or different name."
                        : "Select a picture to use it.");
                for (Artwork.Option o : found) results.addView(result(o));
            });
        }).start();
    }

    private View result(final Artwork.Option o) {
        int w = Mode.car(this) ? 200 : 172, h = Math.round(w * Ui.TILE_H / (float) Ui.TILE_W);
        FrameLayout card = new FrameLayout(this);
        card.setFocusable(true);
        card.setClickable(true);
        card.setBackground(Ui.cardBackground(this));
        card.setPadding(dp(3), dp(3), dp(3), dp(3));
        card.setContentDescription(o.game);
        final ImageView image = new ImageView(this);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        image.setDuplicateParentStateEnabled(true);
        card.addView(image, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        new Thread(() -> {
            final Bitmap b = Artwork.thumb(o.thumb);
            main.post(() -> {
                if (b != null && !isDestroyed()) image.setImageBitmap(b);
            });
        }).start();
        card.setOnClickListener(v -> {
            status.setText("Saving\u2026");
            final android.content.Context app = getApplicationContext();
            new Thread(() -> {
                final boolean ok = Artwork.save(app, pkg, o.url);
                main.post(() -> {
                    if (isDestroyed()) return;
                    status.setText(ok ? "Using that picture. Select another to change it." : "Couldn't download that picture. Try another.");
                    refreshPreview();
                });
            }).start();
        });
        Ui.scaleOnFocus(card, card);
        GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
        lp.width = dp(w);
        lp.height = dp(h);
        lp.setMargins(0, 0, dp(14), dp(14));
        card.setLayoutParams(lp);
        return card;
    }

    // ------------------------------------------------------------------ bits

    private EditText input(String value, String hint) {
        EditText e = new EditText(this);
        e.setText(value);
        e.setHint(hint);
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        e.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        e.setTextColor(Color.WHITE);
        e.setHintTextColor(0xFF6B7486);
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        e.setPadding(dp(14), dp(10), dp(14), dp(10));
        e.setBackground(Ui.rowBackground(this));
        e.setTextColor(Ui.focusColors(0xFF0C0F15, Color.WHITE));
        return e;
    }

    private TextView label(String s) {
        TextView t = text(s, 12, 0xFF8A93A6);
        t.setLetterSpacing(0.15f);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setPadding(0, 0, 0, dp(8));
        return t;
    }

    private View button(String label, boolean primary, Runnable onClick) {
        TextView b = text(label, 15, 0);
        b.setGravity(Gravity.CENTER);
        b.setBackgroundResource(R.drawable.pill_bg);
        b.setTextColor(getResources().getColorStateList(R.color.pill_text, getTheme()));
        if (primary) b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        b.setFocusable(true);
        b.setClickable(true);
        b.setMinHeight(dp(44));
        b.setOnClickListener(v -> onClick.run());
        return b;
    }

    private LinearLayout.LayoutParams gapAbove(int dpGap) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(dpGap), 0, 0);
        return lp;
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
