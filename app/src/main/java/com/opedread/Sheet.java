package com.opedread;

import android.app.Dialog;
import android.content.Context;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.Objects;
import kotlin.jvm.internal.IntCompanionObject;

final class Sheet {
    final LinearLayout body;
    Runnable cleanup = () -> {};
    final Dialog dialog;
    final LinearLayout outer;
    final ScrollView scroll;
    final Ui ui;

    Sheet(Context context, Ui ui, String title) {
        this.ui = ui;
        Dialog dialog = new Dialog(context);
        this.dialog = dialog;
        dialog.requestWindowFeature(1);
        LinearLayout linearLayoutColumn = ui.column();
        this.outer = linearLayoutColumn;
        linearLayoutColumn.setLayoutDirection(0);
        GradientDrawable gradientDrawableRound = ui.round(ui.paint.surface, 28.0f);
        float fD = ui.d(28.0f);
        gradientDrawableRound.setCornerRadii(new float[]{fD, fD, fD, fD, 0.0f, 0.0f, 0.0f, 0.0f});
        linearLayoutColumn.setBackground(gradientDrawableRound);
        ui.padding(linearLayoutColumn, 0.0f, 10.0f, 0.0f, 14.0f);
        View view = new View(context);
        view.setBackground(ui.round(ui.paint.separator, 5.0f));
        view.setImportantForAccessibility(2);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(ui.d(34.0f), ui.d(4.0f));
        layoutParams.gravity = 1;
        linearLayoutColumn.addView(view, layoutParams);
        LinearLayout linearLayoutRow = ui.row();
        ui.padding(linearLayoutRow, 22.0f, 4.0f, 14.0f, 2.0f);
        TextView textViewText = ui.text(title, 22.0f, ui.paint.ink, true);
        ui.heading(textViewText);
        linearLayoutRow.addView(textViewText, new LinearLayout.LayoutParams(0, -2, 1.0f));
        String closeLabel = AppLanguage.text("关闭") + title;
        int i = ui.paint.muted;
        int closeBackground = ui.paint.canvas;
        Objects.requireNonNull(dialog);
        linearLayoutRow.addView(ui.button("close", closeLabel, i, closeBackground, () -> dialog.dismiss()));
        linearLayoutRow.setOnTouchListener(new DismissGesture(ui));
        linearLayoutColumn.addView(linearLayoutRow, ui.line(-2));
        SheetScrollView scrollView = new SheetScrollView(context, context);
        this.scroll = scrollView;
        scrollView.setFillViewport(false);
        scrollView.setVerticalScrollBarEnabled(false);
        scrollView.setClipToPadding(false);
        LinearLayout linearLayoutColumn2 = ui.column();
        this.body = linearLayoutColumn2;
        ui.padding(linearLayoutColumn2, 20.0f, 4.0f, 20.0f, 10.0f);
        scrollView.addView(linearLayoutColumn2, new FrameLayout.LayoutParams(-1, -2));
        linearLayoutColumn.addView(scrollView, new LinearLayout.LayoutParams(-1, -2, 1.0f));
        dialog.setContentView(linearLayoutColumn);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(0));
            window.addFlags(2);
            window.setDimAmount(0.36f);
            window.setGravity(81);
            window.setSoftInputMode(19);
        }
    }

    class DismissGesture implements View.OnTouchListener {
        float start;
        final Ui ui;

        DismissGesture(Ui ui) {
            this.ui = ui;
        }

        @Override
        public boolean onTouch(View view, MotionEvent motionEvent) {
            if (motionEvent.getActionMasked() == 0) {
                this.start = motionEvent.getRawY();
            }
            float fMax = Math.max(0.0f, motionEvent.getRawY() - this.start);
            if (motionEvent.getActionMasked() == 2 && Ui.motion()) {
                Sheet.this.outer.setTranslationY(0.72f * fMax);
            }
            if (motionEvent.getActionMasked() == 1) {
                if (fMax > this.ui.d(45.0f)) {
                    Sheet.this.dialog.dismiss();
                } else {
                    reset();
                }
            }
            if (motionEvent.getActionMasked() == 3) {
                reset();
            }
            return true;
        }

        private void reset() {
            if (Ui.motion()) {
                Sheet.this.outer.animate().translationY(0.0f).setDuration(130L).start();
            } else {
                Sheet.this.outer.setTranslationY(0.0f);
            }
        }
    }

    class SheetScrollView extends ScrollView {
        final Context context;

        SheetScrollView(Context context, Context context2) {
            super(context);
            this.context = context2;
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int iRound = Math.round(this.context.getResources().getDisplayMetrics().heightPixels * 0.63f);
            int size = View.MeasureSpec.getSize(heightMeasureSpec);
            if (View.MeasureSpec.getMode(heightMeasureSpec) != 0 && size > 0) {
                iRound = Math.min(iRound, size);
            }
            super.onMeasure(widthMeasureSpec, View.MeasureSpec.makeMeasureSpec(iRound, IntCompanionObject.MIN_VALUE));
        }
    }

    void show() {
        this.dialog.show();
        Window window = this.dialog.getWindow();
        if (window != null) {
            window.setLayout(Math.min(this.ui.context.getResources().getDisplayMetrics().widthPixels, this.ui.d(580.0f)), -2);
        }
    }

    void foot(View view) {
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.setMargins(this.ui.d(20.0f), this.ui.d(5.0f), this.ui.d(20.0f), 0);
        this.outer.addView(view, layoutParams);
    }
}
