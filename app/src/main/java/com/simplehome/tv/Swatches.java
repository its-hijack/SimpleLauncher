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
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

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

        // The Colour | Picture switch is made once and never rebuilt, so the remote's highlight
        // stays on it (rebuilding a highlighted view sends the highlight to the top of Settings).
        LinearLayout seg = new LinearLayout(a);
        seg.setBackground(Ui.rounded(a, 0x0FFFFFFF, 10, 0, 0));
        seg.setPadding(dp(a, 4), dp(a, 4), dp(a, 4), dp(a, 4));
        final TextView colourSeg = segment(a, "Colour", big);
        final TextView pictureSeg = segment(a, "Picture", big);
        // Tags let Settings put the remote's highlight back after it redraws the page.
        colourSeg.setTag("bg:colour");
        pictureSeg.setTag("bg:picture");
        seg.addView(colourSeg);
        seg.addView(pictureSeg);
        box.addView(seg, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // The swatches get the full width of the page. (Left to the default, Android sized this to
        // match the Colour | Picture switch above it and cut the swatches off after two.)
        final LinearLayout content = new LinearLayout(a);
        content.setOrientation(LinearLayout.VERTICAL);
        box.addView(content, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // White: the half you're looking at. The tick: the one in use.
        final Runnable paintSegs = () -> {
            boolean usingPicture = Prefs.backgroundImage(a) != null;
            paintSegment(a, colourSeg, !picture[0], !usingPicture);
            paintSegment(a, pictureSeg, picture[0], usingPicture);
        };
        final Runnable changed = () -> {
            paintSegs.run();
            if (onChange != null) onChange.run();
        };
        final Runnable[] show = new Runnable[1];
        show[0] = () -> {
            paintSegs.run();
            content.removeAllViews();
            if (!picture[0]) colours(a, big, content, changed);
            else pictures(a, big, content);
        };
        colourSeg.setOnClickListener(v -> {
            picture[0] = false;
            show[0].run();
        });
        pictureSeg.setOnClickListener(v -> {
            picture[0] = true;
            show[0].run();
        });
        show[0].run();
        return box;
    }

    /** A swatch for every background colour. Choosing one repaints them in place (a tick on the chosen one). */
    private static void colours(final Activity a, final boolean big, LinearLayout content, final Runnable onChange) {
        // The background colours, then your own colour if you've made one.
        int own = Prefs.customBackground(a);
        final int[] colours = own != 0 ? append(Ui.BG_COLORS, own) : Ui.BG_COLORS;
        final List<FrameLayout> swatches = new ArrayList<>();
        final TextView caption = caption(a, "", big);
        final Runnable paint = () -> {
            int current = Prefs.backgroundImage(a) == null ? Prefs.background(a) : 0;
            for (int i = 0; i < swatches.size(); i++) setChosen(swatches.get(i), colours[i] == current);
            int index = -1;
            for (int i = 0; i < colours.length; i++) if (colours[i] == current) index = i;
            caption.setText(index < 0 ? "Choose a colour (the picture is in use now)"
                    : (index < Ui.BG_NAMES.length ? Ui.BG_NAMES[index] : "Your own") + " background \u00B7 + makes your own colour");
        };
        LinearLayout rows = new LinearLayout(a);
        rows.setOrientation(LinearLayout.VERTICAL);
        int count = colours.length + 1;   // and the + button
        int perRow = big ? 4 : count;
        LinearLayout line = null;
        for (int i = 0; i < count; i++) {
            if (i % perRow == 0) {
                line = new LinearLayout(a);
                rows.addView(line, gap(a, i == 0 ? 0 : 10));
            }
            View sw;
            if (i < colours.length) {
                final int colour = colours[i];
                FrameLayout f = swatch(a, colour, false, big);
                f.setContentDescription(i < Ui.BG_NAMES.length ? Ui.BG_NAMES[i] : "Your own colour");
                f.setTag("bg:" + i);
                f.setOnClickListener(v -> {
                    Prefs.setBackground(a, colour);   // also stops using a picture
                    paint.run();
                    if (onChange != null) onChange.run();
                });
                swatches.add(f);
                sw = f;
            } else {
                // + : make your own background colour on the spectrum
                sw = rainbow(a, big, false);
                sw.setTag("bg:own");
                sw.setContentDescription("Make your own background colour");
                sw.setOnClickListener(v -> Screen.open(a, new Intent(a, ColorPickerActivity.class)
                        .putExtra(ColorPickerActivity.EXTRA_BACKGROUND, true)));
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(a, big ? 72 : 64), dp(a, big ? 48 : 40));
            lp.setMargins(i % perRow == 0 ? 0 : dp(a, 10), 0, 0, 0);
            line.addView(sw, lp);
        }
        content.addView(rows, gap(a, 12));
        content.addView(caption, gap(a, 8));
        paint.run();
    }

    /** The picture in use (if any) and a button to choose one. */
    private static void pictures(final Activity a, boolean big, LinearLayout content) {
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        android.graphics.Bitmap pic = Wallpapers.current(a);
        LinearLayout.LayoutParams thumbSize = new LinearLayout.LayoutParams(dp(a, big ? 150 : 130), dp(a, big ? 84 : 73));
        if (pic != null) {
            ImageView thumb = new ImageView(a);
            thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
            thumb.setImageBitmap(pic);
            thumb.setBackground(Ui.rounded(a, 0xFF1E2430, 10, 0, 0));
            thumb.setClipToOutline(true);
            row.addView(thumb, thumbSize);
        } else {
            // No picture yet: say so, rather than an empty box.
            TextView none = caption(a, "No picture yet", big);
            none.setGravity(Gravity.CENTER);
            none.setBackground(Ui.rounded(a, 0xFF1E2430, 10, 1, 0x24FFFFFF));
            row.addView(none, thumbSize);
        }
        LinearLayout side = new LinearLayout(a);
        side.setOrientation(LinearLayout.VERTICAL);
        side.setPadding(dp(a, 14), 0, 0, 0);
        TextView choose = button(a, Mode.car(a) ? "Browse USB" : (pic != null ? "Choose another picture" : "Choose a picture"), big);
        choose.setTag("bg:choose");
        choose.setOnClickListener(v -> Pictures.choose(a));
        side.addView(choose, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView note = caption(a, pic != null ? "In use now. SimpleLauncher keeps its own copy." : "SimpleLauncher keeps its own copy, so the original can go.", big);
        note.setMaxWidth(dp(a, 300));
        side.addView(note, gap(a, 6));
        // Sized to its contents: in Settings this sits in a row that wraps its contents, where a
        // weighted (0-wide) column ends up squashed to a sliver.
        row.addView(side, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        content.addView(row, gap(a, 12));
    }

    // ------------------------------------------------------------------ accent

    /** The five accent colours, your own colour if you've made one, and the rainbow button for the spectrum. */
    static LinearLayout accent(final Activity a, final boolean big, final Runnable onChange) {
        final LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int own = Prefs.customAccent(a);
        final int[] colours = own != 0 ? append(Ui.ACCENT_COLORS, own) : Ui.ACCENT_COLORS;
        final List<FrameLayout> swatches = new ArrayList<>();
        final Runnable paint = () -> {
            int current = Prefs.accent(a);
            for (int i = 0; i < swatches.size(); i++) setChosen(swatches.get(i), colours[i] == current);
        };
        for (int i = 0; i < colours.length; i++) {
            final int colour = colours[i];
            FrameLayout sw = swatch(a, colour, true, big);
            sw.setContentDescription(i < Ui.ACCENT_NAMES.length ? Ui.ACCENT_NAMES[i] : "Your own colour");
            sw.setTag("accent:" + i);
            sw.setOnClickListener(v -> {
                Prefs.setAccent(a, colour);
                paint.run();
                if (onChange != null) onChange.run();
            });
            row.addView(sw, circleParams(a, big, i > 0));
            swatches.add(sw);
        }
        View rainbow = rainbow(a, big, true);
        rainbow.setTag("accent:own");
        rainbow.setOnClickListener(v -> Screen.open(a, new Intent(a, ColorPickerActivity.class)));
        row.addView(rainbow, circleParams(a, big, true));
        paint.run();
        return row;
    }

    // ------------------------------------------------------------------ pieces

    /**
     * One colour. The remote's highlight is a white ring and a slight grow; the colour in use
     * has a tick in the middle, so the two never look the same.
     */
    private static FrameLayout swatch(Activity a, int colour, boolean round, boolean big) {
        FrameLayout v = new FrameLayout(a);
        int r = round ? 100 : (big ? 11 : 8);
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, ringed(a, colour, r, dp(a, 3), Color.WHITE, round));
        s.addState(new int[]{}, ringed(a, colour, r, dp(a, 2), 0x24FFFFFF, round));
        v.setBackground(s);
        v.setFocusable(true);
        v.setClickable(true);
        v.setOnFocusChangeListener((view, has) -> view.animate().scaleX(has ? 1.14f : 1f).scaleY(has ? 1.14f : 1f).setDuration(150).start());

        ImageView tick = new ImageView(a);
        tick.setImageResource(R.drawable.ic_check);
        tick.setScaleType(ImageView.ScaleType.CENTER);
        GradientDrawable disc = new GradientDrawable();
        disc.setShape(GradientDrawable.OVAL);
        disc.setColor(Color.WHITE);
        disc.setStroke(dp(a, 1), 0x33000000);
        tick.setBackground(disc);
        tick.setVisibility(View.GONE);
        int t = dp(a, big ? 22 : 18);
        v.addView(tick, new FrameLayout.LayoutParams(t, t, Gravity.CENTER));
        return v;
    }

    private static void setChosen(FrameLayout swatch, boolean chosen) {
        swatch.getChildAt(0).setVisibility(chosen ? View.VISIBLE : View.GONE);
        swatch.setSelected(chosen);
    }

    /** A filled swatch inside a ring (faint normally, white with a dark gap when highlighted). */
    private static android.graphics.drawable.Drawable ringed(Activity a, int colour, int radiusDp, int ringPx, int ringColour, boolean round) {
        GradientDrawable outer = shape(a, round, radiusDp, ringColour);
        GradientDrawable gapRing = shape(a, round, radiusDp, 0xFF0C0F15);
        GradientDrawable inner = shape(a, round, radiusDp, colour);
        boolean white = ringColour == Color.WHITE;
        LayerDrawable l = new LayerDrawable(new android.graphics.drawable.Drawable[]{outer, gapRing, inner});
        int g = white ? ringPx : dp(a, 1);
        int in = white ? ringPx + dp(a, 2) : dp(a, 2);
        l.setLayerInset(1, g, g, g, g);
        l.setLayerInset(2, in, in, in, in);
        return l;
    }

    private static GradientDrawable shape(Activity a, boolean round, int radiusDp, int colour) {
        GradientDrawable d = new GradientDrawable();
        if (round) d.setShape(GradientDrawable.OVAL); else d.setCornerRadius(dp(a, radiusDp));
        d.setColor(colour);
        return d;
    }

    private static View rainbow(Activity a, boolean big, boolean round) {
        TextView v = new TextView(a);
        v.setText("+");
        v.setGravity(Gravity.CENTER);
        v.setTextColor(Color.WHITE);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, big ? 22 : 18);
        v.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        v.setContentDescription("Choose your own colour");
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFFFF4D4D, 0xFFFFC44D, 0xFF6BFF4D, 0xFF4DFFF0, 0xFF4D6BFF, 0xFFE14DFF});
        if (round) g.setShape(GradientDrawable.OVAL); else g.setCornerRadius(dp(a, big ? 11 : 8));
        g.setGradientType(round ? GradientDrawable.SWEEP_GRADIENT : GradientDrawable.LINEAR_GRADIENT);
        GradientDrawable focus = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFFFF4D4D, 0xFFFFC44D, 0xFF6BFF4D, 0xFF4DFFF0, 0xFF4D6BFF, 0xFFE14DFF});
        if (round) focus.setShape(GradientDrawable.OVAL); else focus.setCornerRadius(dp(a, big ? 11 : 8));
        focus.setGradientType(round ? GradientDrawable.SWEEP_GRADIENT : GradientDrawable.LINEAR_GRADIENT);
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

    private static TextView segment(Activity a, String label, boolean big) {
        TextView t = new TextView(a);
        t.setText(label);
        t.setGravity(Gravity.CENTER);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, big ? 15 : 13);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setPadding(dp(a, big ? 16 : 14), 0, dp(a, big ? 16 : 14), 0);
        t.setMinHeight(dp(a, big ? 38 : 32));
        t.setFocusable(true);
        t.setClickable(true);
        return t;
    }

    /**
     * The half you're looking at is white with dark text; the one in use has a tick. The remote's
     * highlight is the accent colour, so you can always tell them apart.
     */
    private static void paintSegment(Activity a, TextView t, boolean on, boolean inUse) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, Ui.rounded(a, Ui.accent(a), 7, 2, Color.WHITE));
        s.addState(new int[]{}, Ui.rounded(a, on ? Color.WHITE : Color.TRANSPARENT, 7, 0, 0));
        t.setBackground(s);
        t.setTextColor(new android.content.res.ColorStateList(
                new int[][]{new int[]{android.R.attr.state_focused}, new int[]{}},
                new int[]{Color.WHITE, on ? 0xFF0C0F15 : 0xFFC9CFDA}));
        t.setText((inUse ? "\u2713 " : "") + t.getText().toString().replace("\u2713 ", ""));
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
