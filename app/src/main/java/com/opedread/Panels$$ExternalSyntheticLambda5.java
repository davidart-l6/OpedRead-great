package com.opedread;

import android.speech.tts.TextToSpeech;
import android.widget.TextView;

/* JADX INFO: compiled from: D8$$SyntheticClass */
/* JADX INFO: loaded from: classes.dex */
public final /* synthetic */ class Panels$$ExternalSyntheticLambda5 implements Runnable {
    public final /* synthetic */ Panels f$0;
    public final /* synthetic */ TextToSpeech[] f$1;
    public final /* synthetic */ Sheet f$2;
    public final /* synthetic */ TextView f$3;
    public final /* synthetic */ int f$4;
    public final /* synthetic */ String f$5;
    public final /* synthetic */ String f$6;
    public final /* synthetic */ Reader f$7;
    public final /* synthetic */ String f$8;

    public /* synthetic */ Panels$$ExternalSyntheticLambda5(Panels panels, TextToSpeech[] textToSpeechArr, Sheet sheet, TextView textView, int i, String str, String str2, Reader reader, String str3) {
        this.f$0 = panels;
        this.f$1 = textToSpeechArr;
        this.f$2 = sheet;
        this.f$3 = textView;
        this.f$4 = i;
        this.f$5 = str;
        this.f$6 = str2;
        this.f$7 = reader;
        this.f$8 = str3;
    }

    @Override // java.lang.Runnable
    public final void run() {
        this.f$0.m124lambda$voices$43$comopedreadPanels(this.f$1, this.f$2, this.f$3, this.f$4, this.f$5, this.f$6, this.f$7, this.f$8);
    }
}
