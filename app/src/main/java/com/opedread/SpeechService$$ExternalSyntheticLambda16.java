package com.opedread;

/* JADX INFO: compiled from: D8$$SyntheticClass */
/* JADX INFO: loaded from: classes.dex */
public final /* synthetic */ class SpeechService$$ExternalSyntheticLambda16 implements VoicePacks.Send {
    public final /* synthetic */ Runnable f$0;

    public /* synthetic */ SpeechService$$ExternalSyntheticLambda16(Runnable runnable) {
        this.f$0 = runnable;
    }

    @Override // com.opedread.VoicePacks.Send
    public final void close() {
        SpeechService.lambda$watch$0(this.f$0);
    }
}
