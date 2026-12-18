package com.opedread;

import android.app.Dialog;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.Layout;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.BackgroundColorSpan;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.Locale;
import java.util.Objects;

final class Reader {
    private final MainActivity activity;
    private final BookStore.Reading reading;
    private final IllustrationLoader illustrations;
    private IllustrationSpan[] visiblePictures = new IllustrationSpan[0];
    private Dialog preview;
    private final Ui.Icon audioIcon;
    private final TextView audioLabel;
    final BookStore.Book book;
    private boolean closed;
    private final FrameLayout content;
    private final TextView crumb;
    private final LinearLayout dock;
    private int ink;
    private float lineGap;
    private final Ui.Icon next;
    private final TextView notices;
    private final LinearLayout overlay;
    private ReadingPage page;
    private int pageColor;
    private int pageHeight;
    private int pageWidth;
    private ReadingPage.Paginator pages;
    private final LinearLayout play;
    private int position;
    private final SharedPreferences preferences;
    private final Ui.Icon prev;
    private final Ui.Progress progress;
    private final TextView progressLabel;
    private final TextView prose;
    private Ui.Palette readerPalette;
    private boolean rightToLeft;
    private final Ui.Icon settingsButton;
    private boolean showingNoise;
    private final LinearLayout stack;
    private float startX;
    private float startY;
    private final String text;
    private final Ui.Icon timerButton;
    private final Ui ui;
    final FrameLayout view;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable countdown = () -> this.refreshTimer();
    private int trackingAt = -1;
    private int trackingEnd = -1;

    String narrationText() {
        return this.text;
    }

    Reader(MainActivity mainActivity, BookStore.Reading reading, int initialOffset) {
        this.activity = mainActivity;
        this.reading = reading;
        this.illustrations = reading.pictures.isEmpty() ? null : new IllustrationLoader(reading.original);
        Ui ui = mainActivity.ui;
        this.ui = ui;
        this.preferences = mainActivity.preferences;
        this.book = reading.book;
        this.text = reading.text;
        this.position = initialOffset;
        FrameLayout frameLayout = new FrameLayout(mainActivity);
        this.view = frameLayout;
        LinearLayout readerPage = ui.column();
        this.stack = readerPage;
        frameLayout.addView(readerPage, new FrameLayout.LayoutParams(-1, -1, 49));
        frameLayout.addOnLayoutChangeListener(this::fitReaderToWindow);
        LinearLayout toolbar = ui.row();
        ui.padding(toolbar, 12.0f, 4.0f, 12.0f, 3.0f);
        int toolbarAccent = ui.paint.accent;
        Objects.requireNonNull(mainActivity);
        toolbar.addView(ui.button("back", AppLanguage.text("返回书架"), toolbarAccent, 0, () -> mainActivity.showShelf()));
        LinearLayout bookHeading = ui.column();
        ui.padding(bookHeading, 2.0f, 0.0f, 4.0f, 0.0f);
        TextView bookTitle = ui.text(book.title, 15.0f, ui.paint.ink, true);
        ui.single(bookTitle);
        bookHeading.addView(bookTitle, ui.line(-2));
        if (Build.VERSION.SDK_INT >= 28) {
            readerPage.setAccessibilityPaneTitle(AppLanguage.text("阅读 ") + book.title);
        }
        bookHeading.addView(ui.space(4.0f));
        TextView bookAuthor = ui.text("", 11.0f, ui.paint.muted, false);
        this.crumb = bookAuthor;
        ui.single(bookAuthor);
        bookHeading.addView(bookAuthor, ui.line(-2));
        toolbar.addView(bookHeading, new LinearLayout.LayoutParams(0, -2, 1.0f));
        toolbar.addView(ui.button("list", AppLanguage.text("章节目录"), ui.paint.accent, 0, () -> showChapters(mainActivity)));
        toolbar.addView(ui.button("type", AppLanguage.text("阅读外观"), ui.paint.accent, 0, () -> showAppearance(mainActivity)));
        readerPage.addView(toolbar, ui.line(-2));
        View toolbarDivider = ui.rule();
        LinearLayout.LayoutParams dividerPlacement = ui.line(Math.max(1, ui.d(0.6f)));
        dividerPlacement.setMargins(ui.d(24.0f), 0, ui.d(24.0f), 0);
        readerPage.addView(toolbarDivider, dividerPlacement);
        FrameLayout frameLayout2 = new FrameLayout(mainActivity);
        this.content = frameLayout2;
        ui.padding(frameLayout2, 28.0f, 17.0f, 28.0f, 1.0f);
        TextView readingText = ui.text("", 20.0f, ui.paint.ink, false);
        this.prose = readingText;
        if (illustrations != null) {
            prose.setAccessibilityDelegate(new PictureActions());
        }
        readingText.setGravity(8388659);
        readingText.setTextIsSelectable(false);
        readingText.setIncludeFontPadding(false);
        if (Build.VERSION.SDK_INT >= 28) {
            readingText.setFallbackLineSpacing(true);
        }
        readingText.setBreakStrategy(ReadingPage.breakStrategy());
        readingText.setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE);
        readingText.setImportantForAccessibility(1);
        frameLayout2.addView(readingText, new FrameLayout.LayoutParams(-1, -1));
        frameLayout2.setClipToPadding(true);
        readerPage.addView(frameLayout2, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        readingText.setOnTouchListener((touchedView, motion) -> this.horizontalGesture(touchedView, motion));
        readingText.addOnLayoutChangeListener(this::repaginateIfResized);
        LinearLayout pageNavigation = ui.row();
        ui.padding(pageNavigation, 10.0f, 0.0f, 10.0f, 0.0f);
        Ui.Icon iconButton = ui.button("back", AppLanguage.text("上一页"), ui.paint.accent, 0, this::previousPage);
        this.prev = iconButton;
        Ui.Icon iconButton2 = ui.button("next", AppLanguage.text("下一页"), ui.paint.accent, 0, this::nextPage);
        this.next = iconButton2;
        pageNavigation.addView(iconButton);
        LinearLayout progressColumn = ui.column();
        progressColumn.setGravity(1);
        ui.padding(progressColumn, 10.0f, 0.0f, 10.0f, 0.0f);
        TextView bookProgress = ui.text("", 11.0f, ui.paint.muted, true);
        this.progressLabel = bookProgress;
        bookProgress.setGravity(17);
        bookProgress.setLetterSpacing(0.04f);
        progressColumn.addView(bookProgress);
        progressColumn.addView(ui.space(6.0f));
        Ui.Progress progress = new Ui.Progress(mainActivity, ui.paint.separator, ui.paint.accent);
        this.progress = progress;
        progressColumn.addView(progress, new LinearLayout.LayoutParams(ui.d(117.0f), ui.d(2.0f)));
        pageNavigation.addView(progressColumn, new LinearLayout.LayoutParams(0, -2, 1.0f));
        pageNavigation.addView(iconButton2);
        readerPage.addView(pageNavigation, ui.line(-2));
        TextView narrationStatus = ui.text("", 13.0f, ui.paint.accent, false);
        this.notices = narrationStatus;
        narrationStatus.setGravity(17);
        narrationStatus.setAccessibilityLiveRegion(1);
        ui.padding(narrationStatus, 13.0f, 7.0f, 13.0f, 7.0f);
        narrationStatus.setVisibility(View.GONE);
        LinearLayout.LayoutParams pagePlacement = ui.line(-2);
        pagePlacement.setMargins(ui.d(20.0f), 0, ui.d(20.0f), ui.d(5.0f));
        readerPage.addView(narrationStatus, pagePlacement);
        LinearLayout playbackBar = ui.row();
        this.dock = playbackBar;
        playbackBar.setBackground(ui.outlined(ui.paint.surface, 26.0f, ui.paint.separator));
        ui.padding(playbackBar, 7.0f, 6.0f, 7.0f, 6.0f);
        int controlAccent = ui.paint.accent;
        Panels panels = mainActivity.panels;
        Objects.requireNonNull(panels);
        Ui.Icon iconButton3 = ui.button("timer", AppLanguage.text("定时停止"), controlAccent, 0, () -> panels.timer());
        this.timerButton = iconButton3;
        playbackBar.addView(iconButton3);
        LinearLayout playButton = ui.row();
        this.play = playButton;
        playButton.setGravity(17);
        playButton.setMinimumHeight(ui.d(50.0f));
        ui.padding(playButton, 9.0f, 7.0f, 10.0f, 7.0f);
        ui.interactive(playButton, ui.paint.accent, 19.0f, () -> this.toggle());
        Ui.Icon icon = ui.icon("play", ui.paint.primaryInk, 22.0f);
        this.audioIcon = icon;
        icon.setImportantForAccessibility(2);
        playButton.addView(icon, new LinearLayout.LayoutParams(ui.d(27.0f), ui.d(25.0f)));
        playButton.addView(ui.space(5.0f));
        TextView playButtonLabel = ui.text(AppLanguage.text("朗读"), 15.0f, ui.paint.primaryInk, true);
        this.audioLabel = playButtonLabel;
        playButtonLabel.setImportantForAccessibility(2);
        playButton.addView(playButtonLabel);
        ui.a11yButton(playButton, AppLanguage.text("开始朗读"));
        playbackBar.addView(playButton, new LinearLayout.LayoutParams(0, -2, 1.0f));
        Ui.Icon iconButton4 = ui.button("wave", AppLanguage.text("声音与语速"), ui.paint.accent, 0, () -> showVoiceSettings(mainActivity));
        this.settingsButton = iconButton4;
        playbackBar.addView(iconButton4);
        LinearLayout.LayoutParams playBarPlacement = ui.line(-2);
        playBarPlacement.setMargins(ui.d(16.0f), 0, ui.d(16.0f), ui.d(7.0f));
        readerPage.addView(playbackBar, playBarPlacement);
        LinearLayout noiseBanner = ui.column();
        this.overlay = noiseBanner;
        noiseBanner.setVisibility(View.GONE);
        FrameLayout.LayoutParams layoutParams = new FrameLayout.LayoutParams(-1, -2, 81);
        layoutParams.setMargins(ui.d(17.0f), 0, ui.d(17.0f), ui.d(125.0f));
        frameLayout.addView(noiseBanner, layoutParams);
        appearance();
        refreshTimer();
    }

    void fitReaderToWindow(View view, int left, int top, int right, int bottom, int oldLeft, int oldTop, int oldRight, int oldBottom) {
        int columnWidth = Math.min(right - left, this.ui.d(720.0f));
        FrameLayout.LayoutParams layoutParams = (FrameLayout.LayoutParams) this.stack.getLayoutParams();
        if (columnWidth <= 0 || layoutParams.width == columnWidth) {
            return;
        }
        layoutParams.width = columnWidth;
        this.stack.setLayoutParams(layoutParams);
    }

    void showChapters(MainActivity mainActivity) {
        mainActivity.panels.chapters(this);
    }

    void showAppearance(MainActivity mainActivity) {
        mainActivity.panels.appearance(this);
    }

    void repaginateIfResized(View view, int left, int top, int right, int bottom, int oldLeft, int oldTop, int oldRight, int oldBottom) {
        int availableWidth = right - left;
        int availableHeight = bottom - top;
        if (availableWidth <= 0 || availableHeight <= 0) {
            return;
        }
        if (availableWidth == this.pageWidth && availableHeight == this.pageHeight) {
            return;
        }
        this.pageWidth = availableWidth;
        this.pageHeight = availableHeight;
        repaginate();
    }

    void previousPage() {
        turn(-1, true);
    }

    void nextPage() {
        turn(1, true);
    }

    void showVoiceSettings(MainActivity mainActivity) {
        mainActivity.panels.voice(this);
    }

    void appearance() {
        String theme = preferences.getString("page.theme", "system");
        boolean dark = "dark".equals(theme);
        boolean paper = "paper".equals(theme);
        pageColor = dark ? Ui.c("#171D1A") : paper ? Ui.c("#F5EFDF") : ui.paint.paper;
        ink = dark ? Ui.c("#E6F0E9") : paper ? Ui.c("#342D20") : ui.paint.ink;
        view.setBackgroundColor(pageColor);
        activity.root.setBackgroundColor(pageColor);
        boolean darkReader = dark || (!paper && ui.paint.dark);
        activity.bars(!darkReader);
        readerPalette = new Ui.Palette(darkReader);
        int accent = readerPalette.accent;
        int muted = readerPalette.muted;
        crumb.setTextColor(muted);
        progressLabel.setTextColor(muted);
        progress.colors(readerPalette.separator, accent);
        prev.change("back", accent);
        next.change("next", accent);
        LinearLayout toolbar = (LinearLayout) stack.getChildAt(0);
        ((Ui.Icon) toolbar.getChildAt(0)).change("back", accent);
        ((Ui.Icon) toolbar.getChildAt(2)).change("list", accent);
        ((Ui.Icon) toolbar.getChildAt(3)).change("type", accent);
        ((TextView) ((LinearLayout) toolbar.getChildAt(1)).getChildAt(0)).setTextColor(ink);
        stack.getChildAt(1).setBackgroundColor(readerPalette.separator);
        dock.setBackground(ui.outlined(readerPalette.surface, 26.0f, readerPalette.separator));
        audioLabel.setTextColor(readerPalette.primaryInk);
        SpeechService.State speech = SpeechService.state();
        audioIcon.change(speech.active() && speech.book == book.id ? "pause" : "play",
                readerPalette.primaryInk);
        ui.interactive(play, accent, 19.0f, () -> this.toggle());
        settingsButton.change("wave", accent);
        notices.setTextColor(accent);

        Locale locale = Locale.forLanguageTag(Synthesis.language(preferences, book));
        rightToLeft = TextUtils.getLayoutDirectionFromLocale(locale) == View.LAYOUT_DIRECTION_RTL;
        prose.setTextLocale(locale);
        prose.setTextDirection(rightToLeft ? View.TEXT_DIRECTION_FIRST_STRONG_RTL : View.TEXT_DIRECTION_FIRST_STRONG_LTR);
        prose.setTypeface(Typeface.create(preferences.getBoolean("serif", true) ? "serif" : "sans-serif", Typeface.NORMAL));
        prose.setTextSize(preferences.getInt("font", 20));
        prose.setTextColor(ink);
        lineGap = ui.d(preferences.getInt("spacing", 8));
        prose.setLineSpacing(lineGap, 1.0f);
        repaginate();
        refreshTimer();
    }

    private void repaginate() {
        if (this.closed || this.pageWidth <= 0 || this.pageHeight <= 0) {
            return;
        }
        this.pages = new ReadingPage.Paginator(reading, prose.getPaint(), pageWidth,
                pageHeight - ui.d(3.0f), lineGap, rightToLeft);
        show(this.position, 0);
    }

    private boolean horizontalGesture(View view, MotionEvent motionEvent) {
        int pageDirection;
        AccessibilityManager accessibilityManager = (AccessibilityManager) this.activity.getSystemService(AccessibilityManager.class);
        if (accessibilityManager != null && accessibilityManager.isTouchExplorationEnabled()) {
            return false;
        }
        if (motionEvent.getActionMasked() == 0) {
            this.prose.animate().cancel();
            this.startX = motionEvent.getX();
            this.startY = motionEvent.getY();
            return true;
        }
        if (motionEvent.getActionMasked() == 2 && Ui.motion() && this.page != null) {
            float x = motionEvent.getX() - this.startX;
            float y = motionEvent.getY() - this.startY;
            if (Math.abs(x) > this.ui.d(10.0f) && Math.abs(x) > Math.abs(y) * 1.3f) {
                pageDirection = x < 0.0f ? 1 : -1;
                if (this.rightToLeft) {
                    pageDirection = -pageDirection;
                }
                if ((pageDirection > 0 && this.page.end < this.text.length()) || (pageDirection < 0 && this.page.start > 0)) {
                    this.prose.setTranslationX(Math.max(-this.ui.d(38.0f), Math.min(this.ui.d(38.0f), x * 0.16f)));
                    this.prose.setAlpha(0.91f);
                }
            }
            return true;
        }
        if (motionEvent.getActionMasked() == 1) {
            float x2 = motionEvent.getX() - this.startX;
            float y2 = motionEvent.getY() - this.startY;
            if (Math.abs(x2) > this.ui.d(34.0f) && Math.abs(x2) > Math.abs(y2) * 1.3f) {
                pageDirection = x2 < 0.0f ? 1 : -1;
                if (this.rightToLeft) {
                    pageDirection = -pageDirection;
                }
                turn(pageDirection, true);
            } else {
                resetDrag();
                if (Math.abs(x2) <= ui.d(10) && Math.abs(y2) <= ui.d(10)) {
                    for (IllustrationSpan span : visiblePictures) {
                        if (span.contains(startX - prose.getTotalPaddingLeft(), startY - prose.getTotalPaddingTop())) {
                            showPicture(span);
                            break;
                        }
                    }
                }
            }
            return true;
        }
        if (motionEvent.getActionMasked() == 3) {
            resetDrag();
        }
        return true;
    }

    private void showPicture(IllustrationSpan span) {
        if (closed || illustrations == null || activity.isFinishing() || activity.isDestroyed()
                || (preview != null && preview.isShowing())) {
            return;
        }
        preview = IllustrationPreview.show(activity, span, illustrations);
        preview.setOnDismissListener(dialog -> {
            if (preview == dialog) {
                preview = null;
            }
        });
    }

    private void displayPictures() {
        if (illustrations == null) {
            return;
        }
        visiblePictures = page.illustrations();
        illustrations.show(visiblePictures, prose, pageColor, ink);
        if (visiblePictures.length == 0) {
            prose.setContentDescription(null);
            return;
        }
        Spanned content = (Spanned) page.content;
        StringBuilder description = new StringBuilder(content.toString());
        for (int i = visiblePictures.length - 1; i >= 0; i--) {
            IllustrationSpan span = visiblePictures[i];
            description.replace(content.getSpanStart(span), content.getSpanEnd(span), span.label());
        }
        prose.setContentDescription(description);
    }

    private final class PictureActions extends View.AccessibilityDelegate {
        private static final int OPEN_IMAGE = 0x02020000;

        @Override
        public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(host, info);
            for (int i = 0; i < visiblePictures.length; i++) {
                String label = AppLanguage.text("查看插图") + " · " + visiblePictures[i].label();
                info.addAction(new AccessibilityNodeInfo.AccessibilityAction(OPEN_IMAGE + i, label));
            }
        }

        @Override
        public boolean performAccessibilityAction(View host, int action, android.os.Bundle args) {
            int index = action - OPEN_IMAGE;
            if (index >= 0 && index < visiblePictures.length) {
                showPicture(visiblePictures[index]);
                return true;
            }
            return super.performAccessibilityAction(host, action, args);
        }
    }

    private void resetDrag() {
        if (Ui.motion()) {
            this.prose.animate().translationX(0.0f).alpha(1.0f).setDuration(125L).start();
        } else {
            this.prose.setTranslationX(0.0f);
            this.prose.setAlpha(1.0f);
        }
    }

    int position() {
        return this.position;
    }

    void selectChapter(int chapterStart) {
        if (this.pages == null) {
            return;
        }
        show(chapterStart, chapterStart >= this.position ? 1 : -1);
        remember();
    }

    private void turn(int direction, boolean saveProgress) {
        ReadingPage currentPage = page;
        if (currentPage == null || pages == null) {
            return;
        }
        if ((direction > 0 && currentPage.end >= text.length()) || (direction < 0 && currentPage.start <= 0)) {
            return;
        }
        int nextOffset = direction > 0 ? currentPage.end : pages.previousStart(currentPage.start);
        show(nextOffset, direction);
        if (saveProgress) {
            remember();
        }
    }

    private void remember() {
        int savedOffset = this.position;
        BookStore.IO.execute(() -> saveReadingPosition(savedOffset));
        SpeechService.State state = SpeechService.state();
        if (state.book == this.book.id) {
            if (state.active() || state.status == SpeechService.Status.PAUSED) {
                this.activity.speak(SpeechService.SEEK, this.book.id, savedOffset);
            }
        }
    }

    void saveReadingPosition(int savedOffset) {
        this.activity.store.savePosition(this.book, savedOffset);
    }

    private void show(int requestedOffset, int animationDirection) {
        ReadingPage.Paginator paginator = this.pages;
        if (paginator == null) {
            return;
        }
        ReadingPage readingPagePage = paginator.page(requestedOffset);
        this.page = readingPagePage;
        this.position = readingPagePage.start;
        paintPage();
        displayPictures();
        this.prose.animate().cancel();
        if (animationDirection != 0 && Ui.motion()) {
            this.prose.setTranslationX(this.ui.d(21.0f) * animationDirection * (this.rightToLeft ? -1 : 1));
            this.prose.setAlpha(0.55f);
            this.prose.animate().translationX(0.0f).alpha(1.0f).setDuration(210L).setInterpolator(new PathInterpolator(0.22f, 0.72f, 0.25f, 1.0f)).start();
        } else {
            this.prose.setAlpha(1.0f);
            this.prose.setTranslationX(0.0f);
        }
        int chapterIndex = this.book.chapterAt(this.position);
        this.crumb.setText(AppLanguage.text(this.book.chapters.get(chapterIndex).title));
        TextTools.Chapter chapter = book.chapters.get(chapterIndex);
        boolean showTitle = chapter.start != position || chapter.title.equals("正文");
        crumb.setVisibility(showTitle ? View.VISIBLE : View.GONE);
        refreshProgress();
        this.prev.setEnabled(this.position > 0);
        this.prev.setAlpha(this.position > 0 ? 1.0f : 0.4f);
        this.next.setEnabled(this.page.end < this.text.length());
        this.next.setAlpha(this.page.end >= this.text.length() ? 0.4f : 1.0f);
    }

    private void refreshProgress() {
        SpeechService.State state = SpeechService.state();
        int percentRead = BookStore.percent((state.book == this.book.id && state.active()) ? state.position : this.position, this.text.length());
        if (state.book == this.book.id && state.status == SpeechService.Status.FINISHED) {
            percentRead = 100;
        }
        this.progressLabel.setText(percentRead + "%");
        this.progressLabel.setContentDescription(AppLanguage.text("阅读进度 ") + percentRead + "%");
        this.progress.progress(percentRead);
    }

    private void paintPage() {
        if (this.page == null) {
            return;
        }
        SpeechService.State state = SpeechService.state();
        if (!state.active() || state.book != this.book.id || state.position >= this.page.end || state.end <= this.page.start || state.end == state.position) {
            this.prose.setText(this.page.content);
            return;
        }
        SpannableString spannableString = new SpannableString(this.page.content);
        int highlightStart = Math.max(0, state.position - this.page.start);
        int highlightEnd = Math.min(spannableString.length(), state.end - this.page.start);
        if (highlightStart < highlightEnd) {
            spannableString.setSpan(new BackgroundColorSpan(Ui.c(Color.red(this.pageColor) < 100 ? "#365245" : "#D8ECDD")), highlightStart, highlightEnd, 33);
        }
        this.prose.setText(spannableString);
    }

    void updateSpeech() {
        if (closed) {
            return;
        }
        SpeechService.State speech = SpeechService.state();
        boolean readingThisBook = speech.book == book.id;
        boolean active = readingThisBook && speech.active();
        boolean paused = readingThisBook && speech.status == SpeechService.Status.PAUSED;
        String buttonText = active
                ? AppLanguage.text(speech.status == SpeechService.Status.BUFFERING ? "准备中" : "暂停")
                : AppLanguage.text(paused ? "继续朗读" : "朗读");
        audioLabel.setText(buttonText);
        audioIcon.change(active ? "pause" : "play", readerPalette.primaryInk);
        play.setContentDescription(AppLanguage.text(active ? "暂停朗读" : paused ? "继续朗读" : "开始朗读"));
        updateSpeechNotice(readingThisBook ? speech.message : "", speech.status);

        int nextHighlightStart = active ? speech.position : -1;
        int nextHighlightEnd = active ? speech.end : -1;
        if (page != null && active && (speech.position < page.start || speech.position >= page.end)) {
            boolean forward = speech.position >= page.end;
            int position = forward && speech.position - page.end < 35 ? page.end : speech.position;
            show(position, forward ? 1 : -1);
        } else if (trackingAt != nextHighlightStart || trackingEnd != nextHighlightEnd) {
            paintPage();
        }
        trackingAt = nextHighlightStart;
        trackingEnd = nextHighlightEnd;
        refreshProgress();
        if (!active && showingNoise) {
            dismissNoise();
        }
        refreshTimer();
    }

    private void updateSpeechNotice(String message, SpeechService.Status status) {
        if (message.contentEquals(notices.getText())) {
            return;
        }
        notices.setText(message);
        notices.setVisibility(message.isEmpty() ? View.GONE : View.VISIBLE);
        notices.setEnabled(!message.isEmpty());
        if (!message.isEmpty() && status == SpeechService.Status.ERROR) {
            boolean openAppInfo = AppLanguage.text(VoiceVoxClient.PAGE_SIZE_NOTICE).equals(message);
            Runnable action = openAppInfo ? activity::openAppInfo : () -> activity.panels.voice(this);
            ui.interactive(notices, readerPalette.tint, 13.0f, action);
            ui.a11yButton(notices, openAppInfo ? message : message + AppLanguage.text("，打开语音设置"));
        } else {
            notices.setBackground(null);
            notices.setOnClickListener(null);
            notices.setContentDescription(null);
            notices.setClickable(false);
        }
    }

    private void toggle() {
        SpeechTiming.mark("tap", "book=" + this.book.id);
        SpeechService.State state = SpeechService.state();
        boolean resumeNarration = false;
        if (state.book == this.book.id && state.active()) {
            this.activity.speak(SpeechService.PAUSE, this.book.id, 0);
            return;
        }
        if (state.book == this.book.id && this.page != null && ((state.status == SpeechService.Status.PAUSED || state.status == SpeechService.Status.ERROR) && state.position >= this.page.start && state.position <= this.page.end)) {
            resumeNarration = true;
        }
        this.activity.speak(SpeechService.PLAY, this.book.id, resumeNarration ? state.position : this.position);
    }

    private void refreshTimer() {
        String timerDescription;
        if (this.closed) {
            return;
        }
        this.main.removeCallbacks(this.countdown);
        long timerDeadline = SpeechService.state().timer;
        int remainingMinutes = this.preferences.getInt("pending.timer", 0);
        if (timerDeadline > 0) {
            remainingMinutes = (int) Math.max(0L, ((timerDeadline - SystemClock.elapsedRealtime()) + 59999) / 60000);
        }
        Ui.Icon icon = this.timerButton;
        Ui.Palette palette = this.readerPalette;
        icon.change("timer", remainingMinutes > 0 ? palette.primaryInk : palette.accent);
        Ui ui = this.ui;
        Ui.Icon icon2 = this.timerButton;
        int timerAccent = remainingMinutes > 0 ? this.readerPalette.accent : 0;
        Panels panels = this.activity.panels;
        Objects.requireNonNull(panels);
        ui.interactive(icon2, timerAccent, 30.0f, () -> panels.timer());
        Ui.Icon icon3 = this.timerButton;
        if (remainingMinutes > 0) {
            timerDescription = AppLanguage.text("定时停止，") + remainingMinutes + AppLanguage.text(" 分钟");
        } else {
            timerDescription = AppLanguage.text("定时停止");
        }
        icon3.setContentDescription(timerDescription);
        if (timerDeadline > 0) {
            this.main.postDelayed(this.countdown, 1000L);
        }
    }

    void noise() {
        if (this.showingNoise) {
            return;
        }
        AudioManager audioManager = (AudioManager) this.activity.getSystemService(AudioManager.class);
        if (audioManager.getStreamVolume(3) >= audioManager.getStreamMaxVolume(3)) {
            return;
        }
        this.showingNoise = true;
        this.overlay.removeAllViews();
        LinearLayout linearLayout = this.overlay;
        Ui ui = this.ui;
        linearLayout.setBackground(ui.outlined(ui.paint.warning, 18.0f, this.ui.paint.separator));
        this.overlay.setElevation(this.ui.d(4.0f));
        this.ui.padding(this.overlay, 13.0f, 9.0f, 12.0f, 9.0f);
        LinearLayout promptHeader = this.ui.row();
        Ui ui2 = this.ui;
        promptHeader.addView(ui2.icon("volume", ui2.paint.warningInk, 19.0f), new LinearLayout.LayoutParams(this.ui.d(30.0f), this.ui.d(34.0f)));
        Ui ui3 = this.ui;
        TextView promptText = ui3.text(AppLanguage.text("周围有些吵，需要提高音量吗？"), 15.0f, ui3.paint.warningInk, true);
        promptText.setAccessibilityLiveRegion(1);
        promptHeader.addView(promptText, new LinearLayout.LayoutParams(0, -2, 1.0f));
        this.overlay.addView(promptHeader, this.ui.line(-2));
        LinearLayout volumeActions = this.ui.row();
        volumeActions.setGravity(8388629);
        volumeActions.addView(this.ui.pill(AppLanguage.text("暂不用"), false, () -> this.dismissNoise()));
        volumeActions.addView(this.ui.space(8.0f));
        volumeActions.addView(this.ui.pill(AppLanguage.text("提高一级"), true, () -> raiseVolumeAndDismissPrompt(audioManager)));
        this.overlay.addView(volumeActions, this.ui.line(-2));
        this.overlay.setVisibility(View.VISIBLE);
    }

    void raiseVolumeAndDismissPrompt(AudioManager audioManager) {
        audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE,
                    AudioManager.FLAG_SHOW_UI);
        dismissNoise();
    }

    private void dismissNoise() {
        this.showingNoise = false;
        this.overlay.setVisibility(View.GONE);
    }

    void close() {
        this.closed = true;
        if (preview != null) {
            preview.dismiss();
        }
        if (illustrations != null) {
            illustrations.close();
        }
        this.main.removeCallbacksAndMessages(null);
        this.prose.animate().cancel();
    }
}
