package com.opedread;

import java.text.Collator;
import java.util.Comparator;

/* JADX INFO: compiled from: D8$$SyntheticClass */
/* JADX INFO: loaded from: classes.dex */
public final /* synthetic */ class Panels$$ExternalSyntheticLambda16 implements Comparator {
    public final /* synthetic */ Collator f$0;

    public /* synthetic */ Panels$$ExternalSyntheticLambda16(Collator collator) {
        this.f$0 = collator;
    }

    @Override // java.util.Comparator
    public final int compare(Object obj, Object obj2) {
        return Panels.lambda$languages$56(this.f$0, (Synthesis.Choice) obj, (Synthesis.Choice) obj2);
    }
}
