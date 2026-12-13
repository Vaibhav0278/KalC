package com.flickcalc.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

/** A key that types its centre label on tap and another one when flicked. */
final class FlickKey extends View {

    interface Listener {
        void onKey(String token);
    }

    private static final long PREVIEW_DELAY = 220, REPEAT_DELAY = 400, REPEAT_EVERY = 70;

    private final Key key;
    private final Palette palette;
    private final Haptics haptics;
    private final FlickPopup popup;
    private final Listener listener;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private final float density, threshold;

    private float downX, downY;
    private int pointer = -1, direction;
    private boolean popupVisible, repeated;

    private final Runnable preview = new Runnable() {
        @Override public void run() {
            popupVisible = true;
            popup.show(FlickKey.this, key, direction);
        }
    };

    private final Runnable repeat = new Runnable() {
        @Override public void run() {
            repeated = true;
            haptics.tick();
            listener.onKey(key.tokens[Flick.CENTER]);
            postDelayed(this, REPEAT_EVERY);
        }
    };

    FlickKey(Context context, Key key, Palette palette, Haptics haptics, FlickPopup popup,
             float thresholdDp, Listener listener) {
        super(context);
        this.key = key;
        this.palette = palette;
        this.haptics = haptics;
        this.popup = popup;
        this.listener = listener;
        density = getResources().getDisplayMetrics().density;
        threshold = thresholdDp * density;
        setClickable(true);
        setFocusable(true);
        setContentDescription(describe(key.labels[Flick.CENTER]));
    }

    private static String describe(String label) {
        switch (label) {
            case "⌫": return "Delete";
            case "AC": return "Clear";
            case "( )": return "Brackets";
            case "÷": return "Divide";
            case "×": return "Multiply";
            case "−": return "Minus";
            default: return label;
        }
    }

    /** Used by screen readers; touch input is handled in onTouchEvent. */
    @Override
    public boolean performClick() {
        super.performClick();
        haptics.tap();
        listener.onKey(key.tokens[Flick.CENTER]);
        return true;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                pointer = event.getPointerId(0);
                downX = event.getX();
                downY = event.getY();
                direction = Flick.CENTER;
                repeated = false;
                popupVisible = false;
                getParent().requestDisallowInterceptTouchEvent(true);
                setPressed(true);
                haptics.tap();
                if (Keypads.DELETE.equals(key.tokens[Flick.CENTER])) {
                    postDelayed(repeat, REPEAT_DELAY);
                } else if (key.hasFlicks()) {
                    postDelayed(preview, PREVIEW_DELAY);
                }
                invalidate();
                return true;

            case MotionEvent.ACTION_MOVE:
                track(event);
                return true;

            case MotionEvent.ACTION_UP:
                track(event);
                int chosen = direction;
                boolean alreadyRepeated = repeated;
                release();
                if (chosen != Flick.CENTER || !alreadyRepeated) listener.onKey(key.tokens[chosen]);
                return true;

            case MotionEvent.ACTION_CANCEL:
                release();
                return true;

            default:
                return true;
        }
    }

    private void track(MotionEvent event) {
        int i = event.findPointerIndex(pointer);
        if (i < 0) return;
        int next = Flick.direction(event.getX(i) - downX, event.getY(i) - downY, threshold);
        // A sloppy tap that drifts toward an empty direction still types the key.
        if (key.tokens[next] == null) next = Flick.CENTER;
        if (next == direction) return;
        direction = next;
        removeCallbacks(repeat);
        if (next != Flick.CENTER) {
            haptics.tick();
            removeCallbacks(preview);
            popupVisible = true;
        }
        if (popupVisible) popup.show(this, key, direction);
        invalidate();
    }

    private void release() {
        removeCallbacks(preview);
        removeCallbacks(repeat);
        popup.hide(this);
        popupVisible = false;
        direction = Flick.CENTER;
        setPressed(false);
        invalidate();
    }

    @Override
    protected void onDetachedFromWindow() {
        release();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth(), h = getHeight(), inset = 3 * density;
        box.set(inset, inset, w - inset, h - inset);
        int fill = key.style == Key.ACCENT ? palette.accent
                : key.style == Key.FUNCTION ? palette.function : palette.number;
        paint.setColor(fill);
        canvas.drawRoundRect(box, 14 * density, 14 * density, paint);
        if (isPressed() || isFocused()) {
            paint.setColor(palette.light ? 0x22000000 : 0x33FFFFFF);
            canvas.drawRoundRect(box, 14 * density, 14 * density, paint);
        }

        int ink = key.style == Key.ACCENT ? palette.onAccent : palette.text;
        String main = key.labels[direction];
        float mainSize = Math.min(Math.min(h * 0.34f, w * 0.32f), 30 * density);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setColor(ink);
        paint.setTextSize(mainSize);
        float mainWidth = paint.measureText(main);
        float middle = h / 2 - (paint.ascent() + paint.descent()) / 2;
        canvas.drawText(main, w / 2, middle, paint);

        if (direction != Flick.CENTER) return;
        paint.setColor(key.style == Key.ACCENT ? palette.onAccent : palette.accentText);
        float hint = Math.min(h * 0.17f, 13 * density);
        float side = (w - mainWidth) / 2 - inset - 3 * density;
        drawHint(canvas, key.labels[Flick.UP], w / 2, inset + hint * 1.15f, hint, w - 4 * inset);
        drawHint(canvas, key.labels[Flick.DOWN], w / 2, h - inset - hint * 0.45f, hint, w - 4 * inset);
        String left = key.labels[Flick.LEFT], right = key.labels[Flick.RIGHT];
        paint.setTextSize(hint);
        boolean fitsBeside = (left == null || paint.measureText(left) <= side)
                && (right == null || paint.measureText(right) <= side);
        if (fitsBeside) {
            float y = h / 2 + hint * 0.35f;
            drawHint(canvas, left, inset + 2 * density + side / 2, y, hint, side);
            drawHint(canvas, right, w - inset - 2 * density - side / 2, y, hint, side);
        } else {
            // Narrow keys: the side choices move to the bottom corners, where they stay legible.
            float y = h - inset - hint * 0.55f, room = w / 2 - inset - 3 * density;
            drawHint(canvas, left, inset + 1 * density + room / 2, y, hint, room);
            drawHint(canvas, right, w - inset - 1 * density - room / 2, y, hint, room);
        }
    }

    private void drawHint(Canvas canvas, String label, float x, float y, float size, float room) {
        if (label == null) return;
        paint.setTextSize(size);
        float width = paint.measureText(label);
        if (width > room && room > 0) paint.setTextSize(size * room / width);
        canvas.drawText(label, x, y, paint);
    }
}
