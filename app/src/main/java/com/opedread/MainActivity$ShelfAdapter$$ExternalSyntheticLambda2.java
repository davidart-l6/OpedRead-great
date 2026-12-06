package com.opedread;

/* JADX INFO: compiled from: D8$$SyntheticClass */
/* JADX INFO: loaded from: classes.dex */
public final /* synthetic */ class MainActivity$ShelfAdapter$$ExternalSyntheticLambda2 implements Runnable {
    public final /* synthetic */ MainActivity.ShelfAdapter f$0;
    public final /* synthetic */ BookStore.Book f$1;

    public /* synthetic */ MainActivity$ShelfAdapter$$ExternalSyntheticLambda2(MainActivity.ShelfAdapter shelfAdapter, BookStore.Book book) {
        this.f$0 = shelfAdapter;
        this.f$1 = book;
    }

    @Override // java.lang.Runnable
    public final void run() {
        this.f$0.m57lambda$getView$2$comopedreadMainActivity$ShelfAdapter(this.f$1);
    }
}
