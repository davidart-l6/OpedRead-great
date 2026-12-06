package com.opedread;

import java.util.function.Consumer;

/* JADX INFO: compiled from: D8$$SyntheticClass */
/* JADX INFO: loaded from: classes.dex */
public final /* synthetic */ class Panels$$ExternalSyntheticLambda69 implements Consumer {
    public final /* synthetic */ Panels f$0;
    public final /* synthetic */ Sheet f$1;
    public final /* synthetic */ Reader f$2;
    public final /* synthetic */ String f$3;
    public final /* synthetic */ String f$4;

    public /* synthetic */ Panels$$ExternalSyntheticLambda69(Panels panels, Sheet sheet, Reader reader, String str, String str2) {
        this.f$0 = panels;
        this.f$1 = sheet;
        this.f$2 = reader;
        this.f$3 = str;
        this.f$4 = str2;
    }

    @Override // java.util.function.Consumer
    public final void accept(Object obj) {
        this.f$0.m120lambda$voices$39$comopedreadPanels(this.f$1, this.f$2, this.f$3, this.f$4, (String) obj);
    }
}
