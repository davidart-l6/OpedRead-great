package com.opedread;

/* JADX INFO: compiled from: D8$$SyntheticClass */
/* JADX INFO: loaded from: classes.dex */
public final /* synthetic */ class LocalPlayback$$ExternalSyntheticLambda7 implements Runnable {
    public final /* synthetic */ LocalPlayback f$0;
    public final /* synthetic */ long f$1;

    public /* synthetic */ LocalPlayback$$ExternalSyntheticLambda7(LocalPlayback localPlayback, long j) {
        this.f$0 = localPlayback;
        this.f$1 = j;
    }

    @Override // java.lang.Runnable
    public final void run() {
        this.f$0.fillPlaybackBuffer(this.f$1);
    }
}
