package com.opedread;

import android.app.Service;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Message;
import android.os.Messenger;
import android.os.ParcelFileDescriptor;
import android.os.Process;
import android.system.ErrnoException;
import android.system.Os;
import android.system.OsConstants;
import android.system.StructPollfd;
import java.io.BufferedOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Objects;

/* JADX INFO: loaded from: classes.dex */
public class VoiceVoxService extends Service {
    static final int FAILED = 1;
    static final int OK = 0;
    static final int PAGE_COMPATIBILITY_REQUIRED = 3;
    static final String PIPE = "pipe";
    static final int RENDER = 2;
    static final int STARTUP_FAILED = 2;
    static final int WARM = 1;
    private VoiceVoxEngine engine;
    private Messenger messenger;
    private HandlerThread thread;
    private Handler worker;

    public static final class Compatibility extends VoiceVoxService {
        @Override // com.opedread.VoiceVoxService
        boolean compatibility() {
            return true;
        }
    }

    boolean compatibility() {
        return false;
    }

    @Override // android.app.Service
    public void onCreate() {
        super.onCreate();
        this.engine = new VoiceVoxEngine(this, VoicePacks.get(this), compatibility());
        HandlerThread handlerThread = new HandlerThread("VOICEVOX synthesis");
        this.thread = handlerThread;
        handlerThread.start();
        this.worker = new Handler(this.thread.getLooper(), this::handle);
        this.messenger = new Messenger(this.worker);
    }

    @Override // android.app.Service
    public IBinder onBind(Intent intent) {
        return this.messenger.getBinder();
    }

    @Override // android.app.Service
    public void onDestroy() {
        Handler handler = this.worker;
        VoiceVoxEngine voiceVoxEngine = this.engine;
        Objects.requireNonNull(voiceVoxEngine);
        handler.post(voiceVoxEngine::release);
        this.thread.quitSafely();
        super.onDestroy();
    }

    private boolean handle(Message message) {
        if (message.sendingUid != Process.myUid()) {
            return true;
        }
        Bundle data = message.getData();
        ParcelFileDescriptor pipe = data.getParcelable(PIPE);
        if (pipe == null) {
            return true;
        }
        try (DataOutputStream reply = new DataOutputStream(
                new BufferedOutputStream(new ParcelFileDescriptor.AutoCloseOutputStream(pipe)))) {
            if (abandoned(pipe)) {
                return true;
            }
            byte[] wave = null;
            long started = 0;
            try {
                VoiceVoxCatalog.Style style = engine.prepare(data.getString("voice"), data.getInt("threads"));
                if (message.what == RENDER && !abandoned(pipe)) {
                    started = SpeechTiming.now();
                    wave = engine.render(style, data.getString("words"), data.getFloat("speed"),
                            data.getString("tone"), VoiceVoxEngine.Tuning.of(data.getFloat("pitch"),
                            data.getFloat("intonation")));
                }
            } catch (VoiceVoxEngine.StartupFailure failure) {
                reply.writeByte(failure.pageSize ? PAGE_COMPATIBILITY_REQUIRED : STARTUP_FAILED);
                return true;
            } catch (IOException failure) {
                reply.writeByte(FAILED);
                reply.writeUTF(failure.getMessage() == null ? "VOICEVOX 朗读失败" : failure.getMessage());
                return true;
            }
            reply.writeByte(OK);
            if (wave != null) {
                reply.writeLong(started);
                reply.writeInt(wave.length);
                reply.write(wave);
            }
        } catch (IOException ignored) {
            // Cancellation closes the reply pipe while the worker may still be running.
        }
        return true;
    }

    private static boolean abandoned(ParcelFileDescriptor parcelFileDescriptor) throws IOException {
        StructPollfd structPollfd = new StructPollfd();
        structPollfd.fd = parcelFileDescriptor.getFileDescriptor();
        try {
            Os.poll(new StructPollfd[]{structPollfd}, 0);
            return (structPollfd.revents & (OsConstants.POLLERR | OsConstants.POLLHUP)) != 0;
        } catch (ErrnoException e) {
            if (e.errno == OsConstants.EINTR) {
                return false;
            }
            throw e.rethrowAsIOException();
        }
    }
}
