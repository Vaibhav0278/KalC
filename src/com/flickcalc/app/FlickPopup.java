package com.flickcalc.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/** Full screen, touch transparent layer that draws the flick choices above the finger. */
final class FlickPopup extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF cell = new RectF();
    private final Palette palette;
    private final float density;
    private Key key;
    private View anchor;
    private int direction;

    FlickPopup(Context context, Palette palette) {
        super(context);
        this.palette = palette;
        density = getResources().getDisplayMetrics().density;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    void show(View anchor, Key key, int direction) {
        this.anchor = anchor;
        this.key = key;
        this.direction = direction;
        invalidate();
    }

    void hide(View owner) {
        if (anchor == owner) {
            key = null;
            anchor = null;
            invalidate();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (key == null) return;
        int[] a = new int[2], me = new int[2];
        anchor.getLocationInWindow(a);
        getLocationInWindow(me);

        float size = 54 * density, gap = 3 * density;
        float reach = size * 1.5f + gap;
        float cx = a[0] - me[0] + anchor.getWidth() / 2f;
        float cy = a[1] - me[1] - reach + anchor.getHeight() * 0.2f;
        float edge = reach + 6 * density;
        cx = Math.max(edge, Math.min(getWidth() - edge, cx));
        cy = Math.max(reach, cy);

        // offsets for CENTER, LEFT, UP, RIGHT, DOWN
        int[][] offsets = {{0, 0}, {-1, 0}, {0, -1}, {1, 0}, {0, 1}};
        for (int i = 0; i < 5; i++) {
            if (key.labels[i] == null) continue;
            float x = cx + offsets[i][0] * (size + gap), y = cy + offsets[i][1] * (size + gap);
            cell.set(x - size / 2, y - size / 2, x + size / 2, y + size / 2);
            boolean selected = i == direction;
            paint.setColor(selected ? palette.accent : palette.popup);
            paint.setShadowLayer(6 * density, 0, 2 * density, 0x66000000);
            canvas.drawRoundRect(cell, 12 * density, 12 * density, paint);
            paint.clearShadowLayer();
            paint.setColor(selected ? palette.onAccent : palette.text);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize((key.labels[i].length() > 3 ? 16 : 22) * density);
            canvas.drawText(key.labels[i], x, y - (paint.ascent() + paint.descent()) / 2, paint);
        }
    }
}
