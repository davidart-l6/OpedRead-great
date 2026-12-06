package com.opedread;

import java.util.List;

/* JADX INFO: compiled from: D8$$SyntheticClass */
/* JADX INFO: loaded from: classes.dex */
public final /* synthetic */ class Panels$$ExternalSyntheticLambda79 implements Runnable {
    public final /* synthetic */ Panels f$0;
    public final /* synthetic */ Sheet f$1;
    public final /* synthetic */ boolean f$2;
    public final /* synthetic */ List f$3;
    public final /* synthetic */ Reader f$4;

    public /* synthetic */ Panels$$ExternalSyntheticLambda79(Panels panels, Sheet sheet, boolean z, List list, Reader reader) {
        this.f$0 = panels;
        this.f$1 = sheet;
        this.f$2 = z;
        this.f$3 = list;
        this.f$4 = reader;
    }

    @Override // java.lang.Runnable
    public final void run() {
        this.f$0.m94lambda$packList$65$comopedreadPanels(this.f$1, this.f$2, this.f$3, this.f$4);
    }
}
