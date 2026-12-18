package com.opedread;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Build;
import android.view.GestureDetector;
import android.view.WindowInsetsController;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.widget.FrameLayout;

/** A temporary view of the original art; the page and its bookmark stay in place. */
final class IllustrationPreview extends View {
    private final RectF destination = new RectF();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final ScaleGestureDetector pinch;
    private final GestureDetector gestures;
    private Bitmap bitmap;
    private float zoom = 1;
    private float shiftX;
    private float shiftY;

    static Dialog show(MainActivity activity, IllustrationSpan span, IllustrationLoader loader) {
        Ui ui = activity.ui;
        Dialog dialog = new Dialog(activity, android.R.style.Theme_Material_NoActionBar);
        FrameLayout frame = new FrameLayout(activity);
        frame.setBackgroundColor(0xff101513);
        frame.setFitsSystemWindows(true);
        IllustrationPreview preview = new IllustrationPreview(activity);
        preview.bitmap = span.bitmap();
        preview.setContentDescription(span.label());
        preview.setOnClickListener(view -> dialog.dismiss());
        frame.addView(preview, new FrameLayout.LayoutParams(-1, -1));
        Ui.Icon close = ui.button("close", AppLanguage.text("关闭插图"), 0xfff1f7f4,
                0xc52c3832, dialog::dismiss);
        FrameLayout.LayoutParams placement = new FrameLayout.LayoutParams(
                ui.d(48), ui.d(48), Gravity.TOP | Gravity.END);
        placement.topMargin = ui.d(12);
        placement.setMarginEnd(ui.d(14));
        frame.addView(close, placement);
        dialog.setContentView(frame);
        dialog.setTitle(AppLanguage.text("查看插图"));
        dialog.show();
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController bars = dialog.getWindow().getInsetsController();
            if (bars != null) {
                bars.setSystemBarsAppearance(0, WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
            }
        }
        loader.preview(span.picture, full -> {
            if (dialog.isShowing()) {
                if (full != null) {
                    preview.bitmap = full;
                    preview.invalidate();
                } else if (preview.bitmap == null) {
                    dialog.dismiss();
                    activity.toast(AppLanguage.text("无法显示插图"));
                }
            }
        });
        return dialog;
    }

    private IllustrationPreview(Context context) {
        super(context);
        paint.setColor(0xfff4f2ec);
        pinch = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(ScaleGestureDetector detector) {
                scale(zoom * detector.getScaleFactor(), detector.getFocusX(), detector.getFocusY());
                return true;
            }
        });
        pinch.setQuickScaleEnabled(false);
        gestures = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(MotionEvent event) {
                return true;
            }

            @Override
            public boolean onDoubleTap(MotionEvent event) {
                scale(zoom > 1.05f ? 1 : 2.5f, event.getX(), event.getY());
                return true;
            }

            @Override
            public boolean onSingleTapConfirmed(MotionEvent event) {
                return performClick();
            }

            @Override
            public boolean onScroll(MotionEvent first, MotionEvent last, float dx, float dy) {
                if (zoom > 1 && last.getPointerCount() == 1 && !pinch.isInProgress()) {
                    shiftX -= dx;
                    shiftY -= dy;
                    invalidate();
                }
                return true;
            }
        });
    }

    private void scale(float desired, float x, float y) {
        float next = Math.max(1, Math.min(desired, 5));
        float ratio = next / zoom;
        shiftX = shiftX * ratio + (x - getWidth() / 2f) * (1 - ratio);
        shiftY = shiftY * ratio + (y - getHeight() / 2f) * (1 - ratio);
        zoom = next;
        invalidate();
    }

    // onSingleTapConfirmed calls performClick after ruling out a double-tap.
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        pinch.onTouchEvent(event);
        gestures.onTouchEvent(event);
        return true;
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (bitmap == null) {
            return;
        }
        // Leave the close control outside the artwork at its resting size.
        float margin = Math.min(64 * getResources().getDisplayMetrics().density,
                Math.min(getWidth(), getHeight()) * 0.18f);
        float wFit = getWidth() > getHeight() ? getWidth() - 2 * margin : getWidth();
        float hFit = getWidth() > getHeight() ? getHeight() : getHeight() - 2 * margin;
        float scale = zoom * Math.min(wFit / bitmap.getWidth(), hFit / bitmap.getHeight());
        float w = bitmap.getWidth() * scale;
        float h = bitmap.getHeight() * scale;
        float dx = Math.max(0, (w - getWidth()) / 2);
        float dy = Math.max(0, (h - getHeight()) / 2);
        shiftX = Math.max(-dx, Math.min(dx, shiftX));
        shiftY = Math.max(-dy, Math.min(dy, shiftY));
        float left = (getWidth() - w) / 2 + shiftX;
        float top = (getHeight() - h) / 2 + shiftY;
        destination.set(left, top, left + w, top + h);
        if (bitmap.hasAlpha()) {
            canvas.drawRect(destination, paint);
        }
        canvas.drawBitmap(bitmap, null, destination, paint);
    }
}
