package com.opedread;

import java.util.List;

/* JADX INFO: compiled from: D8$$SyntheticClass */
/* JADX INFO: loaded from: classes.dex */
public final /* synthetic */ class MainActivity$$ExternalSyntheticLambda8 implements Runnable {
    public final /* synthetic */ MainActivity f$0;
    public final /* synthetic */ List f$1;
    public final /* synthetic */ BookStore.Import f$2;

    public /* synthetic */ MainActivity$$ExternalSyntheticLambda8(MainActivity mainActivity, List list, BookStore.Import r3) {
        this.f$0 = mainActivity;
        this.f$1 = list;
        this.f$2 = r3;
    }

    @Override // java.lang.Runnable
    public final void run() {
        this.f$0.m23lambda$addSample$24$comopedreadMainActivity(this.f$1, this.f$2);
    }
}
