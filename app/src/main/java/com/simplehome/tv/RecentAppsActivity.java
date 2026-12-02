package com.simplehome.tv;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Car mode's Recent apps, when Android's own Recents screen can't be opened (it can only be
 * reached through the HomeCatch accessibility service): the apps last opened from SimpleLauncher,
 * newest first, as big touch tiles.
 */
public class RecentAppsActivity extends Screen {

    private final Handler main = new Handler(Looper.getMainLooper());
    private LinearLayout grid;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(34), dp(22), dp(34), dp(20));
        Ui.applyBackground(this, root);

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = pill("‹  Home");
        back.setOnClickListener(v -> finish());
        header.addView(back, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(56)));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(dp(16), 0, 0, 0);
        texts.addView(text("Recent apps", 28, Color.WHITE));
        texts.addView(text("The apps you opened last, newest first. Tap one to go back to it.", 15, Ui.TEXT_DIM));
        header.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView clear = pill("Clear");
        clear.setOnClickListener(v -> {
            Prefs.get(this).edit().remove("recent_apps").apply();
            draw(new ArrayList<>());
        });
        header.addView(clear, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(56)));
        root.addView(header);

        ScrollView scroll = new ScrollView(this);
        scroll.setClipChildren(true);
        scroll.setClipToPadding(true);
        grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        grid.setGravity(Gravity.CENTER_HORIZONTAL);
        scroll.addView(grid);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        slp.setMargins(0, dp(18), 0, 0);
        root.addView(scroll, slp);
        setContentView(root);

        grid.addView(text("Loading…", 16, Ui.TEXT_DIM));
        final Context app = getApplicationContext();
        new Thread(() -> {
            List<Apps.Entry> all = Apps.load(app);
            Map<String, Apps.Entry> byPkg = new HashMap<>();
            for (Apps.Entry e : all) byPkg.put(e.pkg, e);
            final List<Apps.Entry> recent = new ArrayList<>();
            for (String p : Apps.recent(app)) if (byPkg.containsKey(p)) recent.add(byPkg.get(p));
            main.post(() -> {
                if (!isDestroyed()) draw(recent);
            });
        }, "recent-apps").start();
    }

    private void draw(List<Apps.Entry> recent) {
        grid.removeAllViews();
        if (recent.isEmpty()) {
            TextView none = text("Apps you open from SimpleLauncher will show here.", 17, Ui.TEXT_DIM);
            none.setPadding(0, dp(30), 0, 0);
            grid.addView(none);
            return;
        }
        int across = 4, gap = 16;
        float widthDp = getResources().getDisplayMetrics().widthPixels / getResources().getDisplayMetrics().density;
        int w = Math.max(120, (int) ((widthDp - 68 - (across - 1) * gap) / across));
        LinearLayout line = null;
        for (int i = 0; i < recent.size(); i++) {
            final Apps.Entry e = recent.get(i);
            if (i % across == 0) {
                line = new LinearLayout(this);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.setMargins(0, i == 0 ? 0 : dp(14), 0, 0);
                grid.addView(line, lp);
            }
            Ui.Tile t = Ui.appTile(this, e, w);
            t.root.setOnClickListener(v -> {
                Apps.launch(this, e);
                finish();
            });
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(dp(w), ViewGroup.LayoutParams.WRAP_CONTENT);
            tp.setMargins(i % across == 0 ? 0 : dp(gap), 0, 0, 0);
            line.addView(t.root, tp);
        }
    }

    private TextView pill(String label) {
        TextView b = text(label, 17, 0);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(24), 0, dp(24), 0);
        b.setBackground(Ui.rounded(this, 0x1FFFFFFF, 16, 0, 0));
        b.setTextColor(0xFFE6E9EF);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        b.setClickable(true);
        b.setFocusable(true);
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
