package com.opedread;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Insets;
import android.graphics.Paint;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;


import java.util.ArrayList;
import java.util.Collections;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity {
    private static final ExecutorService CHECKS = Executors.newFixedThreadPool(2, MainActivity::settingsThread);
    static final int ENABLE_MIC = 33;
    static final int SELECT_FILE = 31;
    static final int SELECT_TREE = 32;
    private int buttonInsetBottom;
    private int buttonInsetLeft;
    private int buttonInsetRight;
    private TextView feedbackView;
    private boolean importing;
    private boolean inFront;
    private boolean lightBars;
    private ListView list;
    Sheet openSheet;
    private VoicePacks.Send packWatch;
    VoicePacks packs;
    Panels panels;
    SharedPreferences preferences;
    private EditText query;
    private QuietMonitor quiet;
    Reader reader;
    FrameLayout root;
    private int screenToken;
    private boolean search;
    private LinearLayout shelf;
    private VoicePacks.Send speechWatch;
    BookStore store;
    Ui ui;
    private List<BookStore.Book> books = Collections.EMPTY_LIST;
    private String feedback = "";
    private List<NovelFiles.Item> encodingRetries = Collections.EMPTY_LIST;
    private final View.OnLayoutChangeListener shelfWidth = this::fitShelfToWindow;








    static Thread settingsThread(Runnable runnable) {
        return new Thread(runnable, "Reader settings");
    }

    @Override
    public void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        AppLanguage.init(this);
        this.ui = new Ui(this);
        this.store = BookStore.get(this);
        this.preferences = Synthesis.prefs(this);
        this.packs = VoicePacks.get(this);
        this.panels = new Panels(this);
        this.quiet = new QuietMonitor(this, () -> showAmbientNoisePrompt(), () -> disableUnavailableNoiseMonitoring());
        WindowRoot windowRoot = new WindowRoot(this);
        this.root = windowRoot;
        windowRoot.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        this.root.addOnLayoutChangeListener(this.shelfWidth);
        setContentView(this.root);
        edgeToEdge();
        setVolumeControlStream(3);
        if (Build.VERSION.SDK_INT >= 33) {
            registerPredictiveBack();
        }
        renderShelf();
        refreshShelf();
        this.speechWatch = SpeechService.watch(() -> this.speechChanged());
        this.packWatch = this.packs.subscription(() -> warmSpeechAfterDownload());
        long longExtra = bundle == null ? getIntent().getLongExtra("book", 0L) : bundle.getLong("book");
        int savedPosition = bundle != null ? bundle.getInt("offset", -1) : -1;
        if (longExtra != 0) {
            openBook(longExtra, savedPosition);
        }
    }

    void showAmbientNoisePrompt() {
        Reader reader = this.reader;
        if (reader != null) {
            reader.noise();
        }
    }

    void disableUnavailableNoiseMonitoring() {
        this.preferences.edit().putBoolean("monitor", false).apply();
        toast(AppLanguage.text("麦克风暂时不可用"));
    }

    class WindowRoot extends FrameLayout {
        private final Paint background;

        WindowRoot(Context context) {
            super(context);
            this.background = new Paint();
        }

        @Override
        public void onDrawForeground(Canvas canvas) {
            Canvas canvas2;
            super.onDrawForeground(canvas);
            this.background.setColor(Ui.c(MainActivity.this.lightBars ? "#243630" : "#171D1A"));
            if (MainActivity.this.buttonInsetBottom > 0) {
                canvas.drawRect(0.0f, getHeight() - MainActivity.this.buttonInsetBottom, getWidth(), getHeight(), this.background);
                canvas2 = canvas;
            } else {
                canvas2 = canvas;
            }
            if (MainActivity.this.buttonInsetLeft > 0) {
                canvas2.drawRect(0.0f, 0.0f, MainActivity.this.buttonInsetLeft, getHeight(), this.background);
            }
            if (MainActivity.this.buttonInsetRight > 0) {
                canvas2.drawRect(getWidth() - MainActivity.this.buttonInsetRight, 0.0f, getWidth(), getHeight(), this.background);
            }
        }
    }

    void warmSpeechAfterDownload() {
        VoicePacks.Transfer transfer = this.packs.transfer();
        if (transfer.active || transfer.percent != 100) {
            return;
        }
        warmSpeech();
    }

    private void edgeToEdge() {
        getWindow().setStatusBarColor(0);
        getWindow().setNavigationBarColor(0);
        if (Build.VERSION.SDK_INT >= 29) {
            getWindow().setNavigationBarContrastEnforced(false);
        }
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
        } else {
            getWindow().getDecorView().setSystemUiVisibility(1792);
        }
        this.root.setOnApplyWindowInsetsListener((view, insets) -> this.applyWindowInsets(view, insets));
        bars(!this.ui.paint.dark);
    }

    WindowInsets applyWindowInsets(View view, WindowInsets windowInsets) {
        if (Build.VERSION.SDK_INT >= 30) {
            Insets insets = windowInsets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            this.root.setPadding(insets.left, insets.top, insets.right, insets.bottom);
            Insets insets2 = windowInsets.getInsets(WindowInsets.Type.tappableElement());
            if (this.buttonInsetLeft == insets2.left && this.buttonInsetRight == insets2.right && this.buttonInsetBottom == insets2.bottom) {
                return windowInsets;
            }
            this.buttonInsetLeft = insets2.left;
            this.buttonInsetRight = insets2.right;
            this.buttonInsetBottom = insets2.bottom;
            bars(this.lightBars);
            return windowInsets;
        }
        this.root.setPadding(windowInsets.getSystemWindowInsetLeft(), windowInsets.getSystemWindowInsetTop(), windowInsets.getSystemWindowInsetRight(), windowInsets.getSystemWindowInsetBottom());
        return windowInsets;
    }

    void bars(boolean light) {
        this.lightBars = light;
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController insetsController = getWindow().getInsetsController();
            if (insetsController != null) {
                int systemUiFlags = light ? WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS : 0;
                if (light && this.buttonInsetBottom == 0 && this.buttonInsetLeft == 0 && this.buttonInsetRight == 0) {
                    systemUiFlags |= WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                }
                insetsController.setSystemBarsAppearance(systemUiFlags,
                        WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                                | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
            }
            this.root.invalidate();
            return;
        }
        View decorView = getWindow().getDecorView();
        decorView.setSystemUiVisibility((decorView.getSystemUiVisibility() & (-8209)) | (light ? 8208 : 0));
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            bars(this.lightBars);
        }
    }

    private void registerPredictiveBack() {
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0, () -> this.back());
        }
    }

    // Legacy fallback. Android 13+ uses registerPredictiveBack() above.
    @android.annotation.SuppressLint("GestureBackNavigation")
    @Override
    public void onBackPressed() {
        back();
    }

    private void back() {
        Sheet sheet = this.openSheet;
        if (sheet != null) {
            sheet.dialog.dismiss();
            return;
        }
        if (this.reader != null) {
            showShelf();
        } else if (this.search) {
            this.search = false;
            renderShelf();
        } else {
            finish();
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        long longExtra = intent.getLongExtra("book", 0L);
        if (longExtra > 0) {
            Reader reader = this.reader;
            if (reader == null || reader.book.id != longExtra) {
                openBook(longExtra, -1);
            }
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle bundle) {
        super.onSaveInstanceState(bundle);
        Reader reader = this.reader;
        if (reader != null) {
            bundle.putLong("book", reader.book.id);
            bundle.putInt("offset", this.reader.position());
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        this.inFront = true;
        speechChanged();
        warmSpeech();
    }

    @Override
    protected void onPause() {
        this.inFront = false;
        if (this.reader != null) {
            LocalVoice.get(this).cancelWarm();
        }
        this.quiet.stop();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        VoicePacks.Send send = this.speechWatch;
        if (send != null) {
            send.close();
        }
        VoicePacks.Send send2 = this.packWatch;
        if (send2 != null) {
            send2.close();
        }
        this.quiet.stop();
        Sheet sheet = this.openSheet;
        if (sheet != null) {
            sheet.dialog.dismiss();
        }
        Reader reader = this.reader;
        if (reader != null) {
            reader.close();
        }
        super.onDestroy();
    }

    private void speechChanged() {
        Reader reader = this.reader;
        if (reader != null) {
            reader.updateSpeech();
        }
        updateMonitor();
    }

    void updateMonitor() {
        SpeechService.State state = SpeechService.state();
        this.quiet.playback(state.status == SpeechService.Status.PLAYING);
        if (this.inFront && this.reader != null && state.book == this.reader.book.id && state.active() && this.preferences.getBoolean("monitor", false)
                && checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            this.quiet.start();
        } else {
            this.quiet.stop();
        }
    }

    void enableMonitor(boolean enabled) {
        if (enabled && checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 33);
        } else {
            this.preferences.edit().putBoolean("monitor", enabled).apply();
            updateMonitor();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != 33) {
            return;
        }
        boolean granted = false;
        if (grantResults.length > 0 && grantResults[0] == 0) {
            granted = true;
        }
        this.preferences.edit().putBoolean("monitor", granted).apply();
        if (!granted) {
            toast(AppLanguage.text("已关闭环境音提示"));
        }
        updateMonitor();
        if (this.openSheet != null) {
            this.panels.listeningExtras();
        }
    }

    void brighten(float brightness) {
        WindowManager.LayoutParams attributes = getWindow().getAttributes();
        if (Math.abs(attributes.screenBrightness - brightness) < 0.003f) {
            return;
        }
        attributes.screenBrightness = brightness;
        getWindow().setAttributes(attributes);
    }

    void readingWindow() {
        brighten(this.preferences.getFloat("brightness", -1.0f));
        if (this.preferences.getBoolean("stay.awake", false)) {
            getWindow().addFlags(128);
        } else {
            getWindow().clearFlags(128);
        }
    }

    void openBook(long bookId, int requestedPosition) {
        int requestToken = ++screenToken;
        BookStore.IO.execute(() -> loadBookOnDisk(bookId, requestToken, requestedPosition));
    }

    private void loadBookOnDisk(long bookId, int requestToken, int requestedPosition) {
        try {
            BookStore.Reading reading = store.open(bookId);
            if (reading != null) {
                runOnUiThread(() -> showLoadedBook(requestToken, reading, requestedPosition));
                return;
            }
        } catch (Exception failure) {
            Log.w("OpedRead", "Loading reader text failed: " + failure.getClass().getSimpleName());
        }
        runOnUiThread(() -> reportBookOpenFailure(requestToken));
    }

    private void showLoadedBook(int requestToken, BookStore.Reading reading, int requestedPosition) {
        BookStore.Book book = reading.book;
        if (screenToken != requestToken || isFinishing() || isDestroyed()) {
            return;
        }
        if (openSheet != null) {
            openSheet.dialog.dismiss();
        }
        if (reader != null) {
            reader.close();
        }
        SpeechService.State narration = SpeechService.state();
        boolean playingThisBook = narration.book == book.id && narration.active();
        int savedOrRequestedPosition = requestedPosition < 0 ? book.position : requestedPosition;
        int openedPosition = playingThisBook ? narration.position : savedOrRequestedPosition;
        reader = new Reader(this, reading, openedPosition);
        root.removeAllViews();
        root.addView(reader.view, new FrameLayout.LayoutParams(-1, -1));
        readingWindow();
        reader.updateSpeech();
        updateMonitor();
        warmSpeech();
        if (!playingThisBook) {
            BookStore.IO.execute(() -> store.savePosition(book, openedPosition));
        }
    }

    private void reportBookOpenFailure(int requestToken) {
        if (screenToken == requestToken) {
            toast(AppLanguage.text("无法打开小说"));
        }
    }

    void showShelf() {
        this.screenToken++;
        if (this.reader != null) {
            LocalVoice.get(this).cancelWarm();
            this.reader.close();
            this.reader = null;
        }
        getWindow().clearFlags(128);
        brighten(-1.0f);
        bars(!this.ui.paint.dark);
        updateMonitor();
        this.search = false;
        renderShelf();
        refreshShelf();
    }

    private void refreshShelf() {
        BookStore.IO.execute(() -> this.loadShelfOnDisk());
    }

    void loadShelfOnDisk() {
        List<BookStore.Book> libraryBooks = this.store.books();
        runOnUiThread(() -> this.displayShelfBooks(libraryBooks));
    }

    void displayShelfBooks(List list) {
        if (isDestroyed() || isFinishing()) {
            return;
        }
        this.books = list;
        if (this.reader == null) {
            renderShelf();
        }
    }

    private void renderShelf() {
        if (this.reader != null) {
            return;
        }
        this.root.removeAllViews();
        this.root.setBackgroundColor(this.ui.paint.canvas);
        LinearLayout shelfPage = this.ui.column();
        this.shelf = shelfPage;
        shelfPage.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        this.root.addView(this.shelf, new FrameLayout.LayoutParams(Math.min(getResources().getDisplayMetrics().widthPixels, this.ui.d(650.0f)), -1, 49));
        LinearLayout toolbar = this.ui.row();
        this.ui.padding(toolbar, 23.0f, 6.0f, 19.0f, 4.0f);
        FrameLayout frameLayout = new FrameLayout(this);
        Ui ui = this.ui;
        frameLayout.setBackground(ui.round(ui.paint.tint, 12.0f));
        Ui ui2 = this.ui;
        frameLayout.addView(ui2.icon("mark", ui2.paint.accent, 20.0f), new FrameLayout.LayoutParams(-1, -1));
        frameLayout.setImportantForAccessibility(2);
        toolbar.addView(frameLayout, new LinearLayout.LayoutParams(this.ui.d(37.0f), this.ui.d(37.0f)));
        Ui ui3 = this.ui;
        TextView wordmark = ui3.text("OpedRead", 19.0f, ui3.paint.ink, true);
        wordmark.setLetterSpacing(-0.025f);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(0, -2, 1.0f);
        layoutParams.leftMargin = this.ui.d(10.0f);
        toolbar.addView(wordmark, layoutParams);
        if (this.books.size() > 4) {
            Ui ui4 = this.ui;
            boolean searching = this.search;
            toolbar.addView(ui4.button(searching ? "close" : "search", searching ? AppLanguage.text("关闭搜索") : AppLanguage.text("搜索小说"), ui4.paint.muted, 0, this::toggleShelfSearch));
        }
        Ui ui5 = this.ui;
        AppLanguage.addShelfSwitch(this, ui5, toolbar);
        int importIconColor = ui5.paint.primaryInk;
        int importBackground = this.ui.paint.accent;
        Panels panels = this.panels;
        Objects.requireNonNull(panels);
        toolbar.addView(ui5.button("plus", AppLanguage.text("导入小说"), importIconColor, importBackground, () -> panels.importMenu()));
        this.shelf.addView(toolbar, this.ui.line(-2));
        this.query = null;
        if (this.search) {
            EditText editText = new EditText(this);
            this.query = editText;
            editText.setSingleLine(true);
            this.query.setTextSize(16.0f);
            this.query.setTextColor(this.ui.paint.ink);
            this.query.setHintTextColor(this.ui.paint.muted);
            this.query.setHint(AppLanguage.text("搜索书名"));
            EditText searchBox = this.query;
            Ui ui6 = this.ui;
            searchBox.setBackground(ui6.round(ui6.paint.surface, 18.0f));
            this.ui.padding(this.query, 16.0f, 11.0f, 16.0f, 11.0f);
            LinearLayout.LayoutParams searchPlacement = this.ui.line(-2);
            searchPlacement.setMargins(this.ui.d(23.0f), this.ui.d(7.0f), this.ui.d(23.0f), this.ui.d(4.0f));
            this.shelf.addView(this.query, searchPlacement);
            this.query.addTextChangedListener(new ShelfQueryWatcher());
        }
        fillShelf("");
    }

    void toggleShelfSearch() {
        EditText editText;
        this.search = !this.search;
        renderShelf();
        if (!this.search || (editText = this.query) == null) {
            return;
        }
        editText.requestFocus();
        this.query.post(this::showShelfSearchKeyboard);
    }

    void showShelfSearchKeyboard() {
        EditText field = this.query;
        InputMethodManager keyboard = getSystemService(InputMethodManager.class);
        if (field != null && field.isAttachedToWindow() && keyboard != null) {
            keyboard.showSoftInput(field, InputMethodManager.SHOW_IMPLICIT);
        }
    }

    class ShelfQueryWatcher implements TextWatcher {
        @Override
        public void afterTextChanged(Editable editable) {
        }

        @Override
        public void beforeTextChanged(CharSequence charSequence, int start, int removedCount, int addedCount) {
        }

        ShelfQueryWatcher() {
        }

        @Override
        public void onTextChanged(CharSequence charSequence, int start, int previousCount, int currentCount) {
            MainActivity.this.fillShelf(charSequence.toString());
        }
    }

    void fitShelfToWindow(View view, int left, int top, int right, int bottom, int oldLeft, int oldTop, int oldRight, int oldBottom) {
        LinearLayout linearLayout;
        if (this.reader != null || (linearLayout = this.shelf) == null) {
            return;
        }
        ViewParent parent = linearLayout.getParent();
        FrameLayout frameLayout = this.root;
        if (parent != frameLayout) {
            return;
        }
        int contentWidth = Math.min(this.ui.d(650.0f), (frameLayout.getWidth() - this.root.getPaddingLeft()) - this.root.getPaddingRight());
        ViewGroup.LayoutParams layoutParams = this.shelf.getLayoutParams();
        if (contentWidth <= 0 || layoutParams.width == contentWidth) {
            return;
        }
        layoutParams.width = contentWidth;
        this.shelf.setLayoutParams(layoutParams);
    }

    private void fillShelf(String queryText) {
        View emptyState;
        ListView listView = this.list;
        if (listView != null) {
            ViewParent parent = listView.getParent();
            LinearLayout linearLayout = this.shelf;
            if (parent == linearLayout) {
                linearLayout.removeView(this.list);
            }
        }
        List<BookStore.Book> matchingBooks = new ArrayList<>();
        String filter = queryText.toLowerCase(Locale.ROOT).trim();
        for (BookStore.Book book : this.books) {
            if (book.title.toLowerCase(Locale.ROOT).contains(filter)) {
                matchingBooks.add(book);
            }
        }
        ListView bookList = new ListView(this);
        this.list = bookList;
        bookList.setDivider(null);
        this.list.setSelector(new ColorDrawable(0));
        this.list.setVerticalScrollBarEnabled(false);
        this.list.setClipToPadding(false);
        this.ui.padding(this.list, 22.0f, 0.0f, 22.0f, 22.0f);
        LinearLayout header = this.ui.column();
        this.ui.padding(header, 0.0f, 23.0f, 0.0f, 4.0f);
        LinearLayout titleRow = this.ui.row();
        Ui ui = this.ui;
        TextView shelfTitle = ui.text(AppLanguage.text("书架"), 38.0f, ui.paint.ink, true);
        shelfTitle.setLetterSpacing(-0.035f);
        this.ui.heading(shelfTitle);
        titleRow.addView(shelfTitle, new LinearLayout.LayoutParams(0, -2, 1.0f));
        if (!this.books.isEmpty()) {
            titleRow.addView(this.ui.text(AppLanguage.bookCount(matchingBooks.size()), 14.0f, this.ui.paint.muted, false));
        }
        header.addView(titleRow, this.ui.line(-2));
        Ui ui2 = this.ui;
        TextView textViewText2 = ui2.text("", 14.0f, ui2.paint.accent, true);
        this.feedbackView = textViewText2;
        textViewText2.setAccessibilityLiveRegion(1);
        setFeedbackText();
        header.addView(this.feedbackView, this.ui.line(-2));
        BookStore.Book resumeBook = (matchingBooks.isEmpty() || this.search) ? null : matchingBooks.get(0);
        if (resumeBook != null && resumeBook.opened > 0) {
            header.addView(this.ui.space(18.0f));
            header.addView(resumeCard(resumeBook), this.ui.line(-2));
        }
        if (matchingBooks.isEmpty()) {
            if (this.books.isEmpty()) {
                emptyState = emptyShelf();
            } else {
                Ui ui3 = this.ui;
                emptyState = ui3.text(AppLanguage.text("没有找到匹配的小说"), 16.0f, ui3.paint.muted, false);
            }
            header.addView(emptyState);
        } else {
            header.addView(this.ui.space(23.0f));
            Ui ui4 = this.ui;
            TextView allBooksTitle = ui4.text(AppLanguage.text("全部小说"), 17.0f, ui4.paint.ink, true);
            this.ui.heading(allBooksTitle);
            header.addView(allBooksTitle, this.ui.line(-2));
            header.addView(this.ui.space(8.0f));
        }
        this.list.addHeaderView(header, null, false);
        this.list.setAdapter(new ShelfAdapter(matchingBooks));
        this.shelf.addView(this.list, new LinearLayout.LayoutParams(-1, 0, 1.0f));
    }

    private View emptyShelf() {
        LinearLayout emptyContent = this.ui.column();
        emptyContent.setGravity(1);
        this.ui.padding(emptyContent, 17.0f, 19.0f, 17.0f, 0.0f);
        emptyContent.addView(new Ui.EmptyArt(this, this.ui.paint), new LinearLayout.LayoutParams(this.ui.d(132.0f), this.ui.d(132.0f)));
        emptyContent.addView(this.ui.space(9.0f));
        Ui ui = this.ui;
        TextView emptyTitle = ui.text(AppLanguage.text("还没有小说"), 23.0f, ui.paint.ink, true);
        emptyTitle.setGravity(17);
        emptyContent.addView(emptyTitle, this.ui.line(-2));
        emptyContent.addView(this.ui.space(9.0f));
        Ui ui2 = this.ui;
        TextView importHint = ui2.text(AppLanguage.text("从设备导入 TXT 或 EPUB"), 15.0f, ui2.paint.muted, false);
        importHint.setGravity(17);
        emptyContent.addView(importHint, this.ui.line(-2));
        emptyContent.addView(this.ui.space(23.0f));
        TextView importFolder = this.ui.pill(AppLanguage.text("导入文件夹"), true, this::chooseFolder);
        importFolder.setMinWidth(this.ui.d(152.0f));
        emptyContent.addView(importFolder);
        emptyContent.addView(this.ui.space(6.0f));
        Ui ui3 = this.ui;
        int fileButtonColor = ui3.paint.accent;
        String selectFileLabel = AppLanguage.text("选择 TXT 或 EPUB");
        TextView importFiles = ui3.text(selectFileLabel, 15.0f, fileButtonColor, true);
        importFiles.setGravity(17);
        importFiles.setMinHeight(this.ui.d(48.0f));
        this.ui.padding(importFiles, 16.0f, 6.0f, 16.0f, 6.0f);
        this.ui.interactive(importFiles, 0, 18.0f, this::chooseFiles);
        this.ui.a11yButton(importFiles, selectFileLabel);
        emptyContent.addView(importFiles);
        Ui ui4 = this.ui;
        int sampleButtonColor = ui4.paint.muted;
        String sampleLabel = AppLanguage.text("试读《潮汐来信》");
        TextView sampleButton = ui4.text(sampleLabel, 14.0f, sampleButtonColor, false);
        sampleButton.setGravity(17);
        sampleButton.setMinHeight(this.ui.d(48.0f));
        this.ui.padding(sampleButton, 16.0f, 6.0f, 16.0f, 6.0f);
        this.ui.interactive(sampleButton, 0, 17.0f, this::addSample);
        this.ui.a11yButton(sampleButton, sampleLabel);
        emptyContent.addView(sampleButton);
        return emptyContent;
    }

    private LinearLayout resumeCard(BookStore.Book book) {
        LinearLayout card = this.ui.column();
        boolean finished = book.progress() >= 100;
        Ui ui = this.ui;
        ui.interactive(card, ui.paint.hero, 26.0f, () -> this.openResumeCardBook(book, finished));
        this.ui.padding(card, 16.0f, 15.0f, 15.0f, 14.0f);
        LinearLayout cardRow = this.ui.row();
        cardRow.addView(new Ui.Cover(this, book), new LinearLayout.LayoutParams(this.ui.d(58.0f), this.ui.d(75.0f)));
        LinearLayout bookDetails = this.ui.column();
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(0, -2, 1.0f);
        layoutParams.setMargins(this.ui.d(14.0f), 0, this.ui.d(4.0f), 0);
        cardRow.addView(bookDetails, layoutParams);
        String actionLabel = finished ? AppLanguage.text("再次阅读") : AppLanguage.text("继续阅读");
        Ui ui2 = this.ui;
        bookDetails.addView(ui2.text(actionLabel, 12.0f, ui2.paint.heroMuted, true));
        bookDetails.addView(this.ui.space(7.0f));
        TextView title = this.ui.text(book.title, 20.0f, this.ui.paint.heroInk, true);
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        bookDetails.addView(title);
        bookDetails.addView(this.ui.space(7.0f));
        TextView chapterLabel = this.ui.text(AppLanguage.text(book.chapters.get(book.chapterAt(book.position)).title), 12.0f, this.ui.paint.heroMuted, false);
        this.ui.single(chapterLabel);
        bookDetails.addView(chapterLabel, this.ui.line(-2));
        Ui ui3 = this.ui;
        cardRow.addView(ui3.icon("next", ui3.paint.heroMuted, 21.0f), new LinearLayout.LayoutParams(this.ui.d(29.0f), this.ui.d(46.0f)));
        card.addView(cardRow, this.ui.line(-2));
        card.addView(this.ui.space(13.0f));
        Ui.Progress progress = new Ui.Progress(this, this.ui.paint.heroLine, this.ui.paint.heroMuted);
        progress.progress(book.progress());
        Ui ui4 = this.ui;
        card.addView(progress, ui4.line(ui4.d(3.0f)));
        this.ui.a11yButton(card, actionLabel + " " + book.title + AppLanguage.text("，") + book.progress() + "%");
        bookDetails.setImportantForAccessibility(4);
        return card;
    }

    void openResumeCardBook(BookStore.Book book, boolean finished) {
        openBook(book.id, finished ? 0 : -1);
    }

    final class ShelfAdapter extends BaseAdapter {
        private final List<BookStore.Book> entries;

        ShelfAdapter(List<BookStore.Book> list) {
            this.entries = list;
        }

        @Override
        public int getCount() {
            return this.entries.size();
        }

        @Override
        public BookStore.Book getItem(int index) {
            return this.entries.get(index);
        }

        @Override
        public long getItemId(int index) {
            return getItem(index).id;
        }

        @Override
        public View getView(int index, View view, ViewGroup parent) {
            String metadata;
            BookStore.Book book = this.entries.get(index);
            LinearLayout bookCard = MainActivity.this.ui.column();
            MainActivity.this.ui.padding(bookCard, 0.0f, 0.0f, 0.0f, 7.0f);
            LinearLayout bookRow = MainActivity.this.ui.row();
            MainActivity.this.ui.interactive(bookRow, MainActivity.this.ui.paint.surface, 18.0f, () -> this.openBookFromShelf(book));
            bookRow.setOnLongClickListener(pressedView -> this.showDetailsOnLongPress(book, pressedView));
            MainActivity.this.ui.padding(bookRow, 10.0f, 8.0f, 4.0f, 8.0f);
            bookRow.addView(new Ui.Cover(MainActivity.this, book), new LinearLayout.LayoutParams(MainActivity.this.ui.d(38.0f), MainActivity.this.ui.d(51.0f)));
            bookRow.addView(MainActivity.this.ui.space(12.0f));
            LinearLayout bookLabels = MainActivity.this.ui.column();
            TextView bookTitle = MainActivity.this.ui.text(book.title, 16.0f, MainActivity.this.ui.paint.ink, true);
            bookTitle.setMaxLines(2);
            bookTitle.setEllipsize(TextUtils.TruncateAt.END);
            bookLabels.addView(bookTitle, MainActivity.this.ui.line(-2));
            bookLabels.addView(MainActivity.this.ui.space(5.0f));
            if (book.chapters.size() > 1) {
                metadata = book.chapters.size() + AppLanguage.text(" 章");
            } else {
                metadata = book.charset;
            }
            if (book.opened > 0) {
                metadata = metadata + "  ·  " + book.progress() + "%";
            }
            TextView bookMetadata = MainActivity.this.ui.text(metadata, 12.0f, MainActivity.this.ui.paint.muted, false);
            MainActivity.this.ui.single(bookMetadata);
            bookLabels.addView(bookMetadata, MainActivity.this.ui.line(-2));
            bookRow.addView(bookLabels, new LinearLayout.LayoutParams(0, -2, 1.0f));
            bookRow.addView(MainActivity.this.ui.button("dots", book.title + AppLanguage.text("的书籍选项"), MainActivity.this.ui.paint.muted, 0, () -> this.showShelfBookDetails(book)));
            bookCard.addView(bookRow, MainActivity.this.ui.line(-2));
            return bookCard;
        }

         void openBookFromShelf(BookStore.Book book) {
            MainActivity.this.openBook(book.id, -1);
        }

         boolean showDetailsOnLongPress(BookStore.Book book, View view) {
            MainActivity.this.panels.bookDetails(book);
            return true;
        }

         void showShelfBookDetails(BookStore.Book book) {
            MainActivity.this.panels.bookDetails(book);
        }
    }

    Sheet sheet(String title) {
        Sheet sheet = this.openSheet;
        if (sheet != null) {
            sheet.dialog.dismiss();
        }
        Sheet sheet2 = new Sheet(this, this.ui, title);
        this.openSheet = sheet2;
        sheet2.dialog.setOnDismissListener(dialog -> this.cleanUpDismissedSheet(sheet2, dialog));
        return sheet2;
    }

    void cleanUpDismissedSheet(Sheet sheet, DialogInterface dialogInterface) {
        if (this.openSheet == sheet) {
            this.openSheet = null;
        }
        sheet.cleanup.run();
    }

    void chooseFolder() {
        if (this.importing) {
            return;
        }
        Intent intent = new Intent("android.intent.action.OPEN_DOCUMENT_TREE");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivityForResult(intent, 32);
        } catch (ActivityNotFoundException unused) {
            toast(AppLanguage.text("设备缺少系统文件选择器"));
        }
    }

    void chooseFiles() {
        if (this.importing) {
            return;
        }
        try {
            startActivityForResult(new Intent("android.intent.action.OPEN_DOCUMENT").setType("*/*").addCategory("android.intent.category.OPENABLE").putExtra("android.intent.extra.ALLOW_MULTIPLE", true).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), 31);
        } catch (ActivityNotFoundException unused) {
            toast(AppLanguage.text("设备缺少系统文件选择器"));
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent intent) {
        super.onActivityResult(requestCode, resultCode, intent);
        if (resultCode != RESULT_OK || intent == null) {
            return;
        }
        Uri selectedUri = intent.getData();
        if (requestCode == 32 && selectedUri != null) {
            setFeedback(AppLanguage.text("正在查找小说…"));
            BookStore.IO.execute(() -> scanFolderOnDisk(selectedUri));
        } else if (requestCode == 31) {
            List<Uri> selectedFiles = new ArrayList<>();
            ClipData selection = intent.getClipData();
            if (selection != null) {
                for (int index = 0; index < selection.getItemCount(); index++) {
                    Uri uri = selection.getItemAt(index).getUri();
                    if (uri != null) {
                        selectedFiles.add(uri);
                    }
                }
            } else if (selectedUri != null) {
                selectedFiles.add(selectedUri);
            }
            BookStore.IO.execute(() -> resolveSelectedFilesOnDisk(selectedFiles));
        }
    }

    void scanFolderOnDisk(Uri uri) {
        try {
            NovelFiles.Folder availableBooks = NovelFiles.scan(this, uri);
            runOnUiThread(() -> this.showScannedFolders(availableBooks));
        } catch (Exception unused) {
            runOnUiThread(() -> reportFolderScanFailure());
        }
    }

    void showScannedFolders(NovelFiles.Folder folder) {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        setFeedback("");
        if (folder.count == 0) {
            setFeedback(AppLanguage.text("这个文件夹里没有 TXT 或 EPUB 小说"));
        } else {
            this.panels.folders(folder);
        }
    }

    void reportFolderScanFailure() {
        setFeedback(AppLanguage.text("无法读取该文件夹，请重新选择"));
    }

    private void resolveSelectedFilesOnDisk(List<Uri> selectedFiles) {
        List<NovelFiles.Item> readableFiles = new ArrayList<>();
        int unsupportedFiles = 0;
        for (Uri uri : selectedFiles) {
            try {
                String filename = NovelFiles.name(getContentResolver(), uri);
                if (NovelFiles.supported(filename, getContentResolver().getType(uri))) {
                    readableFiles.add(new NovelFiles.Item(uri, filename));
                } else {
                    unsupportedFiles++;
                }
            } catch (RuntimeException failure) {
                Log.w("OpedRead", "Reading selected document metadata failed: " + failure.getClass().getSimpleName());
            }
        }
        int skippedFileCount = unsupportedFiles;
        runOnUiThread(() -> importItems(readableFiles, skippedFileCount));
    }

    void importItems(List<NovelFiles.Item> files, int unsupportedFiles) {
        importItems(files, unsupportedFiles, null);
    }

    void importItems(List<NovelFiles.Item> files, int unsupportedFiles, String charsetOverride) {
        if (isFinishing() || isDestroyed() || importing) {
            return;
        }
        encodingRetries = Collections.emptyList();
        if (files.isEmpty()) {
            setFeedback(AppLanguage.text("请选择 TXT 或 EPUB 小说"));
            return;
        }
        importing = true;
        showImportProgress(0, files.size());
        BookStore.IO.execute(() -> importBooksOnDisk(files, charsetOverride, unsupportedFiles));
    }

    private void importBooksOnDisk(List<NovelFiles.Item> files, String charsetOverride, int unsupportedFiles) {
        List<NovelFiles.Item> retryableFiles = new ArrayList<>();
        int imported = 0;
        int duplicates = 0;
        int failures = 0;
        int processed = 0;
        for (NovelFiles.Item file : files) {
            try {
                BookStore.Import result = store.add(getContentResolver().openInputStream(file.uri),
                        file.name, false, charsetOverride);
                if (result.added) {
                    imported++;
                } else {
                    duplicates++;
                }
            } catch (Exception failure) {
                failures++;
                String message = failure.getMessage();
                if (message != null && (message.contains(AppLanguage.text("编码")) || message.contains(AppLanguage.text("纯文本")))) {
                    retryableFiles.add(file);
                }
                Log.w("OpedRead", "Novel import", failure);
            }
            int completedFileCount = ++processed;
            runOnUiThread(() -> showImportProgress(completedFileCount, files.size()));
        }
        String feedback = summarizeImport(imported, duplicates, unsupportedFiles, failures, !retryableFiles.isEmpty());
        runOnUiThread(() -> finishBookImport(retryableFiles, feedback));
    }

    private static String summarizeImport(int imported, int duplicates, int unsupportedFiles,
                                          int failures, boolean canRetryWithEncoding) {
        String booksLabel = AppLanguage.text(" 本");
        StringBuilder summary = new StringBuilder(AppLanguage.text("已导入 "));
        summary.append(imported).append(booksLabel);
        if (duplicates > 0) {
            summary.append(AppLanguage.text("  ·  已在书架 ")).append(duplicates).append(booksLabel);
        }
        if (unsupportedFiles > 0) {
            summary.append(AppLanguage.text("  ·  跳过 ")).append(unsupportedFiles).append(AppLanguage.text(" 个不支持的文件"));
        }
        if (failures > 0) {
            summary.append("  ·  ").append(failures).append(AppLanguage.text(" 本无法读取"));
        }
        if (canRetryWithEncoding) {
            summary.append(AppLanguage.text("  ·  指定编码重试"));
        }
        return summary.toString();
    }

    private void showImportProgress(int completed, int total) {
        setFeedback(AppLanguage.text("正在导入 ") + completed + " / " + total);
    }

    private void finishBookImport(List<NovelFiles.Item> retryableFiles, String feedback) {
        importing = false;
        encodingRetries = retryableFiles;
        setFeedback(feedback);
        refreshShelf();
    }

    void addSample() {
        BookStore.IO.execute(() -> this.importSampleOnDisk());
    }

    void importSampleOnDisk() {
        try {
            List<BookStore.Book> previousBooks = this.store.books();
            BookStore.Import sampleImport = this.store.add(getAssets().open(AppLanguage.sampleAsset()), AppLanguage.sampleFilename(), true);
            runOnUiThread(() -> this.openImportedSample(previousBooks, sampleImport));
        } catch (Exception unused) {
            runOnUiThread(() -> reportSampleImportFailure());
        }
    }

    private void openImportedSample(List<BookStore.Book> previousBooks, BookStore.Import sampleImport) {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        books = previousBooks;
        openBook(sampleImport.book.id, -1);
    }

    void reportSampleImportFailure() {
        toast(AppLanguage.text("无法打开试读小说"));
    }

    void recode(BookStore.Book book, String charset) {
        SpeechService.State state = SpeechService.state();
        if (state.book == book.id && state.status != SpeechService.Status.IDLE) {
            speak(SpeechService.STOP, book.id, 0);
        }
        toast(AppLanguage.text("正在重新解码…"));
        BookStore.IO.execute(() -> reencodeBookOnDisk(book, charset));
    }

    void reencodeBookOnDisk(BookStore.Book book, String charset) {
        try {
            BookStore.Book savedBook = this.store.book(book.id);
            if (savedBook == null) {
                return;
            }
            this.store.recode(savedBook, charset);
            runOnUiThread(() -> refreshAfterReencoding(book));
        } catch (Exception unused) {
            runOnUiThread(() -> reportReencodingFailure());
        }
    }

    void refreshAfterReencoding(BookStore.Book book) {
        Reader reader = this.reader;
        if (reader == null || reader.book.id != book.id) {
            refreshShelf();
        } else {
            openBook(book.id, -1);
        }
    }

    void reportReencodingFailure() {
        toast(AppLanguage.text("此编码无法解码该文件"));
    }

    void removeBook(BookStore.Book book) {
        SpeechService.State state = SpeechService.state();
        if (state.book == book.id && state.status != SpeechService.Status.IDLE) {
            speak(SpeechService.STOP, book.id, 0);
        }
        BookStore.IO.execute(() -> deleteBookOnDisk(book));
    }

    void deleteBookOnDisk(BookStore.Book book) {
        this.store.remove(book);
        runOnUiThread(() -> refreshAfterRemoval(book));
    }

    void refreshAfterRemoval(BookStore.Book book) {
        setFeedback(AppLanguage.text("已从书架移除"));
        Reader reader = this.reader;
        if (reader == null || reader.book.id != book.id) {
            refreshShelf();
        } else {
            showShelf();
        }
    }

    void speak(String action, long bookId, int offset) {
        try {
            SpeechService.command(this, action, bookId, offset);
        } catch (RuntimeException unused) {
            toast(AppLanguage.text("暂时无法操作朗读"));
        }
    }

    void reloadSpeech() {
        SpeechService.State state = SpeechService.state();
        if (state.active()) {
            speak(SpeechService.RELOAD, state.book, state.position);
        } else {
            warmSpeech();
        }
        Reader reader = this.reader;
        if (reader != null) {
            reader.updateSpeech();
        }
    }

    void openAppInfo() {
        try {
            startActivity(new Intent("android.settings.APPLICATION_DETAILS_SETTINGS", Uri.fromParts("package", getPackageName(), null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (ActivityNotFoundException unused) {
            toast(AppLanguage.text("请在系统设置的应用管理中打开 OpedRead 的应用信息"));
        }
    }

    private void warmSpeech() {
        if (!this.inFront || this.reader == null || SpeechService.state().active()) {
            return;
        }
        String readingLanguage = Synthesis.language(this.preferences, this.reader.book);
        String selectedEngine = Synthesis.source(this.packs, this.preferences, readingLanguage);
        if (LocalVoice.isLocal(selectedEngine)) {
            LocalVoice localVoice = LocalVoice.get(this);
            VoicePacks installedPacks = this.packs;
            SharedPreferences sharedPreferences = this.preferences;
            LocalOpening.schedule(readingLanguage, selectedEngine, localVoice, Synthesis.voice(installedPacks, sharedPreferences, selectedEngine, readingLanguage), sharedPreferences, this.reader);
        }
    }

    static void check(Runnable runnable) {
        CHECKS.execute(runnable);
    }

    void toast(String rawMessage) {
        String translatedMessage = AppLanguage.message(rawMessage);
        if (isFinishing() || isDestroyed()) {
            return;
        }
        Toast.makeText(this, translatedMessage, Toast.LENGTH_SHORT).show();
    }

    private void setFeedback(String rawMessage) {
        this.feedback = AppLanguage.message(rawMessage);
        setFeedbackText();
    }

    private void setFeedbackText() {
        TextView textView = this.feedbackView;
        if (textView == null) {
            return;
        }
        textView.setVisibility(this.feedback.isEmpty() ? View.GONE : View.VISIBLE);
        this.feedbackView.setText(this.feedback);
        if (!this.feedback.isEmpty()) {
            this.ui.padding(this.feedbackView, 0.0f, 12.0f, 0.0f, 2.0f);
        }
        if (this.encodingRetries.isEmpty()) {
            this.feedbackView.setOnClickListener(null);
            this.feedbackView.setClickable(false);
        } else {
            this.feedbackView.setMinHeight(this.ui.d(48.0f));
            this.feedbackView.setOnClickListener((clickedView) -> showEncodingRetryOptions(clickedView));
        }
    }

    void showEncodingRetryOptions(View view) {
        this.panels.retryEncoding(this.encodingRetries);
    }
}
