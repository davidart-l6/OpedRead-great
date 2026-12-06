package com.opedread;

import android.os.SystemClock;
import android.util.Log;
import com.ibm.icu.impl.number.Padder;

/* JADX INFO: loaded from: classes.dex */
final class SpeechTiming {
    private static final String TAG = "OpedReadTiming";

    static long now() {
        return SystemClock.elapsedRealtimeNanos();
    }

    static void mark(String str, String str2) {
        if (Log.isLoggable(TAG, 3)) {
            Log.d(TAG, str + " at_ms=" + (now() / 1000000) + Padder.FALLBACK_PADDING_STRING + str2);
        }
    }

    static void since(String str, long j, String str2) {
        if (Log.isLoggable(TAG, 3)) {
            long jNow = now();
            Log.d(TAG, str + " at_ms=" + (jNow / 1000000) + " ms=" + ((jNow - j) / 1000000.0d) + Padder.FALLBACK_PADDING_STRING + str2);
        }
    }

    private SpeechTiming() {
    }
}
