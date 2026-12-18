package com.opedread;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Message;
import android.os.Messenger;
import android.os.ParcelFileDescriptor;
import android.os.RemoteException;
import android.os.SystemClock;
import android.system.ErrnoException;
import android.system.Os;
import android.system.OsConstants;
import android.system.StructPollfd;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import jp.hiroshiba.voicevoxcore.blocking.Onnxruntime;

final class VoiceVoxClient {
    private static final int BIND_TIMEOUT_MS = 8000;
    private static final int CHECK_INTERVAL_MS = 100;
    private static final int MAX_WAV_BYTES = 8644096;
    static final String PAGE_SIZE_NOTICE = "VOICEVOX 需要页面大小兼容模式，点按打开应用信息";
    private static final String PREFERRED_COMPATIBILITY = "compatibility_1_17_3";
    private static final int RESPONSE_TIMEOUT_MS = 30000;
    private Boolean compatibilityAvailable;
    private Connection connection;
    private final Context context;
    private boolean preferCompatibility;
    private volatile double realtimeFactor;
    private final SharedPreferences runtimeSettings;
    private boolean singleThread;
    private long warmAfter;

    VoiceVoxClient(Context context) {
        this.context = context;
        SharedPreferences sharedPreferences = context.getSharedPreferences("voicevox_runtime", 0);
        this.runtimeSettings = sharedPreferences;
        this.preferCompatibility = sharedPreferences.getBoolean(PREFERRED_COMPATIBILITY, VoiceVoxRuntime.preferCompatibility());
    }

    private enum Problem {
        CONNECTION("VOICEVOX 语音服务启动失败，请重试"),
        EXIT("VOICEVOX 语音进程异常退出，请重试或切换语音"),
        STARTUP("VOICEVOX 运行库启动失败，请重试或切换语音"),
        PAGE_SIZE(VoiceVoxClient.PAGE_SIZE_NOTICE),
        TIMEOUT("VOICEVOX 合成超时，请重试或切换语音"),
        AUDIO("VOICEVOX 未返回可播放的音频，请重试");

        final String message;

        Problem(String message) {
            this.message = message;
        }
    }

    static final class Unavailable extends IOException {
        private final Problem problem;

        private Unavailable(Problem problem) {
            super(problem.message);
            this.problem = problem;
        }
    }

    private static final class SynthesisFailure extends IOException {
        SynthesisFailure(String message) {
            super(message);
        }
    }

    private static final class Connection implements ServiceConnection {
        final boolean compatibility;
        final CountDownLatch ready = new CountDownLatch(1);
        volatile Messenger remote;

        Connection(boolean compatibility) {
            this.compatibility = compatibility;
        }

        @Override
        public void onServiceConnected(ComponentName componentName, IBinder binder) {
            this.remote = new Messenger(binder);
            this.ready.countDown();
        }

        @Override
        public void onServiceDisconnected(ComponentName componentName) {
            this.remote = null;
            this.ready.countDown();
        }

        @Override
        public void onBindingDied(ComponentName componentName) {
            onServiceDisconnected(componentName);
        }

        @Override
        public void onNullBinding(ComponentName componentName) {
            onServiceDisconnected(componentName);
        }
    }

    double realtimeFactor() {
        return this.realtimeFactor;
    }

    void warm(String voiceId, int threads) throws IOException {
        if (SystemClock.elapsedRealtime() >= this.warmAfter) {
            request(1, voiceId, threads, new Bundle(), () -> false);
        }
    }

    float[] render(String voiceId, int threads, NarrationText.Section section, float f, VoiceVoxEngine.Tuning tuning, BooleanSupplier booleanSupplier) throws IOException {
        Bundle bundle = new Bundle();
        bundle.putString("words", section.chunk.words);
        bundle.putString("tone", section.tone.name());
        bundle.putFloat("speed", section.speed(f));
        bundle.putFloat("pitch", tuning.pitch);
        bundle.putFloat("intonation", tuning.intonation);
        return request(2, voiceId, threads, bundle, booleanSupplier);
    }

    void release() {
        Connection connection = this.connection;
        if (connection != null) {
            this.context.unbindService(connection);
            this.connection = null;
        }
    }

    private float[] request(int operation, String voiceId, int requestedThreads, Bundle bundle, BooleanSupplier booleanSupplier) throws IOException {
        if (this.compatibilityAvailable == null) {
            this.compatibilityAvailable = Boolean.valueOf(VoiceVoxRuntime.supportsCompatibility(this.context));
        }
        boolean useCompatibility = this.compatibilityAvailable.booleanValue() && this.preferCompatibility;
        int initialThreads = this.singleThread ? 1 : requestedThreads;
        try {
            return transfer(operation, voiceId, initialThreads, bundle, useCompatibility, booleanSupplier);
        } catch (Unavailable e) {
            int retryThreadLimit = initialThreads;
            failedAttempt(e, useCompatibility);
            if (e.problem == Problem.TIMEOUT) {
                if (this.compatibilityAvailable.booleanValue()) {
                    this.preferCompatibility = !useCompatibility;
                    throw e;
                }
                throw e;
            }
            boolean retryWithCompatibility = this.compatibilityAvailable.booleanValue() && !useCompatibility;
            int retryThreads = retryWithCompatibility ? retryThreadLimit : 1;
            SpeechTiming.mark("voicevox_retry", "runtime=" + version(retryWithCompatibility) + " threads=" + retryThreads + " reason=" + e.problem);
            try {
                float[] samples = transfer(operation, voiceId, retryThreads, bundle, retryWithCompatibility, booleanSupplier);
                if (!retryWithCompatibility) {
                    this.singleThread = true;
                }
                return samples;
            } catch (SynthesisFailure e2) {
                if (!retryWithCompatibility) {
                    throw e2;
                }
                release();
                throw e;
            } catch (Unavailable e3) {
                failedAttempt(e3, retryWithCompatibility);
                if (e.problem == Problem.PAGE_SIZE) {
                    throw e;
                }
                throw e3;
            }
        }
    }

    private void failedAttempt(Unavailable unavailable, boolean compatibility) {
        release();
        this.realtimeFactor = 0.0d;
        this.warmAfter = SystemClock.elapsedRealtime() + 30000;
        SpeechTiming.mark("voicevox_unavailable", "reason=" + unavailable.problem + " runtime=" + version(compatibility));
    }

    private float[] transfer(int command, String voice, int threads, Bundle request,
                             boolean compatibility, BooleanSupplier cancelled) throws IOException {
        Messenger messenger = connect(compatibility, cancelled);
        try {
            checkCancelled(cancelled);
            ParcelFileDescriptor[] pipe = ParcelFileDescriptor.createPipe();
            try (DataInputStream reply = new DataInputStream(new BufferedInputStream(new Reply(pipe[0], cancelled)))) {
                try (ParcelFileDescriptor writer = pipe[1]) {
                    Message message = Message.obtain((Handler) null, command);
                    Bundle args = new Bundle(request);
                    args.putString("voice", voice);
                    args.putInt("threads", threads);
                    args.putParcelable("pipe", writer);
                    message.setData(args);
                    messenger.send(message);
                }
                int status = reply.readUnsignedByte();
                if (status == 1) {
                    throw new SynthesisFailure(reply.readUTF());
                }
                if (status == 2) {
                    throw new Unavailable(Problem.STARTUP);
                }
                if (status == 3) {
                    throw new Unavailable(Problem.PAGE_SIZE);
                }
                if (status != 0) {
                    throw new Unavailable(Problem.AUDIO);
                }
                if (command == 1) {
                    preferCompatibility = compatibility;
                    warmAfter = 0;
                    return null;
                }
                long started = reply.readLong();
                int size = reply.readInt();
                if (size < 44 || size > MAX_WAV_BYTES) {
                    throw new Unavailable(Problem.AUDIO);
                }
                byte[] wave = new byte[size];
                reply.readFully(wave);
                checkCancelled(cancelled);
                float[] pcm = VoiceVoxEngine.decodeWave(wave);
                preferCompatibility = compatibility;
                warmAfter = 0;
                realtimeFactor = (SpeechTiming.now() - started) * 24000.0 / (pcm.length * 1.0e9);
                if (runtimeSettings.getBoolean(PREFERRED_COMPATIBILITY, false) != compatibility) {
                    runtimeSettings.edit().putBoolean(PREFERRED_COMPATIBILITY, compatibility).apply();
                }
                SpeechTiming.since("voicevox_synthesis", started, "sid=" + voice + " frames=" + pcm.length
                        + " rate=24000 runtime=" + version(compatibility));
                return pcm;
            }
        } catch (RemoteException | EOFException failure) {
            checkCancelled(cancelled);
            throw new Unavailable(Problem.EXIT);
        } catch (SynthesisFailure | Unavailable failure) {
            checkCancelled(cancelled);
            throw failure;
        } catch (IOException failure) {
            checkCancelled(cancelled);
            throw new Unavailable(Problem.AUDIO);
        }
    }

    private Messenger connect(boolean compatibility, BooleanSupplier booleanSupplier) throws Unavailable {
        checkCancelled(booleanSupplier);
        Connection connection = this.connection;
        if (connection != null && (connection.compatibility != compatibility || (this.connection.remote == null && this.connection.ready.getCount() == 0))) {
            release();
        }
        try {
            if (this.connection == null) {
                Connection connection2 = new Connection(compatibility);
                if (!this.context.bindService(new Intent(this.context, (Class<?>) (compatibility ? VoiceVoxService.Compatibility.class : VoiceVoxService.class)), connection2, 1)) {
                    throw new Unavailable(Problem.CONNECTION);
                }
                this.connection = connection2;
            }
            long connectionDeadline = SystemClock.elapsedRealtime() + 8000;
            while (!this.connection.ready.await(100L, TimeUnit.MILLISECONDS)) {
                checkCancelled(booleanSupplier);
                if (SystemClock.elapsedRealtime() >= connectionDeadline) {
                    throw new Unavailable(Problem.CONNECTION);
                }
            }
            Messenger messenger = this.connection.remote;
            if (messenger != null) {
                return messenger;
            }
            throw new Unavailable(Problem.EXIT);
        } catch (InterruptedException unused) {
            Thread.currentThread().interrupt();
            throw new CancellationException();
        } catch (SecurityException unused2) {
            throw new Unavailable(Problem.CONNECTION);
        }
    }

    private static String version(boolean compatibility) {
        return compatibility ? "1.17.3" : Onnxruntime.LIB_RECOMMENDED_VERSION;
    }

    private static final class Reply extends ParcelFileDescriptor.AutoCloseInputStream {
        private final BooleanSupplier cancelled;
        private final long limit;
        private final StructPollfd[] poll;

        Reply(ParcelFileDescriptor parcelFileDescriptor, BooleanSupplier booleanSupplier) {
            super(parcelFileDescriptor);
            this.limit = SystemClock.elapsedRealtime() + 30000;
            StructPollfd[] structPollfdArr = {new StructPollfd()};
            this.poll = structPollfdArr;
            this.cancelled = booleanSupplier;
            structPollfdArr[0].fd = parcelFileDescriptor.getFileDescriptor();
            structPollfdArr[0].events = (short) OsConstants.POLLIN;
        }

        @Override
        public int read(byte[] buffer, int offset, int length) throws IOException {
            if (length == 0) {
                return 0;
            }
            while (true) {
                checkCancelled(this.cancelled);
                long remainingMillis = this.limit - SystemClock.elapsedRealtime();
                if (remainingMillis <= 0) {
                    throw new Unavailable(Problem.TIMEOUT);
                }
                try {
                    if (Os.poll(this.poll, (int) Math.min(100L, remainingMillis)) != 0) {
                        return super.read(buffer, offset, length);
                    }
                    continue;
                } catch (ErrnoException e) {
                    if (e.errno != OsConstants.EINTR) {
                        throw new IOException(e.getMessage(), e);
                    }
                }
            }
        }
    }

    private static void checkCancelled(BooleanSupplier booleanSupplier) {
        if (booleanSupplier.getAsBoolean() || Thread.currentThread().isInterrupted()) {
            throw new CancellationException();
        }
    }
}
