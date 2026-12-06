package com.opedread;

import android.os.SystemClock;
import android.util.Log;

final class SpeechTiming {
    private static final String TAG = "OpedReadTiming";

    static long now() {
        return SystemClock.elapsedRealtimeNanos();
    }

    static void mark(String event, String details) {
        if (Log.isLoggable(TAG, Log.DEBUG)) {
            Log.d(TAG, event + " at_ms=" + now() / 1_000_000 + " " + details);
        }
    }

    static void since(String event, long startedAt, String details) {
        if (Log.isLoggable(TAG, Log.DEBUG)) {
            long finishedAt = now();
            double durationMs = (finishedAt - startedAt) / 1_000_000.0;
            Log.d(TAG, event + " at_ms=" + finishedAt / 1_000_000 + " ms=" + durationMs + " " + details);
        }
    }

    private SpeechTiming() {
    }
}
