package com.opedread;

/* JADX INFO: compiled from: D8$$SyntheticClass */
/* JADX INFO: loaded from: classes.dex */
public final /* synthetic */ class SpeechService$$ExternalSyntheticLambda17 implements Runnable {
    public final /* synthetic */ SpeechService f$0;
    public final /* synthetic */ int f$1;
    public final /* synthetic */ SpeechService.Built f$2;
    public final /* synthetic */ Synthesis.Chunk f$3;

    public /* synthetic */ SpeechService$$ExternalSyntheticLambda17(SpeechService speechService, int i, SpeechService.Built built, Synthesis.Chunk chunk) {
        this.f$0 = speechService;
        this.f$1 = i;
        this.f$2 = built;
        this.f$3 = chunk;
    }

    @Override // java.lang.Runnable
    public final void run() {
        this.f$0.m146lambda$generate$5$comopedreadSpeechService(this.f$1, this.f$2, this.f$3);
    }
}
