package com.simplehome.tv;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.graphics.Color;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Choose which apps appear on the home screen, and in what order. */
public class AppSelectionActivity extends Screen {

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Map<String, Ui.Tile> tiles = new LinkedHashMap<>();
    private List<Apps.Entry> apps = new ArrayList<>();
    private GridLayout grid;

    // Car mode: a touch layout like setup's Your apps
    private boolean car;
    private LinearLayout carLines;
    private TextView chosenCount;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        car = Mode.car(this);
        if (car) {
            buildCarLayout();
        } else {
            setContentView(R.layout.activity_app_selection);
            Ui.applyBackground(this, findViewById(R.id.root));
            grid = findViewById(R.id.grid);
            findViewById(R.id.done).setOnClickListener(v -> finish());
            int widthDp = getResources().getConfiguration().screenWidthDp;
            grid.setColumnCount(Math.max(3, (widthDp - 90) / (Ui.TILE_W + Ui.GAP)));
        }

        final Context app = getApplicationContext();
        new Thread(() -> {
            final List<Apps.Entry> list = Apps.load(app);
            main.post(() -> {
                if (isDestroyed()) return;
                apps = list;
                render();
            });
        }).start();
    }

    private void render() {
        if (car) {
            renderCar();
            return;
        }
        grid.removeAllViews();
        tiles.clear();
        for (final Apps.Entry e : apps) {
            Ui.Tile t = Ui.appTile(this, e);
            Ui.addBadge(this, t);
            t.root.setTag("sel:" + e.pkg);
            t.root.setOnClickListener(v -> toggle(e.pkg));
            t.root.setOnLongClickListener(v -> {
                showOptions(e);
                return true;
            });
            t.root.setOnKeyListener((v, keyCode, event) -> {
                if (keyCode != KeyEvent.KEYCODE_MENU) return false;
                if (event.getAction() == KeyEvent.ACTION_UP) showOptions(e);
                return true;
            });
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = Ui.dp(this, Ui.TILE_W);
            lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
            lp.setMargins(0, 0, Ui.dp(this, Ui.GAP), Ui.dp(this, 14));
            grid.addView(t.root, lp);
            tiles.put(e.pkg, t);
        }
        updateBadges();
        if (grid.getChildCount() > 0) grid.getChildAt(0).requestFocus();
    }

    /** Home-screen apps that are installed, in order. */
    private List<String> selected() {
        List<String> out = new ArrayList<>();
        for (String pkg : Prefs.favourites(this)) {
            if (tiles.containsKey(pkg)) out.add(pkg);
        }
        return out;
    }

    private void updateBadges() {
        List<String> sel = selected();
        for (Map.Entry<String, Ui.Tile> entry : tiles.entrySet()) {
            int index = sel.indexOf(entry.getKey());
            Ui.Tile t = entry.getValue();
            t.badge.setVisibility(index >= 0 ? View.VISIBLE : View.GONE);
            t.badge.setText(String.valueOf(index + 1));
            if (car) {
                // Chosen apps: a white ring and full brightness; the rest are dimmed.
                t.card.setBackground(Ui.rounded(this, Ui.CARD, 12, 3, index >= 0 ? Color.WHITE : Color.TRANSPARENT));
                t.root.setAlpha(index >= 0 ? 1f : 0.6f);
            }
        }
        if (chosenCount != null) chosenCount.setText(sel.size() + " chosen");
    }

    // ------------------------------------------------------------------ Car mode

    private void buildCarLayout() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(Ui.dp(this, 36), Ui.dp(this, 22), Ui.dp(this, 36), Ui.dp(this, 18));
        Ui.applyBackground(this, root);

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.logo);
        logo.setAdjustViewBounds(true);
        head.addView(logo, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(this, 44)));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 12), 0);
        texts.addView(CarUi.text(this, "Apps", 30, Color.WHITE));
        texts.addView(CarUi.text(this, "Tap an app to add it to your home screen or take it off. Hold one on the home screen to move it.", 16, Ui.TEXT_DIM));
        head.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        chosenCount = CarUi.text(this, "", 16, 0xFF8A93A6);
        head.addView(chosenCount);
        root.addView(head);

        LinearLayout area = new LinearLayout(this);
        area.setGravity(Gravity.CENTER_VERTICAL);
        final ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipChildren(true);
        scroll.setClipToPadding(true);
        carLines = new LinearLayout(this);
        carLines.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(carLines);
        area.addView(scroll, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));

        final LinearLayout arrows = new LinearLayout(this);
        arrows.setOrientation(LinearLayout.VERTICAL);
        arrows.setGravity(Gravity.CENTER);
        final TextView up = arrow("\u25B2", () -> scroll.smoothScrollBy(0, -(int) (scroll.getHeight() * 0.9f)));
        final TextView page = CarUi.text(this, "", 14, 0xFF8A93A6);
        page.setGravity(Gravity.CENTER);
        page.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 12));
        final TextView down = arrow("\u25BC", () -> scroll.smoothScrollBy(0, (int) (scroll.getHeight() * 0.9f)));
        arrows.addView(up);
        arrows.addView(page);
        arrows.addView(down);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        alp.setMargins(Ui.dp(this, 18), 0, 0, 0);
        area.addView(arrows, alp);
        final Runnable refresh = () -> {
            int vp = scroll.getHeight(), all = carLines.getHeight();
            boolean more = vp > 0 && all > vp + Ui.dp(this, 2);
            arrows.setVisibility(more ? View.VISIBLE : View.INVISIBLE);
            if (!more) return;
            int sy = scroll.getScrollY();
            up.setAlpha(sy > 2 ? 1f : 0.3f);
            down.setAlpha(sy < all - vp - 2 ? 1f : 0.3f);
            int pages = (int) Math.ceil(all / (float) vp);
            page.setText(Math.min(pages, Math.round(sy / (float) vp) + 1) + "/" + pages);
        };
        scroll.setOnScrollChangeListener((v, x, y, ox, oy) -> refresh.run());
        carLines.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> scroll.post(refresh));
        LinearLayout.LayoutParams arealp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        arealp.setMargins(0, Ui.dp(this, 16), 0, 0);
        root.addView(area, arealp);

        LinearLayout foot = new LinearLayout(this);
        foot.setGravity(Gravity.RIGHT);
        TextView done = CarUi.text(this, "Done", 17, 0);
        done.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
        done.setGravity(Gravity.CENTER);
        done.setBackgroundResource(R.drawable.pill_bg);
        done.setTextColor(getResources().getColorStateList(R.color.pill_text, getTheme()));
        done.setPadding(Ui.dp(this, 38), 0, Ui.dp(this, 38), 0);
        done.setClickable(true);
        done.setFocusable(true);
        done.setOnClickListener(v -> finish());
        foot.addView(done, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(this, 56)));
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        flp.setMargins(0, Ui.dp(this, 12), 0, 0);
        root.addView(foot, flp);
        setContentView(root);
        carLines.addView(CarUi.text(this, "Finding your apps\u2026", 17, Ui.TEXT_DIM));
    }

    private void renderCar() {
        carLines.removeAllViews();
        tiles.clear();
        final int across = 4, gap = 14, arrowsDp = 56 + 18;
        float widthDp = getResources().getDisplayMetrics().widthPixels / getResources().getDisplayMetrics().density;
        int tileW = Math.max(120, (int) ((widthDp - 72 - arrowsDp - (across - 1) * gap) / across));
        LinearLayout line = null;
        for (int i = 0; i < apps.size(); i++) {
            final Apps.Entry e = apps.get(i);
            if (i % across == 0) {
                line = new LinearLayout(this);
                carLines.addView(line, CarUi.gapAbove(this, i == 0 ? 0 : 14));
            }
            Ui.Tile t = Ui.appTile(this, e, tileW);
            Ui.addBadge(this, t);
            t.root.setOnClickListener(v -> toggle(e.pkg));
            t.root.setOnLongClickListener(v -> {
                showOptions(e);
                return true;
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(this, tileW), ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(i % across == 0 ? 0 : Ui.dp(this, gap), 0, 0, 0);
            line.addView(t.root, lp);
            tiles.put(e.pkg, t);
        }
        updateBadges();
    }

    private TextView arrow(String glyph, Runnable onTap) {
        TextView t = CarUi.text(this, glyph, 18, Color.WHITE);
        t.setGravity(Gravity.CENTER);
        t.setBackground(Ui.rounded(this, 0x24FFFFFF, 28, 0, 0));
        t.setClickable(true);
        t.setOnClickListener(v -> onTap.run());
        t.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 56), Ui.dp(this, 56)));
        return t;
    }

    private void toggle(String pkg) {
        List<String> favs = Prefs.favourites(this);
        if (favs.contains(pkg)) {
            favs.remove(pkg);
        } else {
            favs.add(pkg);
        }
        Prefs.setFavourites(this, favs);
        updateBadges();
    }

    private void move(String pkg, int direction) {
        List<String> favs = Prefs.favourites(this);
        List<String> sel = selected();
        int from = sel.indexOf(pkg);
        int to = from + direction;
        if (from < 0 || to < 0 || to >= sel.size()) return;
        Collections.swap(favs, favs.indexOf(pkg), favs.indexOf(sel.get(to)));
        Prefs.setFavourites(this, favs);
        updateBadges();
    }

    private void showOptions(final Apps.Entry e) {
        List<String> sel = selected();
        int index = sel.indexOf(e.pkg);
        List<String> labels = new ArrayList<>();
        final List<Runnable> actions = new ArrayList<>();

        labels.add("Open " + e.label);
        actions.add(() -> Apps.launch(this, e));
        if (index > 0) {
            labels.add("Move earlier (to " + index + ")");
            actions.add(() -> move(e.pkg, -1));
        }
        if (index >= 0 && index < sel.size() - 1) {
            labels.add("Move later (to " + (index + 2) + ")");
            actions.add(() -> move(e.pkg, 1));
        }
        labels.add(index >= 0 ? "Remove from home screen" : "Add to home screen");
        actions.add(() -> toggle(e.pkg));
        if (Prefs.customArt(this) && !Apps.UPDATER.equals(e.pkg)) {
            labels.add("Change its artwork or name");
            actions.add(() -> ArtworkActivity.open(this, e));
        }
        labels.add("App info");
        actions.add(() -> Apps.openAppInfo(this, e.pkg));

        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(e.label)
                .setItems(labels.toArray(new String[0]), (d, which) -> actions.get(which).run())
                .show();
    }
}
