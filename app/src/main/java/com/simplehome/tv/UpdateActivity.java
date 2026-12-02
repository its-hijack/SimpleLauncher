package com.simplehome.tv;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Software update (Settings › Information, or the Launcher Updater tile). Checks GitHub when opened, then shows
 * one of: up to date, update available, the one-time "allow updates" step, downloading, or a problem.
 */
public class UpdateActivity extends Screen {

    static final String EXTRA_INSTALL_RESULT = "install_result";
    static final String EXTRA_INSTALL_MESSAGE = "install_message";
    /** Opened from the Launcher Updater tile: leaving goes straight back to the home screen. */
    static final String EXTRA_FROM_HOME = "from_home";

    private static final int GREEN = 0xFF4ADE80;
    private static final int RED = 0xFFF87171;
    private static final int AMBER = 0xFFFBBF24;
    private static final int BLUE = 0xFF6FB1FF;
    private static final int PANEL = 0xFF151922;
    private static final int INSET = 0xFF0A0C11;
    private static final int LINE = 0xFF232836;
    private static final int LABEL = 0xFF8A93A6;

    private enum State { CHECKING, UP_TO_DATE, AVAILABLE, PERMISSION, DOWNLOADING, WAITING, ERROR }

    private LinearLayout root;

    private State state;
    private Updater.Release release;
    private volatile boolean cancelled;
    private boolean destroyed;
    private int generation;        // ignores results from a check or download that was replaced

    // Download progress views (only while downloading)
    private View progressFill;
    private View progressRest;
    private TextView progressBytes;
    private TextView progressPercent;

    private boolean fromHome;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        fromHome = getIntent().getBooleanExtra(EXTRA_FROM_HOME, false);
        buildLayout();
        if (!handleInstallResult(getIntent())) check();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        handleInstallResult(intent);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Back from the "Install unknown apps" setting: carry straight on once it's allowed.
        if (state == State.PERMISSION && Updater.canInstall(this)) download();
    }

    @Override
    public void finish() {
        super.finish();
        if (fromHome) {
            // Back to the home screen, whatever was opened on the way here.
            Intent home = new Intent(this, MainActivity.class);
            home.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            Apps.tryStart(this, home);
        }
    }

    @Override
    protected void onDestroy() {
        destroyed = true;
        cancelled = true;
        super.onDestroy();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK && state == State.DOWNLOADING) {
            cancelDownload();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    // ------------------------------------------------------------------ flow

    private void check() {
        final int gen = ++generation;
        show(State.CHECKING);
        new Thread(() -> {
            Updater.Release r = null;
            Updater.UpdateException error = null;
            try {
                r = Updater.latest(this);
            } catch (Updater.UpdateException e) {
                error = e;
            }
            final Updater.Release found = r;
            final Updater.UpdateException failed = error;
            runOnUiThread(() -> {
                if (destroyed || gen != generation) return;
                if (failed != null) {
                    showError(failed.title, failed.getMessage());
                    return;
                }
                release = found;
                show(Updater.isNewer(found.build, BuildConfig.BUILD_TAG) ? State.AVAILABLE : State.UP_TO_DATE);
            });
        }, "update-check").start();
    }

    private void startUpdate() {
        if (!Updater.canInstall(this)) {
            show(State.PERMISSION);
            return;
        }
        download();
    }

    private void download() {
        final int gen = ++generation;
        cancelled = false;
        show(State.DOWNLOADING);
        final Updater.Release r = release;
        new Thread(() -> {
            boolean started = false;
            Updater.UpdateException error = null;
            try {
                started = Updater.downloadAndInstall(this, r, new Updater.Progress() {
                    @Override
                    public void onProgress(long done, long total) {
                        runOnUiThread(() -> {
                            if (!destroyed && gen == generation) setProgress(done, total);
                        });
                    }

                    @Override
                    public boolean cancelled() {
                        return cancelled || gen != generation;
                    }
                });
            } catch (Updater.UpdateException e) {
                error = e;
            }
            final boolean ok = started;
            final Updater.UpdateException failed = error;
            runOnUiThread(() -> {
                if (destroyed || gen != generation) return;
                if (failed != null) showError(failed.title, failed.getMessage());
                else if (ok) show(State.WAITING);
                else show(State.AVAILABLE);
            });
        }, "update-download").start();
    }

    private void cancelDownload() {
        cancelled = true;
        generation++;
        show(State.AVAILABLE);
    }

    /** Android's installer reported back (see InstallReceiver). */
    private boolean handleInstallResult(Intent intent) {
        String result = intent != null ? intent.getStringExtra(EXTRA_INSTALL_RESULT) : null;
        if (result == null) return false;
        intent.removeExtra(EXTRA_INSTALL_RESULT);
        generation++;
        if ("cancelled".equals(result)) {
            if (release != null) {
                show(State.AVAILABLE);
                Apps.toast(this, "Update cancelled. Nothing was changed.");
            } else {
                check();
            }
        } else {
            String why = intent.getStringExtra(EXTRA_INSTALL_MESSAGE);
            showError("The update couldn't be installed",
                    "Your device refused the new build" + (why != null && !why.isEmpty() ? " (" + why + ")" : "")
                            + ". Your current SimpleLauncher is still installed and working.");
        }
        return true;
    }

    // ------------------------------------------------------------------ screens

    private String errorTitle;
    private String errorMessage;

    private void showError(String title, String message) {
        errorTitle = title;
        errorMessage = message;
        show(State.ERROR);
    }

    private void show(State s) {
        state = s;
        heroExtra.removeAllViews();
        panelBody.removeAllViews();
        actions.removeAllViews();
        progressFill = progressRest = null;
        versionsBox.setVisibility(View.GONE);
        panel.setVisibility(View.VISIBLE);
        if (backHint != null) backHint.setText("Back to return");
        footer.setText("Updates come from " + Updater.REPO_URL);
        String running = BuildConfig.BUILD_TAG;
        String here = BuildConfig.RELEASE_VERSION + " · " + running;

        switch (s) {
            case CHECKING:
                hero(ICON_CHECK, "CHECKING", BLUE, "Checking GitHub…", "Looking for a newer build than " + running + ".");
                panel.setVisibility(View.GONE);
                break;

            case UP_TO_DATE: {
                hero(ICON_TICK, "UP TO DATE", GREEN, "You're up to date",
                        here + " is the newest release · " + Updater.lastChecked(this).replace("Last checked: ", "Checked "));
                versions(here, release.version + " · " + release.build, true);
                notes("IN THIS VERSION · " + WhatsNewActivity.versionLabel(), release.notes);
                button("Done", true, this::finish);
                button("Check again", false, this::check);
                note("Launcher Updater on the home screen opens this page.");
                break;
            }

            case AVAILABLE: {
                footer.setText("Updates come from " + Updater.REPO_URL + " · Your apps and settings are kept");
                StringBuilder sub = new StringBuilder("Build ").append(release.build);
                if (Updater.size(release.apkSize) != null) sub.append(" · ").append(Updater.size(release.apkSize));
                if (release.published != null) sub.append(" · Released ").append(release.published);
                hero(ICON_DOWNLOAD, "UPDATE AVAILABLE", BLUE, "SimpleLauncher " + release.version, sub.toString());
                versions(here, release.version + " · " + release.build, false);
                notes("WHAT'S NEW", release.notes);
                button("Download and install", true, this::startUpdate);
                button("Not now", false, this::finish);
                note("Your apps and settings are kept.");
                break;
            }

            case PERMISSION: {
                footer.setText(Mode.fireTv(this)
                        ? "Fire TV keeps this under Settings › My Fire TV › Developer options › Install unknown apps"
                        : "Android keeps this under Settings › Apps › Special app access › Install unknown apps");
                hero(ICON_KEY, "ONE-TIME STEP", AMBER, "Allow SimpleLauncher to install updates",
                        "Your device needs your OK once before an app can install its own updates.");
                panelLabel.setText("HOW");
                step("1", car ? "Tap Open settings" : "Select Open settings");
                step("2", "Find SimpleLauncher in the list");
                step("3", "Switch it on, then go back");
                button("Open settings", true, () -> {
                    if (!Updater.openInstallSetting(this)) Apps.toast(this, "Couldn't open your device's settings");
                });
                button("Cancel", false, () -> show(State.AVAILABLE));
                break;
            }

            case DOWNLOADING: {
                if (backHint != null) backHint.setText("Back to cancel");
                footer.setText("Updates come from " + Updater.REPO_URL + " · Your apps and settings are kept");
                hero(ICON_DOWNLOAD, "DOWNLOADING", BLUE, "Getting build " + release.build, "Keep this screen open. It only takes a few seconds.");
                progressBar();
                notes("WHAT'S NEW", release.notes);
                button("Cancel", true, this::cancelDownload);
                note("When it's downloaded, your device asks you to confirm. Choose Install.");
                break;
            }

            case WAITING: {
                hero(ICON_DOWNLOAD, "ALMOST DONE", BLUE, "Choose Install on your screen",
                        "SimpleLauncher closes for a moment, then opens again on build " + release.build + ".");
                panelLabel.setText("DON'T SEE IT?");
                infoText("Go back, then choose Download and install again.");
                button("Back", true, () -> show(State.AVAILABLE));
                break;
            }

            case ERROR: {
                hero(ICON_ERROR, "COULDN'T UPDATE", RED, errorTitle, errorMessage);
                panelLabel.setText("IF THIS KEEPS HAPPENING");
                infoText("Please leave a bug report at " + Updater.ISSUES_URL
                        + ", then reinstall SimpleLauncher from your computer.");
                button("Try again", true, release != null && "The download didn't finish".equals(errorTitle)
                        ? this::startUpdate : this::check);
                button("Back", false, this::finish);
                break;
            }
        }

        content.setAlpha(0f);
        content.animate().alpha(1f).setDuration(220).start();
        if (!car && actions.getChildCount() > 0) actions.getChildAt(0).requestFocus();
    }

    // ------------------------------------------------------------------ layout
    //
    // One design for every screen size: a summary panel across the top (icon, title, versions),
    // then the notes filling whatever space is left, with the buttons in a column beside them.
    // Widths are shares of the screen rather than fixed sizes, so it fills a TV, a tablet or a
    // 1024x600 head unit without big empty gaps.

    private static final int ICON_CHECK = 0, ICON_TICK = 1, ICON_DOWNLOAD = 2, ICON_KEY = 3, ICON_ERROR = 4;

    private boolean car;
    private LinearLayout content;
    private TextView heroIcon, heroLabel, heroTitle, heroSub;
    private LinearLayout heroExtra;
    private LinearLayout versionsBox;
    private TextView versionHere, versionThere, versionArrow;
    private LinearLayout panel;
    private TextView panelLabel;
    private LinearLayout panelBody;
    private LinearLayout actions;
    private TextView actionNote;
    private ToggleView autoToggle;
    private TextView autoHint;
    private TextView backHint;
    private TextView footer;

    private void buildLayout() {
        car = Mode.car(this);
        int widthDp = (int) (getResources().getDisplayMetrics().widthPixels / getResources().getDisplayMetrics().density);
        boolean compact = widthDp < 1100;   // head units and small tablets: slightly tighter spacing

        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(compact ? 30 : 42), dp(compact ? 20 : 28), dp(compact ? 30 : 42), dp(compact ? 14 : 20));
        Ui.applyBackground(this, root);

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.logo);
        logo.setAdjustViewBounds(true);
        header.addView(logo, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(car ? 38 : 32)));
        TextView title = text("Software update", car ? 26 : 23, Color.WHITE, false);
        title.setPadding(dp(12), 0, 0, 0);
        header.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (car) {
            TextView back = pill(fromHome ? "Back to home" : "Back", false);
            back.setOnClickListener(v -> finish());
            header.addView(back);
        } else {
            backHint = text("", 13, LABEL, false);
            header.addView(backHint);
        }
        root.addView(header);

        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        clp.setMargins(0, dp(compact ? 14 : 20), 0, dp(compact ? 10 : 14));
        root.addView(content, clp);

        // Summary across the top
        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.HORIZONTAL);
        hero.setGravity(Gravity.CENTER_VERTICAL);
        hero.setBackground(Ui.rounded(this, PANEL, 14, 0, 0));
        hero.setPadding(dp(compact ? 18 : 24), dp(compact ? 16 : 20), dp(compact ? 18 : 24), dp(compact ? 16 : 20));
        heroIcon = text("", car ? 28 : 26, Color.WHITE, true);
        heroIcon.setGravity(Gravity.CENTER);
        hero.addView(heroIcon, new LinearLayout.LayoutParams(dp(car ? 60 : 58), dp(car ? 60 : 58)));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(dp(18), 0, dp(14), 0);
        heroLabel = sectionLabel("", BLUE);
        texts.addView(heroLabel);
        heroTitle = text("", compact ? 26 : 30, Color.WHITE, false);
        heroTitle.setPadding(0, dp(3), 0, 0);
        texts.addView(heroTitle);
        heroSub = text("", car ? 15 : 14, Ui.TEXT_DIM, false);
        heroSub.setPadding(0, dp(3), 0, 0);
        heroSub.setLineSpacing(0, 1.2f);
        texts.addView(heroSub);
        heroExtra = new LinearLayout(this);
        heroExtra.setOrientation(LinearLayout.VERTICAL);
        texts.addView(heroExtra);
        hero.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        versionsBox = new LinearLayout(this);
        versionsBox.setOrientation(LinearLayout.HORIZONTAL);
        versionsBox.setGravity(Gravity.CENTER_VERTICAL);
        versionsBox.setBackground(Ui.rounded(this, INSET, 12, 0, 0));
        versionsBox.setPadding(dp(16), dp(12), dp(16), dp(12));
        versionHere = versionColumn(versionsBox, "ON THIS DEVICE", false);
        versionArrow = text("→", 20, LABEL, false);
        versionArrow.setPadding(dp(14), 0, dp(14), 0);
        versionsBox.addView(versionArrow);
        versionThere = versionColumn(versionsBox, "ON GITHUB", true);
        hero.addView(versionsBox);
        content.addView(hero);

        // Notes on the left, buttons on the right
        LinearLayout lower = new LinearLayout(this);
        lower.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        llp.setMargins(0, dp(compact ? 12 : 18), 0, 0);
        content.addView(lower, llp);

        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(Ui.rounded(this, PANEL, 14, 0, 0));
        panel.setPadding(dp(compact ? 18 : 24), dp(compact ? 14 : 18), dp(compact ? 18 : 24), dp(compact ? 14 : 18));
        panelLabel = sectionLabel("WHAT'S NEW", LABEL);
        panel.addView(panelLabel);
        ScrollView scroll = new ScrollView(this);
        scroll.setFocusable(false);
        scroll.setVerticalScrollBarEnabled(false);
        panelBody = new LinearLayout(this);
        panelBody.setOrientation(LinearLayout.VERTICAL);
        panelBody.setPadding(0, dp(10), 0, 0);
        scroll.addView(panelBody);
        panel.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        lower.addView(panel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));

        LinearLayout side = new LinearLayout(this);
        side.setOrientation(LinearLayout.VERTICAL);
        int sideDp = Math.max(car ? 250 : 240, Math.min(320, widthDp * 26 / 100));
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(dp(sideDp), ViewGroup.LayoutParams.MATCH_PARENT);
        sp.setMargins(dp(compact ? 14 : 18), 0, 0, 0);
        lower.addView(side, sp);

        // "Check for updates automatically": the green dots on the home screen
        LinearLayout auto = new LinearLayout(this);
        auto.setOrientation(LinearLayout.HORIZONTAL);
        auto.setGravity(Gravity.CENTER_VERTICAL);
        auto.setBackground(Ui.rowBackground(this));
        auto.setPadding(dp(14), dp(12), dp(14), dp(12));
        auto.setFocusable(true);
        auto.setClickable(true);
        LinearLayout autoTexts = new LinearLayout(this);
        autoTexts.setOrientation(LinearLayout.VERTICAL);
        TextView autoLabel = text("Check for updates automatically", car ? 16 : 14, 0, false);
        autoLabel.setTextColor(Ui.focusColors(0xFF0C0F15, Color.WHITE));
        autoLabel.setDuplicateParentStateEnabled(true);
        autoTexts.addView(autoLabel);
        autoHint = text("", 12, 0, false);
        autoHint.setTextColor(Ui.focusColors(0xFF4A5160, Ui.TEXT_DIM));
        autoHint.setDuplicateParentStateEnabled(true);
        autoHint.setPadding(0, dp(3), 0, 0);
        autoTexts.addView(autoHint);
        auto.addView(autoTexts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        autoToggle = new ToggleView(this);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.setMargins(dp(10), 0, 0, 0);
        auto.addView(autoToggle, tlp);
        auto.setOnClickListener(v -> {
            Prefs.setBool(this, Prefs.AUTO_UPDATE, !Prefs.autoUpdate(this));
            paintAuto();
        });
        side.addView(auto);
        paintAuto();

        side.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1f));
        actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.VERTICAL);
        side.addView(actions);
        actionNote = text("", 12, LABEL, false);
        actionNote.setGravity(Gravity.CENTER);
        actionNote.setPadding(0, dp(8), 0, 0);
        side.addView(actionNote);

        footer = text("", 11, LABEL, false);
        root.addView(footer);
        setContentView(root);
    }

    private void paintAuto() {
        boolean on = Prefs.autoUpdate(this);
        autoToggle.setOn(on);
        autoHint.setText(on ? "Every few hours. A green dot shows on Settings and Launcher Updater when one is out."
                : "Off: no checks and no green dots. Check here any time.");
    }

    private TextView versionColumn(LinearLayout box, String label, boolean strong) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView l = sectionLabel(label, LABEL);
        l.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        col.addView(l);
        TextView v = text("", car ? 16 : 15, strong ? Color.WHITE : Ui.TEXT, strong);
        v.setPadding(0, dp(3), 0, 0);
        col.addView(v);
        box.addView(col);
        return v;
    }

    private void hero(int icon, String label, int color, String title, String sub) {
        String[] glyphs = {"…", "✓", "↓", "!", "×"};
        heroIcon.setText(glyphs[icon]);
        heroIcon.setTextColor(color);
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor((color & 0x00FFFFFF) | 0x29000000);
        heroIcon.setBackground(circle);
        heroLabel.setText(label);
        heroLabel.setTextColor(color);
        heroTitle.setText(title);
        heroSub.setText(sub);
    }

    private void versions(String here, String there, boolean same) {
        versionsBox.setVisibility(View.VISIBLE);
        versionHere.setText(here);
        versionThere.setText(there);
        versionArrow.setText(same ? "=" : "→");
        versionArrow.setTextColor(same ? GREEN : LABEL);
    }

    private void notes(String label, String notes) {
        panelLabel.setText(label);
        TextView t = text(notes != null && !notes.trim().isEmpty() ? notes : "No notes were written for this release.",
                car ? 16 : 15, Ui.TEXT, false);
        t.setLineSpacing(0, 1.35f);
        panelBody.addView(t);
    }

    private void note(String s) {
        actionNote.setText(s);
    }

    private TextView sectionLabel(String s, int color) {
        TextView t = text(s, 11, color, true);
        t.setLetterSpacing(0.15f);
        return t;
    }

    private void progressBar() {
        LinearLayout track = new LinearLayout(this);
        track.setOrientation(LinearLayout.HORIZONTAL);
        track.setBackground(Ui.rounded(this, 0xFF2A3040, 4, 0, 0));
        progressFill = new View(this);
        progressFill.setBackground(Ui.rounded(this, Ui.accent(this), 4, 0, 0));
        progressRest = new View(this);
        track.addView(progressFill, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0f));
        track.addView(progressRest, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(8));
        tlp.setMargins(0, dp(12), 0, 0);
        heroExtra.addView(track, tlp);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(6), 0, 0);
        progressBytes = text("Starting…", 12, Ui.TEXT_DIM, false);
        row.addView(progressBytes, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        progressPercent = text("0%", 12, Color.WHITE, true);
        row.addView(progressPercent);
        heroExtra.addView(row);
    }

    private void setProgress(long done, long total) {
        if (progressFill == null) return;
        float p = total > 0 ? Math.min(1f, done / (float) total) : 0f;
        ((LinearLayout.LayoutParams) progressFill.getLayoutParams()).weight = p;
        ((LinearLayout.LayoutParams) progressRest.getLayoutParams()).weight = 1f - p;
        progressFill.requestLayout();
        String d = Updater.size(done), t = Updater.size(total);
        progressBytes.setText(t != null ? (d != null ? d : "0 KB") + " of " + t : (d != null ? d : ""));
        progressPercent.setText(Math.round(p * 100) + "%");
    }

    private void infoText(String message) {
        TextView t = text(message, car ? 16 : 15, Ui.TEXT, false);
        t.setLineSpacing(0, 1.3f);
        panelBody.addView(t);
    }

    private void step(String number, String words) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, 0, 0, dp(10));
        TextView n = text(number, 13, Color.WHITE, true);
        n.setGravity(Gravity.CENTER);
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(Ui.CARD_FOCUSED);
        n.setBackground(circle);
        row.addView(n, new LinearLayout.LayoutParams(dp(26), dp(26)));
        TextView w = text(words, car ? 16 : 15, Ui.TEXT, false);
        w.setPadding(dp(12), 0, 0, 0);
        row.addView(w);
        panelBody.addView(row);
    }

    /** A full-width button in the right-hand column. */
    private void button(String label, boolean primary, Runnable onClick) {
        TextView b = pill(label, primary);
        b.setOnClickListener(v -> onClick.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(car ? 60 : 48));
        if (actions.getChildCount() > 0) lp.setMargins(0, dp(10), 0, 0);
        actions.addView(b, lp);
    }

    private TextView pill(String label, boolean primary) {
        TextView b = new TextView(this);
        b.setText(label);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, car ? 17 : 15);
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(car ? 56 : 40));
        b.setPadding(dp(22), dp(8), dp(22), dp(8));
        b.setBackgroundResource(R.drawable.pill_bg);
        b.setTextColor(getResources().getColorStateList(R.color.pill_text, getTheme()));
        if (primary) b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        b.setFocusable(true);
        b.setClickable(true);
        return b;
    }

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        if (color != 0) t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return t;
    }

    private int dp(float v) {
        return Ui.dp(this, v);
    }
}
