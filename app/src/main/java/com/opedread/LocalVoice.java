package com.opedread;

import android.app.ActivityManager;
import android.content.ComponentCallbacks2;
import android.content.Context;
import android.content.res.Configuration;
import android.os.Build;
import android.os.PowerManager;
import android.os.Process;
import android.util.Log;
import com.ibm.icu.lang.UCharacter;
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

/* JADX INFO: loaded from: classes.dex */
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

    public static /* synthetic */ void $r8$lambda$6f9lufhrLGItH2F5RVdphrFq5wM(LocalVoice localVoice) {
        localVoice.release();
    }

    public static /* synthetic */ Transliterator $r8$lambda$oE8dDsCOhRoKhHEIUTw3Phk87WI() {
        return newNormalizer();
    }

    private static boolean needsChineseNormalizer(String str, String str2) {
        boolean zEquals = "zh".equals(str2);
        return !zEquals ? zEquals : "kokoro-multi-int8".equals(str);
    }

    @Override // android.content.ComponentCallbacks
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

    static boolean isLocal(String str) {
        return "kokoro-multi-int8".equals(str) || "supertonic3-int8".equals(str) || "voicevox".equals(str);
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

    synchronized void warm(String str, String str2, String str3) {
        cancelWarm();
        if (isLocal(str) && mayPreload()) {
            this.warming = this.worker.schedule(() -> warmModel(str, str2, str3), 230L, TimeUnit.MILLISECONDS);
        }
    }

    void warmModel(String str, String str2, String str3) {
        try {
            if (mayPreload()) {
                try {
                    boolean zNeedsChineseNormalizer = needsChineseNormalizer(str, languageCode(str2));
                    if (zNeedsChineseNormalizer) {
                        warmNormalizer();
                    }
                    synchronized (this.packs.modelFiles) {
                        if ("voicevox".equals(str)) {
                            if (this.engine != null) {
                                releaseEngine();
                            }
                            this.voiceVox.warm(str3, inferenceThreads());
                        } else {
                            load(str, str2);
                        }
                    }
                    if (zNeedsChineseNormalizer) {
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
        this.expiry = this.worker.schedule(new LocalVoice$$ExternalSyntheticLambda0(this), resourceConstrained() ? 40L : 150L, TimeUnit.SECONDS);
    }

    @Override // android.content.ComponentCallbacks2
    public void onTrimMemory(int i) {
        if (i == 20) {
            cancelWarm();
        } else if (i >= 10) {
            discardingWhenIdle();
        }
    }

    @Override // android.content.ComponentCallbacks
    public void onLowMemory() {
        discardingWhenIdle();
    }

    private synchronized void discardingWhenIdle() {
        cancelWarm();
        ScheduledFuture<?> scheduledFuture = this.expiry;
        if (scheduledFuture != null) {
            scheduledFuture.cancel(false);
        }
        this.expiry = this.worker.schedule(new LocalVoice$$ExternalSyntheticLambda0(this), 0L, TimeUnit.MILLISECONDS);
    }

    void packRemoved(String str) {
        this.worker.execute(() -> unloadRemovedPack(str));
    }

    void unloadRemovedPack(String str) {
        if (VoiceVoxCatalog.isPack(str)) {
            this.voiceVox.release();
            return;
        }
        if (this.identity.startsWith(str + ":")) {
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

        Clip(NarrationText.Section section, short[] sArr, int i, int i2) {
            this.section = section;
            this.pcm = sArr;
            this.sampleRate = i;
            this.speechEndFrame = i2;
        }

        long durationMs() {
            return (((long) this.pcm.length) * 1000) / ((long) this.sampleRate);
        }
    }

    Clip render(String str, String str2, String str3, float f, NarrationText.Section section, VoiceVoxEngine.Tuning tuning, BooleanSupplier booleanSupplier) throws IOException {
        VoicePacks voicePacks = this.packs;
        synchronized (voicePacks.modelFiles) {
            Clip clipTake = LocalOpening.take(voicePacks, str, str2, str3, f, section);
            if (clipTake != null) {
                checkCancellation(booleanSupplier);
                return clipTake;
            }
            if ("voicevox".equals(str)) {
                checkCancellation(booleanSupplier);
                if (this.engine != null) {
                    releaseEngine();
                }
                float[] fArrRender = this.voiceVox.render(str2, inferenceThreads(), section, f, tuning, booleanSupplier);
                checkCancellation(booleanSupplier);
                return toPcm(fArrRender, 24000, section);
            }
            return renderLocked(str, str2, str3, f, section, booleanSupplier);
        }
    }

    private int inferenceThreads() {
        int iAvailableProcessors = Runtime.getRuntime().availableProcessors();
        if (resourceConstrained() || iAvailableProcessors < 4) {
            return 1;
        }
        return Math.min(3, Math.max(2, iAvailableProcessors / 2));
    }

    private Clip renderLocked(String str, String str2, String str3, float f, NarrationText.Section section, BooleanSupplier booleanSupplier) throws IOException {
        checkCancellation(booleanSupplier);
        String strLanguageCode = languageCode(str3);
        boolean zNeedsChineseNormalizer = needsChineseNormalizer(str, strLanguageCode);
        if (zNeedsChineseNormalizer) {
            warmNormalizer();
        }
        OfflineTts offlineTtsLoad = load(str, str3);
        checkCancellation(booleanSupplier);
        long jNow = SpeechTiming.now();
        GenerationConfig generationConfig = new GenerationConfig();
        generationConfig.setSpeed(section.speed(f));
        generationConfig.setSid(Math.max(0, Math.min(Integer.parseInt(str2), offlineTtsLoad.numSpeakers() - 1)));
        generationConfig.setSilenceScale(silenceScale(str));
        if ("supertonic3-int8".equals(str)) {
            generationConfig.setNumSteps(5);
            generationConfig.setExtra(Collections.singletonMap("lang", strLanguageCode));
        }
        String strTransliterate = section.chunk.words;
        if (zNeedsChineseNormalizer) {
            prepareNormalizer();
            strTransliterate = this.simplifiedChinese.transliterate(strTransliterate);
        }
        SpeechTiming.since("text_preprocess", jNow, "chars=" + strTransliterate.length() + " tone=" + section.tone + " sid=" + generationConfig.getSid());
        checkCancellation(booleanSupplier);
        long jNow2 = SpeechTiming.now();
        GeneratedAudio generatedAudioGenerateWithConfigAndCallback = offlineTtsLoad.generateWithConfigAndCallback(strTransliterate, generationConfig, new StopAtBoundary(booleanSupplier));
        float[] samples = generatedAudioGenerateWithConfigAndCallback.getSamples();
        int sampleRate = generatedAudioGenerateWithConfigAndCallback.getSampleRate();
        SpeechTiming.since("native_infer", jNow2, "chars=" + strTransliterate.length() + " rate=" + sampleRate + " frames=" + samples.length + " cancelled=" + booleanSupplier.getAsBoolean());
        checkCancellation(booleanSupplier);
        if (samples.length == 0 || sampleRate < 8000) {
            throw new IOException("这一段没有生成声音");
        }
        long jNow3 = SpeechTiming.now();
        Clip pcm = toPcm(samples, sampleRate, section);
        SpeechTiming.since("pcm_prepare", jNow3, "frames=" + pcm.pcm.length + " pause_ms=" + section.pauseMs);
        return pcm;
    }

    private static void checkCancellation(BooleanSupplier booleanSupplier) {
        if (booleanSupplier.getAsBoolean()) {
            throw new CancellationException();
        }
    }

    public static final class StopAtBoundary implements Function1<float[], Integer> {
        private final BooleanSupplier cancelled;

        @Override // kotlin.jvm.functions.Function1
        public /* bridge */ /* synthetic */ Integer invoke(float[] fArr) {
            return invoke2(fArr);
        }

        StopAtBoundary(BooleanSupplier booleanSupplier) {
            this.cancelled = booleanSupplier;
        }

        /* JADX INFO: renamed from: invoke, reason: avoid collision after fix types in other method */
        public Integer invoke2(float[] fArr) {
            return Integer.valueOf(!this.cancelled.getAsBoolean() ? 1 : 0);
        }
    }

    private OfflineTts load(String str, String str2) throws IOException {
        VoicePacks.Pack packFind = this.packs.find(str);
        String strLanguageCode = languageCode(str2);
        if (!this.packs.ready(packFind)) {
            throw new IOException("请先下载选中的语音包");
        }
        if (!packFind.languages.contains(strLanguageCode)) {
            throw new IOException("此语音包不支持当前语言");
        }
        StringBuilder sb = new StringBuilder();
        sb.append(str);
        sb.append(":");
        sb.append(packFind.revision);
        sb.append(":");
        sb.append("kokoro-multi-int8".equals(str) ? strLanguageCode : "multi");
        String string = sb.toString();
        if (this.engine != null && this.identity.equals(string)) {
            SpeechTiming.mark("model_reused", "source=" + str);
            return this.engine;
        }
        releaseEngine();
        long jNow = SpeechTiming.now();
        File filePath = this.packs.path(packFind);
        OfflineTtsModelConfig offlineTtsModelConfig = new OfflineTtsModelConfig();
        int iInferenceThreads = inferenceThreads();
        offlineTtsModelConfig.setNumThreads(iInferenceThreads);
        offlineTtsModelConfig.setProvider(cpuProvider());
        OfflineTtsConfig offlineTtsConfig = new OfflineTtsConfig();
        offlineTtsConfig.setModel(offlineTtsModelConfig);
        offlineTtsConfig.setMaxNumSentences(1);
        offlineTtsConfig.setSilenceScale(silenceScale(str));
        if ("kokoro-multi-int8".equals(str)) {
            offlineTtsModelConfig.getKokoro().setModel(path(filePath, "model.int8.onnx"));
            offlineTtsModelConfig.getKokoro().setTokens(path(filePath, "tokens.txt"));
            offlineTtsModelConfig.getKokoro().setVoices(path(filePath, "voices.bin"));
            offlineTtsModelConfig.getKokoro().setDataDir(path(filePath, "espeak-ng-data"));
            offlineTtsModelConfig.getKokoro().setLexicon(path(filePath, "lexicon-us-en.txt") + "," + path(filePath, "lexicon-zh.txt"));
            if (strLanguageCode.equals("zh")) {
                offlineTtsConfig.setRuleFsts(path(filePath, "date-zh.fst") + "," + path(filePath, "number-zh.fst") + "," + path(filePath, "phone-zh.fst"));
            }
        } else if ("supertonic3-int8".equals(str)) {
            offlineTtsModelConfig.getSupertonic().setDurationPredictor(path(filePath, "duration_predictor.int8.onnx"));
            offlineTtsModelConfig.getSupertonic().setTextEncoder(path(filePath, "text_encoder.int8.onnx"));
            offlineTtsModelConfig.getSupertonic().setVectorEstimator(path(filePath, "vector_estimator.int8.onnx"));
            offlineTtsModelConfig.getSupertonic().setVocoder(path(filePath, "vocoder.int8.onnx"));
            offlineTtsModelConfig.getSupertonic().setTtsJson(path(filePath, "tts.json"));
            offlineTtsModelConfig.getSupertonic().setUnicodeIndexer(path(filePath, "unicode_indexer.bin"));
            offlineTtsModelConfig.getSupertonic().setVoiceStyle(path(filePath, "voice.bin"));
        }
        this.engine = new OfflineTts(null, offlineTtsConfig);
        this.identity = string;
        SpeechTiming.since("model_load", jNow, "source=" + str + " threads=" + iInferenceThreads + " speakers=" + this.engine.numSpeakers());
        return this.engine;
    }

    private String cpuProvider() {
        String str = this.provider;
        if (str != null) {
            return str;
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
            this.normalizerTask = new FutureTask<>(new LocalVoice$$ExternalSyntheticLambda5());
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
        long jNow = SpeechTiming.now();
        Transliterator transliterator = Transliterator.getInstance("Traditional-Simplified");
        SpeechTiming.since("normalizer_init", jNow, "lang=zh");
        return transliterator;
    }

    private static String languageCode(String str) {
        return Locale.forLanguageTag(str).getLanguage();
    }

    private static float silenceScale(String str) {
        if ("kokoro-multi-int8".equals(str)) {
            return KOKORO_SILENCE;
        }
        return 1.0f;
    }

    private static String path(File file, String str) {
        return new File(file, str).getAbsolutePath();
    }

    private static Clip toPcm(float[] fArr, int i, NarrationText.Section section) {
        int iMin = Math.min(fArr.length / 4, (i * UCharacter.UnicodeBlock.TAKRI_ID) / 1000);
        int i2 = 0;
        while (i2 < iMin && Math.abs(fArr[i2]) < 0.00165f) {
            i2++;
        }
        int iMax = Math.max(0, i2 - ((i * 26) / 1000));
        int length = fArr.length;
        int iMax2 = Math.max(iMax, fArr.length - ((i * 760) / 1000));
        while (length > iMax2 && Math.abs(fArr[length - 1]) < 0.00165f) {
            length--;
        }
        int i3 = section.pauseMs;
        int iMin2 = Math.min(fArr.length, ((Math.max(i3 + 110, UCharacter.UnicodeBlock.ARABIC_EXTENDED_A_ID) * i) / 1000) + length);
        short[] sArr = new short[Math.max(iMin2, ((i3 * i) / 1000) + length) - iMax];
        for (int i4 = iMax; i4 < iMin2; i4++) {
            sArr[i4 - iMax] = (short) (Math.max(-1.0f, Math.min(1.0f, fArr[i4])) * 32767.0f);
        }
        return new Clip(section, sArr, i, Math.max(0, length - iMax));
    }
}
