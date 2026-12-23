package com.simplehome.tv;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextClock;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The home screen: logo and clock, three buttons, then your apps and Continue Watching.
 * Default layout: one row of apps with Continue Watching underneath.
 * Grid layout: Continue Watching on top, with your apps in a grid underneath.
 */
public class MainActivity extends Activity implements Nav.Edges {

    private static final long WATCH_REFRESH_MS = 15_000;   // back from Plex: fetch again, so what you just watched is first

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Map<String, Apps.Entry> byPkg = new HashMap<>();
    private int loadGeneration = 0;

    private View root;
    private ImageView logo;
    private TextClock clock;
    private TextClock ampm;
    private TextClock date;
    private FrameLayout bodyFrame;
    private android.widget.ScrollView bodyScroll;
    private LinearLayout body;

    // Car mode: big touch-first UI with page-arrow buttons over the scroll area.
    private boolean car;
    /** Car grid: room kept clear on each side for the page-arrow column (6 + 7 + 60 + 7 + 6 dp, plus a little air). */
    private static final int ARROW_LANE = 92;
    private boolean gridResizePending;
    private LinearLayout gridArrows;      // up / label / down, floated at the side
    private LinearLayout rowArrows;       // prev / label / next, under the row
    private TextView gridUp, gridDown, gridPage, rowPrev, rowNext, rowPage;
    private View appsSection;
    private View appsScroll;
    private LinearLayout appsRow;
    private LinearLayout appsGrid;
    private View plexSection;
    private View plexScroll;
    private LinearLayout plexRow;
    private TextView plexStatus;
    private TextView watchLabel;

    private boolean watchLoading;
    private boolean grid;
    private String layoutKey;   // layout and sizes last drawn, to redraw when they change

    private FocusRing ring;
    private Object savedFocusTag;
    private boolean firstRender = true;

    private final BroadcastReceiver packageReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            reloadApps();
        }
    };

    // ------------------------------------------------------------------ lifecycle

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        root = findViewById(R.id.root);
        logo = findViewById(R.id.logo);
        clock = findViewById(R.id.clock);
        ampm = findViewById(R.id.ampm);
        date = findViewById(R.id.date);
        bodyFrame = findViewById(R.id.body_frame);
        bodyScroll = findViewById(R.id.body_scroll);
        body = findViewById(R.id.body);
        appsSection = findViewById(R.id.apps_section);
        appsScroll = findViewById(R.id.apps_scroll);
        appsRow = findViewById(R.id.apps_row);
        appsGrid = findViewById(R.id.apps_grid);
        watchLabel = findViewById(R.id.watch_label);
        plexSection = findViewById(R.id.plex_section);
        plexScroll = findViewById(R.id.plex_scroll);
        plexRow = findViewById(R.id.plex_row);
        plexStatus = findViewById(R.id.plex_status);

        findViewById(R.id.btn_amazon).setOnClickListener(v -> {
            if (Mode.fireTv(this)) {
                HomeButtonService.allowAmazonHome();
                Apps.openAmazonHome(this);
            } else {
                HomeButtonService.allowAmazonHome();
                Mode.openOriginalHome(this);
            }
        });
        findViewById(R.id.btn_apps).setOnClickListener(v -> Screen.open(this, new Intent(this, AppSelectionActivity.class)));
        findViewById(R.id.btn_settings).setOnClickListener(v -> Screen.open(this, new Intent(this, SettingsActivity.class)));

        // The white outline that glides between tiles.
        ring = new FocusRing(this);
        root.getViewTreeObserver().addOnGlobalFocusChangeListener((oldFocus, newFocus) -> onFocusMoved(newFocus));
        root.getViewTreeObserver().addOnScrollChangedListener(() -> {
            ring.follow();
            updateCarArrows();
        });
        root.getViewTreeObserver().addOnGlobalLayoutListener(this::updateCarArrows);

        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_PACKAGE_ADDED);
        filter.addAction(Intent.ACTION_PACKAGE_REMOVED);
        filter.addAction(Intent.ACTION_PACKAGE_CHANGED);
        filter.addAction(Intent.ACTION_PACKAGE_REPLACED);
        filter.addDataScheme("package");
        registerReceiver(packageReceiver, filter);

        // First launch: go straight into setup (no home screen first, no slide), so the first thing
        // anyone sees is setup's pause and then its Welcome screen building itself up.
        if (!Prefs.setupDone(this)) {
            root.setVisibility(View.INVISIBLE);
            startActivity(new Intent(this, SetupActivity.class));
            overridePendingTransition(0, 0);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        root.setVisibility(View.VISIBLE);
        HomeButtonService.launcherShown();
        applySettings();
        reloadApps();
        refreshWatching(false);
        // Now and then, quietly look for a newer build (the green dots).
        Updater.autoCheck(this, () -> {
            if (isDestroyed()) return;
            paintUpdateDot();
            if (byPkg.containsKey(Apps.UPDATER)) renderApps();
        });
        // Just updated to a new build: say what's new, once.
        if (Prefs.setupDone(this) && WhatsNewActivity.due(this)) {
            root.post(() -> WhatsNewActivity.open(this));
        }
    }

    @Override
    protected void onPause() {
        View f = getCurrentFocus();
        savedFocusTag = f != null ? f.getTag() : null;
        super.onPause();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        // Home pressed while already here: back to the first app.
        savedFocusTag = null;
        firstRender = true;
        focusFirstApp();
    }

    @Override
    public void onBackPressed() {
        // This is the home screen; there's nowhere to go back to.
    }

    /** The remote's arrows move the highlight the SimpleLauncher way (see Nav). */
    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (Nav.handle(this, event)) return true;
        return super.dispatchKeyEvent(event);
    }

    /**
     * Up from the top row of tiles: the first tile goes to the first button at the top, the second to the
     * second, and so on (the last button for any further along).
     */
    @Override
    public View escape(View from, int keyCode) {
        if (keyCode != KeyEvent.KEYCODE_DPAD_UP || !isInside(from, body)) return null;
        View settings = findViewById(R.id.btn_settings);
        if (!(settings.getParent() instanceof ViewGroup)) return null;
        View top = (View) settings.getParent();
        List<View> buttons = Nav.focusables(top);
        if (buttons.isEmpty()) return null;
        java.util.Collections.sort(buttons, (p, q) -> Integer.compare(Nav.bounds(p, root).left, Nav.bounds(q, root).left));
        List<View> row = Nav.rowOf(from, root, Nav.focusables(body));
        int i = Math.max(0, row.indexOf(from));
        return buttons.get(Math.min(i, buttons.size() - 1));
    }

    @Override
    protected void onDestroy() {
        try {
            unregisterReceiver(packageReceiver);
        } catch (IllegalArgumentException ignored) {
        }
        super.onDestroy();
    }

    private void applySettings() {
        car = Mode.car(this);
        Ui.applyBackground(this, root);
        Ui.applyClock(this, clock, ampm, date);
        applyCarChrome();
        appsSection.setVisibility(Prefs.showApps(this) ? View.VISIBLE : View.GONE);
        boolean cw = Watching.shown(this);
        plexSection.setVisibility(cw ? View.VISIBLE : View.GONE);
        watchLabel.setText(Watching.title(this));

        // Layout: Grid puts Continue Watching first and the apps in a grid underneath.
        grid = Prefs.gridLayout(this);
        // Continue Watching above or below your apps (Settings › Home screen; the grid has it above, the row below).
        boolean above = Prefs.watchingAbove(this);
        String key = car + "/" + cw + "/" + grid + "/" + Prefs.appSize(this) + "/" + Prefs.cardSize(this)
                + "/" + Prefs.carSize(this) + "/" + Prefs.showRecent(this) + "/" + Prefs.recentCount(this)
                + "/" + above + "/" + Prefs.showNames(this) + "/" + Prefs.customArt(this);
        if (!key.equals(layoutKey)) {
            layoutKey = key;
            body.removeView(appsSection);
            body.removeView(plexSection);
            body.addView(above ? plexSection : appsSection);
            body.addView(above ? appsSection : plexSection);
            // Centre the apps on screen when there's no Continue Watching row; otherwise sit near the top.
            body.setGravity(cw ? Gravity.TOP : Gravity.CENTER_VERTICAL);
            int firstTop = cw ? (above ? 26 : 50) : (car ? 4 : 0);
            appsTopDp = above ? 14 : firstTop;
            setTopMargin(above ? plexSection : appsSection, firstTop);
            setTopMargin(above ? appsSection : plexSection, above ? 14 : 18);
            appsGrid.setGravity(car ? Gravity.CENTER_HORIZONTAL : Gravity.LEFT);
            // Car grid: keep a clear lane on both sides so the arrows never sit over a tile
            // (both sides, so the tiles stay centred and the arrows can switch sides).
            int lane = car && grid ? Ui.dp(this, ARROW_LANE) : 0;
            appsGrid.setPadding(car && grid ? lane : Ui.dp(this, 6), Ui.dp(this, 8), lane, 0);
            appsScroll.setVisibility(grid ? View.GONE : View.VISIBLE);
            appsGrid.setVisibility(grid ? View.VISIBLE : View.GONE);
            if (!byPkg.isEmpty()) renderApps();   // otherwise the app list is still loading
            if (Plex.cache != null || Jellyfin.cache != null) renderWatching(cards());
        }
        positionCarArrows();
        root.post(this::updateCarArrows);
    }

    // ------------------------------------------------------------------ Car mode chrome

    /**
     * Car mode's top bar, as in the mock-up: bigger logo, clock and date; "Apps" and "Settings"
     * as big rounded buttons, then a square home button with a house icon. Everything goes
     * back to the TV layout when Car mode is off.
     */
    private void applyCarChrome() {
        clock.setTextSize(TypedValue.COMPLEX_UNIT_SP, car ? 60 : 40);
        ampm.setTextSize(TypedValue.COMPLEX_UNIT_SP, car ? 24 : 18);
        date.setTextSize(TypedValue.COMPLEX_UNIT_SP, car ? 18 : 14);
        ViewGroup.LayoutParams lp = logo.getLayoutParams();
        lp.height = Ui.dp(this, car ? 72 : 52);
        logo.setLayoutParams(lp);
        // Settings › Customisation: the logo can be hidden (the clock then sits at the left edge).
        logo.setVisibility(Prefs.showLogo(this) ? View.VISIBLE : View.GONE);
        ViewGroup.MarginLayoutParams clockBox = (ViewGroup.MarginLayoutParams) ((View) clock.getParent().getParent()).getLayoutParams();
        clockBox.leftMargin = Prefs.showLogo(this) ? Ui.dp(this, 16) : 0;
        ((View) clock.getParent().getParent()).setLayoutParams(clockBox);

        TextView home = findViewById(R.id.btn_amazon);
        TextView apps = findViewById(R.id.btn_apps);
        TextView settings = findViewById(R.id.btn_settings);
        LinearLayout header = (LinearLayout) home.getParent();
        ensureRecentsButton(header);

        // Order: TV = Home, App Selection, Settings. Car = Apps, Settings, the square Home, then
        // Recent apps in the top-right corner. Only move them when the order is wrong, so a
        // focused button on TV keeps its focus.
        int last = header.getChildCount() - 2;   // the Recent apps button is always last
        boolean ordered = car ? header.indexOfChild(home) == last : header.indexOfChild(settings) == last;
        if (!ordered) reorderButtons(header, home, apps, settings);

        apps.setText(car ? "Apps" : "App Selection");
        String homeLabel = Mode.homeButtonLabel(this);
        home.setContentDescription(homeLabel);
        int i = 0;
        for (TextView b : new TextView[]{apps, settings, home}) {
            LinearLayout.LayoutParams blp = (LinearLayout.LayoutParams) b.getLayoutParams();
            if (car) {
                b.setBackground(carButtonBackground());
                b.setTextColor(0xFFE6E9EF);
                b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19);
                b.setMinHeight(Ui.dp(this, 64));
                b.setMinimumHeight(Ui.dp(this, 64));
                b.setPadding(Ui.dp(this, 26), 0, Ui.dp(this, 26), 0);
                blp.height = Ui.dp(this, 64);
                blp.leftMargin = i == 0 ? 0 : Ui.dp(this, 12);
            } else {
                b.setBackgroundResource(R.drawable.pill_bg);
                b.setTextColor(getResources().getColorStateList(R.color.pill_text, getTheme()));
                b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
                b.setMinHeight(Ui.dp(this, 36));
                b.setMinimumHeight(Ui.dp(this, 36));
                b.setPadding(Ui.dp(this, 18), Ui.dp(this, 8), Ui.dp(this, 18), Ui.dp(this, 8));
                blp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                blp.leftMargin = b == home ? 0 : Ui.dp(this, 10);
            }
            b.setLayoutParams(blp);
            i++;
        }

        // The home button: just the house icon in Car mode, a labelled pill on TV.
        LinearLayout.LayoutParams hlp = (LinearLayout.LayoutParams) home.getLayoutParams();
        if (car) {
            android.graphics.drawable.Drawable icon = getDrawable(R.drawable.ic_home);
            home.setText("");
            home.setCompoundDrawablesWithIntrinsicBounds(icon, null, null, null);
            int side = (Ui.dp(this, 64) - Ui.dp(this, 28)) / 2;
            home.setPadding(side, 0, side, 0);
            hlp.width = Ui.dp(this, 64);
        } else {
            home.setText(homeLabel);
            home.setCompoundDrawablesWithIntrinsicBounds(null, null, null, null);
            hlp.width = ViewGroup.LayoutParams.WRAP_CONTENT;
        }
        home.setLayoutParams(hlp);
        home.setVisibility(Prefs.showHomeButton(this) ? View.VISIBLE : View.GONE);
        recentsButton.setVisibility(car && Prefs.recentsButton(this) ? View.VISIBLE : View.GONE);
        paintUpdateDot();

        // A clear gap under the top bar in Car mode, and no small "YOUR APPS" heading.
        View bar = (View) header;
        LinearLayout.LayoutParams barLp = (LinearLayout.LayoutParams) bar.getLayoutParams();
        barLp.bottomMargin = Ui.dp(this, car ? 20 : 0);
        bar.setLayoutParams(barLp);
        View appsHeading = ((ViewGroup) appsSection).getChildAt(0);
        if (appsHeading instanceof TextView) appsHeading.setVisibility(car ? View.GONE : View.VISIBLE);

        // Keep the scrolling tiles inside their area so they never slide over the clock and
        // buttons. (The focus outline is drawn above everything, so it isn't cut off.)
        bodyScroll.setClipChildren(true);
        bodyScroll.setClipToPadding(true);
        bodyFrame.setClipChildren(true);
        ensureCarArrows();
    }

    private void reorderButtons(LinearLayout header, View home, View apps, View settings) {
        header.removeView(home);
        header.removeView(apps);
        header.removeView(settings);
        header.removeView(recentsButton);
        if (car) {
            header.addView(apps);
            header.addView(settings);
            header.addView(home);
        } else {
            header.addView(home);
            header.addView(apps);
            header.addView(settings);
        }
        header.addView(recentsButton);
    }

    // ------------------------------------------------------------------ Recent apps (Car mode)

    private TextView recentsButton;

    private void ensureRecentsButton(LinearLayout header) {
        if (recentsButton != null) return;
        recentsButton = new TextView(this);
        recentsButton.setContentDescription("Recent apps");
        recentsButton.setCompoundDrawablesWithIntrinsicBounds(getDrawable(R.drawable.ic_recents), null, null, null);
        int side = (Ui.dp(this, 64) - Ui.dp(this, 28)) / 2;
        recentsButton.setPadding(side, 0, side, 0);
        recentsButton.setGravity(Gravity.CENTER);
        recentsButton.setBackground(carButtonBackground());
        recentsButton.setFocusable(true);
        recentsButton.setClickable(true);
        recentsButton.setOnClickListener(v -> openRecents());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(this, 64), Ui.dp(this, 64));
        lp.leftMargin = Ui.dp(this, 12);
        header.addView(recentsButton, lp);
    }

    /** Android's own Recents if HomeCatch's service can open it; otherwise SimpleLauncher's list. */
    private void openRecents() {
        if (HomeButtonService.showSystemRecents()) return;
        Screen.open(this, new Intent(this, RecentAppsActivity.class));
    }

    // ------------------------------------------------------------------ update dot

    /** A small green dot on the Settings button while a newer build is waiting. */
    private void paintUpdateDot() {
        TextView settings = findViewById(R.id.btn_settings);
        if (UpdaterBanner.updateWaiting(this)) {
            android.graphics.drawable.GradientDrawable dot = new android.graphics.drawable.GradientDrawable();
            dot.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            dot.setColor(0xFF22C55E);
            int d = Ui.dp(this, car ? 12 : 9);
            dot.setSize(d, d);
            settings.setCompoundDrawablesWithIntrinsicBounds(null, null, dot, null);
            settings.setCompoundDrawablePadding(Ui.dp(this, 8));
            settings.setContentDescription("Settings, update available");
        } else {
            settings.setCompoundDrawablesWithIntrinsicBounds(null, null, null, null);
            settings.setContentDescription(null);
        }
    }

    private android.graphics.drawable.StateListDrawable carButtonBackground() {
        android.graphics.drawable.StateListDrawable s = new android.graphics.drawable.StateListDrawable();
        s.addState(new int[]{android.R.attr.state_pressed}, Ui.rounded(this, 0x38FFFFFF, 16, 0, 0));
        s.addState(new int[]{android.R.attr.state_focused}, Ui.rounded(this, 0x38FFFFFF, 16, 2, Color.WHITE));
        s.addState(new int[]{}, Ui.rounded(this, 0x1FFFFFFF, 16, 0, 0));
        return s;
    }

    private void ensureCarArrows() {
        if (gridArrows != null || bodyFrame == null) return;
        gridArrows = new LinearLayout(this);
        gridArrows.setOrientation(LinearLayout.VERTICAL);
        gridArrows.setGravity(Gravity.CENTER_HORIZONTAL);
        gridUp = arrowButton("▲", () -> pageGrid(-1));
        gridPage = pageLabel();
        gridDown = arrowButton("▼", () -> pageGrid(1));
        gridArrows.addView(gridUp);
        gridArrows.addView(gridPage);
        gridArrows.addView(gridDown);
        gridArrows.setVisibility(View.GONE);
        bodyFrame.addView(gridArrows, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        rowArrows = new LinearLayout(this);
        rowArrows.setOrientation(LinearLayout.HORIZONTAL);
        rowArrows.setGravity(Gravity.CENTER_VERTICAL);
        rowPrev = arrowButton("◀", () -> pageRow(-1));
        rowPage = pageLabel();
        rowPage.setMinWidth(Ui.dp(this, 44));
        rowNext = arrowButton("▶", () -> pageRow(1));
        rowArrows.addView(rowPrev);
        rowArrows.addView(rowPage);
        rowArrows.addView(rowNext);
        rowArrows.setVisibility(View.GONE);
        // Sits right under the classic row (not floating), so it moves with the row's size.
        LinearLayout.LayoutParams ralp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ralp.gravity = Gravity.CENTER_HORIZONTAL;
        ralp.topMargin = Ui.dp(this, 8);
        ((LinearLayout) appsSection).addView(rowArrows, ralp);
    }

    private TextView arrowButton(String glyph, final Runnable onTap) {
        TextView t = new TextView(this);
        t.setText(glyph);
        t.setTextColor(Color.WHITE);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        t.setGravity(Gravity.CENTER);
        int d = Ui.dp(this, 60);
        t.setWidth(d);
        t.setHeight(d);
        t.setBackground(Ui.rounded(this, 0x24FFFFFF, 30, 0, 0));
        t.setClickable(true);
        t.setFocusable(false);
        int m = Ui.dp(this, 7);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(m, m, m, m);
        t.setLayoutParams(lp);
        t.setOnClickListener(v -> onTap.run());
        return t;
    }

    private TextView pageLabel() {
        TextView t = new TextView(this);
        t.setTextColor(0xFF8A93A6);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        t.setGravity(Gravity.CENTER);
        t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        return t;
    }

    private void positionCarArrows() {
        if (gridArrows == null) return;
        FrameLayout.LayoutParams g = (FrameLayout.LayoutParams) gridArrows.getLayoutParams();
        boolean left = Prefs.arrowsLeft(this);
        g.gravity = Gravity.CENTER_VERTICAL | (left ? Gravity.LEFT : Gravity.RIGHT);
        int m = Ui.dp(this, 6);
        g.setMargins(m, m, m, m);
        gridArrows.setLayoutParams(g);
    }

    // ------------------------------------------------------------------ Car mode pages
    //
    // Car mode shows whole tiles only: each page holds as many complete tiles as fit, and the
    // arrows move a page at a time (no half tile peeking in from the edge).

    private int carPage;            // which page of apps is showing
    private int carPages = 1;       // how many there are
    private int carFrameW, carFrameH;   // the space the current pages were worked out for

    /** Shows the page arrows only when there's more than one page, and dims them at the ends. */
    private void updateCarArrows() {
        if (gridArrows == null) return;
        // The first render can happen before the body has a size: work the pages out again once
        // it does (posted, not run inside the layout pass, and only once until it has run).
        if (car && bodyFrame != null && bodyFrame.getWidth() > 0 && bodyScroll.getHeight() > 0
                && (bodyFrame.getWidth() != carFrameW || bodyScroll.getHeight() != carFrameH)
                && !byPkg.isEmpty() && !gridResizePending) {
            gridResizePending = true;
            root.post(() -> {
                gridResizePending = false;
                if (car) renderApps();
            });
            return;
        }
        boolean paged = car && carPages > 1 && appsSection.getVisibility() == View.VISIBLE;
        gridArrows.setVisibility(paged && grid ? View.VISIBLE : View.GONE);
        rowArrows.setVisibility(paged && !grid ? View.VISIBLE : View.GONE);
        if (!paged) return;
        TextView back = grid ? gridUp : rowPrev, on = grid ? gridDown : rowNext;
        setArrowEnabled(back, carPage > 0);
        setArrowEnabled(on, carPage < carPages - 1);
        (grid ? gridPage : rowPage).setText(pageDots(carPage, carPages, grid));
    }

    /** "● ○ ○": which page you're on. Down the side for the grid, across for the row. */
    private static String pageDots(int page, int pages, boolean vertical) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < pages; i++) {
            if (i > 0) sb.append(vertical ? "\n" : " ");
            sb.append(i == page ? "\u25CF" : "\u25CB");
        }
        return sb.toString();
    }

    private void setArrowEnabled(TextView t, boolean on) {
        t.setAlpha(on ? 1f : 0.3f);
        t.setClickable(on);
    }

    private void pageGrid(int dir) {
        turnPage(dir);
    }

    private void pageRow(int dir) {
        turnPage(dir);
    }

    private void turnPage(int dir) {
        int next = Math.max(0, Math.min(carPages - 1, carPage + dir));
        if (next == carPage) return;
        carPage = next;
        renderApps();
        View holder = grid ? appsGrid : appsRow;
        holder.setAlpha(0f);
        holder.setTranslationX(dir * Ui.dp(this, grid ? 0 : 40));
        holder.setTranslationY(dir * Ui.dp(this, grid ? 30 : 0));
        holder.animate().alpha(1f).translationX(0).translationY(0).setDuration(220).start();
    }

    /**
     * Car mode: the tile width, tiles across, and tiles per page for the space on screen.
     * Returns {width dp, across, per page}.
     */
    private int[] carLayout() {
        float density = getResources().getDisplayMetrics().density;
        int fw = bodyFrame != null ? bodyFrame.getWidth() : 0;
        int fh = bodyScroll != null ? bodyScroll.getHeight() : 0;
        carFrameW = fw;
        carFrameH = fh;
        float widthDp = fw > 0 ? fw / density : getResources().getDisplayMetrics().widthPixels / density - 84;
        float heightDp = fh > 0 ? fh / density : getResources().getDisplayMetrics().heightPixels / density - 190;
        heightDp -= 12 + recentHeightDp();          // top padding and the Recently used row
        int across = CarUi.across(this);
        float labelDp = 30, rowGap = 12;
        float ratio = Ui.TILE_H / (float) Ui.TILE_W;
        float availW = grid ? widthDp - 2 * ARROW_LANE : widthDp - 12;
        float availH = grid ? heightDp : heightDp - 74;   // the row has its arrows underneath
        float w = (availW - (across - 1) * Ui.GAP) / across;
        if (w * ratio + labelDp > availH) w = Math.max(60, (availH - labelDp) / ratio);   // big tiles: fit the height
        int perPage;
        if (grid) {
            int rows = Math.max(1, (int) ((availH + rowGap) / (w * ratio + labelDp + rowGap)));
            perPage = rows * across;
        } else {
            perPage = Math.max(1, Math.min(across, (int) ((availW + Ui.GAP) / (w + Ui.GAP))));
        }
        return new int[]{Math.max(60, (int) w), across, perPage};
    }

    private void setTopMargin(View v, int dp) {
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) v.getLayoutParams();
        lp.topMargin = Ui.dp(this, dp);
        v.setLayoutParams(lp);
    }

    // ------------------------------------------------------------------ your apps row

    private void reloadApps() {
        final int generation = ++loadGeneration;
        final Context app = getApplicationContext();
        new Thread(() -> {
            final List<Apps.Entry> list = Apps.load(app);
            main.post(() -> {
                if (generation != loadGeneration || isDestroyed()) return;
                byPkg.clear();
                for (Apps.Entry e : list) byPkg.put(e.pkg, e);
                renderApps();
            });
        }).start();
    }

    private List<String> visibleFavourites() {
        List<String> visible = new ArrayList<>();
        for (String pkg : Prefs.favourites(this)) {
            if (byPkg.containsKey(pkg)) visible.add(pkg);
        }
        return visible;
    }

    private void renderApps() {
        View focused = getCurrentFocus();
        Object tag = focused != null && (isInside(focused, appsRow) || isInside(focused, appsGrid))
                ? focused.getTag() : savedFocusTag;

        renderRecent();
        int carAcross = 0, perPage = 0;
        int w;
        if (car) {
            int[] layout = carLayout();
            w = layout[0];
            carAcross = grid ? layout[1] : 0;
            perPage = layout[2];
        } else {
            w = Watching.appTileWidth(grid, Prefs.appSize(this));
        }
        List<View> tiles = new ArrayList<>();
        for (String pkg : visibleFavourites()) {
            final Apps.Entry e = byPkg.get(pkg);
            if (e == null) continue;
            Ui.Tile t = Ui.appTile(this, e, w);
            t.card.setBackground(Ui.plainCardBackground(this));
            hideName(t);
            t.root.setTag("app:" + pkg);
            t.root.setOnClickListener(v -> Apps.launch(this, e));
            if (car) {
                // Car mode: hold and drag to move; hold and let go in place for the options.
                t.root.setOnLongClickListener(v -> startTileDrag(v, e));
                t.root.setOnDragListener((v, event) -> onTileDrag(v, event, pkg));
            } else {
                t.root.setOnLongClickListener(v -> {
                    showAppOptions(e);
                    return true;
                });
            }
            t.root.setOnKeyListener((v, keyCode, event) -> onMenuKey(keyCode, event, () -> showAppOptions(e)));
            tiles.add(t.root);
        }
        if (tiles.isEmpty()) {
            Ui.Tile t = Ui.textTile(this, "+", "Choose your apps", w);
            t.card.setBackground(Ui.plainCardBackground(this));
            t.root.setTag("choose");
            t.root.setOnClickListener(v -> Screen.open(this, new Intent(this, AppSelectionActivity.class)));
            tiles.add(t.root);
        }

        // Car mode: only this page's tiles.
        if (car && perPage > 0) {
            carPages = Math.max(1, (tiles.size() + perPage - 1) / perPage);
            carPage = Math.max(0, Math.min(carPage, carPages - 1));
            int from = carPage * perPage;
            tiles = new ArrayList<>(tiles.subList(from, Math.min(tiles.size(), from + perPage)));
        } else {
            carPages = 1;
            carPage = 0;
        }
        // The car row is centred and never scrolls (it's paged); the TV row scrolls from the left.
        appsRow.setGravity(car ? Gravity.CENTER : Gravity.START | Gravity.CENTER_VERTICAL);
        appsRow.setMinimumWidth(car && bodyFrame != null ? bodyFrame.getWidth() : 0);

        appsRow.removeAllViews();
        appsGrid.removeAllViews();
        if (grid) {
            // Car mode uses a fixed number across; otherwise as many as fit the screen at this size.
            int across;
            if (carAcross > 0) {
                across = carAcross;
            } else {
                float widthDp = getResources().getDisplayMetrics().widthPixels / getResources().getDisplayMetrics().density;
                across = Math.max(1, (int) ((widthDp - 84 - 12 + Ui.GAP) / (w + Ui.GAP)));
            }
            LinearLayout line = null;
            for (int i = 0; i < tiles.size(); i++) {
                if (i % across == 0) {
                    line = new LinearLayout(this);
                    line.setOrientation(LinearLayout.HORIZONTAL);
                    line.setClipChildren(false);
                    line.setClipToPadding(false);
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    lp.setMargins(0, i == 0 ? 0 : Ui.dp(this, 12), 0, 0);
                    appsGrid.addView(line, lp);
                }
                LinearLayout.LayoutParams ip = Ui.rowItemParams(this);
                // No gap after the last tile in a car line, so the line is truly centred.
                if (carAcross > 0 && (i % across == across - 1 || i == tiles.size() - 1)) ip.setMargins(0, 0, 0, 0);
                line.addView(tiles.get(i), ip);
            }
        } else {
            for (int i = 0; i < tiles.size(); i++) {
                LinearLayout.LayoutParams ip = Ui.rowItemParams(this);
                if (car && i == tiles.size() - 1) ip.setMargins(0, 0, 0, 0);
                appsRow.addView(tiles.get(i), ip);
            }
        }

        if (car) {
            // Touch device: no d-pad focus highlight to manage.
            ring.hide();
        } else {
            ViewGroup holder = grid ? appsGrid : appsRow;
            View target = tag != null ? holder.findViewWithTag(tag) : null;
            if (target != null) {
                target.requestFocus();
            } else if (firstRender || getCurrentFocus() == null || (tag != null && tag.toString().startsWith("app:"))) {
                focusFirstApp();
            }
        }
        firstRender = false;
        savedFocusTag = null;
        root.post(this::updateCarArrows);
    }

    // ------------------------------------------------------------------ Recently used

    private LinearLayout recentSection;
    private int appsTopDp;   // the gap above Your apps (Recently used takes it when shown)
    private LinearLayout recentRow;

    /**
     * The Recently used row (Settings › Customisation, off unless switched on): the apps opened
     * last, newest first, leaving out the ones already on the home screen and Launcher Updater.
     */
    private void renderRecent() {
        List<Apps.Entry> list = new ArrayList<>();
        if (Prefs.showRecent(this)) {
            List<String> favs = Prefs.favourites(this);
            int want = Prefs.recentCount(this);
            for (String pkg : Apps.recent(this)) {
                if (list.size() >= want) break;
                Apps.Entry e = byPkg.get(pkg);
                if (e != null && !favs.contains(pkg) && !Apps.UPDATER.equals(pkg)) list.add(e);
            }
        }
        if (list.isEmpty()) {
            if (recentSection != null && recentSection.getVisibility() != View.GONE) {
                recentSection.setVisibility(View.GONE);
                setTopMargin(appsSection, appsTopDp);
            }
            return;
        }
        if (recentSection == null) {
            recentSection = new LinearLayout(this);
            TextView heading = new TextView(this);
            heading.setText("RECENTLY USED");
            View yours = ((ViewGroup) appsSection).getChildAt(0);
            if (yours instanceof TextView) {
                TextView y = (TextView) yours;
                heading.setTextSize(TypedValue.COMPLEX_UNIT_PX, y.getTextSize());
                heading.setTextColor(y.getTextColors());
                heading.setLetterSpacing(y.getLetterSpacing());
                heading.setTypeface(y.getTypeface());
            }
            recentSection.addView(heading);
            android.widget.HorizontalScrollView scroll = new android.widget.HorizontalScrollView(this);
            scroll.setHorizontalScrollBarEnabled(false);
            scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
            scroll.setClipChildren(false);
            scroll.setClipToPadding(false);
            recentRow = new LinearLayout(this);
            recentRow.setClipChildren(false);
            recentRow.setClipToPadding(false);
            recentRow.setPadding(Ui.dp(this, 6), Ui.dp(this, 8), Ui.dp(this, 6), Ui.dp(this, 4));
            scroll.addView(recentRow);
            recentSection.addView(scroll);
            body.addView(recentSection, body.indexOfChild(appsSection));
        }
        // Car: a compact strip with its label on the left. TV and phone: a heading above a row
        // of tiles a little smaller than your apps.
        recentSection.setOrientation(car ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        recentSection.setGravity(car ? Gravity.CENTER_VERTICAL : Gravity.START);
        TextView heading = (TextView) recentSection.getChildAt(0);
        heading.setText(car ? "RECENTLY\nUSED" : "RECENTLY USED");
        heading.setPadding(car ? 0 : Ui.dp(this, 6), 0, car ? Ui.dp(this, 14) : 0, 0);
        // Sits just above Your apps, taking the gap that was above it.
        if (body.indexOfChild(recentSection) != body.indexOfChild(appsSection) - 1) {
            body.removeView(recentSection);
            body.addView(recentSection, body.indexOfChild(appsSection));
        }
        LinearLayout.LayoutParams slp = (LinearLayout.LayoutParams) recentSection.getLayoutParams();
        slp.topMargin = Ui.dp(this, appsTopDp);
        slp.bottomMargin = 0;
        recentSection.setLayoutParams(slp);
        setTopMargin(appsSection, car ? 8 : 18);
        recentSection.setVisibility(View.VISIBLE);

        int w = car ? 112 : Watching.appTileWidth(false, Math.max(0, Prefs.appSize(this) - 2));
        recentRow.removeAllViews();
        for (int i = 0; i < list.size(); i++) {
            final Apps.Entry e = list.get(i);
            Ui.Tile t = Ui.appTile(this, e, w);
            t.card.setBackground(Ui.plainCardBackground(this));
            if (car && t.root.getChildCount() > 1) t.root.getChildAt(1).setVisibility(View.GONE);   // no names in the car strip
            hideName(t);
            t.root.setTag("recent:" + e.pkg);
            t.root.setOnClickListener(v -> Apps.launch(this, e));
            LinearLayout.LayoutParams lp = Ui.rowItemParams(this);
            if (car) lp.setMargins(0, 0, Ui.dp(this, 12), 0);
            recentRow.addView(t.root, lp);
        }
    }

    /** Height the Recently used strip takes in Car mode (it comes off the space for app pages). */
    private float recentHeightDp() {
        if (!car || recentSection == null || recentSection.getVisibility() != View.VISIBLE) return 0;
        return 112 * Ui.TILE_H / (float) Ui.TILE_W + 12 + 14 + 6;
    }

    private View firstTile() {
        if (grid) {
            return appsGrid.getChildCount() > 0 ? ((ViewGroup) appsGrid.getChildAt(0)).getChildAt(0) : null;
        }
        return appsRow.getChildCount() > 0 ? appsRow.getChildAt(0) : null;
    }

    private void focusFirstApp() {
        if (car) {
            ring.hide();
            return;
        }
        View first = firstTile();
        if (appsSection.getVisibility() == View.VISIBLE && first != null) {
            first.requestFocus();
        } else if (plexSection.getVisibility() == View.VISIBLE && plexRow.getChildCount() > 0) {
            plexRow.getChildAt(0).requestFocus();
        } else {
            findViewById(R.id.btn_apps).requestFocus();
        }
    }

    private void showAppOptions(final Apps.Entry e) {
        final List<String> visible = visibleFavourites();
        final int index = visible.indexOf(e.pkg);
        List<String> labels = new ArrayList<>();
        final List<Runnable> actions = new ArrayList<>();
        if (index > 0) {
            labels.add(grid ? "Move earlier" : "Move left");
            actions.add(() -> moveFavourite(e.pkg, -1));
        }
        if (index >= 0 && index < visible.size() - 1) {
            labels.add(grid ? "Move later" : "Move right");
            actions.add(() -> moveFavourite(e.pkg, 1));
        }
        labels.add("Remove from home screen");
        actions.add(() -> {
            List<String> favs = Prefs.favourites(this);
            favs.remove(e.pkg);
            Prefs.setFavourites(this, favs);
            renderApps();
        });
        if (Prefs.customArt(this) && !Apps.UPDATER.equals(e.pkg)) {
            labels.add("Change its artwork or name");
            actions.add(() -> ArtworkActivity.open(this, e));
        }
        labels.add("App info");
        actions.add(() -> Apps.openAppInfo(this, e.pkg));
        dialog(e.label, labels, actions);
    }

    // ------------------------------------------------------------------ Car mode: hold and drag to move

    private String draggingPkg;
    private boolean dragMoved;

    private boolean startTileDrag(View tile, Apps.Entry e) {
        draggingPkg = e.pkg;
        dragMoved = false;
        View card = tile instanceof ViewGroup && ((ViewGroup) tile).getChildCount() > 0 ? ((ViewGroup) tile).getChildAt(0) : tile;
        tile.startDragAndDrop(android.content.ClipData.newPlainText("app", e.pkg), new View.DragShadowBuilder(card), e, 0);
        tile.animate().alpha(0.35f).setDuration(120).start();
        return true;
    }

    private boolean onTileDrag(View target, android.view.DragEvent event, String targetPkg) {
        switch (event.getAction()) {
            case android.view.DragEvent.ACTION_DRAG_STARTED:
                return draggingPkg != null;
            case android.view.DragEvent.ACTION_DRAG_ENTERED:
                if (!targetPkg.equals(draggingPkg)) {
                    target.animate().scaleX(0.94f).scaleY(0.94f).setDuration(120).start();
                    dragMoved = true;
                }
                return true;
            case android.view.DragEvent.ACTION_DRAG_EXITED:
                target.animate().scaleX(1f).scaleY(1f).setDuration(120).start();
                return true;
            case android.view.DragEvent.ACTION_DROP:
                target.animate().scaleX(1f).scaleY(1f).setDuration(120).start();
                if (draggingPkg != null && !targetPkg.equals(draggingPkg)) {
                    moveFavouriteTo(draggingPkg, targetPkg);
                    draggingPkg = null;
                }
                return true;
            case android.view.DragEvent.ACTION_DRAG_ENDED:
                target.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(120).start();
                if (draggingPkg != null && targetPkg.equals(draggingPkg)) {
                    // Picked up and let go without moving onto another app: show its options.
                    final String pkg = draggingPkg;
                    draggingPkg = null;
                    if (!dragMoved) {
                        Apps.Entry e = byPkg.get(pkg);
                        if (e != null) root.post(() -> showAppOptions(e));
                    }
                }
                return true;
            default:
                return true;
        }
    }

    /** Moves an app to where another one is (the one there shifts along). */
    private void moveFavouriteTo(String pkg, String beforePkg) {
        List<String> favs = Prefs.favourites(this);
        int from = favs.indexOf(pkg), to = favs.indexOf(beforePkg);
        if (from < 0 || to < 0) return;
        favs.remove(from);
        favs.add(to, pkg);
        Prefs.setFavourites(this, favs);
        root.post(this::renderApps);
    }

    private void moveFavourite(String pkg, int direction) {
        List<String> favs = Prefs.favourites(this);
        List<String> visible = visibleFavourites();
        int from = visible.indexOf(pkg);
        int to = from + direction;
        if (from < 0 || to < 0 || to >= visible.size()) return;
        java.util.Collections.swap(favs, favs.indexOf(pkg), favs.indexOf(visible.get(to)));
        Prefs.setFavourites(this, favs);
        savedFocusTag = "app:" + pkg;
        renderApps();
        View moved = (grid ? appsGrid : appsRow).findViewWithTag("app:" + pkg);
        if (moved != null) moved.requestFocus();
    }

    // ------------------------------------------------------------------ Continue Watching (Plex and Jellyfin)

    private List<Watching.Card> cards() {
        return Watching.merge(Watching.plexOn(this) ? Plex.cache : null,
                Watching.jellyfinOn(this) ? Jellyfin.cache : null);
    }

    private void refreshWatching(boolean force) {
        if (!Watching.shown(this)) return;
        final boolean plex = Watching.plexOn(this), jf = Watching.jellyfinOn(this);
        if (!plex && !jf) {
            showPlexStatus(Watching.emptyMessage(this));
            return;
        }
        if (plex && Plex.cache == null) Plex.cache = Plex.loadSaved(this);
        if (jf && Jellyfin.cache == null) Jellyfin.cache = Jellyfin.loadSaved(this);
        boolean haveSaved = (plex && Plex.cache != null) || (jf && Jellyfin.cache != null);
        if (haveSaved) {
            renderWatching(cards());
        } else {
            showPlexStatus("Loading\u2026");
        }
        if (watchLoading) return;
        boolean fresh = (!plex || (Plex.cache != null && SystemClock.elapsedRealtime() - Plex.cacheTime < WATCH_REFRESH_MS))
                && (!jf || (Jellyfin.cache != null && SystemClock.elapsedRealtime() - Jellyfin.cacheTime < WATCH_REFRESH_MS));
        if (!force && fresh) return;

        watchLoading = true;
        final Context app = getApplicationContext();
        new Thread(() -> {
            final Plex.Result pr = plex ? Plex.continueWatching(app) : null;
            final Jellyfin.Result jr = jf ? Jellyfin.continueWatching(app) : null;
            main.post(() -> {
                watchLoading = false;
                if (isDestroyed()) return;
                long now = SystemClock.elapsedRealtime();
                if (pr != null && !(pr.error != null && pr.items.isEmpty())) {
                    Plex.cache = pr.items;
                    Plex.cacheTime = now;
                }
                if (jr != null && !(jr.error != null && jr.items.isEmpty())) {
                    Jellyfin.cache = jr.items;
                    Jellyfin.cacheTime = now;
                }
                List<Watching.Card> list = cards();
                if (list.isEmpty()) {
                    String error = pr != null && pr.error != null ? pr.error : jr != null ? jr.error : null;
                    boolean anyCache = (plex && Plex.cache != null) || (jf && Jellyfin.cache != null);
                    showPlexStatus(error != null && !anyCache ? error : "Nothing in progress right now.");
                    return;
                }
                renderWatching(list);
            });
        }).start();
    }

    private void showPlexStatus(String message) {
        boolean hadFocus = getCurrentFocus() != null && isInside(getCurrentFocus(), plexRow);
        plexRow.removeAllViews();
        plexScroll.setVisibility(View.GONE);
        plexStatus.setText(message);
        plexStatus.setVisibility(View.VISIBLE);
        if (hadFocus) focusFirstApp();
    }

    private void renderWatching(List<Watching.Card> items) {
        watchLabel.setText(Watching.title(this));
        if (items.isEmpty()) {
            showPlexStatus(Watching.emptyMessage(this));
            return;
        }
        View focused = getCurrentFocus();
        Object tag = focused != null && isInside(focused, plexRow) ? focused.getTag() : savedFocusTag;

        plexStatus.setVisibility(View.GONE);
        plexScroll.setVisibility(View.VISIBLE);
        plexRow.removeAllViews();
        for (Watching.Card item : items) {
            plexRow.addView(watchCard(item), Ui.rowItemParams(this));
        }

        if (tag != null && (tag.toString().startsWith("plex:") || tag.toString().startsWith("jf:"))) {
            View target = plexRow.findViewWithTag(tag);
            if (target == null) target = plexRow.getChildAt(0);
            target.requestFocus();
        }
    }

    private View watchCard(final Watching.Card item) {
        final int w = Watching.cardWidth(Prefs.cardSize(this));
        final int h = Math.round(w * 110 / 195f);
        LinearLayout tile = Ui.baseTile(this);
        tile.setTag(item.key);

        FrameLayout card = Ui.card(this, w, h);
        card.setBackground(Ui.plainCardBackground(this));
        ImageView image = new ImageView(this);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        image.setBackgroundColor(Ui.CARD);
        card.addView(image, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // PLEX or JELLYFIN in the corner
        TextView badge = new TextView(this);
        badge.setText("plex".equals(item.source) ? "PLEX" : "JELLYFIN");
        badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9);
        badge.setLetterSpacing(0.08f);
        badge.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        badge.setTextColor(0xFF0C0F15);
        badge.setBackground(Ui.rounded(this, 0xD9FFFFFF, 3, 0, 0));
        badge.setPadding(Ui.dp(this, 5), Ui.dp(this, 1), Ui.dp(this, 5), Ui.dp(this, 1));
        FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.LEFT);
        bl.setMargins(Ui.dp(this, 6), Ui.dp(this, 6), 0, 0);
        card.addView(badge, bl);

        // Progress bar along the bottom
        LinearLayout bar = new LinearLayout(this);
        bar.setBackgroundColor(0x2EFFFFFF);
        View done = new View(this);
        done.setBackgroundColor(Ui.accent(this));
        int pct = Math.max(0, Math.min(100, item.progress));
        bar.addView(done, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, pct));
        bar.addView(new View(this), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 100 - pct));
        card.addView(bar, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 3), Gravity.BOTTOM));
        tile.addView(card, new LinearLayout.LayoutParams(Ui.dp(this, w), Ui.dp(this, h)));

        TextView title = Ui.label(this, item.title, w);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        title.setTextColor(Ui.focusColors(Color.WHITE, Ui.TEXT));
        tile.addView(title);
        TextView meta = Ui.label(this, item.meta, w);
        meta.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        meta.setPadding(Ui.dp(this, 2), Ui.dp(this, 2), Ui.dp(this, 2), 0);
        tile.addView(meta);

        Ui.scaleOnFocus(tile, card);
        tile.setOnClickListener(v -> Watching.open(this, item));
        tile.setOnKeyListener((v, keyCode, event) -> onMenuKey(keyCode, event, () -> refreshWatching(true)));
        Plex.loadImage(item.imageUrl, image);
        return tile;
    }

    // ------------------------------------------------------------------ helpers

    /** Move the gliding outline to the newly selected tile, or hide it for buttons. */
    private void onFocusMoved(View v) {
        if (car) {
            ring.hide();
            return;
        }
        Object tag = v != null ? v.getTag() : null;
        if (tag instanceof String && (((String) tag).startsWith("app:") || ((String) tag).startsWith("plex:")
                || ((String) tag).startsWith("jf:") || tag.equals("choose")) && v instanceof ViewGroup && ((ViewGroup) v).getChildCount() > 0) {
            ring.moveTo(v, ((ViewGroup) v).getChildAt(0));
        } else {
            ring.hide();
        }
    }

    /** Settings › Customisation › Show app names off: just the tiles. */
    private void hideName(Ui.Tile t) {
        if (!Prefs.showNames(this) && t.root.getChildCount() > 1) t.root.getChildAt(1).setVisibility(View.GONE);
    }

    private boolean onMenuKey(int keyCode, KeyEvent event, Runnable action) {
        if (keyCode != KeyEvent.KEYCODE_MENU) return false;
        if (event.getAction() == KeyEvent.ACTION_UP) action.run();
        return true;
    }

    private static boolean isInside(View v, ViewGroup parent) {
        ViewParent p = v.getParent();
        while (p != null) {
            if (p == parent) return true;
            p = p.getParent();
        }
        return false;
    }

    private void dialog(String title, List<String> labels, final List<Runnable> actions) {
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(title)
                .setItems(labels.toArray(new String[0]), (d, which) -> actions.get(which).run())
                .show();
    }
}
