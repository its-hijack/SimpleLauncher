package com.simplehome.tv;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Car mode building blocks shared by Settings and Setup: big layout cards, a fat tile-size
 * slider, section labels and tappable rows, all sized for a finger rather than a remote.
 */
final class CarUi {

    static final int PANEL = 0xFF151922;
    static final int MUTED = 0xFF8A93A6;
    static final int STEPS = 10;   // Car mode sizes: 10 tiles across down to 1

    private CarUi() {
    }

    interface Pick {
        void picked(int value);
    }

    /** Car mode's app size: 0 = 10 across … 9 = 1 across. */
    static int carSize(Context c) {
        return Prefs.carSize(c);
    }

    /** How many tiles across (and how many per page in the classic row). */
    static int across(Context c) {
        return STEPS - carSize(c);
    }

    static String sizeName(int size) {
        int across = STEPS - size;
        return across == 1 ? "1 big tile" : across + " across";
    }

    static TextView section(Context c, String title, boolean first) {
        TextView t = new TextView(c);
        t.setText(title);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        t.setLetterSpacing(0.15f);
        t.setTextColor(MUTED);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setPadding(Ui.dp(c, 2), Ui.dp(c, first ? 2 : 18), 0, Ui.dp(c, 10));
        return t;
    }

    // ------------------------------------------------------------------ layout cards

    /** Two big cards, Grid and Classic row, each with a little drawing of the layout. */
    static LinearLayout layoutCards(final Context c, final Runnable onChange) {
        final LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        final View grid = layoutCard(c, true);
        final View classic = layoutCard(c, false);
        final Runnable paint = () -> {
            boolean g = Prefs.gridLayout(c);
            paintCard(c, grid, g);
            paintCard(c, classic, !g);
        };
        grid.setOnClickListener(v -> {
            Prefs.setBool(c, Prefs.LAYOUT_GRID, true);
            paint.run();
            if (onChange != null) onChange.run();
        });
        classic.setOnClickListener(v -> {
            Prefs.setBool(c, Prefs.LAYOUT_GRID, false);
            paint.run();
            if (onChange != null) onChange.run();
        });
        paint.run();
        LinearLayout.LayoutParams a = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        LinearLayout.LayoutParams b = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        b.setMargins(Ui.dp(c, 14), 0, 0, 0);
        row.addView(grid, a);
        row.addView(classic, b);
        return row;
    }

    private static View layoutCard(Context c, boolean grid) {
        LinearLayout card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        int p = Ui.dp(c, 12);
        card.setPadding(p, p, p, p);
        card.setClickable(true);
        card.setFocusable(true);
        card.setTag(grid ? "car_layout_grid" : "car_layout_row");

        // A little home screen that follows the size slider.
        MiniLayout pic = new MiniLayout(c, grid);
        card.addView(pic, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, 86)));

        TextView name = new TextView(c);
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        name.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        name.setGravity(Gravity.CENTER);
        name.setPadding(0, Ui.dp(c, 8), 0, 0);
        card.addView(name);
        return card;
    }

    /** Redraws the layout cards' pictures (after the size slider moves). */
    static void refreshCards(LinearLayout cards) {
        for (int i = 0; i < cards.getChildCount(); i++) {
            View card = cards.getChildAt(i);
            if (!(card instanceof LinearLayout)) continue;
            LinearLayout l = (LinearLayout) card;
            l.getChildAt(0).invalidate();
            boolean grid = "car_layout_grid".equals(l.getTag());
            ((TextView) l.getChildAt(1)).setText(grid ? "Grid \u00B7 " + sizeName(carSize(card.getContext())) : "Classic row \u00B7 " + across(card.getContext()) + " a page");
        }
    }

    /** The picture on a layout card: a grid N across, or a row of tiles at the chosen size. */
    static final class MiniLayout extends View {
        private final boolean grid;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();

        MiniLayout(Context c, boolean grid) {
            super(c);
            this.grid = grid;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight(), d = Ui.dp(getContext(), 1);
            paint.setColor(0xFF0A0C11);
            r.set(0, 0, w, h);
            canvas.drawRoundRect(r, 8 * d, 8 * d, paint);
            canvas.save();
            canvas.clipRect(r);
            int size = carSize(getContext());
            float gap = 5 * d;
            if (grid) {
                int cols = STEPS - size;
                float inner = w - 20 * d;
                float cw = (inner - (cols - 1) * gap) / cols, ch = cw * 0.56f;
                float total = 2 * ch + gap;
                if (total > h - 12 * d) {   // keep two rows inside the card
                    ch = (h - 12 * d - gap) / 2f;
                    cw = ch / 0.56f;
                }
                float x0 = (w - (cols * cw + (cols - 1) * gap)) / 2f, y0 = (h - (2 * ch + gap)) / 2f;
                for (int row = 0; row < 2; row++) {
                    for (int col = 0; col < cols; col++) {
                        tile(canvas, x0 + col * (cw + gap), y0 + row * (ch + gap), cw, ch, row == 0 && col == 0, d);
                    }
                }
            } else {
                // Whole tiles only, like the home screen: as many as the size gives per page.
                int per = STEPS - size;
                float inner = w - 20 * d;
                float cw = (inner - (per - 1) * gap) / per, ch = cw * 0.56f;
                if (ch > h - 16 * d) {
                    ch = h - 16 * d;
                    cw = ch / 0.56f;
                }
                float x0 = (w - (per * cw + (per - 1) * gap)) / 2f, y0 = (h - ch) / 2f;
                for (int i = 0; i < per; i++) tile(canvas, x0 + i * (cw + gap), y0, cw, ch, i == 0, d);
            }
            canvas.restore();
        }

        private void tile(Canvas canvas, float x, float y, float w, float h, boolean lit, float d) {
            paint.setColor(lit ? 0xFFE6E9EF : 0xFF2A3040);
            r.set(x, y, x + w, y + h);
            canvas.drawRoundRect(r, 3 * d, 3 * d, paint);
        }
    }

    private static void paintCard(Context c, View card, boolean chosen) {
        card.setBackground(Ui.rounded(c, PANEL, 14, 3, chosen ? Color.WHITE : 0xFF232836));
        TextView name = (TextView) ((LinearLayout) card).getChildAt(1);
        name.setTextColor(chosen ? Color.WHITE : 0xFFA3ABBA);
        boolean grid = "car_layout_grid".equals(card.getTag());
        name.setText(grid ? "Grid \u00B7 " + sizeName(carSize(c)) : "Classic row \u00B7 " + across(c) + " a page");
    }

    // ------------------------------------------------------------------ tile size slider

    /** "App size" panel: the name of the size, a fat slider, and "5 across … 2 across" underneath. */
    static LinearLayout sizePanel(final Context c, final Runnable onChange) {
        LinearLayout panel = new LinearLayout(c);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(Ui.rounded(c, PANEL, 14, 0, 0));
        panel.setPadding(Ui.dp(c, 22), Ui.dp(c, 16), Ui.dp(c, 22), Ui.dp(c, 14));

        LinearLayout top = new LinearLayout(c);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView label = text(c, "App size", 19, Color.WHITE);
        top.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final TextView name = text(c, "", 17, Color.WHITE);
        name.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        top.addView(name);
        panel.addView(top);

        final Slider slider = new Slider(c, STEPS);
        slider.setValue(carSize(c));
        name.setText(sizeName(carSize(c)));
        slider.listener = v -> {
            Prefs.setInt(c, Prefs.CAR_SIZE, v);
            name.setText(sizeName(v));
            if (onChange != null) onChange.run();
        };
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, 48));
        sp.setMargins(0, Ui.dp(c, 12), 0, 0);
        panel.addView(slider, sp);

        LinearLayout ends = new LinearLayout(c);
        ends.setOrientation(LinearLayout.HORIZONTAL);
        TextView small = text(c, "10 across", 13, 0xFF6B7486);
        ends.addView(small, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ends.addView(text(c, "1 big tile", 13, 0xFF6B7486));
        LinearLayout.LayoutParams ep = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ep.setMargins(0, Ui.dp(c, 4), 0, 0);
        panel.addView(ends, ep);
        return panel;
    }

    /** A four-stop slider with a fat track and a big knob: tap anywhere on it, or drag. */
    static final class Slider extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private int value;
        private final int stops;
        Pick listener;

        Slider(Context c, int stops) {
            super(c);
            this.stops = stops;
            setClickable(true);
        }

        void setValue(int v) {
            value = Math.max(0, Math.min(stops - 1, v));
            invalidate();
        }

        private float knobRadius() {
            return Ui.dp(getContext(), 22);
        }

        private float stopX(int i) {
            float r = knobRadius();
            return r + (getWidth() - 2 * r) * i / (float) (stops - 1);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float r = knobRadius();
            float cy = getHeight() / 2f;
            float track = Ui.dp(getContext(), 4);
            paint.setColor(0xFF3A4150);
            rect.set(r, cy - track, getWidth() - r, cy + track);
            canvas.drawRoundRect(rect, track, track, paint);
            int accent = Ui.accent(getContext());
            paint.setColor(accent);
            rect.set(r, cy - track, stopX(value), cy + track);
            canvas.drawRoundRect(rect, track, track, paint);
            for (int i = 0; i < stops; i++) {
                paint.setColor(i <= value ? accent : 0xFF5A6275);
                canvas.drawCircle(stopX(i), cy, Ui.dp(getContext(), stops > 6 ? 4 : 5), paint);
            }
            float x = stopX(value);
            paint.setColor(0xE6FFFFFF);
            canvas.drawCircle(x, cy, r, paint);
            paint.setColor(PANEL);
            canvas.drawCircle(x, cy, r - Ui.dp(getContext(), 2), paint);
            paint.setColor(accent);
            canvas.drawCircle(x, cy, r - Ui.dp(getContext(), 6), paint);
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            int a = e.getAction();
            if (a == MotionEvent.ACTION_DOWN || a == MotionEvent.ACTION_MOVE || a == MotionEvent.ACTION_UP) {
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(a != MotionEvent.ACTION_UP);
                float r = knobRadius();
                float f = (e.getX() - r) / Math.max(1f, getWidth() - 2 * r);
                int v = Math.max(0, Math.min(stops - 1, Math.round(f * (stops - 1))));
                if (v != value) {
                    value = v;
                    invalidate();
                    if (listener != null) listener.picked(v);
                }
                return true;
            }
            return super.onTouchEvent(e);
        }
    }

    // ------------------------------------------------------------------ rows and swatches

    /** A tall rounded panel row: label (+ hint) on the left, anything on the right. */
    static LinearLayout row(Context c, String label, String hint, View right) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(Ui.dp(c, 66));
        row.setPadding(Ui.dp(c, 20), Ui.dp(c, 10), Ui.dp(c, 20), Ui.dp(c, 10));
        row.setBackground(Ui.rounded(c, PANEL, 14, 0, 0));
        row.setClickable(true);
        row.setFocusable(true);
        LinearLayout texts = new LinearLayout(c);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(text(c, label, 19, Color.WHITE));
        if (hint != null) texts.addView(text(c, hint, 13, MUTED));
        row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (right != null) row.addView(right);
        return row;
    }

    /** A round or rounded-square colour swatch with a white ring when chosen. */
    static View swatch(Context c, int color, boolean round, boolean chosen) {
        View v = new View(c);
        int radius = round ? 23 : 11;
        android.graphics.drawable.GradientDrawable d = Ui.rounded(c, color, radius, 3, chosen ? Color.WHITE : 0x1FFFFFFF);
        v.setBackground(d);
        v.setClickable(true);
        v.setFocusable(true);
        return v;
    }

    static TextView text(Context c, String s, int sp, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        return t;
    }

    static LinearLayout.LayoutParams gapAbove(Context c, int dp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, Ui.dp(c, dp), 0, 0);
        return lp;
    }
}
