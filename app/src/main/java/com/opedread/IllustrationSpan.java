package com.opedread;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Build;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.style.ReplacementSpan;

/** Layout is determined from the image header, never from a late decode. */
final class IllustrationSpan extends ReplacementSpan {
    final Illustration picture;
    final int imageWidth;
    final int imageHeight;
    private final int advance;
    private final int ascent;
    private final int descent;
    private final int topInset;
    private final RectF bounds = new RectF();
    private Bitmap bitmap;
    private Paint pixels;
    private boolean failed;

    IllustrationSpan(Illustration picture, TextPaint paint, int width, int height,
                     float lineGap, boolean standalone) {
        this(picture, paint, width, height, lineGap, standalone, Integer.MAX_VALUE);
    }

    IllustrationSpan(Illustration picture, TextPaint paint, int width, int height,
                     float lineGap, boolean standalone, int constrainedHeight) {
        this.picture = picture;
        int available = Math.max(1, height - (int) Math.ceil(lineGap) - 2);
        float em = paint.getTextSize();
        if (picture.placement == Illustration.Placement.BLOCK) {
            int padding = Math.min(available / 12, Math.round(em * 0.45f));
            int limit = standalone ? available : Math.round(available * 0.68f);
            int maxHeight = Math.max(1, Math.min(constrainedHeight, limit - 2 * padding));
            float scale = Math.min((float) width / picture.size.width, (float) maxHeight / picture.size.height);
            // Small ornaments should not become full-width banners.
            scale = Math.min(scale, Math.min(1.6f, Math.max(1f, paint.density)));
            imageWidth = Math.max(1, Math.round(picture.size.width * scale));
            imageHeight = Math.max(1, Math.round(picture.size.height * scale));
            advance = width;
            topInset = standalone ? (available - imageHeight) / 2 : padding;
            ascent = topInset + imageHeight;
            descent = standalone ? available - ascent : padding;
        } else {
            boolean initial = picture.placement == Illustration.Placement.INITIAL;
            int limit = Math.max(1, Math.min(width / 3, Math.round(em * (initial ? 2f : 1.6f))));
            float scale = Math.min((float) limit / picture.size.width,
                    Math.min(available, em * (initial ? 1.48f : 1f)) / picture.size.height);
            imageWidth = Math.max(1, Math.round(picture.size.width * scale));
            imageHeight = Math.max(1, Math.round(picture.size.height * scale));
            advance = Math.min(width, imageWidth + Math.round(em * 0.10f));
            ascent = imageHeight;
            descent = 0;
            topInset = 0;
        }
        if (Build.VERSION.SDK_INT >= 30) {
            setContentDescription(label());
        }
    }

    String label() {
        return picture.alt.isEmpty() ? AppLanguage.text("插图") : picture.alt;
    }

    void setBitmap(Bitmap loaded, boolean lineArt, int paper, int ink) {
        bitmap = loaded;
        failed = loaded == null;
        pixels = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        if (lineArt) {
            // Match the paper and ink tones without inverting colour plates.
            int red = Color.red(ink);
            int green = Color.green(ink);
            int blue = Color.blue(ink);
            pixels.setColorFilter(new ColorMatrixColorFilter(new float[]{
                    (Color.red(paper) - red) / 255f, 0, 0, 0, red,
                    0, (Color.green(paper) - green) / 255f, 0, 0, green,
                    0, 0, (Color.blue(paper) - blue) / 255f, 0, blue,
                    0, 0, 0, 1, 0
            }));
        }
    }

    Bitmap bitmap() {
        return bitmap;
    }

    boolean contains(float x, float y) {
        return !failed && bounds.contains(x, y);
    }

    @Override
    public int getSize(Paint paint, CharSequence text, int start, int end, Paint.FontMetricsInt metrics) {
        if (metrics != null) {
            if (picture.placement == Illustration.Placement.BLOCK) {
                metrics.ascent = metrics.top = -ascent;
                metrics.descent = metrics.bottom = descent;
            } else {
                paint.getFontMetricsInt(metrics);
                metrics.ascent = Math.min(metrics.ascent, -ascent);
                metrics.top = Math.min(metrics.top, -ascent);
            }
        }
        return advance;
    }

    @Override
    public void draw(Canvas canvas, CharSequence text, int start, int end, float x,
                     int top, int baseline, int bottom, Paint paint) {
        float left = x + (advance - imageWidth) * 0.5f;
        float y = baseline - ascent + topInset;
        bounds.set(left, y, left + imageWidth, y + imageHeight);
        if (bitmap != null) {
            canvas.drawBitmap(bitmap, null, bounds, pixels);
        } else if (failed && picture.placement == Illustration.Placement.BLOCK) {
            TextPaint fallback = new TextPaint(paint);
            fallback.setTextSize(Math.min(imageHeight * .7f, paint.getTextSize() * .85f));
            fallback.setTextAlign(Paint.Align.CENTER);
            String words = TextUtils.ellipsize(label(), fallback, advance, TextUtils.TruncateAt.END).toString();
            canvas.drawText(words, bounds.centerX(), bounds.centerY() - (fallback.ascent()
                    + fallback.descent()) / 2, fallback);
        } else if (picture.placement == Illustration.Placement.INITIAL) {
            canvas.drawText(picture.alt, x, baseline, paint);
        }
    }
}
