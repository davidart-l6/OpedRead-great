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

/* JADX INFO: loaded from: classes.dex */
final class Sheet {
    final LinearLayout body;
    Runnable cleanup = () -> {};
    final Dialog dialog;
    final LinearLayout outer;
    final ScrollView scroll;
    final Ui ui;

    Sheet(Context context, Ui ui, String str) {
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
        TextView textViewText = ui.text(str, 22.0f, ui.paint.ink, true);
        ui.heading(textViewText);
        linearLayoutRow.addView(textViewText, new LinearLayout.LayoutParams(0, -2, 1.0f));
        String str2 = AppLanguage.text("关闭") + str;
        int i = ui.paint.muted;
        int i2 = ui.paint.canvas;
        Objects.requireNonNull(dialog);
        linearLayoutRow.addView(ui.button("close", str2, i, i2, () -> dialog.dismiss()));
        linearLayoutRow.setOnTouchListener(new AnonymousClass1(ui));
        linearLayoutColumn.addView(linearLayoutRow, ui.line(-2));
        AnonymousClass2 anonymousClass2 = new AnonymousClass2(context, context);
        this.scroll = anonymousClass2;
        anonymousClass2.setFillViewport(false);
        anonymousClass2.setVerticalScrollBarEnabled(false);
        anonymousClass2.setClipToPadding(false);
        LinearLayout linearLayoutColumn2 = ui.column();
        this.body = linearLayoutColumn2;
        ui.padding(linearLayoutColumn2, 20.0f, 4.0f, 20.0f, 10.0f);
        anonymousClass2.addView(linearLayoutColumn2, new FrameLayout.LayoutParams(-1, -2));
        linearLayoutColumn.addView(anonymousClass2, new LinearLayout.LayoutParams(-1, -2, 1.0f));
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

    /* JADX INFO: renamed from: com.opedread.Sheet$1, reason: invalid class name */
    class AnonymousClass1 implements View.OnTouchListener {
        float start;
        final /* synthetic */ Ui val$ui;

        AnonymousClass1(Ui ui) {
            this.val$ui = ui;
        }

        @Override // android.view.View.OnTouchListener
        public boolean onTouch(View view, MotionEvent motionEvent) {
            if (motionEvent.getActionMasked() == 0) {
                this.start = motionEvent.getRawY();
            }
            float fMax = Math.max(0.0f, motionEvent.getRawY() - this.start);
            if (motionEvent.getActionMasked() == 2 && Ui.motion()) {
                Sheet.this.outer.setTranslationY(0.72f * fMax);
            }
            if (motionEvent.getActionMasked() == 1) {
                if (fMax > this.val$ui.d(45.0f)) {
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

    /* JADX INFO: renamed from: com.opedread.Sheet$2, reason: invalid class name */
    class AnonymousClass2 extends ScrollView {
        final /* synthetic */ Context val$context;

        /* JADX WARN: 'super' call moved to the top of the method (can break code semantics) */
        AnonymousClass2(Context context, Context context2) {
            super(context);
            this.val$context = context2;
        }

        @Override // android.widget.ScrollView, android.widget.FrameLayout, android.view.View
        protected void onMeasure(int i, int i2) {
            int iRound = Math.round(this.val$context.getResources().getDisplayMetrics().heightPixels * 0.63f);
            int size = View.MeasureSpec.getSize(i2);
            if (View.MeasureSpec.getMode(i2) != 0 && size > 0) {
                iRound = Math.min(iRound, size);
            }
            super.onMeasure(i, View.MeasureSpec.makeMeasureSpec(iRound, IntCompanionObject.MIN_VALUE));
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
