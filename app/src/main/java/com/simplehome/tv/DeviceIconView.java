package com.simplehome.tv;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/**
 * The pictures on setup's "What kind of device is this?" cards (design C, "Scene"):
 * a tablet and a phone showing home screens, or a car head unit mounted in a dashboard with the
 * steering wheel in front. Drawn to fit the card, bottom-aligned.
 */
final class DeviceIconView extends View {

    static final int PHONE = 0, CAR = 1;

    private static final int LINE = 0xFFE6E9EF;
    private static final int BODY = 0xFF1E2430;
    private static final int SCREEN = 0xFF0B1426;
    private static final int TILE = 0xFF2A3040;
    private static final int DASH = 0xFF151A24;

    private final int kind;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final Path path = new Path();

    DeviceIconView(Context c, int kind) {
        super(c);
        this.kind = kind;
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);
        stroke.setColor(LINE);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (kind == CAR) drawCar(canvas); else drawPhone(canvas);
    }

    /** Design space 170 x 130, scaled to the view's height, left-aligned. */
    private void drawPhone(Canvas c) {
        float s = getHeight() / 130f;
        int accent = Ui.accent(getContext());
        stroke.setStrokeWidth(3 * s);
        // Tablet
        box(c, s, 6, 10, 112, 84, 10, BODY, true);
        box(c, s, 16, 20, 92, 64, 4, SCREEN, false);
        box(c, s, 24, 30, 22, 13, 2, accent, false);
        box(c, s, 50, 30, 22, 13, 2, TILE, false);
        box(c, s, 76, 30, 22, 13, 2, TILE, false);
        // Phone in front
        box(c, s, 104, 40, 54, 86, 10, BODY, true);
        box(c, s, 111, 50, 40, 64, 3, SCREEN, false);
        box(c, s, 116, 58, 13, 9, 2, accent, false);
        box(c, s, 133, 58, 13, 9, 2, TILE, false);
    }

    /** Design space 400 x 150, stretched across the card's width (keeping its shape), bottom-aligned. */
    private void drawCar(Canvas c) {
        float s = Math.min(getWidth() / 400f, getHeight() / 150f);
        float ox = (getWidth() - 400 * s) / 2f, oy = getHeight() - 150 * s;
        c.save();
        c.translate(ox, oy);
        int accent = Ui.accent(getContext());
        stroke.setStrokeWidth(3 * s);
        // The head unit, half of it sunk into the dash
        box(c, s, 128, 34, 170, 104, 10, BODY, true);
        box(c, s, 138, 44, 150, 80, 4, SCREEN, false);
        box(c, s, 148, 54, 36, 20, 3, accent, false);
        box(c, s, 190, 54, 36, 20, 3, TILE, false);
        box(c, s, 232, 54, 36, 20, 3, TILE, false);
        // The dashboard in front of it
        path.reset();
        path.moveTo(0, 150 * s);
        path.lineTo(0, 100 * s);
        cubic(0, 100, 100, 76, 300, 76, 400, 100, s);
        path.lineTo(400 * s, 150 * s);
        fill.setColor(DASH);
        c.drawPath(path, fill);
        path.reset();
        path.moveTo(0, 100 * s);
        cubic(0, 100, 100, 76, 300, 76, 400, 100, s);
        c.drawPath(path, stroke);
        // The slot it rises from, and the vents
        Paint slot = new Paint(stroke);
        slot.setColor(0xFF5A6275);
        path.reset();
        path.moveTo(122 * s, 94 * s);
        cubic(122, 94, 152, 89, 274, 89, 304, 94, s);
        c.drawPath(path, slot);
        box(c, s, 318, 104, 44, 10, 5, TILE, false);
        box(c, s, 318, 122, 44, 10, 5, TILE, false);
        // Steering wheel
        stroke.setStrokeWidth(7 * s);
        c.drawCircle(62 * s, 128 * s, 34 * s, stroke);
        fill.setColor(LINE);
        c.drawCircle(62 * s, 128 * s, 8 * s, fill);
        stroke.setStrokeWidth(6 * s);
        path.reset();
        path.moveTo(62 * s, 120 * s);
        path.lineTo(62 * s, 96 * s);
        path.moveTo(54 * s, 132 * s);
        path.lineTo(30 * s, 142 * s);
        path.moveTo(70 * s, 132 * s);
        path.lineTo(94 * s, 142 * s);
        c.drawPath(path, stroke);
        c.restore();
    }

    private void cubic(float x0, float y0, float x1, float y1, float x2, float y2, float x3, float y3, float s) {
        path.cubicTo(x1 * s, y1 * s, x2 * s, y2 * s, x3 * s, y3 * s);
    }

    private void box(Canvas c, float s, float x, float y, float w, float h, float rad, int colour, boolean outline) {
        r.set(x * s, y * s, (x + w) * s, (y + h) * s);
        fill.setColor(colour);
        c.drawRoundRect(r, rad * s, rad * s, fill);
        if (outline) c.drawRoundRect(r, rad * s, rad * s, stroke);
    }
}
