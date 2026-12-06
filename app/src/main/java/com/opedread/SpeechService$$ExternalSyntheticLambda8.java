package com.opedread;

import android.media.MediaPlayer;

/* JADX INFO: compiled from: D8$$SyntheticClass */
/* JADX INFO: loaded from: classes.dex */
public final /* synthetic */ class SpeechService$$ExternalSyntheticLambda8 implements MediaPlayer.OnCompletionListener {
    public final /* synthetic */ SpeechService f$0;
    public final /* synthetic */ int f$1;
    public final /* synthetic */ SpeechService.Built f$2;

    public /* synthetic */ SpeechService$$ExternalSyntheticLambda8(SpeechService speechService, int i, SpeechService.Built built) {
        this.f$0 = speechService;
        this.f$1 = i;
        this.f$2 = built;
    }

    @Override // android.media.MediaPlayer.OnCompletionListener
    public final void onCompletion(MediaPlayer mediaPlayer) {
        this.f$0.m151lambda$playFile$9$comopedreadSpeechService(this.f$1, this.f$2, mediaPlayer);
    }
}
