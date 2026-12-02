package com.simplehome.tv;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * "What's new in SimpleLauncher V1.1 (4.0)": shown once after SimpleLauncher updates to a new
 * build (never on a fresh install), and from Settings › Danger Zone › Show what's new.
 *
 * The notes live in res/values/whats_new.xml: change them with every build.
 */
public class WhatsNewActivity extends Screen {

    private ValueAnimator drift;

    /** e.g. "V1.1 (4.0)": the release, then the build part of the tag 021226-4.0. */
    static String versionLabel() {
        String tag = BuildConfig.BUILD_TAG;
        int dash = tag.indexOf('-');
        return BuildConfig.RELEASE_VERSION + " (" + (dash >= 0 ? tag.substring(dash + 1) : tag) + ")";
    }

    /** True once after an update: setup has been done before and this build hasn't been shown yet. */
    static boolean due(Context c) {
        if (!Prefs.setupDone(c)) return false;
        String seen = Prefs.get(c).getString(Prefs.SEEN_BUILD, null);
        return !BuildConfig.BUILD_TAG.equals(seen);
    }

    static void markSeen(Context c) {
        Prefs.get(c).edit().putString(Prefs.SEEN_BUILD, BuildConfig.BUILD_TAG).apply();
    }

    static void open(android.app.Activity from) {
        Screen.open(from, new Intent(from, WhatsNewActivity.class));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        markSeen(this);
        boolean car = Mode.car(this);

        FrameLayout frame = new FrameLayout(this);
        drift = Ui.drift(frame);
        int glowSize = car ? 700 : 900;
        View glow = Ui.glow(this, glowSize);
        FrameLayout.LayoutParams glp = new FrameLayout.LayoutParams(dp(glowSize), dp(glowSize));
        glp.leftMargin = dp(car ? 380 : 520);
        glp.topMargin = -dp(car ? 380 : 440);
        frame.addView(glow, glp);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(car ? 36 : 56), dp(car ? 24 : 36), dp(car ? 36 : 56), dp(car ? 20 : 30));
        frame.addView(root, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.logo);
        logo.setAdjustViewBounds(true);
        top.addView(logo, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(car ? 52 : 62)));
        TextView chip = text("UPDATED TO " + versionLabel().toUpperCase(), 12, 0xFF0C0F15);
        chip.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        chip.setLetterSpacing(0.1f);
        chip.setBackground(Ui.rounded(this, Color.WHITE, 8, 0, 0));
        chip.setPadding(dp(10), dp(5), dp(10), dp(5));
        LinearLayout.LayoutParams chp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        chp.setMargins(dp(14), 0, 0, 0);
        top.addView(chip, chp);
        root.addView(top);

        TextView title = text("What's new in SimpleLauncher " + versionLabel(), car ? 32 : 40, Color.WHITE);
        title.setPadding(0, dp(car ? 12 : 18), 0, dp(4));
        root.addView(title);
        root.addView(text("Your apps and settings came across. Here's what changed in this build.", car ? 16 : 17, Ui.TEXT_DIM));

        // Two columns of cards
        String[] items = getResources().getStringArray(R.array.whats_new);
        LinearLayout cols = new LinearLayout(this);
        cols.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout left = new LinearLayout(this), right = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        right.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < items.length; i++) {
            String[] parts = items[i].split("\\|", 2);
            View card = card(parts[0], parts.length > 1 ? parts[1] : "", car);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
            lp.setMargins(0, 0, 0, dp(car ? 10 : 14));
            (i % 2 == 0 ? left : right).addView(card, lp);
        }
        if (items.length % 2 == 1) right.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1f));
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        LinearLayout.LayoutParams r = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        r.setMargins(dp(car ? 12 : 16), 0, 0, 0);
        cols.addView(left, l);
        cols.addView(right, r);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        clp.setMargins(0, dp(car ? 14 : 22), 0, 0);
        root.addView(cols, clp);

        LinearLayout foot = new LinearLayout(this);
        foot.setGravity(Gravity.CENTER_VERTICAL);
        foot.addView(text("See this again any time: Settings › Danger Zone › Show what's new", 14, 0xFF8A93A6),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView go = text("Continue to home", car ? 17 : 16, 0);
        go.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        go.setGravity(Gravity.CENTER);
        go.setBackgroundResource(R.drawable.pill_bg);
        go.setTextColor(getResources().getColorStateList(R.color.pill_text, getTheme()));
        go.setPadding(dp(30), 0, dp(30), 0);
        go.setFocusable(true);
        go.setClickable(true);
        go.setOnClickListener(v -> finish());
        foot.addView(go, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(car ? 60 : 50)));
        root.addView(foot);

        setContentView(frame);
        if (!car) go.requestFocus();
    }

    @Override
    protected void onDestroy() {
        if (drift != null) drift.cancel();
        super.onDestroy();
    }

    private View card(String title, String body, boolean car) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(Ui.rounded(this, 0xD1151922, 14, 0, 0));
        c.setPadding(dp(car ? 16 : 22), dp(car ? 12 : 18), dp(car ? 16 : 22), dp(car ? 12 : 18));
        TextView t = text(title, car ? 18 : 19, Color.WHITE);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        c.addView(t);
        TextView b = text(body, car ? 14 : 15, Ui.TEXT_DIM);
        b.setPadding(0, dp(5), 0, 0);
        b.setLineSpacing(0, 1.3f);
        c.addView(b);
        return c;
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
