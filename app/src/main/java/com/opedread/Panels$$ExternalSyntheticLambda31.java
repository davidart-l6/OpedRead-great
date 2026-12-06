package com.opedread;

/* JADX INFO: compiled from: D8$$SyntheticClass */
/* JADX INFO: loaded from: classes.dex */
public final /* synthetic */ class Panels$$ExternalSyntheticLambda31 implements Runnable {
    public final /* synthetic */ Panels f$0;
    public final /* synthetic */ VoicePacks.Transfer f$1;
    public final /* synthetic */ VoicePacks.Pack f$2;
    public final /* synthetic */ boolean f$3;
    public final /* synthetic */ Reader f$4;

    public /* synthetic */ Panels$$ExternalSyntheticLambda31(Panels panels, VoicePacks.Transfer transfer, VoicePacks.Pack pack, boolean z, Reader reader) {
        this.f$0 = panels;
        this.f$1 = transfer;
        this.f$2 = pack;
        this.f$3 = z;
        this.f$4 = reader;
    }

    @Override // java.lang.Runnable
    public final void run() {
        this.f$0.m92lambda$packList$62$comopedreadPanels(this.f$1, this.f$2, this.f$3, this.f$4);
    }
}
