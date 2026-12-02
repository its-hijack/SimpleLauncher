package com.simplehome.tv;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.StateListDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * The background and accent choosers with colour swatches, used by setup's Make it yours and
 * Settings › Customisation. "big" sizes them for touch (Car mode); otherwise they suit a remote
 * (each swatch is focusable and grows a white ring when highlighted).
 */
final class Swatches {

    private Swatches() {
    }

    // ------------------------------------------------------------------ background

    /**
     * Colour or Picture. Colour: a swatch for every background colour (Ui.BG_COLORS). Picture: the
     * picture in use and a button to choose one (Car mode starts on the USB stick).
     * onChange runs after the background changes (the screen re-applies it with Ui.applyBackground).
     */
    static LinearLayout background(final Activity a, final boolean big, final Runnable onChange) {
        final LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        final boolean[] picture = {Prefs.backgroundImage(a) != null};
        final Runnable[] draw = new Runnable[1];
        draw[0] = () -> {
            box.removeAllViews();
            // Colour | Picture
            LinearLayout seg = new LinearLayout(a);
            seg.setBackground(Ui.rounded(a, 0x0FFFFFFF, 10, 0, 0));
            seg.setPadding(dp(a, 4), dp(a, 4), dp(a, 4), dp(a, 4));
            seg.addView(segment(a, "Colour", !picture[0], big, () -> {
                picture[0] = false;
                draw[0].run();
            }));
            seg.addView(segment(a, "Picture", picture[0], big, () -> {
                picture[0] = true;
                draw[0].run();
            }));
            box.addView(seg, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            if (!picture[0]) {
                int current = Prefs.backgroundImage(a) == null ? Prefs.background(a) : 0;
                LinearLayout rows = new LinearLayout(a);
                rows.setOrientation(LinearLayout.VERTICAL);
                int perRow = big ? 4 : Ui.BG_COLORS.length;
                LinearLayout line = null;
                for (int i = 0; i < Ui.BG_COLORS.length; i++) {
                    if (i % perRow == 0) {
                        line = new LinearLayout(a);
                        rows.addView(line, gap(a, i == 0 ? 0 : 10));
                    }
                    final int colour = Ui.BG_COLORS[i];
                    View sw = swatch(a, colour, false, colour == current, big);
                    sw.setContentDescription(Ui.BG_NAMES[i]);
                    sw.setOnClickListener(v -> {
                        Prefs.setBackground(a, colour);   // also stops using a picture
                        draw[0].run();
                        if (onChange != null) onChange.run();
                    });
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(a, big ? 72 : 64), dp(a, big ? 48 : 40));
                    lp.setMargins(i % perRow == 0 ? 0 : dp(a, 10), 0, 0, 0);
                    line.addView(sw, lp);
                }
                box.addView(rows, gap(a, 12));
                box.addView(caption(a, current != 0 ? Ui.BG_NAMES[indexOf(Ui.BG_COLORS, current)] + " background" : "Choose a colour", big), gap(a, 8));
            } else {
                LinearLayout row = new LinearLayout(a);
                row.setGravity(Gravity.CENTER_VERTICAL);
                ImageView thumb = new ImageView(a);
                thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
                android.graphics.Bitmap pic = Wallpapers.current(a);
                if (pic != null) thumb.setImageBitmap(pic);
                thumb.setBackground(Ui.rounded(a, 0xFF1E2430, 10, 0, 0));
                thumb.setClipToOutline(true);
                row.addView(thumb, new LinearLayout.LayoutParams(dp(a, big ? 150 : 130), dp(a, big ? 84 : 73)));
                LinearLayout side = new LinearLayout(a);
                side.setOrientation(LinearLayout.VERTICAL);
                side.setPadding(dp(a, 14), 0, 0, 0);
                TextView choose = button(a, Mode.car(a) ? "Browse USB" : "Choose a picture", big);
                choose.setOnClickListener(v -> Pictures.choose(a));
                side.addView(choose);
                side.addView(caption(a, pic != null ? "Saved in SimpleLauncher, so the original can go." : "Copied into SimpleLauncher, so the USB can come out.", big), gap(a, 6));
                row.addView(side, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                box.addView(row, gap(a, 12));
            }
        };
        draw[0].run();
        return box;
    }

    // ------------------------------------------------------------------ accent

    /** The five accent colours, your own colour if you've made one, and the rainbow button for the spectrum. */
    static LinearLayout accent(final Activity a, final boolean big, final Runnable onChange) {
        final LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        final Runnable[] draw = new Runnable[1];
        draw[0] = () -> {
            row.removeAllViews();
            int current = Prefs.accent(a);
            int own = Prefs.customAccent(a);
            int n = 0;
            int[] colours = own != 0 ? append(Ui.ACCENT_COLORS, own) : Ui.ACCENT_COLORS;
            for (int i = 0; i < colours.length; i++) {
                final int colour = colours[i];
                View sw = swatch(a, colour, true, colour == current, big);
                sw.setContentDescription(i < Ui.ACCENT_NAMES.length ? Ui.ACCENT_NAMES[i] : "Your own colour");
                sw.setOnClickListener(v -> {
                    Prefs.setAccent(a, colour);
                    draw[0].run();
                    if (onChange != null) onChange.run();
                });
                row.addView(sw, circleParams(a, big, n++ > 0));
            }
            View rainbow = rainbow(a, big);
            rainbow.setOnClickListener(v -> Screen.open(a, new Intent(a, ColorPickerActivity.class)));
            row.addView(rainbow, circleParams(a, big, true));
        };
        draw[0].run();
        return row;
    }

    // ------------------------------------------------------------------ pieces

    private static View swatch(Activity a, int colour, boolean round, boolean chosen, boolean big) {
        View v = new View(a);
        int r = round ? 100 : (big ? 11 : 8);
        int ring = dp(a, 3);
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, ringed(a, colour, r, ring + dp(a, 1), Color.WHITE, round));
        s.addState(new int[]{}, ringed(a, colour, r, ring, chosen ? Color.WHITE : 0x24FFFFFF, round));
        v.setBackground(s);
        v.setFocusable(true);
        v.setClickable(true);
        v.setOnFocusChangeListener((view, has) -> view.animate().scaleX(has ? 1.12f : 1f).scaleY(has ? 1.12f : 1f).setDuration(150).start());
        return v;
    }

    /** A filled swatch with an outer ring and a dark gap between, like the mock-ups. */
    private static android.graphics.drawable.Drawable ringed(Activity a, int colour, int radiusDp, int ringPx, int ringColour, boolean round) {
        GradientDrawable outer = new GradientDrawable();
        GradientDrawable inner = new GradientDrawable();
        if (round) {
            outer.setShape(GradientDrawable.OVAL);
            inner.setShape(GradientDrawable.OVAL);
        } else {
            outer.setCornerRadius(dp(a, radiusDp));
            inner.setCornerRadius(Math.max(0, dp(a, radiusDp) - ringPx));
        }
        outer.setColor(ringColour);
        inner.setColor(colour);
        LayerDrawable l = new LayerDrawable(new android.graphics.drawable.Drawable[]{outer, inner});
        int inset = ringColour == 0x24FFFFFF ? dp(a, 2) : ringPx + dp(a, 2);
        l.setLayerInset(1, inset, inset, inset, inset);
        if (ringColour != 0x24FFFFFF) {
            // a thin dark gap between the ring and the colour
            GradientDrawable gapRing = new GradientDrawable();
            if (round) gapRing.setShape(GradientDrawable.OVAL); else gapRing.setCornerRadius(dp(a, radiusDp));
            gapRing.setColor(0xFF0C0F15);
            l = new LayerDrawable(new android.graphics.drawable.Drawable[]{outer, gapRing, inner});
            l.setLayerInset(1, ringPx, ringPx, ringPx, ringPx);
            l.setLayerInset(2, inset, inset, inset, inset);
        }
        return l;
    }

    private static View rainbow(Activity a, boolean big) {
        TextView v = new TextView(a);
        v.setText("+");
        v.setGravity(Gravity.CENTER);
        v.setTextColor(Color.WHITE);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, big ? 22 : 18);
        v.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        v.setContentDescription("Choose your own colour");
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFFFF4D4D, 0xFFFFC44D, 0xFF6BFF4D, 0xFF4DFFF0, 0xFF4D6BFF, 0xFFE14DFF});
        g.setShape(GradientDrawable.OVAL);
        g.setGradientType(GradientDrawable.SWEEP_GRADIENT);
        GradientDrawable focus = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFFFF4D4D, 0xFFFFC44D, 0xFF6BFF4D, 0xFF4DFFF0, 0xFF4D6BFF, 0xFFE14DFF});
        focus.setShape(GradientDrawable.OVAL);
        focus.setGradientType(GradientDrawable.SWEEP_GRADIENT);
        focus.setStroke(dp(a, 3), Color.WHITE);
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, focus);
        s.addState(new int[]{}, g);
        v.setBackground(s);
        v.setFocusable(true);
        v.setClickable(true);
        v.setOnFocusChangeListener((view, has) -> view.animate().scaleX(has ? 1.12f : 1f).scaleY(has ? 1.12f : 1f).setDuration(150).start());
        return v;
    }

    private static TextView segment(Activity a, String label, boolean on, boolean big, Runnable onClick) {
        TextView t = new TextView(a);
        t.setText(label);
        t.setGravity(Gravity.CENTER);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, big ? 15 : 13);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setPadding(dp(a, big ? 16 : 12), 0, dp(a, big ? 16 : 12), 0);
        t.setMinHeight(dp(a, big ? 38 : 30));
        t.setTextColor(on ? 0xFF0C0F15 : 0xFFC9CFDA);
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, Ui.rounded(a, on ? Color.WHITE : 0x33FFFFFF, 7, 2, Color.WHITE));
        s.addState(new int[]{}, Ui.rounded(a, on ? Color.WHITE : Color.TRANSPARENT, 7, 0, 0));
        t.setBackground(s);
        t.setFocusable(true);
        t.setClickable(true);
        t.setOnClickListener(v -> onClick.run());
        return t;
    }

    private static TextView button(Activity a, String label, boolean big) {
        TextView b = new TextView(a);
        b.setText(label);
        b.setGravity(Gravity.CENTER);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, big ? 16 : 14);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        b.setPadding(dp(a, 18), 0, dp(a, 18), 0);
        b.setMinHeight(dp(a, big ? 48 : 38));
        b.setBackgroundResource(R.drawable.pill_bg);
        b.setTextColor(a.getResources().getColorStateList(R.color.pill_text, a.getTheme()));
        b.setFocusable(true);
        b.setClickable(true);
        return b;
    }

    private static TextView caption(Activity a, String s, boolean big) {
        TextView t = new TextView(a);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, big ? 13 : 12);
        t.setTextColor(0xFF8A93A6);
        return t;
    }

    private static LinearLayout.LayoutParams circleParams(Activity a, boolean big, boolean gapLeft) {
        int d = dp(a, big ? 46 : 36);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(d, d);
        lp.setMargins(gapLeft ? dp(a, big ? 14 : 12) : 0, dp(a, 4), 0, dp(a, 4));
        return lp;
    }

    private static LinearLayout.LayoutParams gap(Activity a, int top) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(a, top), 0, 0);
        return lp;
    }

    private static int[] append(int[] list, int extra) {
        for (int c : list) if (c == extra) return list;
        int[] out = new int[list.length + 1];
        System.arraycopy(list, 0, out, 0, list.length);
        out[list.length] = extra;
        return out;
    }

    private static int indexOf(int[] list, int v) {
        for (int i = 0; i < list.length; i++) if (list[i] == v) return i;
        return 0;
    }

    private static int dp(Activity a, float v) {
        return Ui.dp(a, v);
    }
}
