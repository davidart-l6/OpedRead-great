package com.opedread;

import android.media.MediaPlayer;

/* JADX INFO: compiled from: D8$$SyntheticClass */
/* JADX INFO: loaded from: classes.dex */
public final /* synthetic */ class SpeechService$$ExternalSyntheticLambda9 implements MediaPlayer.OnErrorListener {
    public final /* synthetic */ SpeechService f$0;
    public final /* synthetic */ int f$1;

    public /* synthetic */ SpeechService$$ExternalSyntheticLambda9(SpeechService speechService, int i) {
        this.f$0 = speechService;
        this.f$1 = i;
    }

    @Override // android.media.MediaPlayer.OnErrorListener
    public final boolean onError(MediaPlayer mediaPlayer, int i, int i2) {
        return this.f$0.m149lambda$playFile$10$comopedreadSpeechService(this.f$1, mediaPlayer, i, i2);
    }
}
