package com.opedread;

/* JADX INFO: compiled from: D8$$SyntheticClass */
/* JADX INFO: loaded from: classes.dex */
public final /* synthetic */ class MainActivity$ShelfAdapter$$ExternalSyntheticLambda0 implements Runnable {
    public final /* synthetic */ MainActivity.ShelfAdapter f$0;
    public final /* synthetic */ BookStore.Book f$1;

    public /* synthetic */ MainActivity$ShelfAdapter$$ExternalSyntheticLambda0(MainActivity.ShelfAdapter shelfAdapter, BookStore.Book book) {
        this.f$0 = shelfAdapter;
        this.f$1 = book;
    }

    @Override // java.lang.Runnable
    public final void run() {
        this.f$0.m55lambda$getView$0$comopedreadMainActivity$ShelfAdapter(this.f$1);
    }
}
