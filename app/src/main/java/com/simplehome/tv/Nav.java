package com.simplehome.tv;

import android.app.Activity;
import android.graphics.Rect;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ScrollView;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;

/**
 * Moving around with a remote or D-pad, the same way as on Windows:
 * <ul>
 *   <li>The highlight moves to whatever is really next to it that way, looking inside the same scrolling
 *       row or list first. It never wraps round to the other end.</li>
 *   <li>Going back the way you came returns you to where you were.</li>
 *   <li>A screen can say where to go off the edge of its list (up from the top row of apps to the buttons
 *       above them; down from the last thing in setup to Next).</li>
 *   <li>Sliders and choices only change once you've selected them ("engaged"): select to start, left and right
 *       to change, select again (or Back, or up and down) when done.</li>
 * </ul>
 */
final class Nav {

    private Nav() {
    }

    /** A screen that knows where to go off the edge of its scrolling area. */
    interface Edges {
        /** Null: the nearest thing that way on the screen (or stay put). */
        View escape(View from, int keyCode);
    }

    private static WeakReference<View> navFrom = new WeakReference<>(null), navTo = new WeakReference<>(null);
    private static int navKey;

    // ------------------------------------------------------------------ select to change

    private static WeakReference<View> engaged = new WeakReference<>(null);
    private static final java.util.WeakHashMap<View, Runnable> engageChanged = new java.util.WeakHashMap<>();

    /**
     * Makes a row "select to change": its key listener only gets left and right while it's engaged.
     * Pressing OK on it starts and stops changing it. onChange (may be null) repaints its hint.
     */
    static void engageable(View row, View.OnKeyListener whileEngaged, Runnable onChange) {
        if (onChange != null) engageChanged.put(row, onChange);
        row.setOnKeyListener((v, keyCode, event) -> {
            if (engaged.get() != v) return false;
            if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
                whileEngaged.onKey(v, keyCode, event);
                return true;   // changing it: left and right stay here
            }
            if ((keyCode == KeyEvent.KEYCODE_DPAD_UP || keyCode == KeyEvent.KEYCODE_DPAD_DOWN) && event.getAction() == KeyEvent.ACTION_DOWN) {
                setEngaged(v, false);   // up or down: done changing it, move on
            }
            return false;
        });
        View.OnFocusChangeListener old = row.getOnFocusChangeListener();
        row.setOnFocusChangeListener((v, has) -> {
            if (!has && engaged.get() == v) setEngaged(v, false);
            if (old != null) old.onFocusChange(v, has);
        });
    }

    /** OK on an engageable row: start or stop changing it. */
    static void toggleEngaged(View row) {
        setEngaged(row, engaged.get() != row);
    }

    static boolean isEngaged(View v) {
        return v != null && engaged.get() == v;
    }

    static void setEngaged(View v, boolean on) {
        View was = engaged.get();
        if (on) {
            if (was == v) return;
            engaged = new WeakReference<>(v);
            if (was != null) changed(was);
            changed(v);
        } else if (was == v) {
            engaged = new WeakReference<>(null);
            changed(v);
        }
    }

    private static void changed(View v) {
        // Being changed: an accent ring round the row.
        boolean on = engaged.get() == v;
        if (on) {
            android.graphics.drawable.GradientDrawable ring = new android.graphics.drawable.GradientDrawable();
            ring.setCornerRadius(Ui.dp(v.getContext(), 10));
            ring.setStroke(Ui.dp(v.getContext(), 3), Ui.accent(v.getContext()));
            v.setForeground(ring);
        } else {
            v.setForeground(null);
        }
        Runnable r = engageChanged.get(v);
        if (r != null) r.run();
    }

    /** Back while changing something: just stop changing it. True if it did. */
    static boolean backOut(Activity a) {
        View v = engaged.get();
        if (v == null || a.getCurrentFocus() != v) return false;
        setEngaged(v, false);
        return true;
    }

    // ------------------------------------------------------------------ moving

    /**
     * Called by a screen's dispatchKeyEvent before anything else. Returns true if it moved the highlight
     * (or deliberately stayed put); false to let the key through as usual.
     */
    private static boolean backEaten;

    static boolean handle(Activity a, KeyEvent e) {
        int key = e.getKeyCode();
        if (key == KeyEvent.KEYCODE_BACK) {
            // Back while changing a slider or choice: just stop changing it.
            if (e.getAction() == KeyEvent.ACTION_DOWN && backOut(a)) {
                backEaten = true;
                return true;
            }
            if (e.getAction() == KeyEvent.ACTION_UP && backEaten) {
                backEaten = false;
                return true;
            }
            return false;
        }
        boolean dpad = key == KeyEvent.KEYCODE_DPAD_UP || key == KeyEvent.KEYCODE_DPAD_DOWN
                || key == KeyEvent.KEYCODE_DPAD_LEFT || key == KeyEvent.KEYCODE_DPAD_RIGHT;
        if (!dpad) return false;
        View focused = a.getCurrentFocus();
        if (focused == null) return false;
        boolean sideways = key == KeyEvent.KEYCODE_DPAD_LEFT || key == KeyEvent.KEYCODE_DPAD_RIGHT;
        // Things that use the arrows themselves: whatever is being changed, text boxes (left and right),
        // and views that ask for them (the colour picker while it's selected, moving an app).
        if (focused instanceof Wants && ((Wants) focused).wantsKey(key)) return false;
        if (isEngaged(focused)) {
            if (sideways) return false;
            if (e.getAction() == KeyEvent.ACTION_DOWN) setEngaged(focused, false);
        }
        if (focused instanceof EditText && sideways) return false;
        if (Boolean.TRUE.equals(focused.getTag(R.id.nav_wants_keys))) return false;
        if (e.getAction() != KeyEvent.ACTION_DOWN) return true;   // the move happens on the press

        View root = a.getWindow().getDecorView();
        View target = find(a, root, focused, key);
        if (target != null) moveTo(focused, target, key);
        return true;
    }

    /** A view that sometimes uses the arrow keys itself (like the colour picker while it's selected). */
    interface Wants {
        boolean wantsKey(int keyCode);
    }

    static View find(Activity a, View root, View from, int key) {
        // A screen's explicit "next" link wins (Settings uses these to go back to the category list).
        int explicit = key == KeyEvent.KEYCODE_DPAD_LEFT ? from.getNextFocusLeftId()
                : key == KeyEvent.KEYCODE_DPAD_RIGHT ? from.getNextFocusRightId()
                : key == KeyEvent.KEYCODE_DPAD_UP ? from.getNextFocusUpId() : from.getNextFocusDownId();
        if (explicit != View.NO_ID) {
            View v = root.findViewById(explicit);
            if (v != null && v.isShown() && v.isFocusable()) return v;
        }
        // Back the way you came: return to where you were.
        View back = navFrom.get();
        if (navTo.get() == from && back != null && key == opposite(navKey) && back.isShown() && back.isFocusable()) return back;

        List<View> all = new ArrayList<>();
        collect(root, from, all);
        Rect f = bounds(from, root);
        for (View area : scrollAreas(from)) {
            List<View> inside = new ArrayList<>();
            for (View v : all) if (isInside(v, area)) inside.add(v);
            View best = best(f, inside, key, root);
            if (best != null) return best;
        }
        if (a instanceof Edges) {
            View edge = ((Edges) a).escape(from, key);
            if (edge != null && edge.isShown()) return edge;
        }
        return best(f, all, key, root);
    }

    private static void moveTo(View from, View to, int key) {
        navFrom = new WeakReference<>(from);
        navTo = new WeakReference<>(to);
        navKey = key;
        to.requestFocus();
        // Keep a little of what's above in view (like the section name); near the top, all the way back.
        to.post(() -> keepContextAbove(to));
    }

    private static void keepContextAbove(View v) {
        for (View area : scrollAreas(v)) {
            if (!(area instanceof ScrollView)) continue;
            ScrollView sv = (ScrollView) area;
            if (sv.getChildCount() == 0) continue;
            Rect r = bounds(v, sv.getChildAt(0));
            int room = Ui.dp(v.getContext(), 56);
            int want = Math.max(0, r.top - room);
            if (want < Ui.dp(v.getContext(), 64)) want = 0;
            if (sv.getScrollY() > want) sv.smoothScrollTo(0, want);
        }
    }

    private static int opposite(int key) {
        switch (key) {
            case KeyEvent.KEYCODE_DPAD_UP: return KeyEvent.KEYCODE_DPAD_DOWN;
            case KeyEvent.KEYCODE_DPAD_DOWN: return KeyEvent.KEYCODE_DPAD_UP;
            case KeyEvent.KEYCODE_DPAD_LEFT: return KeyEvent.KEYCODE_DPAD_RIGHT;
            default: return KeyEvent.KEYCODE_DPAD_LEFT;
        }
    }

    private static void collect(View v, View from, List<View> out) {
        if (v.getVisibility() != View.VISIBLE) return;
        if (v != from && v.isFocusable() && v.isEnabled() && v.isShown() && v.getWidth() > 0 && v.getHeight() > 0
                && !(v instanceof ScrollView) && !(v instanceof HorizontalScrollView)) {
            out.add(v);
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            if (g.getDescendantFocusability() == ViewGroup.FOCUS_BLOCK_DESCENDANTS) return;
            for (int i = 0; i < g.getChildCount(); i++) collect(g.getChildAt(i), from, out);
        }
    }

    private static List<View> scrollAreas(View v) {
        List<View> out = new ArrayList<>();
        for (ViewParent p = v.getParent(); p instanceof View; p = p.getParent()) {
            if (p instanceof ScrollView || p instanceof HorizontalScrollView) out.add((View) p);
        }
        return out;
    }

    private static boolean isInside(View v, View area) {
        for (ViewParent p = v.getParent(); p instanceof View; p = p.getParent()) if (p == area) return true;
        return false;
    }

    /**
     * Where a view sits in the root's coordinates, by its layout (ignoring the grow-and-lift on a highlighted
     * tile, so it lines up with its neighbours). Takes scrolling into account.
     */
    static Rect bounds(View v, View root) {
        int x = 0, y = 0;
        View cur = v;
        while (cur != null && cur != root) {
            x += cur.getLeft();
            y += cur.getTop();
            ViewParent p = cur.getParent();
            if (!(p instanceof View)) break;
            View pv = (View) p;
            x -= pv.getScrollX();
            y -= pv.getScrollY();
            cur = pv;
        }
        return new Rect(x, y, x + v.getWidth(), y + v.getHeight());
    }

    /** How far two things may overlap and still count as one beside (or above) the other. */
    private static int beside(int a, int b) {
        return Math.min(a, b) * 3 / 10;
    }

    /**
     * The nearest view that way: the gap in that direction counts most, then how far it's off to the side
     * (anything lined up wins over something diagonal).
     */
    private static View best(Rect f, List<View> candidates, int key, View root) {
        View best = null;
        double bestScore = Double.MAX_VALUE;
        int fcx = f.centerX(), fcy = f.centerY();
        for (View c : candidates) {
            Rect r = bounds(c, root);
            if (r.width() < 1 || r.height() < 1) continue;
            int cx = r.centerX(), cy = r.centerY();
            double gap, side, overlap;
            switch (key) {
                case KeyEvent.KEYCODE_DPAD_DOWN:
                    if (cy <= fcy + 2 || r.top < f.bottom - beside(f.height(), r.height())) continue;
                    gap = Math.max(0, r.top - f.bottom);
                    overlap = Math.min(f.right, r.right) - Math.max(f.left, r.left);
                    break;
                case KeyEvent.KEYCODE_DPAD_UP:
                    if (cy >= fcy - 2 || r.bottom > f.top + beside(f.height(), r.height())) continue;
                    gap = Math.max(0, f.top - r.bottom);
                    overlap = Math.min(f.right, r.right) - Math.max(f.left, r.left);
                    break;
                case KeyEvent.KEYCODE_DPAD_RIGHT:
                    if (cx <= fcx + 2 || r.left < f.right - beside(f.width(), r.width())) continue;
                    gap = Math.max(0, r.left - f.right);
                    overlap = Math.min(f.bottom, r.bottom) - Math.max(f.top, r.top);
                    break;
                default:
                    if (cx >= fcx - 2 || r.right > f.left + beside(f.width(), r.width())) continue;
                    gap = Math.max(0, f.left - r.right);
                    overlap = Math.min(f.bottom, r.bottom) - Math.max(f.top, r.top);
                    break;
            }
            side = overlap > 0 ? 0 : -overlap;
            boolean vertical = key == KeyEvent.KEYCODE_DPAD_UP || key == KeyEvent.KEYCODE_DPAD_DOWN;
            double drift = vertical ? Math.abs(cx - fcx) : Math.abs(cy - fcy);
            double score = gap + side * 4 + drift * 0.05;
            if (score < bestScore) {
                bestScore = score;
                best = c;
            }
        }
        return best;
    }

    /** The views in one row (by their centre line) of a container, left to right. */
    static List<View> rowOf(View from, View root, List<View> among) {
        Rect f = bounds(from, root);
        List<View> row = new ArrayList<>();
        for (View v : among) {
            Rect r = bounds(v, root);
            if (Math.abs(r.centerY() - f.centerY()) < Math.max(12, f.height() / 4)) row.add(v);
        }
        java.util.Collections.sort(row, (p, q) -> Integer.compare(bounds(p, root).left, bounds(q, root).left));
        return row;
    }

    static List<View> focusables(View root) {
        List<View> out = new ArrayList<>();
        collect(root, null, out);
        return out;
    }

    static boolean isText(View v) {
        return v instanceof TextView && !(v instanceof EditText);
    }
}
