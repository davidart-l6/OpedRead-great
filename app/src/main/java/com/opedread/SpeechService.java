package com.opedread;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.MediaPlayer;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import android.util.Log;
import java.io.File;
import java.io.IOException;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public final class SpeechService extends Service {
    private static final String TAG = "OpedRead";
    private static final String BOOK = "book";
    private static final String CHANNEL = "reading";
    private static final String MINUTES = "minutes";
    static final String NEXT = "next";
    private static final int NOTIFICATION_ID = 144;
    private static final int OPEN_READER_REQUEST = 10;
    private static final int PREVIOUS_REQUEST = 11;
    private static final int PAUSE_REQUEST = 12;
    private static final int PLAY_REQUEST = 13;
    private static final int NEXT_REQUEST = 14;
    private static final int DISMISS_REQUEST = 15;
    private static final long LOCAL_PROGRESS_SAVE_INTERVAL_MS = 5_000L;
    private static final long MEDIA_SESSION_ACTIONS = PlaybackState.ACTION_STOP | PlaybackState.ACTION_PAUSE
            | PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PLAY_PAUSE
            | PlaybackState.ACTION_SKIP_TO_PREVIOUS | PlaybackState.ACTION_SKIP_TO_NEXT;
    static final String PAUSE = "pause";
    static final String PLAY = "play";
    private static final String POSITION = "position";
    static final String PREVIOUS = "previous";
    static final String RELOAD = "reload";
    static final String SEEK = "seek";
    static final String STOP = "stop";
    static final String TIMER = "timer";
    static final String TOGGLE = "toggle";
    private BookStore.Book book;
    private Built current;
    private long deadline;
    private boolean destroyed;
    private AudioFocusRequest focus;
    private boolean foreground;
    private volatile int generation;
    private boolean hasFocus;
    private long lastPlayingSave;
    private BookStore library;
    private LocalPlayback localPlayback;
    private LocalPlayback.Resume localResume;
    private AudioManager manager;
    private NotificationManager notices;
    private VoicePacks packs;
    private MediaPlayer player;
    private int position;
    private SharedPreferences preferences;
    private Built prefetched;
    private long requestedBook;
    private MediaSession session;
    private Synthesis synthesis;
    private TextToSpeech system;
    private boolean systemFailed;
    private boolean systemReady;
    private String text;
    private String utterance;
    private int utteranceSerial;
    private boolean waiting;
    private PowerManager.WakeLock wake;
    private boolean wanted;
    private static State snapshot = new State(0, 0, 0, Status.IDLE, "", "", 0);
    private static final List<Runnable> listeners = new CopyOnWriteArrayList();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService engineThread = Executors.newSingleThreadExecutor(SpeechService::synthesisThread);
    private final AudioAttributes attributes = new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build();
    private final Runnable sleep = this::sleepFinished;
    private final BroadcastReceiver headphones = new HeadphoneDisconnectReceiver();
    private Status status = Status.IDLE;
    private String source = "";
    private String voice = "";
    private String language = "en";
    private String note = "";
    private float speed = 1.0f;

    enum Status {
        IDLE(PlaybackState.STATE_NONE),
        BUFFERING(PlaybackState.STATE_BUFFERING),
        PLAYING(PlaybackState.STATE_PLAYING),
        PAUSED(PlaybackState.STATE_PAUSED),
        FINISHED(PlaybackState.STATE_STOPPED),
        ERROR(PlaybackState.STATE_ERROR);

        final int playbackState;

        Status(int playbackState) {
            this.playbackState = playbackState;
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    static final class State {
        final long book;
        final int end;
        final String message;
        final int position;
        final String source;
        final Status status;
        final long timer;

        State(long book, int position, int end, Status status, String source, String message, long timer) {
            this.book = book;
            this.position = position;
            this.end = end;
            this.status = status;
            this.source = source;
            this.message = message;
            this.timer = timer;
        }

        boolean active() {
            return this.status == Status.PLAYING || this.status == Status.BUFFERING;
        }
    }

    static State state() {
        return snapshot;
    }

    static VoicePacks.Send watch(Runnable runnable) {
        listeners.add(runnable);
        return () -> SpeechService.removePlaybackListener(runnable);
    }

    static void removePlaybackListener(Runnable runnable) {
        listeners.remove(runnable);
    }

    static void command(Context context, String actionName, long bookId, int offset) {
        Intent command = new Intent(context, SpeechService.class)
                .setAction(actionName)
                .putExtra(BOOK, bookId)
                .putExtra(POSITION, offset);
        if (actionName.equals(PLAY) || actionName.equals(TOGGLE)) {
            context.startForegroundService(command);
        } else {
            context.startService(command);
        }
    }

    static void timer(Context context, int minutes) {
        context.startService(new Intent(context, SpeechService.class).setAction(TIMER).putExtra(MINUTES, minutes));
    }

    static Thread synthesisThread(Runnable runnable) {
        return new Thread(runnable, "Narration synthesis");
    }

    class HeadphoneDisconnectReceiver extends BroadcastReceiver {
        HeadphoneDisconnectReceiver() {
        }

        @Override
        public void onReceive(Context context, Intent intent) {
            if (SpeechService.this.wanted && AudioManager.ACTION_AUDIO_BECOMING_NOISY.equals(intent.getAction())) {
                SpeechService.this.pause(AppLanguage.text("音频输出已断开"));
            }
        }
    }

    static final class Built {
        final Synthesis.Chunk chunk;
        final File file;

        Built(Synthesis.Chunk chunk, File file) {
            this.chunk = chunk;
            this.file = file;
        }

        void delete() {
            File file = this.file;
            if (file != null) {
                file.delete();
            }
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        AppLanguage.init(this);
        this.library = BookStore.get(this);
        this.packs = VoicePacks.get(this);
        this.synthesis = new Synthesis(this);
        this.preferences = Synthesis.prefs(this);
        this.notices = getSystemService(NotificationManager.class);
        NotificationChannel notificationChannel = new NotificationChannel(
                CHANNEL, AppLanguage.text("小说朗读"), NotificationManager.IMPORTANCE_LOW);
        notificationChannel.setShowBadge(false);
        this.notices.createNotificationChannel(notificationChannel);
        this.manager = getSystemService(AudioManager.class);
        this.focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(this.attributes)
                .setWillPauseWhenDucked(true)
                .setOnAudioFocusChangeListener(this::focusChanged, this.main)
                .build();
        this.wake = getSystemService(PowerManager.class)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "OpedRead:playback");
        this.wake.setReferenceCounted(false);
        IntentFilter noisyAudio = new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(this.headphones, noisyAudio, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(this.headphones, noisyAudio);
        }
        MediaSession mediaSession = new MediaSession(this, "OpedRead");
        this.session = mediaSession;
        mediaSession.setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS | MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS);
        this.session.setCallback(new MediaSessionControls(), this.main);
        this.session.setSessionActivity(open(0L));
        File[] staleAudio = new File(getCacheDir(), "narration").listFiles();
        if (staleAudio != null) {
            for (File file : staleAudio) {
                file.delete();
            }
        }
    }

    class MediaSessionControls extends MediaSession.Callback {
        MediaSessionControls() {
        }

        @Override
        public void onPlay() {
            SpeechService.this.resume();
        }

        @Override
        public void onPause() {
            SpeechService.this.pause("");
        }

        @Override
        public void onStop() {
            SpeechService.this.stop();
        }

        @Override
        public void onSkipToPrevious() {
            SpeechService.this.jumpChapter(-1);
        }

        @Override
        public void onSkipToNext() {
            SpeechService.this.jumpChapter(1);
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null || intent.getAction() == null) {
            stopSelf();
            return START_NOT_STICKY;
        }
        switch (intent.getAction()) {
            case PREVIOUS:
                jumpChapter(-1);
                break;
            case RELOAD:
                if (wanted && book != null) {
                    start(book.id, position);
                }
                break;
            case TOGGLE:
                if (wanted) {
                    pause("");
                } else {
                    resume();
                }
                break;
            case NEXT:
                jumpChapter(1);
                break;
            case PLAY:
                start(intent.getLongExtra(BOOK, 0L), intent.getIntExtra(POSITION, 0));
                break;
            case SEEK:
                if (book != null && book.id == intent.getLongExtra(BOOK, 0L)) {
                    seek(intent.getIntExtra(POSITION, 0));
                }
                break;
            case STOP:
                stop();
                break;
            case PAUSE:
                pause("");
                break;
            case TIMER:
                setTimer(intent.getIntExtra(MINUTES, 0));
                break;
            default:
                break;
        }
        return START_NOT_STICKY;
    }

    private void resume() {
        if (this.wanted) {
            return;
        }
        BookStore.Book book = this.book;
        start(book == null ? this.preferences.getLong("last.played", 0L) : book.id, this.book == null ? -1 : this.position);
    }

    private void start(long requestedBook, int requestedPosition) {
        invalidate();
        SpeechTiming.mark("request", "book=" + requestedBook + " offset=" + requestedPosition);
        BookStore.Book loadedBook = this.book;
        if (requestedBook != (loadedBook == null ? 0L : loadedBook.id)) {
            this.book = null;
            this.text = null;
        }
        this.requestedBook = requestedBook;
        this.wanted = true;
        this.note = "";
        this.status = Status.BUFFERING;
        this.position = Math.max(0, requestedPosition);
        this.session.setActive(true);
        try {
            enterForeground();
            publish();
            if (requestedBook == 0) {
                stop();
                return;
            }
            if (!this.hasFocus) {
                if (this.manager.requestAudioFocus(this.focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
                    fail(AppLanguage.text("音频暂时不可用，请稍后重试"));
                    return;
                }
                this.hasFocus = true;
            }
            if (!this.wake.isHeld()) {
                this.wake.acquire();
            }
            if (deadline > 0 && deadline <= SystemClock.elapsedRealtime()) {
                this.deadline = 0L;
                this.main.removeCallbacks(this.sleep);
            }
            if (this.deadline == 0) {
                int pendingTimerMinutes = preferences.getInt("pending.timer", 0);
                this.preferences.edit().remove("pending.timer").apply();
                if (pendingTimerMinutes > 0) {
                    setTimer(pendingTimerMinutes);
                }
            }
            if (text != null && book != null && book.id == requestedBook) {
                prepared(book, text, requestedPosition);
            } else {
                int requestGeneration = generation;
                BookStore.IO.execute(() -> loadNarrationBook(requestedBook, requestGeneration, requestedPosition));
            }
        } catch (RuntimeException unused) {
            fail(AppLanguage.text("请在阅读页点按播放"));
        }
    }

    private void loadNarrationBook(long bookId, int requestGeneration, int requestedPosition) {
        try {
            long readStartedAt = SpeechTiming.now();
            BookStore.Book loadedBook = library.book(bookId);
            if (loadedBook != null) {
                String bookText = library.text(loadedBook);
                SpeechTiming.since("book_read", readStartedAt, "chars=" + bookText.length());
                main.post(() -> {
                    if (isCurrentNarration(requestGeneration)) {
                        prepared(loadedBook, bookText, requestedPosition);
                    }
                });
                return;
            }
        } catch (Exception failure) {
            Log.w(TAG, "Reading narration text failed: " + failure.getClass().getSimpleName());
        }
        main.post(() -> {
            if (isCurrentNarration(requestGeneration)) {
                fail(AppLanguage.text("无法打开这本书"));
            }
        });
    }

    private boolean isCurrentNarration(int requestGeneration) {
        return wanted && generation == requestGeneration;
    }

    private void prepared(BookStore.Book book, String bookText, int requestedPosition) {
        this.book = book;
        text = bookText;
        int resumePosition = requestedPosition < 0 ? book.position : requestedPosition;
        position = resumePosition < bookText.length() ? Math.max(0, resumePosition) : 0;
        language = Synthesis.language(preferences, book);
        source = Synthesis.source(packs, preferences, language);
        voice = Synthesis.voice(packs, preferences, source, language);
        speed = preferences.getFloat("speed", 1.0f);
        preferences.edit().putLong("last.played", book.id).apply();
        session.setSessionActivity(open(book.id));
        metadata();
        publish();
        startNarration();
    }

    private void startNarration() {
        if (!LocalVoice.isLocal(this.source)) {
            this.localResume = null;
            advance();
            return;
        }
        VoiceVoxEngine.Tuning tuning = Synthesis.VOICEVOX.equals(this.source) ? VoiceVoxEngine.Tuning.read(this.preferences) : VoiceVoxEngine.Tuning.STANDARD;
        this.localPlayback = new LocalPlayback(LocalVoice.get(this), this.book, this.text, this.position,
                this.source, this.voice, this.language, this.speed, tuning, this.main, this.attributes,
                new LocalNarrationListener(generation));
        LocalPlayback.Resume resume = this.localResume;
        this.localResume = null;
        this.localPlayback.start(resume != null && resume.usable(book, position, source, voice, language, speed, tuning)
                ? resume : null);
    }

    private final class LocalNarrationListener implements LocalPlayback.Listener {
        private final int requestGeneration;

        LocalNarrationListener(int requestGeneration) {
            this.requestGeneration = requestGeneration;
        }

        @Override
        public void chunk(Synthesis.Chunk chunk) {
            if (!isCurrentNarration(requestGeneration)) {
                return;
            }
            if (current != null) {
                SpeechTiming.mark("chunk_finished", "offset=" + current.chunk.start + " end=" + current.chunk.end);
            }
            position = chunk.start;
            current = new Built(chunk, null);
            playing();
        }

        @Override
        public void starved(int stalledPosition) {
            if (isCurrentNarration(requestGeneration)) {
                current = null;
                position = stalledPosition;
                buffer();
            }
        }

        @Override
        public void ended(int finalPosition, Throwable failure) {
            if (!isCurrentNarration(requestGeneration)) {
                return;
            }
            localPlayback = null;
            if (failure != null) {
                position = finalPosition;
                current = null;
                handleEngineFailure(failure);
            } else {
                position = text.length();
                finish(AppLanguage.text("已读完"));
            }
        }
    }

    private void advance() {
        if (!this.wanted || this.book == null || this.text == null) {
            return;
        }
        long splitStartedAt = SpeechTiming.now();
        Synthesis.Chunk next = Synthesis.next(this.text, this.book, this.position, this.language);
        while (next != null && next.words.codePoints().noneMatch(Character::isLetterOrDigit)) {
            int nextOffset = next.end;
            this.position = nextOffset;
            next = Synthesis.next(this.text, this.book, nextOffset, this.language);
        }
        StringBuilder splitDetails = new StringBuilder("chars=");
        splitDetails.append(next == null ? 0 : next.words.length());
        SpeechTiming.since("split", splitStartedAt, splitDetails.toString());
        if (next == null) {
            this.position = this.text.length();
            save();
            finish(AppLanguage.text("已读完"));
            return;
        }
        this.position = next.start;
        if (Synthesis.SYSTEM.equals(this.source)) {
            playSystem(next);
            return;
        }
        Built built = this.prefetched;
        if (built != null && built.chunk.start == next.start) {
            Built built2 = this.prefetched;
            this.prefetched = null;
            playFile(built2);
            return;
        }
        Built built3 = this.prefetched;
        if (built3 != null) {
            built3.delete();
        }
        this.prefetched = null;
        buffer();
        if (this.waiting) {
            return;
        }
        generate(next);
    }

    private void buffer() {
        this.status = Status.BUFFERING;
        publish();
        notifyPlayback();
    }

    private void generate(Synthesis.Chunk chunk) {
        this.waiting = true;
        long queuedAt = SpeechTiming.now();
        int requestGeneration = this.generation;
        String requestedVoice = this.voice;
        String requestedLanguage = this.language;
        float requestedSpeed = this.speed;
        this.engineThread.execute(() -> this.synthesizeRemoteChunk(requestGeneration, queuedAt, chunk, requestedVoice, requestedLanguage, requestedSpeed));
    }

    void synthesizeRemoteChunk(int requestGeneration, long queuedAt, Synthesis.Chunk chunk, String requestedVoice, String requestedLanguage, float requestedSpeed) {
        if (requestGeneration != this.generation) {
            return;
        }
        SpeechTiming.since("worker_delay", queuedAt, "offset=" + chunk.start);
        File audioFile = null;
        try {
            audioFile = this.synthesis.makeRemote(requestedVoice, requestedLanguage, requestedSpeed, chunk.words);
            SpeechService.Built renderedChunk = new Built(chunk, audioFile);
            this.main.post(() -> this.acceptSynthesizedChunk(requestGeneration, renderedChunk, chunk));
        } catch (Exception | LinkageError e) {
            if (audioFile != null) {
                audioFile.delete();
            }
            Log.w("OpedRead", "Narration engine failed", e);
            this.main.post(() -> reportSynthesisFailure(requestGeneration, e));
        }
    }

    void acceptSynthesizedChunk(int requestGeneration, Built built, Synthesis.Chunk chunk) {
        if (requestGeneration != this.generation || !this.wanted) {
            built.delete();
            return;
        }
        this.waiting = false;
        if (this.current == null) {
            if (chunk.start == this.position) {
                playFile(built);
                return;
            } else {
                built.delete();
                advance();
                return;
            }
        }
        this.prefetched = built;
    }

    void reportSynthesisFailure(int requestGeneration, Throwable th) {
        if (requestGeneration == this.generation && this.wanted) {
            this.waiting = false;
            if (this.current == null) {
                handleEngineFailure(th);
            }
        }
    }

    private void handleEngineFailure(Throwable th) {
        if (th instanceof VoiceVoxClient.Unavailable) {
            SpeechTiming.mark("voicevox_stopped", "offset=" + this.position);
            fail(th.getMessage());
            return;
        }
        if (Synthesis.AUTO.equals(this.preferences.getString(Synthesis.PREF_SOURCE, Synthesis.AUTO)) && !Synthesis.SYSTEM.equals(this.source)) {
            this.source = Synthesis.SYSTEM;
            this.voice = this.preferences.getString(Synthesis.voiceKey(Synthesis.SYSTEM, this.language), "");
            this.note = AppLanguage.text("端侧语音暂不可用，已切换到系统语音");
            advance();
            return;
        }
        String message = th.getMessage();
        if (message == null || !message.matches(".*[\\p{IsHan}].*")) {
            message = AppLanguage.text("无法生成朗读，请检查语音设置");
        }
        fail(message);
    }

    private void playFile(Built built) {
        this.current = built;
        long prepareStartedAt = SpeechTiming.now();
        MediaPlayer mediaPlayer = new MediaPlayer();
        this.player = mediaPlayer;
        try {
            mediaPlayer.setAudioAttributes(this.attributes);
            mediaPlayer.setDataSource(built.file.getAbsolutePath());
            int requestGeneration = this.generation;
            mediaPlayer.setOnPreparedListener(player -> this.startPreparedPlayer(requestGeneration, prepareStartedAt, built, player));
            mediaPlayer.setOnCompletionListener(player -> this.finishPlayedChunk(requestGeneration, built, player));
            mediaPlayer.setOnErrorListener((player, errorCode, extraCode) -> this.handlePlayerError(requestGeneration, player, errorCode, extraCode));
            mediaPlayer.prepareAsync();
        } catch (IOException | RuntimeException failure) {
            fail(AppLanguage.text("无法播放这段音频"));
        }
    }

    void startPreparedPlayer(int requestGeneration, long prepareStartedAt, Built built, MediaPlayer mediaPlayer) {
        if (requestGeneration == this.generation && this.player == mediaPlayer && this.wanted) {
            try {
                mediaPlayer.start();
                SpeechTiming.since("player_start", prepareStartedAt, "offset=" + built.chunk.start);
                playing();
                Synthesis.Chunk next = Synthesis.next(this.text, this.book, built.chunk.end, this.language);
                if (next == null || !next.words.codePoints().anyMatch(Character::isLetterOrDigit) || this.waiting) {
                    return;
                }
                generate(next);
            } catch (IllegalStateException unused) {
                fail(AppLanguage.text("无法播放这段音频"));
            }
        }
    }

    void finishPlayedChunk(int requestGeneration, Built built, MediaPlayer mediaPlayer) {
        if (requestGeneration == this.generation && this.player == mediaPlayer && this.wanted) {
            completed(built);
        }
    }

    boolean handlePlayerError(int requestGeneration, MediaPlayer mediaPlayer, int errorCode, int extraCode) {
        if (requestGeneration != this.generation || this.player != mediaPlayer) {
            return true;
        }
        fail(AppLanguage.text("无法播放这段音频"));
        return true;
    }

    private void playSystem(Synthesis.Chunk chunk) {
        if (this.systemFailed) {
            fail(AppLanguage.text("系统语音不可用，请安装语音数据或下载 VoiceStudio 语音包"));
            return;
        }
        if (!this.systemReady) {
            buffer();
            if (this.system == null) {
                this.system = new TextToSpeech(getApplicationContext(), this::postSystemReady);
                return;
            }
            return;
        }
        Locale localeForLanguageTag = Locale.forLanguageTag(this.language);
        if (this.system.setLanguage(localeForLanguageTag) < 0) {
            fail(AppLanguage.text("本机没有") + TextTools.languageName(this.language) + AppLanguage.text("语音，请更换语音来源"));
            return;
        }
        Set<Voice> voices = this.system.getVoices();
        if (voices != null) {
            Voice selectedSystemVoice = voices.stream()
                    .filter(candidate -> isRequestedVoice(localeForLanguageTag, candidate))
                    .findFirst().orElse(null);
            if (selectedSystemVoice == null) {
                selectedSystemVoice = voices.stream()
                        .filter(candidate -> isOfflineVoiceFor(localeForLanguageTag, candidate))
                        .max(Comparator.comparingInt(Voice::getQuality)).orElse(null);
            }
            if (selectedSystemVoice != null) {
                this.system.setVoice(selectedSystemVoice);
            }
        }
        this.system.setSpeechRate(this.speed);
        this.system.setPitch(1.0f);
        StringBuilder utteranceKey = new StringBuilder();
        utteranceKey.append(this.generation);
        utteranceKey.append(":");
        int utteranceNumber = this.utteranceSerial + 1;
        this.utteranceSerial = utteranceNumber;
        utteranceKey.append(utteranceNumber);
        this.utterance = utteranceKey.toString();
        this.current = new Built(chunk, null);
        buffer();
        if (this.system.speak(chunk.words, 0, new Bundle(), this.utterance) == -1) {
            fail(AppLanguage.text("无法启动系统语音"));
        }
    }

    void postSystemReady(int statusCode) {
        this.main.post(() -> onSystemReady(statusCode));
    }

    void onSystemReady(int statusCode) {
        if (this.destroyed) {
            return;
        }
        boolean initialized = statusCode == 0;
        this.systemReady = initialized;
        this.systemFailed = !initialized;
        if (initialized) {
            configureSystem();
        }
        if (this.wanted && Synthesis.SYSTEM.equals(this.source)) {
            advance();
        }
    }

    boolean isRequestedVoice(Locale locale, Voice voice) {
        return voice.getName().equals(this.voice) && voice.getLocale().getLanguage().equals(locale.getLanguage());
    }

    static boolean isOfflineVoiceFor(Locale locale, Voice voice) {
        if (voice.isNetworkConnectionRequired() || !voice.getLocale().getLanguage().equals(locale.getLanguage())) {
            return false;
        }
        if (locale.getCountry().isEmpty() || voice.getLocale().getCountry().equals(locale.getCountry())) {
            return voice.getFeatures() == null || !voice.getFeatures().contains("notInstalled");
        }
        return false;
    }

    class SystemUtteranceListener extends UtteranceProgressListener {
        SystemUtteranceListener() {
        }

         void startSystemUtterance(String utteranceId) {
            if (SpeechService.this.wanted && utteranceId.equals(SpeechService.this.utterance)) {
                SpeechService.this.playing();
            }
        }

        @Override
        public void onStart(String utteranceId) {
            SpeechService.this.main.post(() -> this.startSystemUtterance(utteranceId));
        }

        @Override
        public void onDone(String utteranceId) {
            SpeechService.this.main.post(() -> this.finishSystemUtterance(utteranceId));
        }

         void finishSystemUtterance(String utteranceId) {
            if (SpeechService.this.wanted && utteranceId.equals(SpeechService.this.utterance) && SpeechService.this.current != null) {
                SpeechService speechService = SpeechService.this;
                speechService.completed(speechService.current);
            }
        }

        @Override
        public void onError(String utteranceId) {
            SpeechService.this.main.post(() -> this.failSystemUtterance(utteranceId));
        }

         void failSystemUtterance(String utteranceId) {
            if (SpeechService.this.wanted && utteranceId.equals(SpeechService.this.utterance)) {
                SpeechService.this.fail(AppLanguage.text("系统语音出错，请检查语音数据"));
            }
        }

        @Override
        public void onError(String utteranceId, int errorCode) {
            onError(utteranceId);
        }
    }

    private void configureSystem() {
        this.system.setAudioAttributes(this.attributes);
        this.system.setOnUtteranceProgressListener(new SystemUtteranceListener());
    }

    private void playing() {
        this.status = Status.PLAYING;
        SpeechTiming.mark("playing", "offset=" + this.position + " source=" + this.source);
        long nowMillis = SystemClock.elapsedRealtime();
        if (LocalVoice.isLocal(this.source)) {
            long lastSavedAt = this.lastPlayingSave;
            if (lastSavedAt == 0 || nowMillis - lastSavedAt >= LOCAL_PROGRESS_SAVE_INTERVAL_MS) {
                save();
                this.lastPlayingSave = nowMillis;
            }
        } else {
            save();
            this.lastPlayingSave = nowMillis;
        }
        publish();
        notifyPlayback();
    }

    private void completed(Built built) {
        SpeechTiming.mark("chunk_finished", "offset=" + built.chunk.start + " end=" + built.chunk.end);
        clearPlayer();
        this.utterance = null;
        this.current = null;
        this.position = built.chunk.end;
        built.delete();
        save();
        advance();
    }

    private void seek(int requestedPosition) {
        if (this.book == null || this.text == null) {
            return;
        }
        this.localResume = null;
        invalidate();
        this.position = Math.max(0, Math.min(requestedPosition, this.text.length()));
        save();
        metadata();
        if (this.wanted) {
            buffer();
            startNarration();
        } else {
            this.status = Status.PAUSED;
            publish();
            notifyPlayback();
        }
    }

    private void jumpChapter(int chapterDelta) {
        BookStore.Book book = this.book;
        if (book == null) {
            return;
        }
        seek(this.book.chapters.get(Math.max(0, Math.min(this.book.chapters.size() - 1, book.chapterAt(this.position) + chapterDelta))).start);
    }

    private void setTimer(int minutes) {
        this.main.removeCallbacks(this.sleep);
        long durationMs = TimeUnit.MINUTES.toMillis(minutes);
        this.deadline = durationMs > 0 ? SystemClock.elapsedRealtime() + durationMs : 0L;
        if (this.deadline > 0) {
            this.main.postDelayed(this.sleep, durationMs);
        }
        publish();
        notifyPlayback();
    }

    private void sleepFinished() {
        long stopAtMillis = this.deadline;
        if (stopAtMillis == 0) {
            return;
        }
        long remainingMillis = stopAtMillis - SystemClock.elapsedRealtime();
        if (remainingMillis > 0) {
            this.main.postDelayed(this.sleep, remainingMillis);
        } else {
            this.deadline = 0L;
            pause(AppLanguage.text("定时已停止"));
        }
    }

    private void focusChanged(int focusChange) {
        if (this.wanted && (focusChange == AudioManager.AUDIOFOCUS_LOSS
                || focusChange == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
                || focusChange == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK)) {
            pause(AppLanguage.text("朗读已暂停"));
        }
    }

    private void invalidate() {
        this.generation++;
        this.lastPlayingSave = 0L;
        LocalPlayback localPlayback = this.localPlayback;
        if (localPlayback != null) {
            localPlayback.cancel(false);
            this.localPlayback = null;
        }
        this.waiting = false;
        this.synthesis.cancelRemote();
        this.utterance = null;
        TextToSpeech textToSpeech = this.system;
        if (textToSpeech != null) {
            textToSpeech.stop();
        }
        clearPlayer();
        Built built = this.current;
        if (built != null) {
            built.delete();
        }
        Built built2 = this.prefetched;
        if (built2 != null) {
            built2.delete();
        }
        this.current = null;
        this.prefetched = null;
    }

    private void clearPlayer() {
        MediaPlayer mediaPlayer = this.player;
        if (mediaPlayer != null) {
            mediaPlayer.release();
            this.player = null;
        }
    }

    private void pause(String message) {
        LocalPlayback localPlayback = this.localPlayback;
        if (localPlayback != null) {
            LocalPlayback.Resume resumeCancel = localPlayback.cancel(true);
            this.localResume = resumeCancel;
            if (resumeCancel != null) {
                this.position = resumeCancel.offset;
            }
            this.localPlayback = null;
            String bookText = this.text;
            if (bookText != null && this.position >= bookText.length()) {
                finish(AppLanguage.text("已读完"));
                return;
            }
        }
        hold(Status.PAUSED, message);
    }

    private void fail(String rawMessage) {
        hold(Status.ERROR, AppLanguage.message(rawMessage));
    }

    private void finish(String message) {
        hold(Status.FINISHED, message);
    }

    private void hold(Status status, String message) {
        this.wanted = false;
        invalidate();
        this.status = status;
        this.note = message;
        save();
        if (this.wake.isHeld()) {
            this.wake.release();
        }
        if (this.hasFocus) {
            this.manager.abandonAudioFocusRequest(this.focus);
        }
        this.hasFocus = false;
        if (status != Status.PAUSED) {
            this.localResume = null;
            this.deadline = 0L;
            this.main.removeCallbacks(this.sleep);
        }
        if (this.foreground) {
            this.foreground = false;
            stopForeground(STOP_FOREGROUND_DETACH);
        }
        publish();
        notifyPlayback();
    }

    private void stop() {
        hold(Status.IDLE, "");
        this.notices.cancel(NOTIFICATION_ID);
        this.session.setActive(false);
        stopSelf();
    }

    private void save() {
        BookStore.Book book = this.book;
        int savedOffset = this.position;
        if (book != null) {
            BookStore.IO.execute(() -> persistPosition(book, savedOffset));
        }
    }

    void persistPosition(BookStore.Book book, int savedOffset) {
        this.library.savePosition(book, savedOffset);
    }

    private void publish() {
        BookStore.Book book = this.book;
        long bookId = book == null ? this.requestedBook : book.id;
        int publishedPosition = this.position;
        Built built = this.current;
        snapshot = new State(bookId, publishedPosition, built == null ? publishedPosition : built.chunk.end, this.status, this.source, this.note, this.deadline);
        this.session.setPlaybackState(new PlaybackState.Builder()
                .setActions(MEDIA_SESSION_ACTIONS)
                .setState(this.status.playbackState, PlaybackState.PLAYBACK_POSITION_UNKNOWN,
                        this.status == Status.PLAYING ? this.speed : 0.0f)
                .build());
        metadata();
        Iterator<Runnable> listenerIterator = listeners.iterator();
        while (listenerIterator.hasNext()) {
            listenerIterator.next().run();
        }
    }

    private void metadata() {
        if (this.book == null) {
            return;
        }
        this.session.setMetadata(new MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, this.book.title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, this.book.chapters.get(this.book.chapterAt(this.position)).title)
                .build());
    }

    private PendingIntent open(long bookId) {
        Intent reader = new Intent(this, MainActivity.class)
                .setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra(BOOK, bookId);
        return PendingIntent.getActivity(this, OPEN_READER_REQUEST, reader,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private PendingIntent command(String actionName, int requestCode, boolean startInForeground) {
        Intent action = new Intent(this, SpeechService.class).setAction(actionName);
        if (startInForeground) {
            return PendingIntent.getForegroundService(this, requestCode, action, PendingIntent.FLAG_IMMUTABLE);
        }
        return PendingIntent.getService(this, requestCode, action, PendingIntent.FLAG_IMMUTABLE);
    }

    private Notification notification() {
        BookStore.Book book = this.book;
        String notificationTitle = book == null ? "OpedRead" : book.title;
        String chapterTitle = book == null ? AppLanguage.text("正在打开") : book.chapters.get(book.chapterAt(this.position)).title;
        if (this.status == Status.BUFFERING) {
            chapterTitle = AppLanguage.text("正在准备朗读");
        }
        if (!this.note.isEmpty() && !this.wanted) {
            chapterTitle = this.note;
        }
        boolean narrating = this.wanted;
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_media_book)
                .setContentTitle(notificationTitle)
                .setContentText(chapterTitle)
                .setShowWhen(false)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setOnlyAlertOnce(true)
                .setContentIntent(open(book == null ? this.requestedBook : book.id))
                .setDeleteIntent(command(STOP, DISMISS_REQUEST, false))
                .setOngoing(narrating)
                .addAction(new Notification.Action.Builder(R.drawable.ic_media_back, AppLanguage.text("上一章"),
                        command(PREVIOUS, PREVIOUS_REQUEST, false)).build())
                .addAction(new Notification.Action.Builder(narrating ? R.drawable.ic_media_pause : R.drawable.ic_media_play,
                        narrating ? AppLanguage.text("暂停") : AppLanguage.text("播放"),
                        narrating ? command(PAUSE, PAUSE_REQUEST, false) : command(TOGGLE, PLAY_REQUEST, true)).build())
                .addAction(new Notification.Action.Builder(R.drawable.ic_media_next, AppLanguage.text("下一章"),
                        command(NEXT, NEXT_REQUEST, false)).build())
                .setStyle(new Notification.MediaStyle().setMediaSession(this.session.getSessionToken())
                        .setShowActionsInCompactView(0, 1, 2))
                .build();
    }

    private void enterForeground() {
        Notification notification = notification();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }
        this.foreground = true;
    }

    // notification() always binds a MediaStyle to our active MediaSession.
    // Media-session notifications are exempt from the Android 13 runtime prompt.
    @android.annotation.SuppressLint("NotificationPermission")
    private void notifyPlayback() {
        if (this.foreground || this.book != null) {
            this.notices.notify(NOTIFICATION_ID, notification());
        }
    }

    @Override
    public void onDestroy() {
        this.destroyed = true;
        invalidate();
        this.main.removeCallbacksAndMessages(null);
        TextToSpeech textToSpeech = this.system;
        if (textToSpeech != null) {
            textToSpeech.shutdown();
        }
        if (this.wake.isHeld()) {
            this.wake.release();
        }
        if (this.hasFocus) {
            this.manager.abandonAudioFocusRequest(this.focus);
        }
        unregisterReceiver(this.headphones);
        this.session.release();
        this.engineThread.shutdown();
        super.onDestroy();
    }
}
