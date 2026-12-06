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

        private Tuning(float pitch, float intonation) {
            this.pitch = pitch;
            this.intonation = intonation;
        }

        static Tuning read(SharedPreferences sharedPreferences) {
            return of(sharedPreferences.getFloat(VoiceVoxEngine.PITCH, 0.0f), sharedPreferences.getFloat(VoiceVoxEngine.INTONATION, 1.0f));
        }

        static Tuning of(float pitch, float intonation) {
            return new Tuning(clamp(pitch, -0.15f, 0.15f, 0.0f), clamp(intonation, 0.0f, 2.0f, 1.0f));
        }

        boolean same(Tuning tuning) {
            return this.pitch == tuning.pitch && this.intonation == tuning.intonation;
        }

        private static float clamp(float value, float min, float max, float defaultValue) {
            return Float.isFinite(value) ? Math.max(min, Math.min(max, value)) : defaultValue;
        }
    }

    VoiceVoxEngine(Context context, VoicePacks packs, boolean compatibility) {
        this.context = context;
        this.packs = packs;
        this.compatibility = compatibility;
    }

    static final class StartupFailure extends IOException {
        final boolean pageSize;

        StartupFailure(boolean pageSize) {
            super("VOICEVOX 运行库启动失败，请重试或切换语音");
            this.pageSize = pageSize;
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
        long startedAt = SpeechTiming.now();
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
                StringBuilder textBuilder = new StringBuilder("source=voicevox threads=");
                textBuilder.append(this.threads);
                textBuilder.append(" runtime=");
                textBuilder.append(this.compatibility ? "1.17.3" : Onnxruntime.LIB_RECOMMENDED_VERSION);
                SpeechTiming.since("model_load", startedAt, textBuilder.toString());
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

    private void startRuntime(VoicePacks.Pack pack, int threads) throws StartupFailure {
        try {
            this.synthesizer = Synthesizer.builder(Onnxruntime.loadOnce().filename(VoiceVoxRuntime.library(this.context, this.compatibility).getAbsolutePath()).perform(), new OpenJtalk(this.packs.voiceVox.dictionaryData.directory(this.packs.path(pack)).getAbsolutePath())).accelerationMode(AccelerationMode.CPU).cpuNumThreads(threads).build();
            this.threads = threads;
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
        long startedAt = SpeechTiming.now();
        try {
            AudioQuery audioQueryCreateAudioQuery = this.synthesizer.createAudioQuery(str, style.id);
            audioQueryCreateAudioQuery.speedScale = f;
            audioQueryCreateAudioQuery.pitchScale = tuning.pitch;
            audioQueryCreateAudioQuery.intonationScale = tuning.intonation;
            audioQueryCreateAudioQuery.prePhonemeLength = 0.04d;
            audioQueryCreateAudioQuery.postPhonemeLength = 0.08d;
            audioQueryCreateAudioQuery.outputSamplingRate = RATE;
            audioQueryCreateAudioQuery.outputStereo = false;
            SpeechTiming.since("text_preprocess", startedAt, "source=voicevox sid=" + style.id + " chars=" + str.length() + " tone=" + str2);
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

    static float[] decodeWave(byte[] bytes) throws IOException {
        // RIFF chunk names are read as four little-endian bytes.
        final int riff = 0x46464952;
        final int wave = 0x45564157;
        final int format = 0x20746D66;
        final int data = 0x61746164;
        ByteBuffer input = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        if (input.remaining() < 12 || input.getInt() != riff) {
            throw new IOException("VOICEVOX 音频无效");
        }
        input.getInt();
        if (input.getInt() != wave) {
            throw new IOException("VOICEVOX 音频无效");
        }
        boolean monoPcm16 = false;
        while (input.remaining() >= 8) {
            int chunkType = input.getInt();
            int chunkSize = input.getInt();
            if (chunkSize < 0 || chunkSize > input.remaining()) {
                break;
            }
            int nextChunk = input.position() + chunkSize + (chunkSize & 1);
            if (chunkType == format && chunkSize >= 16) {
                short encoding = input.getShort();
                short channels = input.getShort();
                int sampleRate = input.getInt();
                input.getInt(); // Byte rate
                short bytesPerFrame = input.getShort();
                short bitsPerSample = input.getShort();
                monoPcm16 = encoding == 1 && channels == 1 && sampleRate == RATE
                        && bytesPerFrame == 2 && bitsPerSample == 16;
            } else if (chunkType == data && monoPcm16 && chunkSize > 0 && (chunkSize & 1) == 0) {
                float[] samples = new float[chunkSize / Short.BYTES];
                for (int index = 0; index < samples.length; index++) {
                    samples[index] = input.getShort() / 32768.0f;
                }
                return samples;
            }
            if (nextChunk > input.limit()) {
                break;
            }
            input.position(nextChunk);
        }
        throw new IOException("VOICEVOX 生成的音频格式异常");
    }
}
