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

        void ended(int finalOffset, Throwable th);

        void starved(int stalledOffset);
    }









    private static final class Playing {
        final LocalVoice.Clip clip;
        final int resumeFrame;
        final long trackFrame;

        Playing(LocalVoice.Clip clip, int resumeFrame, long trackFrame) {
            this.clip = clip;
            this.resumeFrame = resumeFrame;
            this.trackFrame = trackFrame;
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

        private Resume(LocalPlayback localPlayback, int offset, LocalVoice.Clip clip, int frame, LocalVoice.Clip clip2) {
            this.bookFile = localPlayback.book.textFile;
            this.source = localPlayback.source;
            this.voice = localPlayback.voice;
            this.language = localPlayback.language;
            this.speed = localPlayback.speed;
            this.tuning = localPlayback.tuning;
            this.offset = offset;
            this.clip = clip;
            this.frame = frame;
            this.following = clip2;
        }

        boolean usable(BookStore.Book book, int offset, String requestedSource, String requestedVoice, String requestedLanguage, float requestedSpeed, VoiceVoxEngine.Tuning tuning) {
            return this.offset == offset && book.textFile.equals(this.bookFile) && this.source.equals(requestedSource) && this.voice.equals(requestedVoice) && this.language.equals(requestedLanguage) && this.speed == requestedSpeed && this.tuning.same(tuning);
        }
    }

    LocalPlayback(LocalVoice localVoice, BookStore.Book book, String text, int initialOffset, String source, String voice, String language, float speed, VoiceVoxEngine.Tuning tuning, Handler handler, AudioAttributes audioAttributes, Listener listener) {
        this.engine = localVoice;
        this.book = book;
        this.text = text;
        this.initialOffset = initialOffset;
        this.source = source;
        this.voice = voice;
        this.language = language;
        this.speed = speed;
        this.tuning = tuning;
        this.main = handler;
        this.attributes = audioAttributes;
        this.listener = listener;
        this.plan = new NarrationText(text, book, initialOffset, language);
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
        long queuedAt = SpeechTiming.now();
        this.synthesis = this.engine.run(() -> this.fillPlaybackBuffer(queuedAt));
    }

    void fillPlaybackBuffer(long queuedAt) {
        SpeechTiming.since("worker_delay", queuedAt, "");
        produce();
    }

    Resume cancel(boolean preserveResume) {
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
                if (preserveResume) {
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
        StringBuilder resumeDetails = new StringBuilder("resume_pcm=");
        resumeDetails.append((resumeResumeAudio == null || resumeResumeAudio.clip == null) ? false : true);
        SpeechTiming.mark("local_cancel", resumeDetails.toString());
        return resumeResumeAudio;
    }

    private Resume resumeAudio(AudioTrack audioTrack) {
        LocalVoice.Clip clip;
        LocalVoice.Clip clip2;
        LocalVoice.Clip clip3 = this.playing.clip;
        int resumeFrame = (int) Math.min(clip3.pcm.length - 1, Math.max(0L, playedFrames(audioTrack) - this.playing.trackFrame) + ((long) this.playing.resumeFrame));
        int clipStartOffset = clip3.section.chunk.start;
        LocalVoice.Clip clipNextReady = this.buffer.nextReady();
        if (clipNextReady != null && !onlySpacing(clip3.section.chunk.end, clipNextReady.section.chunk.start)) {
            clipNextReady = null;
        }
        if (resumeFrame >= clip3.speechEndFrame - (clip3.sampleRate / 24)) {
            clipStartOffset = clip3.section.chunk.end;
            resumeFrame = 0;
            clip = clipNextReady;
            clip2 = null;
        } else {
            clip = clip3;
            clip2 = clipNextReady;
        }
        return new Resume(this, clipStartOffset, clip, resumeFrame, clip2);
    }

    private boolean onlySpacing(int startOffset, int endOffset) {
        if (endOffset < startOffset) {
            return false;
        }
        while (startOffset < endOffset) {
            int codePoint = this.text.codePointAt(startOffset);
            if (Character.isLetterOrDigit(codePoint)) {
                return false;
            }
            startOffset += Character.charCount(codePoint);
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
                        int finishedAt = offset;
                        Throwable playbackFailure = buffer.failure();
                        post(() -> this.notifyPlaybackEnded(finishedAt, playbackFailure));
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

    void notifyPlaybackEnded(int finalOffset, Throwable th) {
        this.listener.ended(finalOffset, th);
    }

    void reportStarved(int stalledOffset) {
        this.listener.starved(stalledOffset);
    }

    void reportPlaybackError(int failedOffset, Exception exc) {
        this.listener.ended(failedOffset, exc);
    }

    private AudioTrack open(int sampleRate) throws IOException {
        AudioTrack audioTrack;
        long openStartedAt = SpeechTiming.now();
        int minBufferSize = AudioTrack.getMinBufferSize(sampleRate, 4, 2);
        if (minBufferSize <= 0) {
            throw new IOException("设备无法播放此采样率");
        }
        synchronized (this.audioLock) {
            if (this.cancelled) {
                throw new CancellationException();
            }
            AudioTrack audioTrackBuild = new AudioTrack.Builder().setAudioAttributes(this.attributes).setAudioFormat(new AudioFormat.Builder().setSampleRate(sampleRate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build()).setTransferMode(AudioTrack.MODE_STREAM).setBufferSizeInBytes(Math.max(minBufferSize, (sampleRate * 180) / 1000)).build();
            this.track = audioTrackBuild;
            if (audioTrackBuild.getState() != 1) {
                throw new IOException("无法启动音频输出");
            }
            this.track.play();
            SpeechTiming.since("player_start", openStartedAt, "rate=" + sampleRate);
            audioTrack = this.track;
        }
        return audioTrack;
    }

    private void write(AudioTrack audioTrack, Playing playing, boolean afterGap) throws InterruptedException, IOException {
        LocalVoice.Clip clip = playing.clip;
        int frameOffset = playing.resumeFrame;
        synchronized (this.audioLock) {
            if (this.cancelled) {
                return;
            }
            this.playing = new Playing(clip, frameOffset, this.writtenFrames);
            int framesPerWrite = clip.sampleRate / 12;
            boolean firstWrite = true;
            while (!this.cancelled && frameOffset < clip.pcm.length) {
                int writtenSamples = audioTrack.write(clip.pcm, frameOffset, Math.min(framesPerWrite, clip.pcm.length - frameOffset), AudioTrack.WRITE_BLOCKING);
                if (writtenSamples < 0) {
                    throw new IOException("音频输出已中断（" + writtenSamples + "）");
                }
                if (writtenSamples == 0) {
                    Thread.sleep(10L);
                } else {
                    frameOffset += writtenSamples;
                    this.writtenFrames += (long) writtenSamples;
                    if (firstWrite) {
                        SpeechTiming.mark("pcm_write", "offset=" + clip.section.chunk.start + " after_gap=" + afterGap);
                        post(() -> reportCurrentClip(clip));
                        firstWrite = false;
                    }
                }
            }
        }
    }

    void reportCurrentClip(LocalVoice.Clip clip) {
        this.listener.chunk(clip.section.chunk);
    }

    private long playedFrames(AudioTrack audioTrack) {
        long framesWritten = this.writtenFrames;
        long unsignedLong = ((-4294967296L) & framesWritten) | Integer.toUnsignedLong(audioTrack.getPlaybackHeadPosition());
        return (unsignedLong <= framesWritten || framesWritten < 4294967296L) ? unsignedLong : unsignedLong - 4294967296L;
    }

    private void drain(AudioTrack audioTrack) throws InterruptedException {
        long drainDeadline = SystemClock.elapsedRealtime() + 1600;
        while (!this.cancelled && playedFrames(audioTrack) < this.writtenFrames && SystemClock.elapsedRealtime() < drainDeadline) {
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

        synchronized void awaitCapacity(long nextDurationMs) throws InterruptedException {
            while (!LocalPlayback.this.cancelled && !this.ready.isEmpty()) {
                boolean zResourceConstrained = LocalPlayback.this.engine.resourceConstrained();
                if (this.ready.size() < (zResourceConstrained ? 1 : 3)) {
                    if (this.pendingMs + nextDurationMs <= (zResourceConstrained ? 8000L : LocalPlayback.MAX_PENDING_MS)) {
                        break;
                    }
                }
                wait(200L);
            }
            if (LocalPlayback.this.cancelled) {
                throw new CancellationException();
            }
        }

        synchronized void addResume(LocalVoice.Clip clip, int resumeFrame) {
            add(new Playing(clip, resumeFrame, 0L));
        }

        synchronized boolean canReuse(LocalVoice.Clip clip) {
            return !LocalPlayback.this.engine.resourceConstrained() && this.pendingMs + clip.durationMs() <= LocalPlayback.MAX_PENDING_MS;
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
            if (this.ready.isEmpty() && !this.ended && !LocalPlayback.this.cancelled) {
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
