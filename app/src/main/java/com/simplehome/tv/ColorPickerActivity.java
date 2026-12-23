package com.simplehome.tv;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Locale;

/**
 * "Your own colour" for the accent: a colour square (how strong and how bright) above a rainbow
 * strip (which colour). Touch: tap or drag. Remote: up/down picks the square or the strip,
 * left/right/up/down move within it.
 */
public class ColorPickerActivity extends Screen {

    /** Extra: pick the background colour instead of the accent. */
    static final String EXTRA_BACKGROUND = "background";

    private boolean background;
    private View previewHome;
    private TextView readable;

    private final float[] hsv = new float[3];
    private SquareView square;
    private HueView hue;
    private View swatch;
    private TextView hex;
    private View previewTrack, previewBar, previewBadge;
    private View useButton;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        boolean car = Mode.car(this);
        background = getIntent().getBooleanExtra(EXTRA_BACKGROUND, false);
        int start = background
                ? (Prefs.customBackground(this) != 0 ? Prefs.customBackground(this) : 0xFF2A1420)
                : (Prefs.customAccent(this) != 0 ? Prefs.customAccent(this) : Prefs.accent(this));
        Color.colorToHSV(start, hsv);
        if (hsv[1] < 0.15f) hsv[1] = 0.8f;   // starting from white or grey: give the square somewhere to be

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(car ? 30 : 42), dp(car ? 22 : 30), dp(car ? 30 : 42), dp(car ? 18 : 24));
        Ui.applyBackground(this, root);

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.logo);
        logo.setAdjustViewBounds(true);
        header.addView(logo, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(car ? 40 : 30)));
        TextView title = text(background ? "Your own background colour" : "Your own accent colour", car ? 26 : 22, Color.WHITE);
        title.setPadding(dp(12), 0, 0, 0);
        header.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        hex = text("", car ? 18 : 15, Color.WHITE);
        hex.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        swatch = new View(this);
        header.addView(swatch, new LinearLayout.LayoutParams(dp(30), dp(30)));
        hex.setPadding(dp(10), 0, 0, 0);
        header.addView(hex);
        root.addView(header);

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        blp.setMargins(0, dp(car ? 14 : 20), 0, 0);
        root.addView(body, blp);

        // Left: first the rainbow (which colour), then the square (its shade): pick a colour, then the variant of it.
        LinearLayout pick = new LinearLayout(this);
        pick.setOrientation(LinearLayout.VERTICAL);
        square = new SquareView(this);
        hue = new HueView(this);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(car ? 56 : 44));
        hlp.setMargins(0, 0, 0, dp(14));
        pick.addView(hue, hlp);
        pick.addView(square, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        body.addView(pick, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));

        // Right: how it looks, and the buttons
        LinearLayout side = new LinearLayout(this);
        side.setOrientation(LinearLayout.VERTICAL);
        side.addView(label("HOW IT LOOKS"));
        if (background) {
            previewHome = BackgroundPickerActivity.homePreview(this, Prefs.accent(this));
            previewHome.setPadding(dp(12), dp(10), dp(12), dp(10));
            side.addView(previewHome, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(car ? 120 : 140)));
            readable = text("", 13, Ui.TEXT_DIM);
            readable.setPadding(0, dp(10), 0, 0);
            readable.setLineSpacing(0, 1.25f);
            side.addView(readable);
        }
        LinearLayout preview = new LinearLayout(this);
        preview.setOrientation(LinearLayout.VERTICAL);
        preview.setBackground(Ui.rounded(this, 0xFF151922, 12, 0, 0));
        preview.setPadding(dp(16), dp(16), dp(16), dp(16));
        LinearLayout sw = new LinearLayout(this);
        sw.setGravity(Gravity.CENTER_VERTICAL);
        sw.addView(text("A switch", 15, Ui.TEXT), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        previewTrack = new View(this);
        sw.addView(previewTrack, new LinearLayout.LayoutParams(dp(40), dp(24)));
        preview.addView(sw);
        LinearLayout barTrack = new LinearLayout(this);
        barTrack.setBackground(Ui.rounded(this, 0x29FFFFFF, 3, 0, 0));
        previewBar = new View(this);
        barTrack.addView(previewBar, new LinearLayout.LayoutParams(0, dp(6), 0.62f));
        barTrack.addView(new View(this), new LinearLayout.LayoutParams(0, dp(6), 0.38f));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(6));
        tlp.setMargins(0, dp(16), 0, dp(16));
        preview.addView(barTrack, tlp);
        LinearLayout badgeRow = new LinearLayout(this);
        badgeRow.setGravity(Gravity.CENTER_VERTICAL);
        previewBadge = new View(this);
        badgeRow.addView(previewBadge, new LinearLayout.LayoutParams(dp(26), dp(26)));
        TextView bl = text("App order numbers", 14, Ui.TEXT_DIM);
        bl.setPadding(dp(10), 0, 0, 0);
        badgeRow.addView(bl);
        preview.addView(badgeRow);
        if (!background) side.addView(preview);
        side.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1f));
        TextView hint = text(car ? "Tap or drag on the square and the rainbow."
                        : "Press OK on the rainbow or the square to change it, then the arrows. OK again when done.",
                13, 0xFF8A93A6);
        hint.setPadding(0, 0, 0, dp(12));
        side.addView(hint);
        useButton = button(background ? "Use as background" : "Use this colour", true, car, this::save);
        side.addView(useButton);
        side.addView(button("Cancel", false, car, this::finish));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(dp(car ? 270 : 290), ViewGroup.LayoutParams.MATCH_PARENT);
        slp.setMargins(dp(car ? 20 : 28), 0, 0, 0);
        body.addView(side, slp);

        setContentView(root);
        update();
        if (!car) hue.requestFocus();
    }

    private void update() {
        int c = Color.HSVToColor(hsv);
        swatch.setBackground(Ui.rounded(this, c, 8, 1, 0x33FFFFFF));
        hex.setText(String.format(Locale.ROOT, "#%06X", c & 0xFFFFFF));
        previewTrack.setBackground(Ui.rounded(this, c, 12, 0, 0));
        previewBar.setBackground(Ui.rounded(this, c, 3, 0, 0));
        android.graphics.drawable.GradientDrawable dot = new android.graphics.drawable.GradientDrawable();
        dot.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        dot.setColor(c);
        previewBadge.setBackground(dot);
        square.invalidate();
        hue.invalidate();
        if (background) {
            previewHome.setBackground(Ui.rounded(this, c, 10, 1, 0x1FFFFFFF));
            boolean bright = hsv[2] > 0.5f && luminance(c) > 0.18f;
            readable.setText(bright
                    ? "Quite bright: white text may be hard to read. Darker shades work best."
                    : "Easy to read: white text stands out well on this.");
            readable.setTextColor(bright ? 0xFFE5A00D : 0xFF86EFAC);
        }
    }

    private static float luminance(int c) {
        return (0.2126f * Color.red(c) + 0.7152f * Color.green(c) + 0.0722f * Color.blue(c)) / 255f;
    }

    private void save() {
        int c = Color.HSVToColor(hsv);
        if (background) {
            Prefs.setBackground(this, c);   // also stops using a picture
            Prefs.setInt(this, Prefs.CUSTOM_BG, c);
        } else {
            Prefs.setAccent(this, c);
            Prefs.setInt(this, Prefs.CUSTOM_ACCENT, c);
        }
        finish();
    }

    // ------------------------------------------------------------------ the two pickers

    /** Saturation left to right, brightness top to bottom, for the current hue. */
    private final class SquareView extends View implements Nav.Wants {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        /** Selected (OK): all four arrows change the shade. */
        @Override
        public boolean wantsKey(int keyCode) {
            return Nav.isEngaged(this);
        }
        private final RectF rect = new RectF();

        SquareView(Context c) {
            super(c);
            setFocusable(true);
            setClickable(true);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float r = dp(12);
            rect.set(0, 0, getWidth(), getHeight());
            int pure = Color.HSVToColor(new float[]{hsv[0], 1f, 1f});
            paint.setShader(new LinearGradient(0, 0, getWidth(), 0, Color.WHITE, pure, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(rect, r, r, paint);
            paint.setShader(new LinearGradient(0, 0, 0, getHeight(), 0x00000000, 0xFF000000, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(rect, r, r, paint);
            paint.setShader(null);
            float x = hsv[1] * getWidth(), y = (1f - hsv[2]) * getHeight();
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(3));
            paint.setColor(Color.WHITE);
            canvas.drawCircle(x, y, dp(isFocused() ? 15 : 12), paint);
            paint.setColor(0x66000000);
            paint.setStrokeWidth(dp(1));
            canvas.drawCircle(x, y, dp(isFocused() ? 17 : 14), paint);
            paint.setStyle(Paint.Style.FILL);
            if (isFocused()) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(dp(3));
                paint.setColor(Color.WHITE);
                rect.inset(dp(1.5f), dp(1.5f));
                canvas.drawRoundRect(rect, r, r, paint);
                paint.setStyle(Paint.Style.FILL);
            }
        }

        @Override
        protected void onFocusChanged(boolean gainFocus, int direction, android.graphics.Rect previous) {
            super.onFocusChanged(gainFocus, direction, previous);
            if (!gainFocus) Nav.setEngaged(this, false);
            invalidate();
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(e.getAction() != MotionEvent.ACTION_UP);
            hsv[1] = clamp(e.getX() / Math.max(1, getWidth()));
            hsv[2] = 1f - clamp(e.getY() / Math.max(1, getHeight()));
            update();
            return true;
        }

        @Override
        public boolean onKeyDown(int keyCode, KeyEvent event) {
            float step = 0.05f;
            if (isOk(keyCode)) {
                // OK starts and stops changing the shade.
                Nav.toggleEngaged(this);
                invalidate();
                return true;
            }
            if (!Nav.isEngaged(this)) return super.onKeyDown(keyCode, event);
            // Changing it: the arrows change the shade and stop at the edges.
            if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT) hsv[1] = clamp(hsv[1] - step);
            else if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) hsv[1] = clamp(hsv[1] + step);
            else if (keyCode == KeyEvent.KEYCODE_DPAD_UP) hsv[2] = clamp(hsv[2] + step);
            else if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN) hsv[2] = clamp(hsv[2] - step);
            else return super.onKeyDown(keyCode, event);
            update();
            return true;
        }
    }

    /** The rainbow: which colour. */
    private final class HueView extends View implements Nav.Wants {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        /** Selected (OK): left and right change the colour; up and down still move on. */
        @Override
        public boolean wantsKey(int keyCode) {
            return Nav.isEngaged(this) && (keyCode == KeyEvent.KEYCODE_DPAD_LEFT || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT);
        }
        private final RectF rect = new RectF();

        HueView(Context c) {
            super(c);
            setFocusable(true);
            setClickable(true);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float h = getHeight(), r = h / 2f;
            rect.set(0, 0, getWidth(), h);
            int[] colours = new int[7];
            for (int i = 0; i < 7; i++) colours[i] = Color.HSVToColor(new float[]{i * 60f % 360f, 1f, 1f});
            paint.setShader(new LinearGradient(r, 0, getWidth() - r, 0, colours, null, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(rect, r, r, paint);
            paint.setShader(null);
            float x = r + (getWidth() - 2 * r) * hsv[0] / 360f;
            paint.setColor(Color.HSVToColor(new float[]{hsv[0], 1f, 1f}));
            canvas.drawCircle(x, r, r - dp(5), paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(isFocused() ? 4 : 3));
            paint.setColor(Color.WHITE);
            canvas.drawCircle(x, r, r - dp(5), paint);
            paint.setStyle(Paint.Style.FILL);
        }

        @Override
        protected void onFocusChanged(boolean gainFocus, int direction, android.graphics.Rect previous) {
            super.onFocusChanged(gainFocus, direction, previous);
            if (!gainFocus) Nav.setEngaged(this, false);
            invalidate();
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(e.getAction() != MotionEvent.ACTION_UP);
            float r = getHeight() / 2f;
            hsv[0] = 359.9f * clamp((e.getX() - r) / Math.max(1, getWidth() - 2 * r));
            update();
            return true;
        }

        @Override
        public boolean onKeyDown(int keyCode, KeyEvent event) {
            if (isOk(keyCode)) {
                // OK starts and stops changing the colour.
                Nav.toggleEngaged(this);
                invalidate();
                return true;
            }
            if (!Nav.isEngaged(this)) return super.onKeyDown(keyCode, event);
            if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT) hsv[0] = (hsv[0] + 354f) % 360f;
            else if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) hsv[0] = (hsv[0] + 6f) % 360f;
            else return super.onKeyDown(keyCode, event);
            update();
            return true;
        }
    }

    // ------------------------------------------------------------------ bits

    private static boolean isOk(int keyCode) {
        return keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER
                || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER || keyCode == KeyEvent.KEYCODE_BUTTON_A;
    }

    private static float clamp(float v) {
        return Math.max(0f, Math.min(1f, v));
    }

    private TextView label(String s) {
        TextView t = text(s, 12, 0xFF8A93A6);
        t.setLetterSpacing(0.15f);
        t.setPadding(0, 0, 0, dp(8));
        return t;
    }

    private View button(String label, boolean primary, boolean car, Runnable onClick) {
        TextView b = text(label, car ? 17 : 15, 0);
        b.setGravity(Gravity.CENTER);
        b.setBackgroundResource(R.drawable.pill_bg);
        b.setTextColor(getResources().getColorStateList(R.color.pill_text, getTheme()));
        if (primary) b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        b.setFocusable(true);
        b.setClickable(true);
        b.setOnClickListener(v -> onClick.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(car ? 58 : 46));
        lp.setMargins(0, dp(8), 0, 0);
        b.setLayoutParams(lp);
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
