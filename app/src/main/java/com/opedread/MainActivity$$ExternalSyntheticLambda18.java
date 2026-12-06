package com.opedread;

/* JADX INFO: compiled from: D8$$SyntheticClass */
/* JADX INFO: loaded from: classes.dex */
public final /* synthetic */ class MainActivity$$ExternalSyntheticLambda18 implements Runnable {
    public final /* synthetic */ MainActivity f$0;
    public final /* synthetic */ int f$1;
    public final /* synthetic */ long f$2;
    public final /* synthetic */ int f$3;
    public final /* synthetic */ BookStore.Book f$4;
    public final /* synthetic */ String f$5;

    public /* synthetic */ MainActivity$$ExternalSyntheticLambda18(MainActivity mainActivity, int i, long j, int i2, BookStore.Book book, String str) {
        this.f$0 = mainActivity;
        this.f$1 = i;
        this.f$2 = j;
        this.f$3 = i2;
        this.f$4 = book;
        this.f$5 = str;
    }

    @Override // java.lang.Runnable
    public final void run() {
        this.f$0.m40lambda$openBook$6$comopedreadMainActivity(this.f$1, this.f$2, this.f$3, this.f$4, this.f$5);
    }
}
