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

/* JADX INFO: loaded from: classes.dex */
public final class SpeechService extends Service {
    private static final String BOOK = "book";
    private static final String CHANNEL = "reading";
    private static final String MINUTES = "minutes";
    static final String NEXT = "next";
    private static final int NOTIFICATION = 144;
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
    private final AudioAttributes attributes = new AudioAttributes.Builder().setUsage(1).setContentType(1).build();
    private final Runnable sleep = this::sleepFinished;
    private final BroadcastReceiver headphones = new AnonymousClass1();
    private Status status = Status.IDLE;
    private String source = "";
    private String voice = "";
    private String language = "en";
    private String note = "";
    private float speed = 1.0f;

    enum Status {
        IDLE,
        BUFFERING,
        PLAYING,
        PAUSED,
        FINISHED,
        ERROR
    }

    public static /* synthetic */ void $r8$lambda$fU9giGvQKCAOxTSgZL5xqRjSlBY(SpeechService speechService, int i) {
        speechService.focusChanged(i);
    }

    @Override // android.app.Service
    public IBinder onBind(Intent intent) {
        return null;
    }

    static /* synthetic */ boolean access$000(SpeechService speechService) {
        return speechService.wanted;
    }

    static /* synthetic */ void access$100(SpeechService speechService, String str) {
        speechService.pause(str);
    }

    static /* synthetic */ LocalPlayback access$1002(SpeechService speechService, LocalPlayback localPlayback) {
        speechService.localPlayback = localPlayback;
        return localPlayback;
    }

    static /* synthetic */ void access$1100(SpeechService speechService, Throwable th) {
        speechService.handleEngineFailure(th);
    }

    static /* synthetic */ String access$1200(SpeechService speechService) {
        return speechService.text;
    }

    static /* synthetic */ void access$1300(SpeechService speechService, String str) {
        speechService.finish(str);
    }

    static /* synthetic */ Handler access$1400(SpeechService speechService) {
        return speechService.main;
    }

    static /* synthetic */ String access$1500(SpeechService speechService) {
        return speechService.utterance;
    }

    static /* synthetic */ void access$1600(SpeechService speechService, String str) {
        speechService.fail(str);
    }

    static /* synthetic */ void access$1700(SpeechService speechService, Built built) {
        speechService.completed(built);
    }

    static /* synthetic */ void access$200(SpeechService speechService) {
        speechService.resume();
    }

    static /* synthetic */ void access$300(SpeechService speechService) {
        speechService.stop();
    }

    static /* synthetic */ void access$400(SpeechService speechService, int i) {
        speechService.jumpChapter(i);
    }

    static /* synthetic */ int access$500(SpeechService speechService) {
        return speechService.generation;
    }

    static /* synthetic */ Built access$600(SpeechService speechService) {
        return speechService.current;
    }

    static /* synthetic */ Built access$602(SpeechService speechService, Built built) {
        speechService.current = built;
        return built;
    }

    static /* synthetic */ int access$702(SpeechService speechService, int i) {
        speechService.position = i;
        return i;
    }

    static /* synthetic */ void access$800(SpeechService speechService) {
        speechService.playing();
    }

    static /* synthetic */ void access$900(SpeechService speechService) {
        speechService.buffer();
    }

    static final class State {
        final long book;
        final int end;
        final String message;
        final int position;
        final String source;
        final Status status;
        final long timer;

        State(long j, int i, int i2, Status status, String str, String str2, long j2) {
            this.book = j;
            this.position = i;
            this.end = i2;
            this.status = status;
            this.source = str;
            this.message = str2;
            this.timer = j2;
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
        return new SpeechService$$ExternalSyntheticLambda16(runnable);
    }

    static /* synthetic */ void lambda$watch$0(Runnable runnable) {
        listeners.remove(runnable);
    }

    static void command(Context context, String str, long j, int i) {
        Intent intentPutExtra = new Intent(context, (Class<?>) SpeechService.class).setAction(str).putExtra(BOOK, j).putExtra(POSITION, i);
        if (str.equals(PLAY) || str.equals(TOGGLE)) {
            context.startForegroundService(intentPutExtra);
        } else {
            context.startService(intentPutExtra);
        }
    }

    static void timer(Context context, int i) {
        context.startService(new Intent(context, (Class<?>) SpeechService.class).setAction(TIMER).putExtra(MINUTES, i));
    }

    static Thread synthesisThread(Runnable runnable) {
        return new Thread(runnable, "Narration synthesis");
    }

    /* JADX INFO: renamed from: com.opedread.SpeechService$1, reason: invalid class name */
    class AnonymousClass1 extends BroadcastReceiver {
        AnonymousClass1() {
        }

        @Override // android.content.BroadcastReceiver
        public void onReceive(Context context, Intent intent) {
            if (SpeechService.access$000(SpeechService.this) && "android.media.AUDIO_BECOMING_NOISY".equals(intent.getAction())) {
                SpeechService.access$100(SpeechService.this, AppLanguage.text("音频输出已断开"));
            }
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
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

    @Override // android.app.Service
    public void onCreate() {
        super.onCreate();
        AppLanguage.init(this);
        this.library = BookStore.get(this);
        this.packs = VoicePacks.get(this);
        this.synthesis = new Synthesis(this);
        this.preferences = Synthesis.prefs(this);
        this.notices = (NotificationManager) getSystemService(NotificationManager.class);
        NotificationChannel notificationChannel = new NotificationChannel(CHANNEL, AppLanguage.text("小说朗读"), 2);
        notificationChannel.setShowBadge(false);
        this.notices.createNotificationChannel(notificationChannel);
        this.manager = (AudioManager) getSystemService(AudioManager.class);
        this.focus = new AudioFocusRequest.Builder(1).setAudioAttributes(this.attributes).setWillPauseWhenDucked(true).setOnAudioFocusChangeListener(new SpeechService$$ExternalSyntheticLambda15(this), this.main).build();
        PowerManager.WakeLock wakeLockNewWakeLock = ((PowerManager) getSystemService(PowerManager.class)).newWakeLock(1, "OpedRead:playback");
        this.wake = wakeLockNewWakeLock;
        wakeLockNewWakeLock.setReferenceCounted(false);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(this.headphones, new IntentFilter("android.media.AUDIO_BECOMING_NOISY"), 4);
        } else {
            registerReceiver(this.headphones, new IntentFilter("android.media.AUDIO_BECOMING_NOISY"));
        }
        MediaSession mediaSession = new MediaSession(this, "OpedRead");
        this.session = mediaSession;
        mediaSession.setFlags(3);
        this.session.setCallback(new AnonymousClass2(), this.main);
        this.session.setSessionActivity(open(0L));
        File[] fileArrListFiles = new File(getCacheDir(), "narration").listFiles();
        if (fileArrListFiles != null) {
            for (File file : fileArrListFiles) {
                file.delete();
            }
        }
    }

    /* JADX INFO: renamed from: com.opedread.SpeechService$2, reason: invalid class name */
    class AnonymousClass2 extends MediaSession.Callback {
        AnonymousClass2() {
        }

        @Override // android.media.session.MediaSession.Callback
        public void onPlay() {
            SpeechService.access$200(SpeechService.this);
        }

        @Override // android.media.session.MediaSession.Callback
        public void onPause() {
            SpeechService.access$100(SpeechService.this, "");
        }

        @Override // android.media.session.MediaSession.Callback
        public void onStop() {
            SpeechService.access$300(SpeechService.this);
        }

        @Override // android.media.session.MediaSession.Callback
        public void onSkipToPrevious() {
            SpeechService.access$400(SpeechService.this, -1);
        }

        @Override // android.media.session.MediaSession.Callback
        public void onSkipToNext() {
            SpeechService.access$400(SpeechService.this, 1);
        }
    }

    /* JADX WARN: Can't fix incorrect switch cases order, some code will duplicate */
    @Override // android.app.Service
    public int onStartCommand(Intent intent, int i, int i2) {
        BookStore.Book book;
        if (intent == null || intent.getAction() == null) {
            stopSelf();
            return 2;
        }
        String action = intent.getAction();
        action.hashCode();
        switch (action) {
            case "previous":
                jumpChapter(-1);
                return 2;
            case "reload":
                if (this.wanted && (book = this.book) != null) {
                    start(book.id, this.position);
                }
                return 2;
            case "toggle":
                if (this.wanted) {
                    pause("");
                } else {
                    resume();
                }
                return 2;
            case "next":
                jumpChapter(1);
                return 2;
            case "play":
                start(intent.getLongExtra(BOOK, 0L), intent.getIntExtra(POSITION, 0));
                return 2;
            case "seek":
                BookStore.Book book2 = this.book;
                if (book2 != null && book2.id == intent.getLongExtra(BOOK, 0L)) {
                    seek(intent.getIntExtra(POSITION, 0));
                }
                return 2;
            case "stop":
                stop();
                return 2;
            case "pause":
                pause("");
                return 2;
            case "timer":
                setTimer(intent.getIntExtra(MINUTES, 0));
                return 2;
            default:
                return 2;
        }
    }

    private void resume() {
        if (this.wanted) {
            return;
        }
        BookStore.Book book = this.book;
        start(book == null ? this.preferences.getLong("last.played", 0L) : book.id, this.book == null ? -1 : this.position);
    }

    private void start(long j, int i) {
        BookStore.Book book;
        invalidate();
        SpeechTiming.mark("request", "book=" + j + " offset=" + i);
        BookStore.Book book2 = this.book;
        if (j != (book2 == null ? 0L : book2.id)) {
            this.book = null;
            this.text = null;
        }
        this.requestedBook = j;
        this.wanted = true;
        this.note = "";
        this.status = Status.BUFFERING;
        this.position = Math.max(0, i);
        this.session.setActive(true);
        try {
            enterForeground();
            publish();
            if (j == 0) {
                stop();
                return;
            }
            if (!this.hasFocus) {
                if (this.manager.requestAudioFocus(this.focus) != 1) {
                    fail(AppLanguage.text("音频暂时不可用，请稍后重试"));
                    return;
                }
                this.hasFocus = true;
            }
            if (!this.wake.isHeld()) {
                this.wake.acquire();
            }
            long j2 = this.deadline;
            if (j2 > 0 && j2 <= SystemClock.elapsedRealtime()) {
                this.deadline = 0L;
                this.main.removeCallbacks(this.sleep);
            }
            if (this.deadline == 0) {
                int i2 = this.preferences.getInt("pending.timer", 0);
                this.preferences.edit().remove("pending.timer").apply();
                if (i2 > 0) {
                    setTimer(i2);
                }
            }
            if (this.text != null && (book = this.book) != null && book.id == j) {
                prepared(this.book, this.text, i);
            } else {
                BookStore.IO.execute(new SpeechService$$ExternalSyntheticLambda14(this, j, this.generation, i));
            }
        } catch (RuntimeException unused) {
            fail(AppLanguage.text("请在阅读页点按播放"));
        }
    }

    /* JADX INFO: renamed from: lambda$start$4$com-opedread-SpeechService, reason: not valid java name */
    /* synthetic */ void m158lambda$start$4$comopedreadSpeechService(long j, int i, int i2) {
        try {
            long jNow = SpeechTiming.now();
            BookStore.Book book = this.library.book(j);
            try {
                if (book == null) {
                    throw new IOException(AppLanguage.text("书籍已移除"));
                }
                String strText = this.library.text(book);
                SpeechTiming.since("book_read", jNow, "chars=" + strText.length());
                this.main.post(() -> completeBookLoad(i, book, strText, i2));
                return;
            } catch (Exception unused) {
            }
        } catch (Exception unused2) {
        }
        this.main.post(() -> reportBookLoadFailure(i));
    }

    void completeBookLoad(int i, BookStore.Book book, String str, int i2) {
        if (i == this.generation && this.wanted) {
            prepared(book, str, i2);
        }
    }

    void reportBookLoadFailure(int i) {
        if (i == this.generation && this.wanted) {
            fail(AppLanguage.text("无法打开这本书"));
        }
    }

    private void prepared(BookStore.Book book, String str, int i) {
        this.book = book;
        this.text = str;
        if (i < 0) {
            i = book.position;
        }
        this.position = i < this.text.length() ? Math.max(0, i) : 0;
        String strLanguage = Synthesis.language(this.preferences, this.book);
        this.language = strLanguage;
        String strSource = Synthesis.source(this.packs, this.preferences, strLanguage);
        this.source = strSource;
        this.voice = Synthesis.voice(this.packs, this.preferences, strSource, this.language);
        this.speed = this.preferences.getFloat("speed", 1.0f);
        this.preferences.edit().putLong("last.played", this.book.id).apply();
        this.session.setSessionActivity(open(this.book.id));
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
        int i = this.generation;
        VoiceVoxEngine.Tuning tuning = "voicevox".equals(this.source) ? VoiceVoxEngine.Tuning.read(this.preferences) : VoiceVoxEngine.Tuning.STANDARD;
        this.localPlayback = new LocalPlayback(LocalVoice.get(this), this.book, this.text, this.position, this.source, this.voice, this.language, this.speed, tuning, this.main, this.attributes, new AnonymousClass3(i));
        LocalPlayback.Resume resume = this.localResume;
        this.localResume = null;
        this.localPlayback.start((resume == null || resume.usable(this.book, this.position, this.source, this.voice, this.language, this.speed, tuning)) ? resume : null);
    }

    /* JADX INFO: renamed from: com.opedread.SpeechService$3, reason: invalid class name */
    class AnonymousClass3 implements LocalPlayback.Listener {
        final /* synthetic */ int val$ticket;

        AnonymousClass3(int i) {
            this.val$ticket = i;
        }

        @Override // com.opedread.LocalPlayback.Listener
        public void chunk(Synthesis.Chunk chunk) {
            if (this.val$ticket == SpeechService.access$500(SpeechService.this) && SpeechService.access$000(SpeechService.this)) {
                if (SpeechService.access$600(SpeechService.this) != null) {
                    SpeechTiming.mark("chunk_finished", "offset=" + SpeechService.access$600(SpeechService.this).chunk.start + " end=" + SpeechService.access$600(SpeechService.this).chunk.end);
                }
                SpeechService.access$702(SpeechService.this, chunk.start);
                SpeechService.access$602(SpeechService.this, new Built(chunk, null));
                SpeechService.access$800(SpeechService.this);
            }
        }

        @Override // com.opedread.LocalPlayback.Listener
        public void starved(int i) {
            if (this.val$ticket == SpeechService.access$500(SpeechService.this) && SpeechService.access$000(SpeechService.this)) {
                SpeechService.access$602(SpeechService.this, null);
                SpeechService.access$702(SpeechService.this, i);
                SpeechService.access$900(SpeechService.this);
            }
        }

        @Override // com.opedread.LocalPlayback.Listener
        public void ended(int i, Throwable th) {
            if (this.val$ticket == SpeechService.access$500(SpeechService.this) && SpeechService.access$000(SpeechService.this)) {
                SpeechService.access$1002(SpeechService.this, null);
                if (th != null) {
                    SpeechService.access$702(SpeechService.this, i);
                    SpeechService.access$602(SpeechService.this, null);
                    SpeechService.access$1100(SpeechService.this, th);
                } else {
                    SpeechService speechService = SpeechService.this;
                    SpeechService.access$702(speechService, SpeechService.access$1200(speechService).length());
                    SpeechService.access$1300(SpeechService.this, AppLanguage.text("已读完"));
                }
            }
        }
    }

    private void advance() {
        if (!this.wanted || this.book == null || this.text == null) {
            return;
        }
        long jNow = SpeechTiming.now();
        Synthesis.Chunk next = Synthesis.next(this.text, this.book, this.position, this.language);
        while (next != null && next.words.codePoints().noneMatch(new NarrationText$$ExternalSyntheticLambda0())) {
            int i = next.end;
            this.position = i;
            next = Synthesis.next(this.text, this.book, i, this.language);
        }
        StringBuilder sb = new StringBuilder("chars=");
        sb.append(next == null ? 0 : next.words.length());
        SpeechTiming.since("split", jNow, sb.toString());
        if (next == null) {
            this.position = this.text.length();
            save();
            finish(AppLanguage.text("已读完"));
            return;
        }
        this.position = next.start;
        if ("system".equals(this.source)) {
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
        long jNow = SpeechTiming.now();
        this.engineThread.execute(new SpeechService$$ExternalSyntheticLambda6(this, this.generation, jNow, chunk, this.voice, this.language, this.speed));
    }

    /* JADX INFO: renamed from: lambda$generate$7$com-opedread-SpeechService, reason: not valid java name */
    /* synthetic */ void m148lambda$generate$7$comopedreadSpeechService(int i, long j, Synthesis.Chunk chunk, String str, String str2, float f) {
        if (i != this.generation) {
            return;
        }
        SpeechTiming.since("worker_delay", j, "offset=" + chunk.start);
        File fileMakeRemote = null;
        try {
            fileMakeRemote = this.synthesis.makeRemote(str, str2, f, chunk.words);
            this.main.post(new SpeechService$$ExternalSyntheticLambda17(this, i, new Built(chunk, fileMakeRemote), chunk));
        } catch (Exception | LinkageError e) {
            if (fileMakeRemote != null) {
                fileMakeRemote.delete();
            }
            Log.w("OpedRead", "Narration engine failed", e);
            this.main.post(() -> reportSynthesisFailure(i, e));
        }
    }

    /* JADX INFO: renamed from: lambda$generate$5$com-opedread-SpeechService, reason: not valid java name */
    /* synthetic */ void m146lambda$generate$5$comopedreadSpeechService(int i, Built built, Synthesis.Chunk chunk) {
        if (i != this.generation || !this.wanted) {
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

    void reportSynthesisFailure(int i, Throwable th) {
        if (i == this.generation && this.wanted) {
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
        if ("auto".equals(this.preferences.getString("source", "auto")) && !"system".equals(this.source)) {
            this.source = "system";
            this.voice = this.preferences.getString(Synthesis.voiceKey("system", this.language), "");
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
        long jNow = SpeechTiming.now();
        MediaPlayer mediaPlayer = new MediaPlayer();
        this.player = mediaPlayer;
        try {
            mediaPlayer.setAudioAttributes(this.attributes);
            mediaPlayer.setDataSource(built.file.getAbsolutePath());
            int i = this.generation;
            mediaPlayer.setOnPreparedListener(new SpeechService$$ExternalSyntheticLambda7(this, i, jNow, built));
            mediaPlayer.setOnCompletionListener(new SpeechService$$ExternalSyntheticLambda8(this, i, built));
            mediaPlayer.setOnErrorListener(new SpeechService$$ExternalSyntheticLambda9(this, i));
            mediaPlayer.prepareAsync();
        } catch (IOException | RuntimeException failure) {
            fail(AppLanguage.text("无法播放这段音频"));
        }
    }

    /* JADX INFO: renamed from: lambda$playFile$8$com-opedread-SpeechService, reason: not valid java name */
    /* synthetic */ void m150lambda$playFile$8$comopedreadSpeechService(int i, long j, Built built, MediaPlayer mediaPlayer) {
        if (i == this.generation && this.player == mediaPlayer && this.wanted) {
            try {
                mediaPlayer.start();
                SpeechTiming.since("player_start", j, "offset=" + built.chunk.start);
                playing();
                Synthesis.Chunk next = Synthesis.next(this.text, this.book, built.chunk.end, this.language);
                if (next == null || !next.words.codePoints().anyMatch(new NarrationText$$ExternalSyntheticLambda0()) || this.waiting) {
                    return;
                }
                generate(next);
            } catch (IllegalStateException unused) {
                fail(AppLanguage.text("无法播放这段音频"));
            }
        }
    }

    /* JADX INFO: renamed from: lambda$playFile$9$com-opedread-SpeechService, reason: not valid java name */
    /* synthetic */ void m151lambda$playFile$9$comopedreadSpeechService(int i, Built built, MediaPlayer mediaPlayer) {
        if (i == this.generation && this.player == mediaPlayer && this.wanted) {
            completed(built);
        }
    }

    /* JADX INFO: renamed from: lambda$playFile$10$com-opedread-SpeechService, reason: not valid java name */
    /* synthetic */ boolean m149lambda$playFile$10$comopedreadSpeechService(int i, MediaPlayer mediaPlayer, int i2, int i3) {
        if (i != this.generation || this.player != mediaPlayer) {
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
            Voice voiceOrElse = voices.stream()
                    .filter(candidate -> isRequestedVoice(localeForLanguageTag, candidate))
                    .findFirst().orElse(null);
            if (voiceOrElse == null) {
                voiceOrElse = voices.stream()
                        .filter(candidate -> isOfflineVoiceFor(localeForLanguageTag, candidate))
                        .max(Comparator.comparingInt(Voice::getQuality)).orElse(null);
            }
            if (voiceOrElse != null) {
                this.system.setVoice(voiceOrElse);
            }
        }
        this.system.setSpeechRate(this.speed);
        this.system.setPitch(1.0f);
        StringBuilder sb = new StringBuilder();
        sb.append(this.generation);
        sb.append(":");
        int i = this.utteranceSerial + 1;
        this.utteranceSerial = i;
        sb.append(i);
        this.utterance = sb.toString();
        this.current = new Built(chunk, null);
        buffer();
        if (this.system.speak(chunk.words, 0, new Bundle(), this.utterance) == -1) {
            fail(AppLanguage.text("无法启动系统语音"));
        }
    }

    void postSystemReady(int i) {
        this.main.post(() -> onSystemReady(i));
    }

    void onSystemReady(int i) {
        if (this.destroyed) {
            return;
        }
        boolean z = i == 0;
        this.systemReady = z;
        this.systemFailed = !z;
        if (z) {
            configureSystem();
        }
        if (this.wanted && "system".equals(this.source)) {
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

    /* JADX INFO: renamed from: com.opedread.SpeechService$4, reason: invalid class name */
    class AnonymousClass4 extends UtteranceProgressListener {
        AnonymousClass4() {
        }

        /* JADX INFO: renamed from: lambda$onStart$0$com-opedread-SpeechService$4, reason: not valid java name */
        /* synthetic */ void m161lambda$onStart$0$comopedreadSpeechService$4(String str) {
            if (SpeechService.access$000(SpeechService.this) && str.equals(SpeechService.access$1500(SpeechService.this))) {
                SpeechService.access$800(SpeechService.this);
            }
        }

        @Override // android.speech.tts.UtteranceProgressListener
        public void onStart(String str) {
            SpeechService.access$1400(SpeechService.this).post(new SpeechService$4$$ExternalSyntheticLambda0(this, str));
        }

        @Override // android.speech.tts.UtteranceProgressListener
        public void onDone(String str) {
            SpeechService.access$1400(SpeechService.this).post(new SpeechService$4$$ExternalSyntheticLambda2(this, str));
        }

        /* JADX INFO: renamed from: lambda$onDone$1$com-opedread-SpeechService$4, reason: not valid java name */
        /* synthetic */ void m159lambda$onDone$1$comopedreadSpeechService$4(String str) {
            if (SpeechService.access$000(SpeechService.this) && str.equals(SpeechService.access$1500(SpeechService.this)) && SpeechService.access$600(SpeechService.this) != null) {
                SpeechService speechService = SpeechService.this;
                SpeechService.access$1700(speechService, SpeechService.access$600(speechService));
            }
        }

        @Override // android.speech.tts.UtteranceProgressListener
        public void onError(String str) {
            SpeechService.access$1400(SpeechService.this).post(new SpeechService$4$$ExternalSyntheticLambda1(this, str));
        }

        /* JADX INFO: renamed from: lambda$onError$2$com-opedread-SpeechService$4, reason: not valid java name */
        /* synthetic */ void m160lambda$onError$2$comopedreadSpeechService$4(String str) {
            if (SpeechService.access$000(SpeechService.this) && str.equals(SpeechService.access$1500(SpeechService.this))) {
                SpeechService.access$1600(SpeechService.this, AppLanguage.text("系统语音出错，请检查语音数据"));
            }
        }

        @Override // android.speech.tts.UtteranceProgressListener
        public void onError(String str, int i) {
            onError(str);
        }
    }

    private void configureSystem() {
        this.system.setAudioAttributes(this.attributes);
        this.system.setOnUtteranceProgressListener(new AnonymousClass4());
    }

    /* JADX WARN: Code duplicated, block: B:8:0x003f  */
    private void playing() {
        this.status = Status.PLAYING;
        SpeechTiming.mark("playing", "offset=" + this.position + " source=" + this.source);
        long jElapsedRealtime = SystemClock.elapsedRealtime();
        if (LocalVoice.isLocal(this.source)) {
            long j = this.lastPlayingSave;
            if (j == 0 || jElapsedRealtime - j >= 5000) {
                save();
                this.lastPlayingSave = jElapsedRealtime;
            }
        } else {
            save();
            this.lastPlayingSave = jElapsedRealtime;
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

    private void seek(int i) {
        if (this.book == null || this.text == null) {
            return;
        }
        this.localResume = null;
        invalidate();
        this.position = Math.max(0, Math.min(i, this.text.length()));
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

    private void jumpChapter(int i) {
        BookStore.Book book = this.book;
        if (book == null) {
            return;
        }
        seek(this.book.chapters.get(Math.max(0, Math.min(this.book.chapters.size() - 1, book.chapterAt(this.position) + i))).start);
    }

    private void setTimer(int i) {
        this.main.removeCallbacks(this.sleep);
        long jElapsedRealtime = i > 0 ? SystemClock.elapsedRealtime() + (((long) i) * 60000) : 0L;
        this.deadline = jElapsedRealtime;
        if (jElapsedRealtime > 0) {
            this.main.postDelayed(this.sleep, ((long) i) * 60000);
        }
        publish();
        notifyPlayback();
    }

    private void sleepFinished() {
        long j = this.deadline;
        if (j == 0) {
            return;
        }
        long jElapsedRealtime = j - SystemClock.elapsedRealtime();
        if (jElapsedRealtime > 0) {
            this.main.postDelayed(this.sleep, jElapsedRealtime);
        } else {
            this.deadline = 0L;
            pause(AppLanguage.text("定时已停止"));
        }
    }

    private void focusChanged(int i) {
        if (this.wanted) {
            if (i == -1 || i == -2 || i == -3) {
                pause(AppLanguage.text("朗读已暂停"));
            }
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

    private void pause(String str) {
        LocalPlayback localPlayback = this.localPlayback;
        if (localPlayback != null) {
            LocalPlayback.Resume resumeCancel = localPlayback.cancel(true);
            this.localResume = resumeCancel;
            if (resumeCancel != null) {
                this.position = resumeCancel.offset;
            }
            this.localPlayback = null;
            String str2 = this.text;
            if (str2 != null && this.position >= str2.length()) {
                finish(AppLanguage.text("已读完"));
                return;
            }
        }
        hold(Status.PAUSED, str);
    }

    private void fail(String str) {
        hold(Status.ERROR, AppLanguage.message(str));
    }

    private void finish(String str) {
        hold(Status.FINISHED, str);
    }

    private void hold(Status status, String str) {
        this.wanted = false;
        invalidate();
        this.status = status;
        this.note = str;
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
            stopForeground(2);
        }
        publish();
        notifyPlayback();
    }

    private void stop() {
        hold(Status.IDLE, "");
        this.notices.cancel(144);
        this.session.setActive(false);
        stopSelf();
    }

    private void save() {
        BookStore.Book book = this.book;
        int i = this.position;
        if (book != null) {
            BookStore.IO.execute(() -> persistPosition(book, i));
        }
    }

    void persistPosition(BookStore.Book book, int i) {
        this.library.savePosition(book, i);
    }

    private void publish() {
        BookStore.Book book = this.book;
        long j = book == null ? this.requestedBook : book.id;
        int i = this.position;
        Built built = this.current;
        snapshot = new State(j, i, built == null ? i : built.chunk.end, this.status, this.source, this.note, this.deadline);
        int i2 = this.status == Status.PAUSED ? 2 : 0;
        if (this.status == Status.PLAYING) {
            i2 = 3;
        }
        if (this.status == Status.BUFFERING) {
            i2 = 6;
        }
        if (this.status == Status.FINISHED) {
            i2 = 1;
        }
        if (this.status == Status.ERROR) {
            i2 = 7;
        }
        this.session.setPlaybackState(new PlaybackState.Builder().setActions(567L).setState(i2, -1L, this.status == Status.PLAYING ? this.speed : 0.0f).build());
        metadata();
        Iterator<Runnable> it = listeners.iterator();
        while (it.hasNext()) {
            it.next().run();
        }
    }

    private void metadata() {
        if (this.book == null) {
            return;
        }
        this.session.setMetadata(new MediaMetadata.Builder().putString("android.media.metadata.TITLE", this.book.title).putString("android.media.metadata.ARTIST", this.book.chapters.get(this.book.chapterAt(this.position)).title).build());
    }

    private PendingIntent open(long j) {
        return PendingIntent.getActivity(this, 10, new Intent(this, (Class<?>) MainActivity.class).setFlags(603979776).putExtra(BOOK, j), 201326592);
    }

    private PendingIntent command(String str, int i, boolean z) {
        Intent action = new Intent(this, (Class<?>) SpeechService.class).setAction(str);
        if (z) {
            return PendingIntent.getForegroundService(this, i, action, 67108864);
        }
        return PendingIntent.getService(this, i, action, 67108864);
    }

    private Notification notification() {
        BookStore.Book book = this.book;
        String str = book == null ? "OpedRead" : book.title;
        BookStore.Book book2 = this.book;
        String strText = book2 == null ? AppLanguage.text("正在打开") : book2.chapters.get(this.book.chapterAt(this.position)).title;
        if (this.status == Status.BUFFERING) {
            strText = AppLanguage.text("正在准备朗读");
        }
        if (!this.note.isEmpty() && !this.wanted) {
            strText = this.note;
        }
        Notification.Builder onlyAlertOnce = new Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_media_book).setContentTitle(str).setContentText(strText).setShowWhen(false).setVisibility(1).setOnlyAlertOnce(true);
        BookStore.Book book3 = this.book;
        Notification.Builder builderAddAction = onlyAlertOnce.setContentIntent(open(book3 == null ? this.requestedBook : book3.id)).setDeleteIntent(command(STOP, 15, false)).setOngoing(this.wanted).addAction(new Notification.Action.Builder(R.drawable.ic_media_back, AppLanguage.text("上一章"), command(PREVIOUS, 11, false)).build());
        boolean z = this.wanted;
        return builderAddAction.addAction(new Notification.Action.Builder(z ? R.drawable.ic_media_pause : R.drawable.ic_media_play, z ? AppLanguage.text("暂停") : AppLanguage.text("播放"), z ? command(PAUSE, 12, false) : command(TOGGLE, 13, true)).build()).addAction(new Notification.Action.Builder(R.drawable.ic_media_next, AppLanguage.text("下一章"), command(NEXT, 14, false)).build()).setStyle(new Notification.MediaStyle().setMediaSession(this.session.getSessionToken()).setShowActionsInCompactView(0, 1, 2)).build();
    }

    private void enterForeground() {
        Notification notification = notification();
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(144, notification, 2);
        } else {
            startForeground(144, notification);
        }
        this.foreground = true;
    }

    private void notifyPlayback() {
        if (this.foreground || this.book != null) {
            this.notices.notify(144, notification());
        }
    }

    @Override // android.app.Service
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
