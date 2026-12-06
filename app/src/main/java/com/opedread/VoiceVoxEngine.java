package com.opedread;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.UUID;
import jp.hiroshiba.voicevoxcore.AccelerationMode;
import jp.hiroshiba.voicevoxcore.AudioQuery;
import jp.hiroshiba.voicevoxcore.blocking.Onnxruntime;
import jp.hiroshiba.voicevoxcore.blocking.OpenJtalk;
import jp.hiroshiba.voicevoxcore.blocking.Synthesizer;
import jp.hiroshiba.voicevoxcore.blocking.VoiceModelFile;

/* JADX INFO: loaded from: classes.dex */
final class VoiceVoxEngine {
    static final String INTONATION = "voicevox.intonation";
    static final String PITCH = "voicevox.pitch";
    static final int RATE = 24000;
    private final boolean compatibility;
    private final Context context;
    private UUID loadedModel;
    private VoicePacks.Pack loadedPack;
    private final VoicePacks packs;
    private Synthesizer synthesizer;
    private int threads;

    static final class Tuning {
        static final Tuning STANDARD = new Tuning(0.0f, 1.0f);
        final float intonation;
        final float pitch;

        private Tuning(float f, float f2) {
            this.pitch = f;
            this.intonation = f2;
        }

        static Tuning read(SharedPreferences sharedPreferences) {
            return of(sharedPreferences.getFloat(VoiceVoxEngine.PITCH, 0.0f), sharedPreferences.getFloat(VoiceVoxEngine.INTONATION, 1.0f));
        }

        static Tuning of(float f, float f2) {
            return new Tuning(clamp(f, -0.15f, 0.15f, 0.0f), clamp(f2, 0.0f, 2.0f, 1.0f));
        }

        boolean same(Tuning tuning) {
            return this.pitch == tuning.pitch && this.intonation == tuning.intonation;
        }

        private static float clamp(float f, float f2, float f3, float f4) {
            return Float.isFinite(f) ? Math.max(f2, Math.min(f3, f)) : f4;
        }
    }

    VoiceVoxEngine(Context context, VoicePacks voicePacks, boolean z) {
        this.context = context;
        this.packs = voicePacks;
        this.compatibility = z;
    }

    static final class StartupFailure extends IOException {
        final boolean pageSize;

        StartupFailure(boolean z) {
            super("VOICEVOX 运行库启动失败，请重试或切换语音");
            this.pageSize = z;
        }
    }

    VoiceVoxCatalog.Style prepare(String str, int i) throws IOException {
        if (!this.packs.supportsVoiceVox) {
            throw new IOException("此版本的设备架构无法运行 VOICEVOX");
        }
        VoiceVoxCatalog.Style style = this.packs.voiceVox.style(str);
        VoicePacks.Pack pack = this.packs.voiceVox.dictionary;
        if (style == null || !this.packs.ready(style.pack) || !this.packs.ready(pack)) {
            throw new IOException("请先下载 VOICEVOX 日语字典和角色语音包");
        }
        if (style.pack == this.loadedPack && i == this.threads) {
            SpeechTiming.mark("model_reused", "source=voicevox");
            return style;
        }
        long jNow = SpeechTiming.now();
        try {
            unloadModel();
            if (this.synthesizer == null || this.threads != i) {
                startRuntime(pack, i);
            }
            VoiceModelFile voiceModelFile = new VoiceModelFile(new File(this.packs.path(style.pack), style.pack.entries.get(0).path).getAbsolutePath());
            try {
                this.synthesizer.loadVoiceModel(voiceModelFile).perform();
                this.loadedModel = voiceModelFile.id;
                this.loadedPack = style.pack;
                voiceModelFile.close();
                StringBuilder sb = new StringBuilder("source=voicevox threads=");
                sb.append(this.threads);
                sb.append(" runtime=");
                sb.append(this.compatibility ? "1.17.3" : Onnxruntime.LIB_RECOMMENDED_VERSION);
                SpeechTiming.since("model_load", jNow, sb.toString());
                return style;
            } catch (Throwable th) {
                try {
                    voiceModelFile.close();
                } catch (Throwable th2) {
                    th.addSuppressed(th2);
                }
                throw th;
            }
        } catch (LinkageError | RuntimeException unused) {
            release();
            throw new IOException("VOICEVOX 模型加载失败，请检查已下载的语音包");
        }
    }

    private void startRuntime(VoicePacks.Pack pack, int i) throws StartupFailure {
        try {
            this.synthesizer = Synthesizer.builder(Onnxruntime.loadOnce().filename(VoiceVoxRuntime.library(this.context, this.compatibility).getAbsolutePath()).perform(), new OpenJtalk(this.packs.voiceVox.dictionaryData.directory(this.packs.path(pack)).getAbsolutePath())).accelerationMode(AccelerationMode.CPU).cpuNumThreads(i).build();
            this.threads = i;
        } catch (IOException | LinkageError | RuntimeException e) {
            release();
            throw new StartupFailure(this.compatibility && pageAlignmentFailure(e));
        }
    }

    private static boolean pageAlignmentFailure(Throwable th) {
        while (th != null) {
            String message = th.getMessage();
            if (message != null && message.contains("program alignment") && message.contains("system page size")) {
                return true;
            }
            th = th.getCause();
        }
        return false;
    }

    byte[] render(VoiceVoxCatalog.Style style, String str, float f, String str2, Tuning tuning) throws IOException {
        long jNow = SpeechTiming.now();
        try {
            AudioQuery audioQueryCreateAudioQuery = this.synthesizer.createAudioQuery(str, style.id);
            audioQueryCreateAudioQuery.speedScale = f;
            audioQueryCreateAudioQuery.pitchScale = tuning.pitch;
            audioQueryCreateAudioQuery.intonationScale = tuning.intonation;
            audioQueryCreateAudioQuery.prePhonemeLength = 0.04d;
            audioQueryCreateAudioQuery.postPhonemeLength = 0.08d;
            audioQueryCreateAudioQuery.outputSamplingRate = RATE;
            audioQueryCreateAudioQuery.outputStereo = false;
            SpeechTiming.since("text_preprocess", jNow, "source=voicevox sid=" + style.id + " chars=" + str.length() + " tone=" + str2);
            return this.synthesizer.synthesis(audioQueryCreateAudioQuery, style.id).interrogativeUpspeak(true).perform();
        } catch (LinkageError | RuntimeException unused) {
            throw new IOException("VOICEVOX 无法朗读这一段");
        }
    }

    void release() {
        try {
            unloadModel();
        } catch (LinkageError | RuntimeException unused) {
            Log.w("OpedRead", "VOICEVOX model could not be unloaded");
        } finally {
            this.synthesizer = null;
            this.threads = 0;
        }
    }

    private void unloadModel() {
        UUID uuid = this.loadedModel;
        this.loadedPack = null;
        this.loadedModel = null;
        if (uuid != null) {
            this.synthesizer.unloadVoiceModel(uuid);
        }
    }

    static float[] decodeWave(byte[] bArr) throws IOException {
        ByteBuffer byteBufferOrder = ByteBuffer.wrap(bArr).order(ByteOrder.LITTLE_ENDIAN);
        if (byteBufferOrder.remaining() < 12 || byteBufferOrder.getInt() != 1179011410) {
            throw new IOException("VOICEVOX 音频无效");
        }
        byteBufferOrder.getInt();
        if (byteBufferOrder.getInt() != 1163280727) {
            throw new IOException("VOICEVOX 音频无效");
        }
        boolean z = false;
        while (byteBufferOrder.remaining() >= 8) {
            int i = byteBufferOrder.getInt();
            int i2 = byteBufferOrder.getInt();
            if (i2 < 0 || i2 > byteBufferOrder.remaining()) {
                break;
            }
            int iPosition = byteBufferOrder.position() + i2;
            if (i == 544501094 && i2 >= 16) {
                short s = byteBufferOrder.getShort();
                short s2 = byteBufferOrder.getShort();
                int i3 = byteBufferOrder.getInt();
                byteBufferOrder.getInt();
                z = s == 1 && s2 == 1 && i3 == RATE && byteBufferOrder.getShort() == 2 && byteBufferOrder.getShort() == 16;
            } else if (i == 1635017060 && z && i2 > 0 && (i2 & 1) == 0) {
                int i4 = i2 / 2;
                float[] fArr = new float[i4];
                for (int i5 = 0; i5 < i4; i5++) {
                    fArr[i5] = byteBufferOrder.getShort() / 32768.0f;
                }
                return fArr;
            }
            int i6 = iPosition + (i2 & 1);
            if (i6 > byteBufferOrder.limit()) {
                break;
            }
            byteBufferOrder.position(i6);
        }
        throw new IOException("VOICEVOX 生成的音频格式异常");
    }
}
