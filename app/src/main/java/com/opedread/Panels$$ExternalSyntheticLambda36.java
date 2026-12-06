package com.opedread;

import android.widget.TextView;
import java.util.List;

/* JADX INFO: compiled from: D8$$SyntheticClass */
/* JADX INFO: loaded from: classes.dex */
public final /* synthetic */ class Panels$$ExternalSyntheticLambda36 implements Runnable {
    public final /* synthetic */ Panels f$0;
    public final /* synthetic */ Sheet f$1;
    public final /* synthetic */ TextView f$2;
    public final /* synthetic */ String f$3;
    public final /* synthetic */ List f$4;
    public final /* synthetic */ Reader f$5;

    public /* synthetic */ Panels$$ExternalSyntheticLambda36(Panels panels, Sheet sheet, TextView textView, String str, List list, Reader reader) {
        this.f$0 = panels;
        this.f$1 = sheet;
        this.f$2 = textView;
        this.f$3 = str;
        this.f$4 = list;
        this.f$5 = reader;
    }

    @Override // java.lang.Runnable
    public final void run() {
        this.f$0.m97lambda$serverModels$81$comopedreadPanels(this.f$1, this.f$2, this.f$3, this.f$4, this.f$5);
    }
}
