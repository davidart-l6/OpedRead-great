package com.opedread;

import android.content.DialogInterface;

/* JADX INFO: compiled from: D8$$SyntheticClass */
/* JADX INFO: loaded from: classes.dex */
public final /* synthetic */ class MainActivity$$ExternalSyntheticLambda25 implements DialogInterface.OnDismissListener {
    public final /* synthetic */ MainActivity f$0;
    public final /* synthetic */ Sheet f$1;

    public /* synthetic */ MainActivity$$ExternalSyntheticLambda25(MainActivity mainActivity, Sheet sheet) {
        this.f$0 = mainActivity;
        this.f$1 = sheet;
    }

    @Override // android.content.DialogInterface.OnDismissListener
    public final void onDismiss(DialogInterface dialogInterface) {
        this.f$0.m54lambda$sheet$15$comopedreadMainActivity(this.f$1, dialogInterface);
    }
}
