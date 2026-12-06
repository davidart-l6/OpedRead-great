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

/* JADX INFO: loaded from: classes.dex */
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

    static /* synthetic */ void access$200(BooleanSupplier booleanSupplier) {
        checkCancelled(booleanSupplier);
    }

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

        Problem(String str) {
            this.message = str;
        }
    }

    static final class Unavailable extends IOException {
        private final Problem problem;

        static /* synthetic */ Problem access$000(Unavailable unavailable) {
            return unavailable.problem;
        }

        private Unavailable(Problem problem) {
            super(problem.message);
            this.problem = problem;
        }
    }

    private static final class SynthesisFailure extends IOException {
        SynthesisFailure(String str) {
            super(str);
        }
    }

    private static final class Connection implements ServiceConnection {
        final boolean compatibility;
        final CountDownLatch ready = new CountDownLatch(1);
        volatile Messenger remote;

        Connection(boolean z) {
            this.compatibility = z;
        }

        @Override // android.content.ServiceConnection
        public void onServiceConnected(ComponentName componentName, IBinder iBinder) {
            this.remote = new Messenger(iBinder);
            this.ready.countDown();
        }

        @Override // android.content.ServiceConnection
        public void onServiceDisconnected(ComponentName componentName) {
            this.remote = null;
            this.ready.countDown();
        }

        @Override // android.content.ServiceConnection
        public void onBindingDied(ComponentName componentName) {
            onServiceDisconnected(componentName);
        }

        @Override // android.content.ServiceConnection
        public void onNullBinding(ComponentName componentName) {
            onServiceDisconnected(componentName);
        }
    }

    double realtimeFactor() {
        return this.realtimeFactor;
    }

    void warm(String str, int i) throws IOException {
        if (SystemClock.elapsedRealtime() >= this.warmAfter) {
            request(1, str, i, new Bundle(), () -> false);
        }
    }

    float[] render(String str, int i, NarrationText.Section section, float f, VoiceVoxEngine.Tuning tuning, BooleanSupplier booleanSupplier) throws IOException {
        Bundle bundle = new Bundle();
        bundle.putString("words", section.chunk.words);
        bundle.putString("tone", section.tone.name());
        bundle.putFloat("speed", section.speed(f));
        bundle.putFloat("pitch", tuning.pitch);
        bundle.putFloat("intonation", tuning.intonation);
        return request(2, str, i, bundle, booleanSupplier);
    }

    void release() {
        Connection connection = this.connection;
        if (connection != null) {
            this.context.unbindService(connection);
            this.connection = null;
        }
    }

    private float[] request(int i, String str, int i2, Bundle bundle, BooleanSupplier booleanSupplier) throws IOException {
        if (this.compatibilityAvailable == null) {
            this.compatibilityAvailable = Boolean.valueOf(VoiceVoxRuntime.supportsCompatibility(this.context));
        }
        boolean z = this.compatibilityAvailable.booleanValue() && this.preferCompatibility;
        int i3 = this.singleThread ? 1 : i2;
        try {
            return transfer(i, str, i3, bundle, z, booleanSupplier);
        } catch (Unavailable e) {
            int i4 = i3;
            failedAttempt(e, z);
            if (Unavailable.access$000(e) == Problem.TIMEOUT) {
                if (this.compatibilityAvailable.booleanValue()) {
                    this.preferCompatibility = !z;
                    throw e;
                }
                throw e;
            }
            boolean z2 = this.compatibilityAvailable.booleanValue() && !z;
            int i5 = z2 ? i4 : 1;
            SpeechTiming.mark("voicevox_retry", "runtime=" + version(z2) + " threads=" + i5 + " reason=" + Unavailable.access$000(e));
            try {
                float[] fArrTransfer = transfer(i, str, i5, bundle, z2, booleanSupplier);
                if (!z2) {
                    this.singleThread = true;
                }
                return fArrTransfer;
            } catch (SynthesisFailure e2) {
                if (!z2) {
                    throw e2;
                }
                release();
                throw e;
            } catch (Unavailable e3) {
                failedAttempt(e3, z2);
                if (Unavailable.access$000(e) == Problem.PAGE_SIZE) {
                    throw e;
                }
                throw e3;
            }
        }
    }

    private void failedAttempt(Unavailable unavailable, boolean z) {
        release();
        this.realtimeFactor = 0.0d;
        this.warmAfter = SystemClock.elapsedRealtime() + 30000;
        SpeechTiming.mark("voicevox_unavailable", "reason=" + Unavailable.access$000(unavailable) + " runtime=" + version(z));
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

    private Messenger connect(boolean z, BooleanSupplier booleanSupplier) throws Unavailable {
        checkCancelled(booleanSupplier);
        Connection connection = this.connection;
        if (connection != null && (connection.compatibility != z || (this.connection.remote == null && this.connection.ready.getCount() == 0))) {
            release();
        }
        try {
            if (this.connection == null) {
                Connection connection2 = new Connection(z);
                if (!this.context.bindService(new Intent(this.context, (Class<?>) (z ? VoiceVoxService.Compatibility.class : VoiceVoxService.class)), connection2, 1)) {
                    throw new Unavailable(Problem.CONNECTION);
                }
                this.connection = connection2;
            }
            long jElapsedRealtime = SystemClock.elapsedRealtime() + 8000;
            while (!this.connection.ready.await(100L, TimeUnit.MILLISECONDS)) {
                checkCancelled(booleanSupplier);
                if (SystemClock.elapsedRealtime() >= jElapsedRealtime) {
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

    private static String version(boolean z) {
        return z ? "1.17.3" : Onnxruntime.LIB_RECOMMENDED_VERSION;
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

        @Override // android.os.ParcelFileDescriptor.AutoCloseInputStream, java.io.FileInputStream, java.io.InputStream
        public int read(byte[] bArr, int i, int i2) throws IOException {
            if (i2 == 0) {
                return 0;
            }
            while (true) {
                VoiceVoxClient.access$200(this.cancelled);
                long jElapsedRealtime = this.limit - SystemClock.elapsedRealtime();
                if (jElapsedRealtime <= 0) {
                    throw new Unavailable(Problem.TIMEOUT);
                }
                try {
                    if (Os.poll(this.poll, (int) Math.min(100L, jElapsedRealtime)) != 0) {
                        return super.read(bArr, i, i2);
                    }
                    continue;
                } catch (ErrnoException e) {
                    if (e.errno != OsConstants.EINTR) {
                        throw e.rethrowAsIOException();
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
