package com.opedread;

import android.app.ActivityManager;
import android.content.ComponentCallbacks2;
import android.content.Context;
import android.content.res.Configuration;
import android.os.Build;
import android.os.PowerManager;
import android.os.Process;
import android.util.Log;
import com.ibm.icu.text.Transliterator;
import com.k2fsa.sherpa.onnx.GeneratedAudio;
import com.k2fsa.sherpa.onnx.GenerationConfig;
import com.k2fsa.sherpa.onnx.OfflineTts;
import com.k2fsa.sherpa.onnx.OfflineTtsConfig;
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Locale;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.FutureTask;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import kotlin.jvm.functions.Function1;

final class LocalVoice implements ComponentCallbacks2 {
    private static final int IDLE_SECONDS = 150;
    private static final float KOKORO_SILENCE = 0.62f;
    private static final long PREWARM_RAM_BYTES = 2500000000L;
    private static LocalVoice instance;
    private final Context context;
    private OfflineTts engine;
    private ScheduledFuture<?> expiry;
    private String identity;
    private final ActivityManager memory;
    private FutureTask<Transliterator> normalizerTask;
    private final VoicePacks packs;
    private final PowerManager power;
    private String provider;
    private Transliterator simplifiedChinese;
    private final VoiceVoxClient voiceVox;
    private ScheduledFuture<?> warming;
    private final ScheduledThreadPoolExecutor worker;



    private static boolean needsChineseNormalizer(String source, String languageCode) {
        boolean isMandarin = "zh".equals(languageCode);
        return !isMandarin ? isMandarin : "kokoro-multi-int8".equals(source);
    }

    @Override
    public void onConfigurationChanged(Configuration configuration) {
    }

    void retainWarmEngine() {
        renewExpiry();
    }

    synchronized void warmOpening(Runnable runnable) {
        cancelWarm();
        if (mayPreload()) {
            this.warming = this.worker.schedule(runnable, 70L, TimeUnit.MILLISECONDS);
        }
    }

    static Thread inferenceThread(Runnable runnable) {
        return new Thread(runnable, "OpedRead inference");
    }

    static synchronized LocalVoice get(Context context) {
        if (instance == null) {
            instance = new LocalVoice(context.getApplicationContext());
        }
        return instance;
    }

    static boolean isLocal(String source) {
        return "kokoro-multi-int8".equals(source) || "supertonic3-int8".equals(source) || Synthesis.VOICEVOX.equals(source);
    }

    private LocalVoice(Context context) {
        ScheduledThreadPoolExecutor scheduledThreadPoolExecutor = new ScheduledThreadPoolExecutor(1, LocalVoice::inferenceThread);
        this.worker = scheduledThreadPoolExecutor;
        this.identity = "";
        this.context = context;
        this.memory = (ActivityManager) context.getSystemService(ActivityManager.class);
        this.power = (PowerManager) context.getSystemService(PowerManager.class);
        this.packs = VoicePacks.get(context);
        this.voiceVox = new VoiceVoxClient(context);
        scheduledThreadPoolExecutor.setRemoveOnCancelPolicy(true);
        context.registerComponentCallbacks(this);
    }

    boolean resourceConstrained() {
        return this.memory.isLowRamDevice() || this.power.isPowerSaveMode() || underThermalPressure();
    }

    private boolean underThermalPressure() {
        return Build.VERSION.SDK_INT >= 29 && this.power.getCurrentThermalStatus() >= 2;
    }

    private boolean mayPreload() {
        if (resourceConstrained()) {
            return false;
        }
        ActivityManager.MemoryInfo memoryInfo = new ActivityManager.MemoryInfo();
        this.memory.getMemoryInfo(memoryInfo);
        return !memoryInfo.lowMemory && memoryInfo.totalMem >= PREWARM_RAM_BYTES && memoryInfo.availMem > Math.max(720000000L, memoryInfo.threshold * 2);
    }

    synchronized void warm(String source, String languageTag, String voice) {
        cancelWarm();
        if (isLocal(source) && mayPreload()) {
            this.warming = this.worker.schedule(() -> warmModel(source, languageTag, voice), 230L, TimeUnit.MILLISECONDS);
        }
    }

    void warmModel(String source, String languageTag, String voice) {
        try {
            if (mayPreload()) {
                try {
                    boolean normalizeChinese = needsChineseNormalizer(source, languageCode(languageTag));
                    if (normalizeChinese) {
                        warmNormalizer();
                    }
                    synchronized (this.packs.modelFiles) {
                        if (Synthesis.VOICEVOX.equals(source)) {
                            if (this.engine != null) {
                                releaseEngine();
                            }
                            this.voiceVox.warm(voice, inferenceThreads());
                        } else {
                            load(source, languageTag);
                        }
                    }
                    if (normalizeChinese) {
                        prepareNormalizer();
                    }
                    renewExpiry();
                } catch (IOException | LinkageError | RuntimeException e) {
                    Log.w("OpedRead", "Narration prewarm", e);
                    renewExpiry();
                }
            }
        } catch (Throwable th) {
            renewExpiry();
            throw th;
        }
    }

    synchronized void cancelWarm() {
        ScheduledFuture<?> scheduledFuture = this.warming;
        if (scheduledFuture != null) {
            scheduledFuture.cancel(false);
            this.warming = null;
        }
    }

    synchronized Future<?> run(Runnable runnable) {
        cancelWarm();
        ScheduledFuture<?> scheduledFuture = this.expiry;
        if (scheduledFuture != null) {
            scheduledFuture.cancel(false);
        }
        return this.worker.schedule(() -> runInference(runnable), 0L, TimeUnit.MILLISECONDS);
    }

    void runInference(Runnable runnable) {
        Process.setThreadPriority(0);
        try {
            runnable.run();
        } finally {
            renewExpiry();
        }
    }

    private synchronized void renewExpiry() {
        ScheduledFuture<?> scheduledFuture = this.expiry;
        if (scheduledFuture != null) {
            scheduledFuture.cancel(false);
        }
        this.expiry = this.worker.schedule(() -> this.release(), resourceConstrained() ? 40L : 150L, TimeUnit.SECONDS);
    }

    @Override
    public void onTrimMemory(int level) {
        if (level == 20) {
            cancelWarm();
        } else if (level >= 10) {
            discardingWhenIdle();
        }
    }

    @Override
    public void onLowMemory() {
        discardingWhenIdle();
    }

    private synchronized void discardingWhenIdle() {
        cancelWarm();
        ScheduledFuture<?> scheduledFuture = this.expiry;
        if (scheduledFuture != null) {
            scheduledFuture.cancel(false);
        }
        this.expiry = this.worker.schedule(() -> this.release(), 0L, TimeUnit.MILLISECONDS);
    }

    void packRemoved(String packId) {
        this.worker.execute(() -> unloadRemovedPack(packId));
    }

    void unloadRemovedPack(String packId) {
        if (VoiceVoxCatalog.isPack(packId)) {
            this.voiceVox.release();
            return;
        }
        if (this.identity.startsWith(packId + ":")) {
            release();
        }
    }

    double voiceVoxRealtimeFactor() {
        return this.voiceVox.realtimeFactor();
    }

    static final class Clip {
        final short[] pcm;
        final int sampleRate;
        final NarrationText.Section section;
        final int speechEndFrame;

        Clip(NarrationText.Section section, short[] sArr, int sampleRate, int speechEndFrame) {
            this.section = section;
            this.pcm = sArr;
            this.sampleRate = sampleRate;
            this.speechEndFrame = speechEndFrame;
        }

        long durationMs() {
            return (((long) this.pcm.length) * 1000) / ((long) this.sampleRate);
        }
    }

    Clip render(String source, String voice, String languageTag, float speed, NarrationText.Section section, VoiceVoxEngine.Tuning tuning, BooleanSupplier booleanSupplier) throws IOException {
        VoicePacks packsSnapshot = this.packs;
        synchronized (packsSnapshot.modelFiles) {
            Clip clipTake = LocalOpening.take(packsSnapshot, source, voice, languageTag, speed, section);
            if (clipTake != null) {
                checkCancellation(booleanSupplier);
                return clipTake;
            }
            if (Synthesis.VOICEVOX.equals(source)) {
                checkCancellation(booleanSupplier);
                if (this.engine != null) {
                    releaseEngine();
                }
                float[] samples = this.voiceVox.render(voice, inferenceThreads(), section, speed, tuning, booleanSupplier);
                checkCancellation(booleanSupplier);
                return toPcm(samples, 24000, section);
            }
            return renderLocked(source, voice, languageTag, speed, section, booleanSupplier);
        }
    }

    private int inferenceThreads() {
        int availableCores = Runtime.getRuntime().availableProcessors();
        if (resourceConstrained() || availableCores < 4) {
            return 1;
        }
        return Math.min(3, Math.max(2, availableCores / 2));
    }

    private Clip renderLocked(String source, String voice, String languageTag, float f, NarrationText.Section section, BooleanSupplier booleanSupplier) throws IOException {
        checkCancellation(booleanSupplier);
        String strLanguageCode = languageCode(languageTag);
        boolean normalizeChinese = needsChineseNormalizer(source, strLanguageCode);
        if (normalizeChinese) {
            warmNormalizer();
        }
        OfflineTts offlineTtsLoad = load(source, languageTag);
        checkCancellation(booleanSupplier);
        long normalizeStartedAt = SpeechTiming.now();
        GenerationConfig generationConfig = new GenerationConfig();
        generationConfig.setSpeed(section.speed(f));
        generationConfig.setSid(Math.max(0, Math.min(Integer.parseInt(voice), offlineTtsLoad.numSpeakers() - 1)));
        generationConfig.setSilenceScale(silenceScale(source));
        if ("supertonic3-int8".equals(source)) {
            generationConfig.setNumSteps(5);
            generationConfig.setExtra(Collections.singletonMap("lang", strLanguageCode));
        }
        String words = section.chunk.words;
        if (normalizeChinese) {
            prepareNormalizer();
            words = this.simplifiedChinese.transliterate(words);
        }
        SpeechTiming.since("text_preprocess", normalizeStartedAt, "chars=" + words.length() + " tone=" + section.tone + " sid=" + generationConfig.getSid());
        checkCancellation(booleanSupplier);
        long generateStartedAt = SpeechTiming.now();
        GeneratedAudio generatedAudioGenerateWithConfigAndCallback = offlineTtsLoad.generateWithConfigAndCallback(words, generationConfig, new StopAtBoundary(booleanSupplier));
        float[] samples = generatedAudioGenerateWithConfigAndCallback.getSamples();
        int sampleRate = generatedAudioGenerateWithConfigAndCallback.getSampleRate();
        SpeechTiming.since("native_infer", generateStartedAt, "chars=" + words.length() + " rate=" + sampleRate + " frames=" + samples.length + " cancelled=" + booleanSupplier.getAsBoolean());
        checkCancellation(booleanSupplier);
        if (samples.length == 0 || sampleRate < 8000) {
            throw new IOException("这一段没有生成声音");
        }
        long pcmStartedAt = SpeechTiming.now();
        Clip pcm = toPcm(samples, sampleRate, section);
        SpeechTiming.since("pcm_prepare", pcmStartedAt, "frames=" + pcm.pcm.length + " pause_ms=" + section.pauseMs);
        return pcm;
    }

    private static void checkCancellation(BooleanSupplier booleanSupplier) {
        if (booleanSupplier.getAsBoolean()) {
            throw new CancellationException();
        }
    }

    public static final class StopAtBoundary implements Function1<float[], Integer> {
        private final BooleanSupplier cancelled;

        StopAtBoundary(BooleanSupplier cancelled) {
            this.cancelled = cancelled;
        }

        @Override
        public Integer invoke(float[] samples) {
            return cancelled.getAsBoolean() ? 0 : 1;
        }
    }

    private OfflineTts load(String source, String languageTag) throws IOException {
        VoicePacks.Pack packFind = this.packs.find(source);
        String strLanguageCode = languageCode(languageTag);
        if (!this.packs.ready(packFind)) {
            throw new IOException("请先下载选中的语音包");
        }
        if (!packFind.languages.contains(strLanguageCode)) {
            throw new IOException("此语音包不支持当前语言");
        }
        StringBuilder keyBuilder = new StringBuilder();
        keyBuilder.append(source);
        keyBuilder.append(":");
        keyBuilder.append(packFind.revision);
        keyBuilder.append(":");
        keyBuilder.append("kokoro-multi-int8".equals(source) ? strLanguageCode : "multi");
        String engineKey = keyBuilder.toString();
        if (this.engine != null && this.identity.equals(engineKey)) {
            SpeechTiming.mark("model_reused", "source=" + source);
            return this.engine;
        }
        releaseEngine();
        long loadStartedAt = SpeechTiming.now();
        File packDirectory = this.packs.path(packFind);
        OfflineTtsModelConfig offlineTtsModelConfig = new OfflineTtsModelConfig();
        int threads = inferenceThreads();
        offlineTtsModelConfig.setNumThreads(threads);
        offlineTtsModelConfig.setProvider(cpuProvider());
        OfflineTtsConfig offlineTtsConfig = new OfflineTtsConfig();
        offlineTtsConfig.setModel(offlineTtsModelConfig);
        offlineTtsConfig.setMaxNumSentences(1);
        offlineTtsConfig.setSilenceScale(silenceScale(source));
        if ("kokoro-multi-int8".equals(source)) {
            offlineTtsModelConfig.getKokoro().setModel(path(packDirectory, "model.int8.onnx"));
            offlineTtsModelConfig.getKokoro().setTokens(path(packDirectory, "tokens.txt"));
            offlineTtsModelConfig.getKokoro().setVoices(path(packDirectory, "voices.bin"));
            offlineTtsModelConfig.getKokoro().setDataDir(path(packDirectory, "espeak-ng-data"));
            offlineTtsModelConfig.getKokoro().setLexicon(path(packDirectory, "lexicon-us-en.txt") + "," + path(packDirectory, "lexicon-zh.txt"));
            if (strLanguageCode.equals("zh")) {
                offlineTtsConfig.setRuleFsts(path(packDirectory, "date-zh.fst") + "," + path(packDirectory, "number-zh.fst") + "," + path(packDirectory, "phone-zh.fst"));
            }
        } else if ("supertonic3-int8".equals(source)) {
            offlineTtsModelConfig.getSupertonic().setDurationPredictor(path(packDirectory, "duration_predictor.int8.onnx"));
            offlineTtsModelConfig.getSupertonic().setTextEncoder(path(packDirectory, "text_encoder.int8.onnx"));
            offlineTtsModelConfig.getSupertonic().setVectorEstimator(path(packDirectory, "vector_estimator.int8.onnx"));
            offlineTtsModelConfig.getSupertonic().setVocoder(path(packDirectory, "vocoder.int8.onnx"));
            offlineTtsModelConfig.getSupertonic().setTtsJson(path(packDirectory, "tts.json"));
            offlineTtsModelConfig.getSupertonic().setUnicodeIndexer(path(packDirectory, "unicode_indexer.bin"));
            offlineTtsModelConfig.getSupertonic().setVoiceStyle(path(packDirectory, "voice.bin"));
        }
        this.engine = new OfflineTts(null, offlineTtsConfig);
        this.identity = engineKey;
        SpeechTiming.since("model_load", loadStartedAt, "source=" + source + " threads=" + threads + " speakers=" + this.engine.numSpeakers());
        return this.engine;
    }

    private String cpuProvider() {
        String providerName = this.provider;
        if (providerName != null) {
            return providerName;
        }
        File file = new File(this.context.getCacheDir(), "narration-onnx.conf");
        try {
            BookStore.write(file, "SessionConfig.session.intra_op.allow_spinning=0\nSessionConfig.session.inter_op.allow_spinning=0\n".getBytes(StandardCharsets.UTF_8));
            this.provider = "cpu:" + file.getAbsolutePath();
        } catch (IOException e) {
            this.provider = "cpu";
            Log.w("OpedRead", "Unable to apply narration CPU options", e);
        }
        return this.provider;
    }

    private void release() {
        releaseEngine();
        this.simplifiedChinese = null;
        FutureTask<Transliterator> futureTask = this.normalizerTask;
        if (futureTask != null) {
            futureTask.cancel(false);
            this.normalizerTask = null;
        }
    }

    private void releaseEngine() {
        LocalOpening.clear();
        OfflineTts offlineTts = this.engine;
        if (offlineTts != null) {
            offlineTts.release();
            this.engine = null;
            SpeechTiming.mark("model_released", "");
        }
        this.voiceVox.release();
        this.identity = "";
    }

    private void warmNormalizer() {
        if (this.simplifiedChinese == null && this.normalizerTask == null && !resourceConstrained()) {
            this.normalizerTask = new FutureTask<>(() -> newNormalizer());
            BookStore.IO.execute(this.normalizerTask);
        }
    }

    private void prepareNormalizer() {
        if (this.simplifiedChinese != null) {
            return;
        }
        FutureTask<Transliterator> futureTask = this.normalizerTask;
        if (futureTask == null) {
            this.simplifiedChinese = newNormalizer();
            return;
        }
        futureTask.run();
        try {
            this.simplifiedChinese = futureTask.get();
            this.normalizerTask = null;
        } catch (InterruptedException unused) {
            Thread.currentThread().interrupt();
            throw new CancellationException();
        } catch (ExecutionException e) {
            this.normalizerTask = null;
            throw new IllegalStateException("无法加载中文文本转换", e.getCause());
        }
    }

    private static Transliterator newNormalizer() {
        long loadStartedAt = SpeechTiming.now();
        Transliterator transliterator = Transliterator.getInstance("Traditional-Simplified");
        SpeechTiming.since("normalizer_init", loadStartedAt, "lang=zh");
        return transliterator;
    }

    private static String languageCode(String languageTag) {
        return Locale.forLanguageTag(languageTag).getLanguage();
    }

    private static float silenceScale(String source) {
        if ("kokoro-multi-int8".equals(source)) {
            return KOKORO_SILENCE;
        }
        return 1.0f;
    }

    private static String path(File file, String relativePath) {
        return new File(file, relativePath).getAbsolutePath();
    }

    private static Clip toPcm(float[] samples, int sampleRate, NarrationText.Section section) {
        int leadingScanLimit = Math.min(samples.length / 4, sampleRate * 220 / 1000);
        int leadingQuietFrames = 0;
        while (leadingQuietFrames < leadingScanLimit && Math.abs(samples[leadingQuietFrames]) < 0.00165f) {
            leadingQuietFrames++;
        }
        int firstFrame = Math.max(0, leadingQuietFrames - ((sampleRate * 26) / 1000));
        int speechEnd = samples.length;
        int trailingScanLimit = Math.max(firstFrame, samples.length - ((sampleRate * 760) / 1000));
        while (speechEnd > trailingScanLimit && Math.abs(samples[speechEnd - 1]) < 0.00165f) {
            speechEnd--;
        }
        int retainedTailMs = Math.max(section.pauseMs + 110, 210);
        int copyEnd = Math.min(samples.length, speechEnd + retainedTailMs * sampleRate / 1000);
        int paddedEnd = Math.max(copyEnd, speechEnd + section.pauseMs * sampleRate / 1000);
        short[] pcm = new short[paddedEnd - firstFrame];
        for (int frame = firstFrame; frame < copyEnd; frame++) {
            pcm[frame - firstFrame] = (short) (Math.max(-1.0f, Math.min(1.0f, samples[frame])) * 32767.0f);
        }
        return new Clip(section, pcm, sampleRate, Math.max(0, speechEnd - firstFrame));
    }
}
