package com.opedread;

import android.view.View;

/* JADX INFO: compiled from: D8$$SyntheticClass */
/* JADX INFO: loaded from: classes.dex */
public final /* synthetic */ class MainActivity$ShelfAdapter$$ExternalSyntheticLambda1 implements View.OnLongClickListener {
    public final /* synthetic */ MainActivity.ShelfAdapter f$0;
    public final /* synthetic */ BookStore.Book f$1;

    public /* synthetic */ MainActivity$ShelfAdapter$$ExternalSyntheticLambda1(MainActivity.ShelfAdapter shelfAdapter, BookStore.Book book) {
        this.f$0 = shelfAdapter;
        this.f$1 = book;
    }

    @Override // android.view.View.OnLongClickListener
    public final boolean onLongClick(View view) {
        return this.f$0.m56lambda$getView$1$comopedreadMainActivity$ShelfAdapter(this.f$1, view);
    }
}
