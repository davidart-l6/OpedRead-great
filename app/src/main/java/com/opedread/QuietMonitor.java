package com.opedread;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.audiofx.AcousticEchoCanceler;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;

/* JADX INFO: loaded from: classes.dex */
final class QuietMonitor {
    private volatile boolean active;
    private final AudioManager audio;
    private volatile int generation;
    private final Runnable heard;
    private long lastPrompt;
    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile boolean speaking;
    private volatile long spokenUntil;
    private final Runnable unavailable;

    QuietMonitor(Context context, Runnable runnable, Runnable runnable2) {
        this.audio = (AudioManager) context.getSystemService(AudioManager.class);
        this.heard = runnable;
        this.unavailable = runnable2;
    }

    void playback(boolean z) {
        if (this.speaking && !z) {
            this.spokenUntil = SystemClock.elapsedRealtime() + 180;
        }
        this.speaking = z;
    }

    void start() {
        if (this.active) {
            return;
        }
        this.active = true;
        int i = this.generation + 1;
        this.generation = i;
        new Thread(new QuietMonitor$$ExternalSyntheticLambda2(this, i), "Ambient sound level").start();
    }

    /* JADX INFO: renamed from: lambda$start$0$com-opedread-QuietMonitor, reason: not valid java name */
    /* synthetic */ void m134lambda$start$0$comopedreadQuietMonitor(int i) {
        sample(i);
    }

    void stop() {
        this.active = false;
        this.generation++;
    }

    private void sample(int generation) {
        AudioRecord recorder = null;
        AcousticEchoCanceler echoCanceler = null;
        try {
            int rate = 16000;
            int minBuffer = AudioRecord.getMinBufferSize(rate, 16, 2);
            if (minBuffer <= 0) {
                throw new IllegalStateException("Microphone buffer unavailable");
            }
            recorder = new AudioRecord(6, rate, 16, 2, Math.max(minBuffer * 2, 6400));
            if (recorder.getState() != AudioRecord.STATE_INITIALIZED) {
                throw new IllegalStateException("Microphone unavailable");
            }
            boolean echoCanceled = false;
            if (AcousticEchoCanceler.isAvailable()) {
                try {
                    echoCanceler = AcousticEchoCanceler.create(recorder.getAudioSessionId());
                    echoCanceled = echoCanceler != null && echoCanceler.setEnabled(true) == 0
                            && echoCanceler.getEnabled();
                } catch (RuntimeException ignored) {
                    // Fall back to the threshold for playback without echo cancellation.
                }
            }
            if (!active || generation != this.generation) {
                return;
            }
            recorder.startRecording();
            short[] samples = new short[1600];
            long started = SystemClock.elapsedRealtime();
            long headphoneCheck = 0;
            boolean headphones = false;
            double level = -78.0;
            double noisySeconds = 0;
            while (active && generation == this.generation) {
                int count = recorder.read(samples, 0, samples.length);
                if (count < 0) {
                    throw new IllegalStateException("Microphone read failed");
                }
                if (count == 0) {
                    continue;
                }
                long now = SystemClock.elapsedRealtime();
                if (now - headphoneCheck > 2200) {
                    headphones = heads();
                    headphoneCheck = now;
                }
                double energy = 0;
                for (int index = 0; index < count; index++) {
                    double sample = samples[index] / 32768.0;
                    energy += sample * sample;
                }
                level = level * 0.67 + Math.log10(Math.max(1e-8, energy / count)) * 10 * 0.33;
                double threshold = headphones || (!speaking && now >= spokenUntil)
                        ? -33 : (echoCanceled ? -25 : -20);
                noisySeconds = Math.max(0, noisySeconds + (level > threshold ? count / (double) rate : -0.16));
                if (now - started > 1300 && noisySeconds >= 2.2) {
                    main.post(new QuietMonitor$$ExternalSyntheticLambda0(this, generation));
                    noisySeconds = 0;
                }
            }
        } catch (RuntimeException failure) {
            main.post(new QuietMonitor$$ExternalSyntheticLambda1(this, generation));
        } finally {
            if (recorder != null) {
                try {
                    recorder.stop();
                } catch (IllegalStateException ignored) {
                    // The device may have rejected recording before it started.
                }
                recorder.release();
            }
            if (echoCanceler != null) {
                echoCanceler.release();
            }
        }
    }

    /* JADX INFO: renamed from: lambda$sample$1$com-opedread-QuietMonitor, reason: not valid java name */
    /* synthetic */ void m132lambda$sample$1$comopedreadQuietMonitor(int i) {
        long jElapsedRealtime = SystemClock.elapsedRealtime();
        if (this.active && i == this.generation) {
            long j = this.lastPrompt;
            if (j == 0 || jElapsedRealtime - j > 120000) {
                this.lastPrompt = jElapsedRealtime;
                this.heard.run();
            }
        }
    }

    /* JADX INFO: renamed from: lambda$sample$2$com-opedread-QuietMonitor, reason: not valid java name */
    /* synthetic */ void m133lambda$sample$2$comopedreadQuietMonitor(int i) {
        if (this.active && i == this.generation) {
            this.active = false;
            this.unavailable.run();
        }
    }

    private boolean heads() {
        List<AudioDeviceInfo> listAsList;
        if (Build.VERSION.SDK_INT >= 33) {
            try {
                listAsList = this.audio.getAudioDevicesForAttributes(new AudioAttributes.Builder().setUsage(1).setContentType(1).build());
            } catch (RuntimeException unused) {
                listAsList = Arrays.asList(this.audio.getDevices(2));
            }
        } else {
            listAsList = Arrays.asList(this.audio.getDevices(2));
        }
        Iterator<AudioDeviceInfo> it = listAsList.iterator();
        while (it.hasNext()) {
            int type = ((AudioDeviceInfo) it.next()).getType();
            if (type == 3 || type == 4 || type == 7 || type == 8 || type == 22 || type == 23 || type == 26) {
                return true;
            }
        }
        return false;
    }
}
