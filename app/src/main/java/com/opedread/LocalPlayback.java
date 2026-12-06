package com.opedread;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Handler;
import android.os.Process;
import android.os.SystemClock;
import android.util.Log;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.concurrent.CancellationException;
import java.util.concurrent.Future;

/* JADX INFO: loaded from: classes.dex */
final class LocalPlayback {
    private static final int MAX_PENDING_CLIPS = 3;
    private static final long MAX_PENDING_MS = 18000;
    private final AudioAttributes attributes;
    private final BookStore.Book book;
    private volatile boolean cancelled;
    private final LocalVoice engine;
    private final int initialOffset;
    private final String language;
    private final Listener listener;
    private final Handler main;
    private final NarrationText plan;
    private Thread playback;
    private Playing playing;
    private final String source;
    private final float speed;
    private Future<?> synthesis;
    private final String text;
    private AudioTrack track;
    private final VoiceVoxEngine.Tuning tuning;
    private final String voice;
    private volatile long writtenFrames;
    private final Buffer buffer = new Buffer();
    private final Object audioLock = new Object();

    interface Listener {
        void chunk(Synthesis.Chunk chunk);

        void ended(int i, Throwable th);

        void starved(int i);
    }

    static /* synthetic */ BookStore.Book access$100(LocalPlayback localPlayback) {
        return localPlayback.book;
    }

    static /* synthetic */ String access$200(LocalPlayback localPlayback) {
        return localPlayback.source;
    }

    static /* synthetic */ String access$300(LocalPlayback localPlayback) {
        return localPlayback.voice;
    }

    static /* synthetic */ String access$400(LocalPlayback localPlayback) {
        return localPlayback.language;
    }

    static /* synthetic */ float access$500(LocalPlayback localPlayback) {
        return localPlayback.speed;
    }

    static /* synthetic */ VoiceVoxEngine.Tuning access$600(LocalPlayback localPlayback) {
        return localPlayback.tuning;
    }

    static /* synthetic */ boolean access$800(LocalPlayback localPlayback) {
        return localPlayback.cancelled;
    }

    static /* synthetic */ LocalVoice access$900(LocalPlayback localPlayback) {
        return localPlayback.engine;
    }

    private static final class Playing {
        final LocalVoice.Clip clip;
        final int resumeFrame;
        final long trackFrame;

        Playing(LocalVoice.Clip clip, int i, long j) {
            this.clip = clip;
            this.resumeFrame = i;
            this.trackFrame = j;
        }
    }

    static final class Resume {
        final String bookFile;
        final LocalVoice.Clip clip;
        final LocalVoice.Clip following;
        final int frame;
        final String language;
        final int offset;
        final String source;
        final float speed;
        final VoiceVoxEngine.Tuning tuning;
        final String voice;

        private Resume(LocalPlayback localPlayback, int i, LocalVoice.Clip clip, int i2, LocalVoice.Clip clip2) {
            this.bookFile = LocalPlayback.access$100(localPlayback).textFile;
            this.source = LocalPlayback.access$200(localPlayback);
            this.voice = LocalPlayback.access$300(localPlayback);
            this.language = LocalPlayback.access$400(localPlayback);
            this.speed = LocalPlayback.access$500(localPlayback);
            this.tuning = LocalPlayback.access$600(localPlayback);
            this.offset = i;
            this.clip = clip;
            this.frame = i2;
            this.following = clip2;
        }

        boolean usable(BookStore.Book book, int i, String str, String str2, String str3, float f, VoiceVoxEngine.Tuning tuning) {
            return this.offset == i && book.textFile.equals(this.bookFile) && this.source.equals(str) && this.voice.equals(str2) && this.language.equals(str3) && this.speed == f && this.tuning.same(tuning);
        }
    }

    LocalPlayback(LocalVoice localVoice, BookStore.Book book, String str, int i, String str2, String str3, String str4, float f, VoiceVoxEngine.Tuning tuning, Handler handler, AudioAttributes audioAttributes, Listener listener) {
        this.engine = localVoice;
        this.book = book;
        this.text = str;
        this.initialOffset = i;
        this.source = str2;
        this.voice = str3;
        this.language = str4;
        this.speed = f;
        this.tuning = tuning;
        this.main = handler;
        this.attributes = audioAttributes;
        this.listener = listener;
        this.plan = new NarrationText(str, book, i, str4);
    }

    void start(Resume resume) {
        if (resume != null && resume.clip != null) {
            this.plan.skipThrough(resume.clip.section.chunk.end);
            this.buffer.addResume(resume.clip, resume.frame);
            SpeechTiming.mark("pcm_reused", "offset=" + resume.clip.section.chunk.start + " frame=" + resume.frame);
            if (resume.following != null && this.buffer.canReuse(resume.following)) {
                this.buffer.addResume(resume.following, 0);
                this.plan.skipThrough(resume.following.section.chunk.end);
            }
        }
        Thread thread = new Thread(this::play, "OpedRead audio");
        this.playback = thread;
        thread.start();
        this.synthesis = this.engine.run(new LocalPlayback$$ExternalSyntheticLambda7(this, SpeechTiming.now()));
    }

    void fillPlaybackBuffer(long j) {
        SpeechTiming.since("worker_delay", j, "");
        produce();
    }

    Resume cancel(boolean z) {
        Resume resumeResumeAudio;
        this.cancelled = true;
        Future<?> future = this.synthesis;
        if (future != null) {
            future.cancel(true);
        }
        synchronized (this.audioLock) {
            AudioTrack audioTrack = this.track;
            resumeResumeAudio = null;
            if (audioTrack != null) {
                if (z) {
                    try {
                        if (this.playing != null) {
                            resumeResumeAudio = resumeAudio(audioTrack);
                        }
                    } catch (IllegalStateException unused) {
                    }
                }
                this.track.pause();
                this.track.flush();
            }
        }
        this.buffer.clear();
        Thread thread = this.playback;
        if (thread != null) {
            thread.interrupt();
        }
        StringBuilder sb = new StringBuilder("resume_pcm=");
        sb.append((resumeResumeAudio == null || resumeResumeAudio.clip == null) ? false : true);
        SpeechTiming.mark("local_cancel", sb.toString());
        return resumeResumeAudio;
    }

    private Resume resumeAudio(AudioTrack audioTrack) {
        LocalVoice.Clip clip;
        LocalVoice.Clip clip2;
        LocalVoice.Clip clip3 = this.playing.clip;
        int iMin = (int) Math.min(clip3.pcm.length - 1, Math.max(0L, playedFrames(audioTrack) - this.playing.trackFrame) + ((long) this.playing.resumeFrame));
        int i = clip3.section.chunk.start;
        LocalVoice.Clip clipNextReady = this.buffer.nextReady();
        if (clipNextReady != null && !onlySpacing(clip3.section.chunk.end, clipNextReady.section.chunk.start)) {
            clipNextReady = null;
        }
        if (iMin >= clip3.speechEndFrame - (clip3.sampleRate / 24)) {
            i = clip3.section.chunk.end;
            iMin = 0;
            clip = clipNextReady;
            clip2 = null;
        } else {
            clip = clip3;
            clip2 = clipNextReady;
        }
        return new Resume(this, i, clip, iMin, clip2);
    }

    private boolean onlySpacing(int i, int i2) {
        if (i2 < i) {
            return false;
        }
        while (i < i2) {
            int iCodePointAt = this.text.codePointAt(i);
            if (Character.isLetterOrDigit(iCodePointAt)) {
                return false;
            }
            i += Character.charCount(iCodePointAt);
        }
        return true;
    }

    private void produce() {
        Throwable failure = null;
        try {
            while (!cancelled) {
                buffer.awaitCapacity(0);
                long started = SpeechTiming.now();
                NarrationText.Section section = plan.next();
                if (section == null) {
                    break;
                }
                SpeechTiming.since("split", started, "chars=" + section.chunk.words.length() + " offset=" + section.chunk.start);
                buffer.add(engine.render(source, voice, language, speed, section, tuning, () -> cancelled));
            }
        } catch (InterruptedException | CancellationException cancelledWork) {
            Thread.currentThread().interrupt();
        } catch (Exception | LinkageError error) {
            failure = error;
            if (!cancelled) {
                Log.w("OpedRead", "Local narration", error);
            }
        } finally {
            buffer.finish(failure);
        }
    }

    /* JADX INFO: renamed from: lambda$produce$1$com-opedread-LocalPlayback, reason: not valid java name */
    /* synthetic */ boolean m17lambda$produce$1$comopedreadLocalPlayback() {
        return this.cancelled;
    }

    private void play() {
        try {
            Process.setThreadPriority(-16);
        } catch (SecurityException ignored) {
            // Playback still works when the higher thread priority is unavailable.
        }
        int offset = initialOffset;
        boolean buffering = false;
        AudioTrack output = null;
        try {
            while (!cancelled) {
                Playing next = buffer.take();
                if (next == null) {
                    if (buffer.finished()) {
                        if (output != null) {
                            drain(output);
                        }
                        post(new LocalPlayback$$ExternalSyntheticLambda1(this, offset, buffer.failure()));
                        return;
                    }
                    if (output != null && !buffering && playedFrames(output) >= writtenFrames) {
                        SpeechTiming.mark("buffer_starved", "offset=" + offset);
                        int stalledAt = offset;
                        post(() -> reportStarved(stalledAt));
                        buffering = true;
                    }
                    continue;
                }
                if (cancelled) {
                    break;
                }
                LocalVoice.Clip clip = next.clip;
                if (output == null) {
                    output = open(clip.sampleRate);
                }
                if (output.getSampleRate() != clip.sampleRate) {
                    throw new IOException("语音采样率发生变化");
                }
                write(output, next, buffering);
                offset = clip.section.chunk.end;
                buffering = false;
            }
        } catch (IOException | RuntimeException failure) {
            if (!cancelled) {
                int failedAt = offset;
                post(() -> reportPlaybackError(failedAt, failure));
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } finally {
            synchronized (audioLock) {
                if (track != null) {
                    track.release();
                    track = null;
                }
                playing = null;
            }
        }
    }

    /* JADX INFO: renamed from: lambda$play$2$com-opedread-LocalPlayback, reason: not valid java name */
    /* synthetic */ void m13lambda$play$2$comopedreadLocalPlayback(int i, Throwable th) {
        this.listener.ended(i, th);
    }

    void reportStarved(int i) {
        this.listener.starved(i);
    }

    void reportPlaybackError(int i, Exception exc) {
        this.listener.ended(i, exc);
    }

    private AudioTrack open(int i) throws IOException {
        AudioTrack audioTrack;
        long jNow = SpeechTiming.now();
        int minBufferSize = AudioTrack.getMinBufferSize(i, 4, 2);
        if (minBufferSize <= 0) {
            throw new IOException("设备无法播放此采样率");
        }
        synchronized (this.audioLock) {
            if (this.cancelled) {
                throw new CancellationException();
            }
            AudioTrack audioTrackBuild = new AudioTrack.Builder().setAudioAttributes(this.attributes).setAudioFormat(new AudioFormat.Builder().setSampleRate(i).setChannelMask(4).setEncoding(2).build()).setTransferMode(1).setBufferSizeInBytes(Math.max(minBufferSize, (i * 180) / 1000)).build();
            this.track = audioTrackBuild;
            if (audioTrackBuild.getState() != 1) {
                throw new IOException("无法启动音频输出");
            }
            this.track.play();
            SpeechTiming.since("player_start", jNow, "rate=" + i);
            audioTrack = this.track;
        }
        return audioTrack;
    }

    private void write(AudioTrack audioTrack, Playing playing, boolean z) throws InterruptedException, IOException {
        LocalVoice.Clip clip = playing.clip;
        int i = playing.resumeFrame;
        synchronized (this.audioLock) {
            if (this.cancelled) {
                return;
            }
            this.playing = new Playing(clip, i, this.writtenFrames);
            int i2 = clip.sampleRate / 12;
            boolean z2 = true;
            while (!this.cancelled && i < clip.pcm.length) {
                int iWrite = audioTrack.write(clip.pcm, i, Math.min(i2, clip.pcm.length - i), 0);
                if (iWrite < 0) {
                    throw new IOException("音频输出已中断（" + iWrite + "）");
                }
                if (iWrite == 0) {
                    Thread.sleep(10L);
                } else {
                    i += iWrite;
                    this.writtenFrames += (long) iWrite;
                    if (z2) {
                        SpeechTiming.mark("pcm_write", "offset=" + clip.section.chunk.start + " after_gap=" + z);
                        post(() -> reportCurrentClip(clip));
                        z2 = false;
                    }
                }
            }
        }
    }

    void reportCurrentClip(LocalVoice.Clip clip) {
        this.listener.chunk(clip.section.chunk);
    }

    private long playedFrames(AudioTrack audioTrack) {
        long j = this.writtenFrames;
        long unsignedLong = ((-4294967296L) & j) | Integer.toUnsignedLong(audioTrack.getPlaybackHeadPosition());
        return (unsignedLong <= j || j < 4294967296L) ? unsignedLong : unsignedLong - 4294967296L;
    }

    private void drain(AudioTrack audioTrack) throws InterruptedException {
        long jElapsedRealtime = SystemClock.elapsedRealtime() + 1600;
        while (!this.cancelled && playedFrames(audioTrack) < this.writtenFrames && SystemClock.elapsedRealtime() < jElapsedRealtime) {
            Thread.sleep(15L);
        }
    }

    private void post(Runnable runnable) {
        this.main.post(() -> deliverIfActive(runnable));
    }

    void deliverIfActive(Runnable runnable) {
        if (this.cancelled) {
            return;
        }
        runnable.run();
    }

    private final class Buffer {
        private boolean ended;
        private Throwable error;
        private long pendingMs;
        private final ArrayDeque<Playing> ready;

        private Buffer() {
            this.ready = new ArrayDeque<>();
        }

        synchronized void awaitCapacity(long j) throws InterruptedException {
            while (!LocalPlayback.access$800(LocalPlayback.this) && !this.ready.isEmpty()) {
                boolean zResourceConstrained = LocalPlayback.access$900(LocalPlayback.this).resourceConstrained();
                if (this.ready.size() < (zResourceConstrained ? 1 : 3)) {
                    if (this.pendingMs + j <= (zResourceConstrained ? 8000L : LocalPlayback.MAX_PENDING_MS)) {
                        break;
                    }
                }
                wait(200L);
            }
            if (LocalPlayback.access$800(LocalPlayback.this)) {
                throw new CancellationException();
            }
        }

        synchronized void addResume(LocalVoice.Clip clip, int i) {
            add(new Playing(clip, i, 0L));
        }

        synchronized boolean canReuse(LocalVoice.Clip clip) {
            return !LocalPlayback.access$900(LocalPlayback.this).resourceConstrained() && this.pendingMs + clip.durationMs() <= LocalPlayback.MAX_PENDING_MS;
        }

        synchronized LocalVoice.Clip nextReady() {
            Playing playingPeekFirst;
            playingPeekFirst = this.ready.peekFirst();
            return playingPeekFirst == null ? null : playingPeekFirst.clip;
        }

        synchronized void add(LocalVoice.Clip clip) throws InterruptedException {
            awaitCapacity(clip.durationMs());
            add(new Playing(clip, 0, 0L));
        }

        private void add(Playing playing) {
            this.ready.addLast(playing);
            this.pendingMs += playing.clip.durationMs();
            SpeechTiming.mark("buffer_add", "count=" + this.ready.size() + " duration_ms=" + this.pendingMs);
            notifyAll();
        }

        synchronized Playing take() throws InterruptedException {
            Playing playingPollFirst;
            if (this.ready.isEmpty() && !this.ended && !LocalPlayback.access$800(LocalPlayback.this)) {
                wait(45L);
            }
            playingPollFirst = this.ready.pollFirst();
            if (playingPollFirst != null) {
                this.pendingMs -= playingPollFirst.clip.durationMs();
                notifyAll();
            }
            return playingPollFirst;
        }

        synchronized boolean finished() {
            return this.ended && this.ready.isEmpty();
        }

        synchronized Throwable failure() {
            return this.error;
        }

        synchronized void finish(Throwable th) {
            this.error = th;
            this.ended = true;
            notifyAll();
        }

        synchronized void clear() {
            this.ready.clear();
            this.pendingMs = 0L;
            notifyAll();
        }
    }
}
