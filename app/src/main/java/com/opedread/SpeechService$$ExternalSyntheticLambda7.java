package com.opedread;

import android.media.MediaPlayer;

/* JADX INFO: compiled from: D8$$SyntheticClass */
/* JADX INFO: loaded from: classes.dex */
public final /* synthetic */ class SpeechService$$ExternalSyntheticLambda7 implements MediaPlayer.OnPreparedListener {
    public final /* synthetic */ SpeechService f$0;
    public final /* synthetic */ int f$1;
    public final /* synthetic */ long f$2;
    public final /* synthetic */ SpeechService.Built f$3;

    public /* synthetic */ SpeechService$$ExternalSyntheticLambda7(SpeechService speechService, int i, long j, SpeechService.Built built) {
        this.f$0 = speechService;
        this.f$1 = i;
        this.f$2 = j;
        this.f$3 = built;
    }

    @Override // android.media.MediaPlayer.OnPreparedListener
    public final void onPrepared(MediaPlayer mediaPlayer) {
        this.f$0.m150lambda$playFile$8$comopedreadSpeechService(this.f$1, this.f$2, this.f$3, mediaPlayer);
    }
}
