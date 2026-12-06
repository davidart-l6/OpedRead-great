package com.opedread;

import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.SpannableString;
import android.text.TextUtils;
import android.text.style.BackgroundColorSpan;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityManager;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.Locale;
import java.util.Objects;

/* JADX INFO: loaded from: classes.dex */
final class Reader {
    private final MainActivity activity;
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
    private final Runnable countdown = () -> Reader.$r8$lambda$ex1t6JDy1wGycbb8o2A9BaVrjSk(this);
    private int trackingAt = -1;
    private int trackingEnd = -1;

    public static /* synthetic */ void $r8$lambda$HMZgJ8fb2RMNJpOOfp5IhC26Vas(Reader reader) {
        reader.dismissNoise();
    }

    /* JADX INFO: renamed from: $r8$lambda$I_h18-Rhd6Xtgb_7yOfck5_xU-w, reason: not valid java name */
    public static /* synthetic */ void m135$r8$lambda$I_h18Rhd6Xtgb_7yOfck5_xUw(Reader reader) {
        reader.toggle();
    }

    public static /* synthetic */ boolean $r8$lambda$ackQ2SWDZSY7NLWsNdHiC6gM4OI(Reader reader, View view, MotionEvent motionEvent) {
        return reader.horizontalGesture(view, motionEvent);
    }

    public static /* synthetic */ void $r8$lambda$ex1t6JDy1wGycbb8o2A9BaVrjSk(Reader reader) {
        reader.refreshTimer();
    }

    String narrationText() {
        return this.text;
    }

    /* JADX WARN: Type inference fix 'apply assigned field type' failed
    java.lang.UnsupportedOperationException: ArgType.getObject(), call class: class jadx.core.dex.instructions.args.ArgType$UnknownArg
    	at jadx.core.dex.instructions.args.ArgType.getObject(ArgType.java:596)
    	at jadx.core.dex.attributes.nodes.ClassTypeVarsAttr.getTypeVarsMapFor(ClassTypeVarsAttr.java:35)
    	at jadx.core.dex.nodes.utils.TypeUtils.replaceClassGenerics(TypeUtils.java:177)
    	at jadx.core.dex.visitors.typeinference.FixTypesVisitor.insertExplicitUseCast(FixTypesVisitor.java:397)
    	at jadx.core.dex.visitors.typeinference.FixTypesVisitor.tryFieldTypeWithNewCasts(FixTypesVisitor.java:359)
    	at jadx.core.dex.visitors.typeinference.FixTypesVisitor.applyFieldType(FixTypesVisitor.java:309)
    	at jadx.core.dex.visitors.typeinference.FixTypesVisitor.visit(FixTypesVisitor.java:94)
     */
    Reader(MainActivity mainActivity, BookStore.Book book, String str, int i) {
        this.activity = mainActivity;
        Ui ui = mainActivity.ui;
        this.ui = ui;
        this.preferences = mainActivity.preferences;
        this.book = book;
        this.text = str;
        this.position = i;
        FrameLayout frameLayout = new FrameLayout(mainActivity);
        this.view = frameLayout;
        LinearLayout linearLayoutColumn = ui.column();
        this.stack = linearLayoutColumn;
        frameLayout.addView(linearLayoutColumn, new FrameLayout.LayoutParams(-1, -1, 49));
        frameLayout.addOnLayoutChangeListener(this::fitReaderToWindow);
        LinearLayout linearLayoutRow = ui.row();
        ui.padding(linearLayoutRow, 12.0f, 4.0f, 12.0f, 3.0f);
        int i2 = ui.paint.accent;
        Objects.requireNonNull(mainActivity);
        linearLayoutRow.addView(ui.button("back", AppLanguage.text("返回书架"), i2, 0, () -> mainActivity.showShelf()));
        LinearLayout linearLayoutColumn2 = ui.column();
        ui.padding(linearLayoutColumn2, 2.0f, 0.0f, 4.0f, 0.0f);
        TextView textViewText = ui.text(book.title, 15.0f, ui.paint.ink, true);
        ui.single(textViewText);
        linearLayoutColumn2.addView(textViewText, ui.line(-2));
        if (Build.VERSION.SDK_INT >= 28) {
            linearLayoutColumn.setAccessibilityPaneTitle(AppLanguage.text("阅读 ") + book.title);
        }
        linearLayoutColumn2.addView(ui.space(4.0f));
        TextView textViewText2 = ui.text("", 11.0f, ui.paint.muted, false);
        this.crumb = textViewText2;
        ui.single(textViewText2);
        linearLayoutColumn2.addView(textViewText2, ui.line(-2));
        linearLayoutRow.addView(linearLayoutColumn2, new LinearLayout.LayoutParams(0, -2, 1.0f));
        linearLayoutRow.addView(ui.button("list", AppLanguage.text("章节目录"), ui.paint.accent, 0, () -> showChapters(mainActivity)));
        linearLayoutRow.addView(ui.button("type", AppLanguage.text("阅读外观"), ui.paint.accent, 0, () -> showAppearance(mainActivity)));
        linearLayoutColumn.addView(linearLayoutRow, ui.line(-2));
        View viewRule = ui.rule();
        LinearLayout.LayoutParams layoutParamsLine = ui.line(Math.max(1, ui.d(0.6f)));
        layoutParamsLine.setMargins(ui.d(24.0f), 0, ui.d(24.0f), 0);
        linearLayoutColumn.addView(viewRule, layoutParamsLine);
        FrameLayout frameLayout2 = new FrameLayout(mainActivity);
        this.content = frameLayout2;
        ui.padding(frameLayout2, 28.0f, 17.0f, 28.0f, 1.0f);
        TextView textViewText3 = ui.text("", 20.0f, ui.paint.ink, false);
        this.prose = textViewText3;
        textViewText3.setGravity(8388659);
        textViewText3.setTextIsSelectable(false);
        textViewText3.setIncludeFontPadding(false);
        if (Build.VERSION.SDK_INT >= 28) {
            textViewText3.setFallbackLineSpacing(true);
        }
        textViewText3.setBreakStrategy(0);
        textViewText3.setHyphenationFrequency(0);
        textViewText3.setImportantForAccessibility(1);
        frameLayout2.addView(textViewText3, new FrameLayout.LayoutParams(-1, -1));
        frameLayout2.setClipToPadding(true);
        linearLayoutColumn.addView(frameLayout2, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        textViewText3.setOnTouchListener((View.OnTouchListener) (callback013, callback113) -> Reader.$r8$lambda$ackQ2SWDZSY7NLWsNdHiC6gM4OI(this, callback013, callback113));
        textViewText3.addOnLayoutChangeListener(this::repaginateIfResized);
        LinearLayout linearLayoutRow2 = ui.row();
        ui.padding(linearLayoutRow2, 10.0f, 0.0f, 10.0f, 0.0f);
        Ui.Icon iconButton = ui.button("back", AppLanguage.text("上一页"), ui.paint.accent, 0, this::previousPage);
        this.prev = iconButton;
        Ui.Icon iconButton2 = ui.button("next", AppLanguage.text("下一页"), ui.paint.accent, 0, this::nextPage);
        this.next = iconButton2;
        linearLayoutRow2.addView(iconButton);
        LinearLayout linearLayoutColumn3 = ui.column();
        linearLayoutColumn3.setGravity(1);
        ui.padding(linearLayoutColumn3, 10.0f, 0.0f, 10.0f, 0.0f);
        TextView textViewText4 = ui.text("", 11.0f, ui.paint.muted, true);
        this.progressLabel = textViewText4;
        textViewText4.setGravity(17);
        textViewText4.setLetterSpacing(0.04f);
        linearLayoutColumn3.addView(textViewText4);
        linearLayoutColumn3.addView(ui.space(6.0f));
        Ui.Progress progress = new Ui.Progress(mainActivity, ui.paint.separator, ui.paint.accent);
        this.progress = progress;
        linearLayoutColumn3.addView(progress, new LinearLayout.LayoutParams(ui.d(117.0f), ui.d(2.0f)));
        linearLayoutRow2.addView(linearLayoutColumn3, new LinearLayout.LayoutParams(0, -2, 1.0f));
        linearLayoutRow2.addView(iconButton2);
        linearLayoutColumn.addView(linearLayoutRow2, ui.line(-2));
        TextView textViewText5 = ui.text("", 13.0f, ui.paint.accent, false);
        this.notices = textViewText5;
        textViewText5.setGravity(17);
        textViewText5.setAccessibilityLiveRegion(1);
        ui.padding(textViewText5, 13.0f, 7.0f, 13.0f, 7.0f);
        textViewText5.setVisibility(8);
        LinearLayout.LayoutParams layoutParamsLine2 = ui.line(-2);
        layoutParamsLine2.setMargins(ui.d(20.0f), 0, ui.d(20.0f), ui.d(5.0f));
        linearLayoutColumn.addView(textViewText5, layoutParamsLine2);
        LinearLayout linearLayoutRow3 = ui.row();
        this.dock = linearLayoutRow3;
        linearLayoutRow3.setBackground(ui.outlined(ui.paint.surface, 26.0f, ui.paint.separator));
        ui.padding(linearLayoutRow3, 7.0f, 6.0f, 7.0f, 6.0f);
        int i3 = ui.paint.accent;
        Panels panels = mainActivity.panels;
        Objects.requireNonNull(panels);
        Ui.Icon iconButton3 = ui.button("timer", AppLanguage.text("定时停止"), i3, 0, new Reader$$ExternalSyntheticLambda5(panels));
        this.timerButton = iconButton3;
        linearLayoutRow3.addView(iconButton3);
        LinearLayout linearLayoutRow4 = ui.row();
        this.play = linearLayoutRow4;
        linearLayoutRow4.setGravity(17);
        linearLayoutRow4.setMinimumHeight(ui.d(50.0f));
        ui.padding(linearLayoutRow4, 9.0f, 7.0f, 10.0f, 7.0f);
        ui.interactive(linearLayoutRow4, ui.paint.accent, 19.0f, new Reader$$ExternalSyntheticLambda4(this));
        Ui.Icon icon = ui.icon("play", ui.paint.primaryInk, 22.0f);
        this.audioIcon = icon;
        icon.setImportantForAccessibility(2);
        linearLayoutRow4.addView(icon, new LinearLayout.LayoutParams(ui.d(27.0f), ui.d(25.0f)));
        linearLayoutRow4.addView(ui.space(5.0f));
        TextView textViewText6 = ui.text(AppLanguage.text("朗读"), 15.0f, ui.paint.primaryInk, true);
        this.audioLabel = textViewText6;
        textViewText6.setImportantForAccessibility(2);
        linearLayoutRow4.addView(textViewText6);
        ui.a11yButton(linearLayoutRow4, AppLanguage.text("开始朗读"));
        linearLayoutRow3.addView(linearLayoutRow4, new LinearLayout.LayoutParams(0, -2, 1.0f));
        Ui.Icon iconButton4 = ui.button("wave", AppLanguage.text("声音与语速"), ui.paint.accent, 0, () -> showVoiceSettings(mainActivity));
        this.settingsButton = iconButton4;
        linearLayoutRow3.addView(iconButton4);
        LinearLayout.LayoutParams layoutParamsLine3 = ui.line(-2);
        layoutParamsLine3.setMargins(ui.d(16.0f), 0, ui.d(16.0f), ui.d(7.0f));
        linearLayoutColumn.addView(linearLayoutRow3, layoutParamsLine3);
        LinearLayout linearLayoutColumn4 = ui.column();
        this.overlay = linearLayoutColumn4;
        linearLayoutColumn4.setVisibility(8);
        FrameLayout.LayoutParams layoutParams = new FrameLayout.LayoutParams(-1, -2, 81);
        layoutParams.setMargins(ui.d(17.0f), 0, ui.d(17.0f), ui.d(125.0f));
        frameLayout.addView(linearLayoutColumn4, layoutParams);
        appearance();
        refreshTimer();
    }

    /* JADX INFO: renamed from: lambda$new$0$com-opedread-Reader, reason: not valid java name */
    /* synthetic */ void fitReaderToWindow(View view, int i, int i2, int i3, int i4, int i5, int i6, int i7, int i8) {
        int iMin = Math.min(i3 - i, this.ui.d(720.0f));
        FrameLayout.LayoutParams layoutParams = (FrameLayout.LayoutParams) this.stack.getLayoutParams();
        if (iMin <= 0 || layoutParams.width == iMin) {
            return;
        }
        layoutParams.width = iMin;
        this.stack.setLayoutParams(layoutParams);
    }

    /* JADX INFO: renamed from: lambda$new$1$com-opedread-Reader, reason: not valid java name */
    /* synthetic */ void showChapters(MainActivity mainActivity) {
        mainActivity.panels.chapters(this);
    }

    /* JADX INFO: renamed from: lambda$new$2$com-opedread-Reader, reason: not valid java name */
    /* synthetic */ void showAppearance(MainActivity mainActivity) {
        mainActivity.panels.appearance(this);
    }

    /* JADX INFO: renamed from: lambda$new$3$com-opedread-Reader, reason: not valid java name */
    /* synthetic */ void repaginateIfResized(View view, int i, int i2, int i3, int i4, int i5, int i6, int i7, int i8) {
        int i9 = i3 - i;
        int i10 = i4 - i2;
        if (i9 <= 0 || i10 <= 0) {
            return;
        }
        if (i9 == this.pageWidth && i10 == this.pageHeight) {
            return;
        }
        this.pageWidth = i9;
        this.pageHeight = i10;
        repaginate();
    }

    /* JADX INFO: renamed from: lambda$new$4$com-opedread-Reader, reason: not valid java name */
    /* synthetic */ void previousPage() {
        turn(-1, true);
    }

    /* JADX INFO: renamed from: lambda$new$5$com-opedread-Reader, reason: not valid java name */
    /* synthetic */ void nextPage() {
        turn(1, true);
    }

    /* JADX INFO: renamed from: lambda$new$6$com-opedread-Reader, reason: not valid java name */
    /* synthetic */ void showVoiceSettings(MainActivity mainActivity) {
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
        ui.interactive(play, accent, 19.0f, new Reader$$ExternalSyntheticLambda4(this));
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
        this.pages = new ReadingPage.Paginator(this.book, this.text, this.prose.getPaint(), this.pageWidth, this.pageHeight - this.ui.d(3.0f), this.lineGap, this.rightToLeft);
        show(this.position, 0);
    }

    private boolean horizontalGesture(View view, MotionEvent motionEvent) {
        int i;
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
                i = x < 0.0f ? 1 : -1;
                if (this.rightToLeft) {
                    i = -i;
                }
                if ((i > 0 && this.page.end < this.text.length()) || (i < 0 && this.page.start > 0)) {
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
                i = x2 < 0.0f ? 1 : -1;
                if (this.rightToLeft) {
                    i = -i;
                }
                turn(i, true);
            } else {
                resetDrag();
            }
            return true;
        }
        if (motionEvent.getActionMasked() == 3) {
            resetDrag();
        }
        return true;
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

    void selectChapter(int i) {
        if (this.pages == null) {
            return;
        }
        show(i, i >= this.position ? 1 : -1);
        remember();
    }

    private void turn(int i, boolean z) {
        ReadingPage readingPage = this.page;
        if (readingPage == null || this.pages == null) {
            return;
        }
        if (i <= 0 || readingPage.end < this.text.length()) {
            if (i >= 0 || this.page.start > 0) {
                show(i > 0 ? this.page.end : this.pages.previousStart(this.page.start), i);
                if (z) {
                    remember();
                }
            }
        }
    }

    private void remember() {
        int i = this.position;
        BookStore.IO.execute(() -> m144lambda$remember$7$comopedreadReader(i));
        SpeechService.State state = SpeechService.state();
        if (state.book == this.book.id) {
            if (state.active() || state.status == SpeechService.Status.PAUSED) {
                this.activity.speak("seek", this.book.id, i);
            }
        }
    }

    /* JADX INFO: renamed from: lambda$remember$7$com-opedread-Reader, reason: not valid java name */
    /* synthetic */ void m144lambda$remember$7$comopedreadReader(int i) {
        this.activity.store.savePosition(this.book, i);
    }

    private void show(int i, int i2) {
        ReadingPage.Paginator paginator = this.pages;
        if (paginator == null) {
            return;
        }
        ReadingPage readingPagePage = paginator.page(i);
        this.page = readingPagePage;
        this.position = readingPagePage.start;
        paintPage();
        this.prose.animate().cancel();
        if (i2 != 0 && Ui.motion()) {
            this.prose.setTranslationX(this.ui.d(21.0f) * i2 * (this.rightToLeft ? -1 : 1));
            this.prose.setAlpha(0.55f);
            this.prose.animate().translationX(0.0f).alpha(1.0f).setDuration(210L).setInterpolator(new PathInterpolator(0.22f, 0.72f, 0.25f, 1.0f)).start();
        } else {
            this.prose.setAlpha(1.0f);
            this.prose.setTranslationX(0.0f);
        }
        int iChapterAt = this.book.chapterAt(this.position);
        this.crumb.setText(AppLanguage.text(this.book.chapters.get(iChapterAt).title));
        this.crumb.setVisibility((this.book.chapters.get(iChapterAt).start != this.position || this.book.chapters.get(iChapterAt).title.equals("正文")) ? 0 : 8);
        refreshProgress();
        this.prev.setEnabled(this.position > 0);
        this.prev.setAlpha(this.position > 0 ? 1.0f : 0.4f);
        this.next.setEnabled(this.page.end < this.text.length());
        this.next.setAlpha(this.page.end >= this.text.length() ? 0.4f : 1.0f);
    }

    private void refreshProgress() {
        SpeechService.State state = SpeechService.state();
        int iPercent = BookStore.percent((state.book == this.book.id && state.active()) ? state.position : this.position, this.text.length());
        if (state.book == this.book.id && state.status == SpeechService.Status.FINISHED) {
            iPercent = 100;
        }
        this.progressLabel.setText(iPercent + "%");
        this.progressLabel.setContentDescription(AppLanguage.text("阅读进度 ") + iPercent + "%");
        this.progress.progress(iPercent);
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
        int iMax = Math.max(0, state.position - this.page.start);
        int iMin = Math.min(spannableString.length(), state.end - this.page.start);
        if (iMax < iMin) {
            spannableString.setSpan(new BackgroundColorSpan(Ui.c(Color.red(this.pageColor) < 100 ? "#365245" : "#D8ECDD")), iMax, iMin, 33);
        }
        this.prose.setText(spannableString);
    }

    /* JADX WARN: Code duplicated, block: B:86:0x0162  */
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
        boolean z = false;
        if (state.book == this.book.id && state.active()) {
            this.activity.speak("pause", this.book.id, 0);
            return;
        }
        if (state.book == this.book.id && this.page != null && ((state.status == SpeechService.Status.PAUSED || state.status == SpeechService.Status.ERROR) && state.position >= this.page.start && state.position <= this.page.end)) {
            z = true;
        }
        this.activity.speak("play", this.book.id, z ? state.position : this.position);
    }

    private void refreshTimer() {
        String strText;
        if (this.closed) {
            return;
        }
        this.main.removeCallbacks(this.countdown);
        long j = SpeechService.state().timer;
        int iMax = this.preferences.getInt("pending.timer", 0);
        if (j > 0) {
            iMax = (int) Math.max(0L, ((j - SystemClock.elapsedRealtime()) + 59999) / 60000);
        }
        Ui.Icon icon = this.timerButton;
        Ui.Palette palette = this.readerPalette;
        icon.change("timer", iMax > 0 ? palette.primaryInk : palette.accent);
        Ui ui = this.ui;
        Ui.Icon icon2 = this.timerButton;
        int i = iMax > 0 ? this.readerPalette.accent : 0;
        Panels panels = this.activity.panels;
        Objects.requireNonNull(panels);
        ui.interactive(icon2, i, 30.0f, new Reader$$ExternalSyntheticLambda5(panels));
        Ui.Icon icon3 = this.timerButton;
        if (iMax > 0) {
            strText = AppLanguage.text("定时停止，") + iMax + AppLanguage.text(" 分钟");
        } else {
            strText = AppLanguage.text("定时停止");
        }
        icon3.setContentDescription(strText);
        if (j > 0) {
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
        LinearLayout linearLayoutRow = this.ui.row();
        Ui ui2 = this.ui;
        linearLayoutRow.addView(ui2.icon("volume", ui2.paint.warningInk, 19.0f), new LinearLayout.LayoutParams(this.ui.d(30.0f), this.ui.d(34.0f)));
        Ui ui3 = this.ui;
        TextView textViewText = ui3.text(AppLanguage.text("周围有些吵，需要提高音量吗？"), 15.0f, ui3.paint.warningInk, true);
        textViewText.setAccessibilityLiveRegion(1);
        linearLayoutRow.addView(textViewText, new LinearLayout.LayoutParams(0, -2, 1.0f));
        this.overlay.addView(linearLayoutRow, this.ui.line(-2));
        LinearLayout linearLayoutRow2 = this.ui.row();
        linearLayoutRow2.setGravity(8388629);
        linearLayoutRow2.addView(this.ui.pill(AppLanguage.text("暂不用"), false, () -> Reader.$r8$lambda$HMZgJ8fb2RMNJpOOfp5IhC26Vas(this)));
        linearLayoutRow2.addView(this.ui.space(8.0f));
        linearLayoutRow2.addView(this.ui.pill(AppLanguage.text("提高一级"), true, () -> m143lambda$noise$9$comopedreadReader(audioManager)));
        this.overlay.addView(linearLayoutRow2, this.ui.line(-2));
        this.overlay.setVisibility(0);
    }

    /* JADX INFO: renamed from: lambda$noise$9$com-opedread-Reader, reason: not valid java name */
    /* synthetic */ void m143lambda$noise$9$comopedreadReader(AudioManager audioManager) {
        audioManager.adjustStreamVolume(3, 1, 1);
        dismissNoise();
    }

    private void dismissNoise() {
        this.showingNoise = false;
        this.overlay.setVisibility(8);
    }

    void close() {
        this.closed = true;
        this.main.removeCallbacksAndMessages(null);
        this.prose.animate().cancel();
    }
}
