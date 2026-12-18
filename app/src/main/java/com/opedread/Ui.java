package com.opedread;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.LinearLayout;
import android.widget.TextView;

final class Ui {
    static final int MATCH = -1;
    static final int WRAP = -2;
    final Context context;
    final float density;
    final Palette paint;

    static int alpha(int color, int alpha) {
        return (color & 16777215) | (alpha << 24);
    }

    static final class Palette {
        final int accent;
        final int canvas;
        final boolean dark;
        final int hero;
        final int heroInk;
        final int heroLine;
        final int heroMuted;
        final int ink;
        final int muted;
        final int paper;
        final int primaryInk;
        final int separator;
        final int surface;
        final int tint;
        final int warning;
        final int warningInk;

        Palette(boolean dark) {
            this.dark = dark;
            this.canvas = Ui.c(dark ? "#141B18" : "#F1F5F1");
            this.surface = Ui.c(dark ? "#202A25" : "#FFFFFF");
            this.paper = Ui.c(dark ? "#181F1B" : "#F9FAF4");
            this.ink = Ui.c(dark ? "#EEF5EF" : "#1C2B25");
            this.muted = Ui.c(dark ? "#B1C4B9" : "#52665C");
            this.separator = Ui.c(dark ? "#384A41" : "#DCE6DF");
            this.accent = Ui.c(dark ? "#A7DFCC" : "#175A4C");
            this.tint = Ui.c(dark ? "#2B483D" : "#E1EEE6");
            this.primaryInk = Ui.c(dark ? "#112C24" : "#FFFFFF");
            this.hero = Ui.c(dark ? "#223D35" : "#1E453A");
            this.heroInk = Ui.c("#F3FAF6");
            this.heroMuted = Ui.c("#C0D9CE");
            this.heroLine = Ui.c("#517467");
            this.warning = Ui.c(dark ? "#453D2D" : "#F4ECD6");
            this.warningInk = Ui.c(dark ? "#FFE7B3" : "#593D17");
        }
    }

    Ui(Context context) {
        this.context = context;
        this.density = context.getResources().getDisplayMetrics().density;
        this.paint = new Palette((context.getResources().getConfiguration().uiMode & 48) == 32);
    }

    int d(float f) {
        return Math.round(f * this.density);
    }

    static int c(String hexColor) {
        return Color.parseColor(hexColor);
    }

    TextView text(CharSequence charSequence, float f, int i, boolean z) {
        Typeface typefaceCreate;
        TextView textView = new TextView(this.context);
        textView.setText(charSequence);
        textView.setTextColor(i);
        textView.setTextSize(2, f);
        textView.setIncludeFontPadding(false);
        if (z) {
            typefaceCreate = Typeface.create("sans-serif-medium", Typeface.NORMAL);
        } else {
            typefaceCreate = Typeface.create("sans-serif", Typeface.NORMAL);
        }
        textView.setTypeface(typefaceCreate);
        return textView;
    }

    void heading(TextView textView) {
        if (Build.VERSION.SDK_INT >= 28) {
            textView.setAccessibilityHeading(true);
        }
    }

    void single(TextView textView) {
        textView.setMaxLines(1);
        textView.setEllipsize(TextUtils.TruncateAt.END);
    }

    void padding(View view, float left, float top, float right, float bottom) {
        view.setPadding(d(left), d(top), d(right), d(bottom));
    }

    LinearLayout column() {
        LinearLayout linearLayout = new LinearLayout(this.context);
        linearLayout.setOrientation(LinearLayout.VERTICAL);
        return linearLayout;
    }

    LinearLayout row() {
        LinearLayout linearLayout = new LinearLayout(this.context);
        linearLayout.setGravity(16);
        linearLayout.setOrientation(LinearLayout.HORIZONTAL);
        return linearLayout;
    }

    LinearLayout.LayoutParams line(int i) {
        return new LinearLayout.LayoutParams(-1, i);
    }

    View space(float f) {
        View view = new View(this.context);
        view.setLayoutParams(new LinearLayout.LayoutParams(d(f), d(f)));
        view.setImportantForAccessibility(2);
        return view;
    }

    GradientDrawable round(int i, float f) {
        GradientDrawable gradientDrawable = new GradientDrawable();
        gradientDrawable.setCornerRadius(d(f));
        gradientDrawable.setColor(i);
        return gradientDrawable;
    }

    GradientDrawable outlined(int i, float f, int strokeColor) {
        GradientDrawable gradientDrawableRound = round(i, f);
        gradientDrawableRound.setStroke(Math.max(1, d(0.7f)), strokeColor);
        return gradientDrawableRound;
    }

    void interactive(View view, int i, float f, Runnable runnable) {
        view.setBackground(new RippleDrawable(ColorStateList.valueOf(alpha(this.paint.ink, 29)), round(i, f), round(-1, f)));
        view.setOnClickListener(pressed -> runnable.run());
        view.setFocusable(true);
    }

    class HiddenFeedbackAccessibilityDelegate extends View.AccessibilityDelegate {
        HiddenFeedbackAccessibilityDelegate() {
        }

        @Override
        public void onInitializeAccessibilityNodeInfo(View view, AccessibilityNodeInfo accessibilityNodeInfo) {
            super.onInitializeAccessibilityNodeInfo(view, accessibilityNodeInfo);
            accessibilityNodeInfo.setClassName("android.widget.Button");
        }
    }

    void a11yButton(View view, String description) {
        view.setContentDescription(description);
        view.setAccessibilityDelegate(new HiddenFeedbackAccessibilityDelegate());
    }

    Icon button(String iconName, String description, int iconColor, int backgroundColor, Runnable runnable) {
        Icon icon = icon(iconName, iconColor, 22.0f);
        interactive(icon, backgroundColor, 50.0f, runnable);
        a11yButton(icon, description);
        icon.setLayoutParams(new LinearLayout.LayoutParams(d(48.0f), d(48.0f)));
        return icon;
    }

    TextView pill(String label, boolean z, Runnable runnable) {
        Palette palette = this.paint;
        TextView textViewText = text(label, 15.0f, z ? palette.primaryInk : palette.accent, true);
        textViewText.setGravity(17);
        textViewText.setMinHeight(d(48.0f));
        padding(textViewText, 16.0f, 10.0f, 16.0f, 10.0f);
        interactive(textViewText, z ? this.paint.accent : this.paint.tint, 18.0f, runnable);
        a11yButton(textViewText, label);
        return textViewText;
    }

    Icon icon(String iconName, int i, float f) {
        return new Icon(this.context, iconName, i, d(f));
    }

    View rule() {
        View view = new View(this.context);
        view.setMinimumHeight(Math.max(1, d(0.7f)));
        view.setBackgroundColor(this.paint.separator);
        view.setImportantForAccessibility(2);
        return view;
    }

    static boolean motion() {
        return ValueAnimator.areAnimatorsEnabled();
    }

    static final class Icon extends View {
        private int color;
        private String kind;
        private final Paint pen;
        private final int size;

        Icon(Context context, String kind, int color, int size) {
            super(context);
            this.pen = new Paint(1);
            this.kind = kind;
            this.color = color;
            this.size = size;
        }

        void change(String kind, int color) {
            this.kind = kind;
            this.color = color;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            Canvas canvas2 = canvas;
            super.onDraw(canvas);
            canvas2.save();
            canvas2.translate((getWidth() - this.size) / 2.0f, (getHeight() - this.size) / 2.0f);
            int i = this.size;
            canvas2.scale(i / 24.0f, i / 24.0f);
            this.pen.setColor(this.color);
            this.pen.setStyle(Paint.Style.STROKE);
            this.pen.setStrokeWidth(1.65f);
            this.pen.setStrokeJoin(Paint.Join.ROUND);
            this.pen.setStrokeCap(Paint.Cap.ROUND);
            String iconName = this.kind;
            iconName.hashCode();
            switch (iconName) {
                case "folder":
                    Path path = new Path();
                    path.moveTo(3.0f, 18.0f);
                    path.lineTo(3.0f, 6.0f);
                    path.quadTo(3.0f, 4.5f, 5.0f, 4.5f);
                    path.lineTo(9.0f, 4.5f);
                    path.lineTo(11.0f, 7.0f);
                    path.lineTo(19.0f, 7.0f);
                    path.quadTo(21.0f, 7.0f, 21.0f, 9.0f);
                    path.lineTo(21.0f, 18.0f);
                    path.quadTo(21.0f, 20.0f, 19.0f, 20.0f);
                    path.lineTo(5.0f, 20.0f);
                    path.quadTo(3.0f, 20.0f, 3.0f, 18.0f);
                    canvas2.drawPath(path, this.pen);
                    break;
                case "search":
                    canvas2.drawCircle(10.6f, 10.5f, 5.3f, this.pen);
                    lines(canvas2, 14.6f, 14.6f, 19.0f, 19.0f);
                    break;
                case "volume":
                    lines(canvas2, 3.0f, 10.0f, 7.0f, 10.0f, 11.5f, 6.0f, 11.5f, 18.0f, 7.0f, 14.0f, 3.0f, 14.0f, 3.0f, 10.0f);
                    canvas2.drawArc(10.0f, 8.0f, 18.0f, 16.0f, -49.0f, 98.0f, false, this.pen);
                    canvas2 = canvas;
                    canvas2.drawArc(8.0f, 4.8f, 22.0f, 19.2f, -49.0f, 98.0f, false, this.pen);
                    break;
                case "sun":
                    canvas2.drawCircle(12.0f, 12.0f, 4.0f, this.pen);
                    for (int index = 0; index < 8; index++) {
                        canvas2.drawLine(12.0f, 2.9f, 12.0f, 5.3f, this.pen);
                        canvas2.rotate(45.0f, 12.0f, 12.0f);
                    }
                    break;
                case "back":
                    lines(canvas2, 14.5f, 5.5f, 8.0f, 12.0f, 14.5f, 18.5f);
                    break;
                case "book":
                case "mark":
                    Path path2 = new Path();
                    path2.moveTo(3.0f, 4.5f);
                    path2.cubicTo(6.0f, 3.4f, 9.6f, 4.0f, 12.0f, 6.0f);
                    path2.cubicTo(14.4f, 4.0f, 18.0f, 3.4f, 21.0f, 4.5f);
                    path2.lineTo(21.0f, 18.5f);
                    path2.cubicTo(18.0f, 17.4f, 14.4f, 17.9f, 12.0f, 20.0f);
                    path2.cubicTo(9.6f, 17.9f, 6.0f, 17.4f, 3.0f, 18.5f);
                    path2.close();
                    canvas2.drawPath(path2, this.pen);
                    canvas2.drawLine(12.0f, 6.0f, 12.0f, 20.0f, this.pen);
                    if ("mark".equals(this.kind)) {
                        canvas2 = canvas;
                        canvas2.drawLine(6.2f, 9.7f, 6.2f, 13.7f, this.pen);
                        canvas2.drawLine(9.0f, 8.4f, 9.0f, 14.5f, this.pen);
                        canvas2.drawLine(15.0f, 9.2f, 15.0f, 13.5f, this.pen);
                        canvas2.drawLine(17.8f, 8.0f, 17.8f, 14.8f, this.pen);
                    } else {
                        canvas2 = canvas;
                    }
                    break;
                case "dots":
                    this.pen.setStyle(Paint.Style.FILL);
                    for (int tickX = 5; tickX <= 19; tickX += 7) {
                        canvas2.drawCircle(tickX, 12.0f, 1.35f, this.pen);
                    }
                    break;
                case "file":
                    lines(canvas2, 6.0f, 3.0f, 14.0f, 3.0f, 19.0f, 8.0f, 19.0f, 21.0f, 6.0f, 21.0f, 6.0f, 3.0f);
                    lines(canvas2, 14.0f, 3.0f, 14.0f, 8.0f, 19.0f, 8.0f);
                    canvas2.drawLine(9.0f, 12.0f, 16.0f, 12.0f, this.pen);
                    canvas2 = canvas;
                    canvas2.drawLine(9.0f, 16.0f, 16.0f, 16.0f, this.pen);
                    break;
                case "list":
                    for (int tickY = 6; tickY <= 18; tickY += 6) {
                        float f = tickY;
                        canvas2.drawCircle(4.0f, f, 0.75f, this.pen);
                        canvas2.drawLine(8.5f, f, 20.0f, f, this.pen);
                    }
                    break;
                case "next":
                    lines(canvas2, 9.5f, 5.5f, 16.0f, 12.0f, 9.5f, 18.5f);
                    break;
                case "play":
                    this.pen.setStyle(Paint.Style.FILL);
                    Path path3 = new Path();
                    path3.moveTo(8.0f, 4.8f);
                    path3.quadTo(6.6f, 4.0f, 6.6f, 5.8f);
                    path3.lineTo(6.6f, 18.2f);
                    path3.quadTo(6.6f, 20.0f, 8.0f, 19.2f);
                    path3.lineTo(18.8f, 12.9f);
                    path3.quadTo(20.3f, 12.0f, 18.8f, 11.1f);
                    path3.close();
                    canvas2.drawPath(path3, this.pen);
                    break;
                case "plus":
                    lines(canvas2, 12.0f, 5.0f, 12.0f, 19.0f);
                    lines(canvas2, 5.0f, 12.0f, 19.0f, 12.0f);
                    break;
                case "type":
                    lines(canvas2, 2.8f, 17.5f, 8.2f, 6.0f, 13.6f, 17.5f);
                    canvas2.drawLine(5.2f, 13.5f, 11.2f, 13.5f, this.pen);
                    canvas2 = canvas;
                    canvas2.drawRoundRect(15.2f, 11.1f, 20.8f, 17.6f, 2.9f, 2.9f, this.pen);
                    canvas2.drawLine(20.8f, 11.1f, 20.8f, 17.6f, this.pen);
                    break;
                case "wave":
                    canvas2.drawLine(3.5f, 10.5f, 3.5f, 13.5f, this.pen);
                    canvas2 = canvas;
                    canvas2.drawLine(7.7f, 7.8f, 7.7f, 16.2f, this.pen);
                    canvas2.drawLine(12.0f, 4.5f, 12.0f, 19.5f, this.pen);
                    canvas2.drawLine(16.3f, 7.8f, 16.3f, 16.2f, this.pen);
                    canvas2.drawLine(20.5f, 10.5f, 20.5f, 13.5f, this.pen);
                    break;
                case "check":
                    lines(canvas2, 5.0f, 12.2f, 9.4f, 16.4f, 19.0f, 7.0f);
                    break;
                case "close":
                    lines(canvas2, 6.5f, 6.5f, 17.5f, 17.5f);
                    lines(canvas2, 17.5f, 6.5f, 6.5f, 17.5f);
                    break;
                case "pause":
                    this.pen.setStyle(Paint.Style.FILL);
                    canvas2 = canvas;
                    canvas2.drawRoundRect(6.8f, 5.0f, 10.4f, 19.0f, 1.0f, 1.0f, this.pen);
                    canvas2.drawRoundRect(13.6f, 5.0f, 17.2f, 19.0f, 1.0f, 1.0f, this.pen);
                    break;
                case "timer":
                    canvas2.drawCircle(12.0f, 13.0f, 7.5f, this.pen);
                    lines(canvas2, 12.0f, 8.8f, 12.0f, 13.0f, 15.0f, 14.3f);
                    canvas2.drawLine(9.8f, 2.7f, 14.2f, 2.7f, this.pen);
                    canvas2 = canvas;
                    canvas2.drawLine(12.0f, 2.7f, 12.0f, 5.3f, this.pen);
                    canvas2.drawLine(18.4f, 6.7f, 20.0f, 5.1f, this.pen);
                    break;
            }
            canvas2.restore();
        }

        private void lines(Canvas canvas, float... samples) {
            Path path = new Path();
            path.moveTo(samples[0], samples[1]);
            for (int i = 2; i < samples.length; i += 2) {
                path.lineTo(samples[i], samples[i + 1]);
            }
            canvas.drawPath(path, this.pen);
        }
    }

    static final class Progress extends View {
        private int fill;
        private final Paint pen;
        private int progress;
        private int track;

        Progress(Context context, int track, int fill) {
            super(context);
            this.pen = new Paint(1);
            this.track = track;
            this.fill = fill;
            setImportantForAccessibility(2);
        }

        void colors(int track, int fill) {
            this.track = track;
            this.fill = fill;
            invalidate();
        }

        void progress(int i) {
            this.progress = Math.max(0, Math.min(100, i));
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float height = getHeight() / 2.0f;
            this.pen.setColor(this.track);
            canvas.drawRoundRect(0.0f, 0.0f, getWidth(), getHeight(), height, height, this.pen);
            if (this.progress == 0) {
                return;
            }
            this.pen.setColor(this.fill);
            canvas.drawRoundRect(0.0f, 0.0f, Math.max(height * 2.0f, getWidth() * (this.progress / 100.0f)), getHeight(), height, height, this.pen);
        }
    }

    static final class Cover extends View {
        private static final int[][] COLORS = {new int[]{-13216178, -15389144, -3609893}, new int[]{-11707519, -14273457, -2628360}, new int[]{-8366274, -11653083, -10069}, new int[]{-10137490, -12898744, -993286}, new int[]{-12752794, -15319740, -3542040}};
        private final int index;
        private final Paint pen;

        Cover(Context context, BookStore.Book book) {
            super(context);
            this.pen = new Paint(1);
            this.index = book.sample ? 4 : Math.floorMod(book.title.hashCode(), COLORS.length);
            setImportantForAccessibility(2);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float width = getWidth();
            float height = getHeight();
            int[] iArr = COLORS[this.index];
            float f = 0.105f * width;
            RectF rectF = new RectF(0.0f, 0.0f, width, height);
            Path path = new Path();
            path.addRoundRect(rectF, f, f, Path.Direction.CW);
            canvas.save();
            canvas.clipPath(path);
            this.pen.setStyle(Paint.Style.FILL);
            this.pen.setShader(new LinearGradient(0.0f, 0.0f, width, height, iArr[0], iArr[1], Shader.TileMode.CLAMP));
            canvas.drawRect(rectF, this.pen);
            this.pen.setShader(null);
            this.pen.setColor(Ui.alpha(iArr[2], 17));
            canvas.drawRect(0.0f, 0.0f, width * 0.09f, height, this.pen);
            this.pen.setColor(Ui.alpha(iArr[2], 27));
            canvas.drawCircle(width * 0.75f, 0.31f * height, 0.39f * width, this.pen);
            this.pen.setStyle(Paint.Style.STROKE);
            this.pen.setStrokeWidth(Math.max(1.0f, width * 0.014f));
            for (int i = 0; i < 7; i++) {
                this.pen.setColor(Ui.alpha(iArr[2], (i * 12) + 39));
                float waveIndex = i;
                float waveCenter = ((0.07f * waveIndex) + 0.41f) * height;
                Path path2 = new Path();
                path2.moveTo(width * 0.1f, (0.12f * height) + waveCenter);
                path2.cubicTo(width * 0.38f, waveCenter - (0.17f * height), width * ((waveIndex * 0.012f) + 0.61f), waveCenter + (0.14f * height), width * 1.05f, waveCenter - (height * 0.1f));
                canvas.drawPath(path2, this.pen);
            }
            this.pen.setStyle(Paint.Style.FILL);
            this.pen.setColor(iArr[2]);
            canvas.drawCircle(width * 0.71f, height * 0.22f, 0.045f * width, this.pen);
            canvas.restore();
        }
    }

    static final class EmptyArt extends View {
        private final Palette colors;
        private final Paint pen;

        EmptyArt(Context context, Palette palette) {
            super(context);
            this.pen = new Paint(1);
            this.colors = palette;
            setImportantForAccessibility(2);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float fMin = Math.min(getWidth(), getHeight()) / 120.0f;
            canvas.save();
            float f = 120.0f * fMin;
            canvas.translate((getWidth() - f) / 2.0f, (getHeight() - f) / 2.0f);
            canvas.scale(fMin, fMin);
            this.pen.setStyle(Paint.Style.FILL);
            this.pen.setColor(this.colors.tint);
            canvas.drawCircle(60.0f, 59.0f, 44.0f, this.pen);
            this.pen.setStyle(Paint.Style.STROKE);
            this.pen.setStrokeWidth(1.0f);
            this.pen.setColor(Ui.alpha(this.colors.accent, 70));
            canvas.drawCircle(60.0f, 59.0f, 49.0f, this.pen);
            canvas.drawCircle(60.0f, 59.0f, 54.0f, this.pen);
            this.pen.setStyle(Paint.Style.FILL);
            this.pen.setColor(this.colors.surface);
            Path path = new Path();
            Path path2 = new Path();
            path.moveTo(34.0f, 46.0f);
            path.cubicTo(43.0f, 41.0f, 52.0f, 43.0f, 58.0f, 48.0f);
            path.lineTo(58.0f, 76.0f);
            path.cubicTo(52.0f, 71.0f, 43.0f, 69.0f, 34.0f, 73.0f);
            path.close();
            path2.moveTo(62.0f, 48.0f);
            path2.cubicTo(68.0f, 43.0f, 78.0f, 41.0f, 86.0f, 46.0f);
            path2.lineTo(86.0f, 73.0f);
            path2.cubicTo(78.0f, 69.0f, 68.0f, 71.0f, 62.0f, 76.0f);
            path2.close();
            canvas.drawPath(path, this.pen);
            canvas.drawPath(path2, this.pen);
            this.pen.setStyle(Paint.Style.STROKE);
            this.pen.setStrokeWidth(1.5f);
            this.pen.setStrokeCap(Paint.Cap.ROUND);
            this.pen.setColor(this.colors.accent);
            canvas.drawPath(path, this.pen);
            canvas.drawPath(path2, this.pen);
            for (int i = 0; i < 3; i++) {
                float lineY = (i * 5) + 51;
                canvas.drawLine(40.0f, lineY, 51.0f, lineY, this.pen);
                canvas.drawLine(69.0f, lineY, 80.0f, lineY, this.pen);
            }
            canvas.restore();
        }
    }
}
