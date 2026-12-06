package com.opedread;

/* JADX INFO: compiled from: D8$$SyntheticClass */
/* JADX INFO: loaded from: classes.dex */
public final /* synthetic */ class VoicePacks$$ExternalSyntheticLambda3 implements VoicePacks.Send {
    public final /* synthetic */ VoicePacks f$0;
    public final /* synthetic */ Runnable f$1;

    public /* synthetic */ VoicePacks$$ExternalSyntheticLambda3(VoicePacks voicePacks, Runnable runnable) {
        this.f$0 = voicePacks;
        this.f$1 = runnable;
    }

    @Override // com.opedread.VoicePacks.Send
    public final void close() {
        this.f$0.m167lambda$subscription$1$comopedreadVoicePacks(this.f$1);
    }
}
