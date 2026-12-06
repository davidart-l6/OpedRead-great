package com.opedread;

/* JADX INFO: compiled from: D8$$SyntheticClass */
/* JADX INFO: loaded from: classes.dex */
public final /* synthetic */ class SpeechService$$ExternalSyntheticLambda6 implements Runnable {
    public final /* synthetic */ SpeechService f$0;
    public final /* synthetic */ int f$1;
    public final /* synthetic */ long f$2;
    public final /* synthetic */ Synthesis.Chunk f$3;
    public final /* synthetic */ String f$4;
    public final /* synthetic */ String f$5;
    public final /* synthetic */ float f$6;

    public /* synthetic */ SpeechService$$ExternalSyntheticLambda6(SpeechService speechService, int i, long j, Synthesis.Chunk chunk, String str, String str2, float f) {
        this.f$0 = speechService;
        this.f$1 = i;
        this.f$2 = j;
        this.f$3 = chunk;
        this.f$4 = str;
        this.f$5 = str2;
        this.f$6 = f;
    }

    @Override // java.lang.Runnable
    public final void run() {
        this.f$0.m148lambda$generate$7$comopedreadSpeechService(this.f$1, this.f$2, this.f$3, this.f$4, this.f$5, this.f$6);
    }
}
