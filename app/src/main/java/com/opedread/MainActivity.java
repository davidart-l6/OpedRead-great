package com.opedread;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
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
import com.ibm.icu.impl.number.Padder;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/* JADX INFO: loaded from: classes.dex */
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

    public static /* synthetic */ void $r8$lambda$LMc1PG1dSEErFB_W0H_cm0DjAwY(MainActivity mainActivity) {
        mainActivity.speechChanged();
    }

    public static /* synthetic */ void $r8$lambda$T6ZjuhfBLZn64z56ZZGa1f1ysOM(MainActivity mainActivity) {
        mainActivity.back();
    }

    static /* synthetic */ boolean access$000(MainActivity mainActivity) {
        return mainActivity.lightBars;
    }

    static /* synthetic */ int access$100(MainActivity mainActivity) {
        return mainActivity.buttonInsetBottom;
    }

    static /* synthetic */ int access$200(MainActivity mainActivity) {
        return mainActivity.buttonInsetLeft;
    }

    static /* synthetic */ int access$300(MainActivity mainActivity) {
        return mainActivity.buttonInsetRight;
    }

    static /* synthetic */ void access$400(MainActivity mainActivity, String str) {
        mainActivity.fillShelf(str);
    }

    static /* synthetic */ Thread settingsThread(Runnable runnable) {
        return new Thread(runnable, "Reader settings");
    }

    @Override // android.app.Activity
    public void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        AppLanguage.init(this);
        this.ui = new Ui(this);
        this.store = BookStore.get(this);
        this.preferences = Synthesis.prefs(this);
        this.packs = VoicePacks.get(this);
        this.panels = new Panels(this);
        this.quiet = new QuietMonitor(this, () -> m36lambda$onCreate$1$comopedreadMainActivity(), () -> m37lambda$onCreate$2$comopedreadMainActivity());
        AnonymousClass1 anonymousClass1 = new AnonymousClass1(this);
        this.root = anonymousClass1;
        anonymousClass1.setLayoutDirection(0);
        this.root.addOnLayoutChangeListener(this.shelfWidth);
        setContentView(this.root);
        edgeToEdge();
        setVolumeControlStream(3);
        if (Build.VERSION.SDK_INT >= 33) {
            registerPredictiveBack();
        }
        renderShelf();
        refreshShelf();
        this.speechWatch = SpeechService.watch(() -> MainActivity.$r8$lambda$LMc1PG1dSEErFB_W0H_cm0DjAwY(this));
        this.packWatch = this.packs.subscription(() -> m38lambda$onCreate$3$comopedreadMainActivity());
        long longExtra = bundle == null ? getIntent().getLongExtra("book", 0L) : bundle.getLong("book");
        int i = bundle != null ? bundle.getInt("offset", -1) : -1;
        if (longExtra != 0) {
            openBook(longExtra, i);
        }
    }

    /* JADX INFO: renamed from: lambda$onCreate$1$com-opedread-MainActivity, reason: not valid java name */
    /* synthetic */ void m36lambda$onCreate$1$comopedreadMainActivity() {
        Reader reader = this.reader;
        if (reader != null) {
            reader.noise();
        }
    }

    /* JADX INFO: renamed from: lambda$onCreate$2$com-opedread-MainActivity, reason: not valid java name */
    /* synthetic */ void m37lambda$onCreate$2$comopedreadMainActivity() {
        this.preferences.edit().putBoolean("monitor", false).apply();
        toast(AppLanguage.text("麦克风暂时不可用"));
    }

    /* JADX INFO: renamed from: com.opedread.MainActivity$1, reason: invalid class name */
    class AnonymousClass1 extends FrameLayout {
        private final Paint background;

        AnonymousClass1(Context context) {
            super(context);
            this.background = new Paint();
        }

        @Override // android.view.View
        public void onDrawForeground(Canvas canvas) {
            Canvas canvas2;
            super.onDrawForeground(canvas);
            this.background.setColor(Ui.c(MainActivity.access$000(MainActivity.this) ? "#243630" : "#171D1A"));
            if (MainActivity.access$100(MainActivity.this) > 0) {
                canvas.drawRect(0.0f, getHeight() - MainActivity.access$100(MainActivity.this), getWidth(), getHeight(), this.background);
                canvas2 = canvas;
            } else {
                canvas2 = canvas;
            }
            if (MainActivity.access$200(MainActivity.this) > 0) {
                canvas2.drawRect(0.0f, 0.0f, MainActivity.access$200(MainActivity.this), getHeight(), this.background);
            }
            if (MainActivity.access$300(MainActivity.this) > 0) {
                canvas2.drawRect(getWidth() - MainActivity.access$300(MainActivity.this), 0.0f, getWidth(), getHeight(), this.background);
            }
        }
    }

    /* JADX INFO: renamed from: lambda$onCreate$3$com-opedread-MainActivity, reason: not valid java name */
    /* synthetic */ void m38lambda$onCreate$3$comopedreadMainActivity() {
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
        this.root.setOnApplyWindowInsetsListener(new MainActivity$$ExternalSyntheticLambda6(this));
        bars(!this.ui.paint.dark);
    }

    /* JADX INFO: renamed from: lambda$edgeToEdge$4$com-opedread-MainActivity, reason: not valid java name */
    /* synthetic */ WindowInsets m26lambda$edgeToEdge$4$comopedreadMainActivity(View view, WindowInsets windowInsets) {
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

    void bars(boolean z) {
        this.lightBars = z;
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController insetsController = getWindow().getInsetsController();
            if (insetsController != null) {
                int i = z ? 8 : 0;
                if (z && this.buttonInsetBottom == 0 && this.buttonInsetLeft == 0 && this.buttonInsetRight == 0) {
                    i |= 16;
                }
                insetsController.setSystemBarsAppearance(i, 24);
            }
            this.root.invalidate();
            return;
        }
        View decorView = getWindow().getDecorView();
        decorView.setSystemUiVisibility((decorView.getSystemUiVisibility() & (-8209)) | (z ? 8208 : 0));
    }

    @Override // android.app.Activity, android.view.Window.Callback
    public void onWindowFocusChanged(boolean z) {
        super.onWindowFocusChanged(z);
        if (z) {
            bars(this.lightBars);
        }
    }

    private void registerPredictiveBack() {
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0, new MainActivity$$ExternalSyntheticLambda7(this));
        }
    }

    @Override // android.app.Activity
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

    @Override // android.app.Activity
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

    @Override // android.app.Activity
    protected void onSaveInstanceState(Bundle bundle) {
        super.onSaveInstanceState(bundle);
        Reader reader = this.reader;
        if (reader != null) {
            bundle.putLong("book", reader.book.id);
            bundle.putInt("offset", this.reader.position());
        }
    }

    @Override // android.app.Activity
    protected void onResume() {
        super.onResume();
        this.inFront = true;
        speechChanged();
        warmSpeech();
    }

    @Override // android.app.Activity
    protected void onPause() {
        this.inFront = false;
        if (this.reader != null) {
            LocalVoice.get(this).cancelWarm();
        }
        this.quiet.stop();
        super.onPause();
    }

    @Override // android.app.Activity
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
        if (this.inFront && this.reader != null && state.book == this.reader.book.id && state.active() && this.preferences.getBoolean("monitor", false) && checkSelfPermission("android.permission.RECORD_AUDIO") == 0) {
            this.quiet.start();
        } else {
            this.quiet.stop();
        }
    }

    void enableMonitor(boolean z) {
        if (z && checkSelfPermission("android.permission.RECORD_AUDIO") != 0) {
            requestPermissions(new String[]{"android.permission.RECORD_AUDIO"}, 33);
        } else {
            this.preferences.edit().putBoolean("monitor", z).apply();
            updateMonitor();
        }
    }

    @Override // android.app.Activity
    public void onRequestPermissionsResult(int i, String[] strArr, int[] iArr) {
        super.onRequestPermissionsResult(i, strArr, iArr);
        if (i != 33) {
            return;
        }
        boolean z = false;
        if (iArr.length > 0 && iArr[0] == 0) {
            z = true;
        }
        this.preferences.edit().putBoolean("monitor", z).apply();
        if (!z) {
            toast(AppLanguage.text("已关闭环境音提示"));
        }
        updateMonitor();
        if (this.openSheet != null) {
            this.panels.listeningExtras();
        }
    }

    void brighten(float f) {
        WindowManager.LayoutParams attributes = getWindow().getAttributes();
        if (Math.abs(attributes.screenBrightness - f) < 0.003f) {
            return;
        }
        attributes.screenBrightness = f;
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

    void openBook(long j, int i) {
        int i2 = this.screenToken + 1;
        this.screenToken = i2;
        BookStore.IO.execute(() -> m42lambda$openBook$8$comopedreadMainActivity(j, i2, i));
    }

    /* JADX INFO: renamed from: lambda$openBook$8$com-opedread-MainActivity, reason: not valid java name */
    /* synthetic */ void m42lambda$openBook$8$comopedreadMainActivity(long j, int i, int i2) {
        try {
            BookStore.Book book = this.store.book(j);
            try {
                if (book == null) {
                    throw new IOException();
                }
                runOnUiThread(new MainActivity$$ExternalSyntheticLambda18(this, i, j, i2, book, this.store.text(book)));
                return;
            } catch (Exception unused) {
            }
        } catch (Exception unused2) {
        }
        runOnUiThread(() -> m41lambda$openBook$7$comopedreadMainActivity(i));
    }

    /* JADX INFO: renamed from: lambda$openBook$6$com-opedread-MainActivity, reason: not valid java name */
    /* synthetic */ void m40lambda$openBook$6$comopedreadMainActivity(int i, long j, int i2, BookStore.Book book, String str) {
        if (this.screenToken != i || isFinishing() || isDestroyed()) {
            return;
        }
        Sheet sheet = this.openSheet;
        if (sheet != null) {
            sheet.dialog.dismiss();
        }
        Reader reader = this.reader;
        if (reader != null) {
            reader.close();
        }
        SpeechService.State state = SpeechService.state();
        if (state.book == j && state.active()) {
            i2 = state.position;
        } else if (i2 < 0) {
            i2 = book.position;
        }
        this.reader = new Reader(this, book, str, i2);
        this.root.removeAllViews();
        this.root.addView(this.reader.view, new FrameLayout.LayoutParams(-1, -1));
        readingWindow();
        this.reader.updateSpeech();
        updateMonitor();
        warmSpeech();
        if (state.active() && state.book == j) {
            return;
        }
        int openedPosition = i2;
        BookStore.IO.execute(() -> m39lambda$openBook$5$comopedreadMainActivity(book, openedPosition));
    }

    /* JADX INFO: renamed from: lambda$openBook$5$com-opedread-MainActivity, reason: not valid java name */
    /* synthetic */ void m39lambda$openBook$5$comopedreadMainActivity(BookStore.Book book, int i) {
        this.store.savePosition(book, i);
    }

    /* JADX INFO: renamed from: lambda$openBook$7$com-opedread-MainActivity, reason: not valid java name */
    /* synthetic */ void m41lambda$openBook$7$comopedreadMainActivity(int i) {
        if (this.screenToken == i) {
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
        BookStore.IO.execute(new MainActivity$$ExternalSyntheticLambda2(this));
    }

    /* JADX INFO: renamed from: lambda$refreshShelf$10$com-opedread-MainActivity, reason: not valid java name */
    /* synthetic */ void m46lambda$refreshShelf$10$comopedreadMainActivity() {
        runOnUiThread(new MainActivity$$ExternalSyntheticLambda15(this, this.store.books()));
    }

    /* JADX INFO: renamed from: lambda$refreshShelf$9$com-opedread-MainActivity, reason: not valid java name */
    /* synthetic */ void m47lambda$refreshShelf$9$comopedreadMainActivity(List list) {
        if (isDestroyed() || isFinishing()) {
            return;
        }
        this.books = list;
        if (this.reader == null) {
            renderShelf();
        }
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
    private void renderShelf() {
        if (this.reader != null) {
            return;
        }
        this.root.removeAllViews();
        this.root.setBackgroundColor(this.ui.paint.canvas);
        LinearLayout linearLayoutColumn = this.ui.column();
        this.shelf = linearLayoutColumn;
        linearLayoutColumn.setLayoutDirection(0);
        this.root.addView(this.shelf, new FrameLayout.LayoutParams(Math.min(getResources().getDisplayMetrics().widthPixels, this.ui.d(650.0f)), -1, 49));
        LinearLayout linearLayoutRow = this.ui.row();
        this.ui.padding(linearLayoutRow, 23.0f, 6.0f, 19.0f, 4.0f);
        FrameLayout frameLayout = new FrameLayout(this);
        Ui ui = this.ui;
        frameLayout.setBackground(ui.round(ui.paint.tint, 12.0f));
        Ui ui2 = this.ui;
        frameLayout.addView(ui2.icon("mark", ui2.paint.accent, 20.0f), new FrameLayout.LayoutParams(-1, -1));
        frameLayout.setImportantForAccessibility(2);
        linearLayoutRow.addView(frameLayout, new LinearLayout.LayoutParams(this.ui.d(37.0f), this.ui.d(37.0f)));
        Ui ui3 = this.ui;
        TextView textViewText = ui3.text("OpedRead", 19.0f, ui3.paint.ink, true);
        textViewText.setLetterSpacing(-0.025f);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(0, -2, 1.0f);
        layoutParams.leftMargin = this.ui.d(10.0f);
        linearLayoutRow.addView(textViewText, layoutParams);
        if (this.books.size() > 4) {
            Ui ui4 = this.ui;
            boolean z = this.search;
            linearLayoutRow.addView(ui4.button(z ? "close" : "search", z ? AppLanguage.text("关闭搜索") : AppLanguage.text("搜索小说"), ui4.paint.muted, 0, this::toggleShelfSearch));
        }
        Ui ui5 = this.ui;
        AppLanguage.addShelfSwitch(this, ui5, linearLayoutRow);
        int i = ui5.paint.primaryInk;
        int i2 = this.ui.paint.accent;
        Panels panels = this.panels;
        Objects.requireNonNull(panels);
        linearLayoutRow.addView(ui5.button("plus", AppLanguage.text("导入小说"), i, i2, () -> panels.importMenu()));
        this.shelf.addView(linearLayoutRow, this.ui.line(-2));
        this.query = null;
        if (this.search) {
            EditText editText = new EditText(this);
            this.query = editText;
            editText.setSingleLine(true);
            this.query.setTextSize(16.0f);
            this.query.setTextColor(this.ui.paint.ink);
            this.query.setHintTextColor(this.ui.paint.muted);
            this.query.setHint(AppLanguage.text("搜索书名"));
            EditText editText2 = this.query;
            Ui ui6 = this.ui;
            editText2.setBackground(ui6.round(ui6.paint.surface, 18.0f));
            this.ui.padding(this.query, 16.0f, 11.0f, 16.0f, 11.0f);
            LinearLayout.LayoutParams layoutParamsLine = this.ui.line(-2);
            layoutParamsLine.setMargins(this.ui.d(23.0f), this.ui.d(7.0f), this.ui.d(23.0f), this.ui.d(4.0f));
            this.shelf.addView(this.query, layoutParamsLine);
            this.query.addTextChangedListener(new ShelfQueryWatcher());
        }
        fillShelf("");
    }

    /* JADX INFO: renamed from: lambda$renderShelf$12$com-opedread-MainActivity, reason: not valid java name */
    /* synthetic */ void toggleShelfSearch() {
        EditText editText;
        this.search = !this.search;
        renderShelf();
        if (!this.search || (editText = this.query) == null) {
            return;
        }
        editText.requestFocus();
        this.query.post(this::showShelfSearchKeyboard);
    }

    /* JADX INFO: renamed from: lambda$renderShelf$11$com-opedread-MainActivity, reason: not valid java name */
    /* synthetic */ void showShelfSearchKeyboard() {
        EditText field = this.query;
        InputMethodManager keyboard = getSystemService(InputMethodManager.class);
        if (field != null && field.isAttachedToWindow() && keyboard != null) {
            keyboard.showSoftInput(field, InputMethodManager.SHOW_IMPLICIT);
        }
    }

    /* JADX INFO: renamed from: com.opedread.MainActivity$2, reason: invalid class name */
    class ShelfQueryWatcher implements TextWatcher {
        @Override // android.text.TextWatcher
        public void afterTextChanged(Editable editable) {
        }

        @Override // android.text.TextWatcher
        public void beforeTextChanged(CharSequence charSequence, int i, int i2, int i3) {
        }

        ShelfQueryWatcher() {
        }

        @Override // android.text.TextWatcher
        public void onTextChanged(CharSequence charSequence, int i, int i2, int i3) {
            MainActivity.access$400(MainActivity.this, charSequence.toString());
        }
    }

    /* JADX INFO: renamed from: lambda$new$13$com-opedread-MainActivity, reason: not valid java name */
    /* synthetic */ void fitShelfToWindow(View view, int i, int i2, int i3, int i4, int i5, int i6, int i7, int i8) {
        LinearLayout linearLayout;
        if (this.reader != null || (linearLayout = this.shelf) == null) {
            return;
        }
        ViewParent parent = linearLayout.getParent();
        FrameLayout frameLayout = this.root;
        if (parent != frameLayout) {
            return;
        }
        int iMin = Math.min(this.ui.d(650.0f), (frameLayout.getWidth() - this.root.getPaddingLeft()) - this.root.getPaddingRight());
        ViewGroup.LayoutParams layoutParams = this.shelf.getLayoutParams();
        if (iMin <= 0 || layoutParams.width == iMin) {
            return;
        }
        layoutParams.width = iMin;
        this.shelf.setLayoutParams(layoutParams);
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
    private void fillShelf(String str) {
        View viewText;
        ListView listView = this.list;
        if (listView != null) {
            ViewParent parent = listView.getParent();
            LinearLayout linearLayout = this.shelf;
            if (parent == linearLayout) {
                linearLayout.removeView(this.list);
            }
        }
        List<BookStore.Book> matchingBooks = new ArrayList<>();
        String strTrim = str.toLowerCase(Locale.ROOT).trim();
        for (BookStore.Book book : this.books) {
            if (book.title.toLowerCase(Locale.ROOT).contains(strTrim)) {
                matchingBooks.add(book);
            }
        }
        ListView listView2 = new ListView(this);
        this.list = listView2;
        listView2.setDivider(null);
        this.list.setSelector(new ColorDrawable(0));
        this.list.setVerticalScrollBarEnabled(false);
        this.list.setClipToPadding(false);
        this.ui.padding(this.list, 22.0f, 0.0f, 22.0f, 22.0f);
        LinearLayout linearLayoutColumn = this.ui.column();
        this.ui.padding(linearLayoutColumn, 0.0f, 23.0f, 0.0f, 4.0f);
        LinearLayout linearLayoutRow = this.ui.row();
        Ui ui = this.ui;
        TextView textViewText = ui.text(AppLanguage.text("书架"), 38.0f, ui.paint.ink, true);
        textViewText.setLetterSpacing(-0.035f);
        this.ui.heading(textViewText);
        linearLayoutRow.addView(textViewText, new LinearLayout.LayoutParams(0, -2, 1.0f));
        if (!this.books.isEmpty()) {
            linearLayoutRow.addView(this.ui.text(AppLanguage.bookCount(matchingBooks.size()), 14.0f, this.ui.paint.muted, false));
        }
        linearLayoutColumn.addView(linearLayoutRow, this.ui.line(-2));
        Ui ui2 = this.ui;
        TextView textViewText2 = ui2.text("", 14.0f, ui2.paint.accent, true);
        this.feedbackView = textViewText2;
        textViewText2.setAccessibilityLiveRegion(1);
        setFeedbackText();
        linearLayoutColumn.addView(this.feedbackView, this.ui.line(-2));
        BookStore.Book book2 = (matchingBooks.isEmpty() || this.search) ? null : matchingBooks.get(0);
        if (book2 != null && book2.opened > 0) {
            linearLayoutColumn.addView(this.ui.space(18.0f));
            linearLayoutColumn.addView(resumeCard(book2), this.ui.line(-2));
        }
        if (matchingBooks.isEmpty()) {
            if (this.books.isEmpty()) {
                viewText = emptyShelf();
            } else {
                Ui ui3 = this.ui;
                viewText = ui3.text(AppLanguage.text("没有找到匹配的小说"), 16.0f, ui3.paint.muted, false);
            }
            linearLayoutColumn.addView(viewText);
        } else {
            linearLayoutColumn.addView(this.ui.space(23.0f));
            Ui ui4 = this.ui;
            TextView textViewText3 = ui4.text(AppLanguage.text("全部小说"), 17.0f, ui4.paint.ink, true);
            this.ui.heading(textViewText3);
            linearLayoutColumn.addView(textViewText3, this.ui.line(-2));
            linearLayoutColumn.addView(this.ui.space(8.0f));
        }
        this.list.addHeaderView(linearLayoutColumn, null, false);
        this.list.setAdapter(new ShelfAdapter(matchingBooks));
        this.shelf.addView(this.list, new LinearLayout.LayoutParams(-1, 0, 1.0f));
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
    private View emptyShelf() {
        LinearLayout linearLayoutColumn = this.ui.column();
        linearLayoutColumn.setGravity(1);
        this.ui.padding(linearLayoutColumn, 17.0f, 19.0f, 17.0f, 0.0f);
        linearLayoutColumn.addView(new Ui.EmptyArt(this, this.ui.paint), new LinearLayout.LayoutParams(this.ui.d(132.0f), this.ui.d(132.0f)));
        linearLayoutColumn.addView(this.ui.space(9.0f));
        Ui ui = this.ui;
        TextView textViewText = ui.text(AppLanguage.text("还没有小说"), 23.0f, ui.paint.ink, true);
        textViewText.setGravity(17);
        linearLayoutColumn.addView(textViewText, this.ui.line(-2));
        linearLayoutColumn.addView(this.ui.space(9.0f));
        Ui ui2 = this.ui;
        TextView textViewText2 = ui2.text(AppLanguage.text("从设备导入 TXT 或 EPUB"), 15.0f, ui2.paint.muted, false);
        textViewText2.setGravity(17);
        linearLayoutColumn.addView(textViewText2, this.ui.line(-2));
        linearLayoutColumn.addView(this.ui.space(23.0f));
        TextView textViewPill = this.ui.pill(AppLanguage.text("导入文件夹"), true, this::chooseFolder);
        textViewPill.setMinWidth(this.ui.d(152.0f));
        linearLayoutColumn.addView(textViewPill);
        linearLayoutColumn.addView(this.ui.space(6.0f));
        Ui ui3 = this.ui;
        int i = ui3.paint.accent;
        String strText = AppLanguage.text("选择 TXT 或 EPUB");
        TextView textViewText3 = ui3.text(strText, 15.0f, i, true);
        textViewText3.setGravity(17);
        textViewText3.setMinHeight(this.ui.d(48.0f));
        this.ui.padding(textViewText3, 16.0f, 6.0f, 16.0f, 6.0f);
        this.ui.interactive(textViewText3, 0, 18.0f, this::chooseFiles);
        this.ui.a11yButton(textViewText3, strText);
        linearLayoutColumn.addView(textViewText3);
        Ui ui4 = this.ui;
        int i2 = ui4.paint.muted;
        String strText2 = AppLanguage.text("试读《潮汐来信》");
        TextView textViewText4 = ui4.text(strText2, 14.0f, i2, false);
        textViewText4.setGravity(17);
        textViewText4.setMinHeight(this.ui.d(48.0f));
        this.ui.padding(textViewText4, 16.0f, 6.0f, 16.0f, 6.0f);
        this.ui.interactive(textViewText4, 0, 17.0f, this::addSample);
        this.ui.a11yButton(textViewText4, strText2);
        linearLayoutColumn.addView(textViewText4);
        return linearLayoutColumn;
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
    private LinearLayout resumeCard(BookStore.Book book) {
        LinearLayout linearLayoutColumn = this.ui.column();
        boolean z = book.progress() >= 100;
        Ui ui = this.ui;
        ui.interactive(linearLayoutColumn, ui.paint.hero, 26.0f, new MainActivity$$ExternalSyntheticLambda3(this, book, z));
        this.ui.padding(linearLayoutColumn, 16.0f, 15.0f, 15.0f, 14.0f);
        LinearLayout linearLayoutRow = this.ui.row();
        linearLayoutRow.addView(new Ui.Cover(this, book), new LinearLayout.LayoutParams(this.ui.d(58.0f), this.ui.d(75.0f)));
        LinearLayout linearLayoutColumn2 = this.ui.column();
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(0, -2, 1.0f);
        layoutParams.setMargins(this.ui.d(14.0f), 0, this.ui.d(4.0f), 0);
        linearLayoutRow.addView(linearLayoutColumn2, layoutParams);
        String strText = z ? AppLanguage.text("再次阅读") : AppLanguage.text("继续阅读");
        Ui ui2 = this.ui;
        linearLayoutColumn2.addView(ui2.text(strText, 12.0f, ui2.paint.heroMuted, true));
        linearLayoutColumn2.addView(this.ui.space(7.0f));
        TextView textViewText = this.ui.text(book.title, 20.0f, this.ui.paint.heroInk, true);
        textViewText.setMaxLines(2);
        textViewText.setEllipsize(TextUtils.TruncateAt.END);
        linearLayoutColumn2.addView(textViewText);
        linearLayoutColumn2.addView(this.ui.space(7.0f));
        TextView textViewText2 = this.ui.text(AppLanguage.text(book.chapters.get(book.chapterAt(book.position)).title), 12.0f, this.ui.paint.heroMuted, false);
        this.ui.single(textViewText2);
        linearLayoutColumn2.addView(textViewText2, this.ui.line(-2));
        Ui ui3 = this.ui;
        linearLayoutRow.addView(ui3.icon("next", ui3.paint.heroMuted, 21.0f), new LinearLayout.LayoutParams(this.ui.d(29.0f), this.ui.d(46.0f)));
        linearLayoutColumn.addView(linearLayoutRow, this.ui.line(-2));
        linearLayoutColumn.addView(this.ui.space(13.0f));
        Ui.Progress progress = new Ui.Progress(this, this.ui.paint.heroLine, this.ui.paint.heroMuted);
        progress.progress(book.progress());
        Ui ui4 = this.ui;
        linearLayoutColumn.addView(progress, ui4.line(ui4.d(3.0f)));
        this.ui.a11yButton(linearLayoutColumn, strText + Padder.FALLBACK_PADDING_STRING + book.title + AppLanguage.text("，") + book.progress() + "%");
        linearLayoutColumn2.setImportantForAccessibility(4);
        return linearLayoutColumn;
    }

    /* JADX INFO: renamed from: lambda$resumeCard$14$com-opedread-MainActivity, reason: not valid java name */
    /* synthetic */ void m52lambda$resumeCard$14$comopedreadMainActivity(BookStore.Book book, boolean z) {
        openBook(book.id, z ? 0 : -1);
    }

    /* JADX INFO: Access modifiers changed from: private */
    final class ShelfAdapter extends BaseAdapter {
        private final List<BookStore.Book> entries;

        ShelfAdapter(List<BookStore.Book> list) {
            this.entries = list;
        }

        @Override // android.widget.Adapter
        public int getCount() {
            return this.entries.size();
        }

        @Override // android.widget.Adapter
        public BookStore.Book getItem(int i) {
            return this.entries.get(i);
        }

        @Override // android.widget.Adapter
        public long getItemId(int i) {
            return getItem(i).id;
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
        @Override // android.widget.Adapter
        public View getView(int i, View view, ViewGroup viewGroup) {
            String str;
            BookStore.Book book = this.entries.get(i);
            LinearLayout linearLayoutColumn = MainActivity.this.ui.column();
            MainActivity.this.ui.padding(linearLayoutColumn, 0.0f, 0.0f, 0.0f, 7.0f);
            LinearLayout linearLayoutRow = MainActivity.this.ui.row();
            MainActivity.this.ui.interactive(linearLayoutRow, MainActivity.this.ui.paint.surface, 18.0f, new MainActivity$ShelfAdapter$$ExternalSyntheticLambda0(this, book));
            linearLayoutRow.setOnLongClickListener(new MainActivity$ShelfAdapter$$ExternalSyntheticLambda1(this, book));
            MainActivity.this.ui.padding(linearLayoutRow, 10.0f, 8.0f, 4.0f, 8.0f);
            linearLayoutRow.addView(new Ui.Cover(MainActivity.this, book), new LinearLayout.LayoutParams(MainActivity.this.ui.d(38.0f), MainActivity.this.ui.d(51.0f)));
            linearLayoutRow.addView(MainActivity.this.ui.space(12.0f));
            LinearLayout linearLayoutColumn2 = MainActivity.this.ui.column();
            TextView textViewText = MainActivity.this.ui.text(book.title, 16.0f, MainActivity.this.ui.paint.ink, true);
            textViewText.setMaxLines(2);
            textViewText.setEllipsize(TextUtils.TruncateAt.END);
            linearLayoutColumn2.addView(textViewText, MainActivity.this.ui.line(-2));
            linearLayoutColumn2.addView(MainActivity.this.ui.space(5.0f));
            if (book.chapters.size() > 1) {
                str = book.chapters.size() + AppLanguage.text(" 章");
            } else {
                str = book.charset;
            }
            if (book.opened > 0) {
                str = str + "  ·  " + book.progress() + "%";
            }
            TextView textViewText2 = MainActivity.this.ui.text(str, 12.0f, MainActivity.this.ui.paint.muted, false);
            MainActivity.this.ui.single(textViewText2);
            linearLayoutColumn2.addView(textViewText2, MainActivity.this.ui.line(-2));
            linearLayoutRow.addView(linearLayoutColumn2, new LinearLayout.LayoutParams(0, -2, 1.0f));
            linearLayoutRow.addView(MainActivity.this.ui.button("dots", book.title + AppLanguage.text("的书籍选项"), MainActivity.this.ui.paint.muted, 0, new MainActivity$ShelfAdapter$$ExternalSyntheticLambda2(this, book)));
            linearLayoutColumn.addView(linearLayoutRow, MainActivity.this.ui.line(-2));
            return linearLayoutColumn;
        }

        /* JADX INFO: renamed from: lambda$getView$0$com-opedread-MainActivity$ShelfAdapter, reason: not valid java name */
        /* synthetic */ void m55lambda$getView$0$comopedreadMainActivity$ShelfAdapter(BookStore.Book book) {
            MainActivity.this.openBook(book.id, -1);
        }

        /* JADX INFO: renamed from: lambda$getView$1$com-opedread-MainActivity$ShelfAdapter, reason: not valid java name */
        /* synthetic */ boolean m56lambda$getView$1$comopedreadMainActivity$ShelfAdapter(BookStore.Book book, View view) {
            MainActivity.this.panels.bookDetails(book);
            return true;
        }

        /* JADX INFO: renamed from: lambda$getView$2$com-opedread-MainActivity$ShelfAdapter, reason: not valid java name */
        /* synthetic */ void m57lambda$getView$2$comopedreadMainActivity$ShelfAdapter(BookStore.Book book) {
            MainActivity.this.panels.bookDetails(book);
        }
    }

    Sheet sheet(String str) {
        Sheet sheet = this.openSheet;
        if (sheet != null) {
            sheet.dialog.dismiss();
        }
        Sheet sheet2 = new Sheet(this, this.ui, str);
        this.openSheet = sheet2;
        sheet2.dialog.setOnDismissListener(new MainActivity$$ExternalSyntheticLambda25(this, sheet2));
        return sheet2;
    }

    /* JADX INFO: renamed from: lambda$sheet$15$com-opedread-MainActivity, reason: not valid java name */
    /* synthetic */ void m54lambda$sheet$15$comopedreadMainActivity(Sheet sheet, DialogInterface dialogInterface) {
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
        intent.addFlags(1);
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
            startActivityForResult(new Intent("android.intent.action.OPEN_DOCUMENT").setType("*/*").addCategory("android.intent.category.OPENABLE").putExtra("android.intent.extra.ALLOW_MULTIPLE", true).addFlags(1), 31);
        } catch (ActivityNotFoundException unused) {
            toast(AppLanguage.text("设备缺少系统文件选择器"));
        }
    }

    @Override // android.app.Activity
    protected void onActivityResult(int i, int i2, Intent intent) {
        super.onActivityResult(i, i2, intent);
        if (i2 != -1 || intent == null) {
            return;
        }
        if (i == 32 && intent.getData() != null) {
            setFeedback(AppLanguage.text("正在查找小说…"));
            BookStore.IO.execute(new MainActivity$$ExternalSyntheticLambda27(this, intent.getData()));
        }
        if (i == 31) {
            ArrayList arrayList = new ArrayList();
            ClipData clipData = intent.getClipData();
            if (clipData != null) {
                for (int i3 = 0; i3 < clipData.getItemCount(); i3++) {
                    Uri uri = clipData.getItemAt(i3).getUri();
                    if (uri != null) {
                        arrayList.add(uri);
                    }
                }
            } else if (intent.getData() != null) {
                arrayList.add(intent.getData());
            }
            BookStore.IO.execute(() -> m35lambda$onActivityResult$20$comopedreadMainActivity(arrayList));
        }
    }

    /* JADX INFO: renamed from: lambda$onActivityResult$18$com-opedread-MainActivity, reason: not valid java name */
    /* synthetic */ void m33lambda$onActivityResult$18$comopedreadMainActivity(Uri uri) {
        try {
            runOnUiThread(new MainActivity$$ExternalSyntheticLambda34(this, NovelFiles.scan(this, uri)));
        } catch (Exception unused) {
            runOnUiThread(() -> m32lambda$onActivityResult$17$comopedreadMainActivity());
        }
    }

    /* JADX INFO: renamed from: lambda$onActivityResult$16$com-opedread-MainActivity, reason: not valid java name */
    /* synthetic */ void m31lambda$onActivityResult$16$comopedreadMainActivity(NovelFiles.Folder folder) {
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

    /* JADX INFO: renamed from: lambda$onActivityResult$17$com-opedread-MainActivity, reason: not valid java name */
    /* synthetic */ void m32lambda$onActivityResult$17$comopedreadMainActivity() {
        setFeedback(AppLanguage.text("无法读取该文件夹，请重新选择"));
    }

    /* JADX INFO: renamed from: lambda$onActivityResult$20$com-opedread-MainActivity, reason: not valid java name */
    /* synthetic */ void m35lambda$onActivityResult$20$comopedreadMainActivity(ArrayList arrayList) {
        ArrayList arrayList2 = new ArrayList();
        Iterator it = arrayList.iterator();
        int i = 0;
        while (it.hasNext()) {
            Uri uri = (Uri) it.next();
            try {
                String strName = NovelFiles.name(getContentResolver(), uri);
                if (NovelFiles.supported(strName, getContentResolver().getType(uri))) {
                    arrayList2.add(new NovelFiles.Item(uri, strName));
                } else {
                    i++;
                }
            } catch (RuntimeException unused) {
            }
        }
        int skippedFileCount = i;
        runOnUiThread(() -> m34lambda$onActivityResult$19$comopedreadMainActivity(arrayList2, skippedFileCount));
    }

    /* JADX INFO: renamed from: lambda$onActivityResult$19$com-opedread-MainActivity, reason: not valid java name */
    /* synthetic */ void m34lambda$onActivityResult$19$comopedreadMainActivity(List list, int i) {
        importItems(list, i);
    }

    void importItems(List<NovelFiles.Item> list, int i) {
        importItems(list, i, null);
    }

    void importItems(List<NovelFiles.Item> list, int i, String str) {
        if (isFinishing() || isDestroyed() || this.importing) {
            return;
        }
        this.encodingRetries = Collections.EMPTY_LIST;
        if (list.isEmpty()) {
            setFeedback(AppLanguage.text("请选择 TXT 或 EPUB 小说"));
            return;
        }
        this.importing = true;
        setFeedback(AppLanguage.text("正在导入 0 / ") + list.size());
        BookStore.IO.execute(() -> m29lambda$importItems$23$comopedreadMainActivity(list, str, i));
    }

    /* JADX INFO: renamed from: lambda$importItems$23$com-opedread-MainActivity, reason: not valid java name */
    /* synthetic */ void m29lambda$importItems$23$comopedreadMainActivity(List list, String str, int i) {
        ArrayList arrayList = new ArrayList();
        Iterator it = list.iterator();
        int i2 = 0;
        int i3 = 0;
        int i4 = 0;
        int i5 = 0;
        while (it.hasNext()) {
            NovelFiles.Item item = (NovelFiles.Item) it.next();
            try {
                if (this.store.add(getContentResolver().openInputStream(item.uri), item.name, false, str).added) {
                    i2++;
                } else {
                    i3++;
                }
            } catch (Exception e) {
                i4++;
                String message = e.getMessage();
                if (message != null && (message.contains(AppLanguage.text("编码")) || message.contains(AppLanguage.text("纯文本")))) {
                    arrayList.add(item);
                }
                Log.w("OpedRead", "Novel import", e);
            }
            i5++;
            int completedFileCount = i5;
            runOnUiThread(() -> m27lambda$importItems$21$comopedreadMainActivity(completedFileCount, list));
        }
        StringBuilder sb = new StringBuilder(AppLanguage.text("已导入 "));
        sb.append(i2);
        String strText = AppLanguage.text(" 本");
        sb.append(strText);
        String string = sb.toString();
        if (i3 > 0) {
            string = string + AppLanguage.text("  ·  已在书架 ") + i3 + strText;
        }
        if (i > 0) {
            string = string + AppLanguage.text("  ·  跳过 ") + i + AppLanguage.text(" 个不支持的文件");
        }
        if (i4 > 0) {
            string = string + "  ·  " + i4 + AppLanguage.text(" 本无法读取");
        }
        if (!arrayList.isEmpty()) {
            string = string + AppLanguage.text("  ·  指定编码重试");
        }
        String feedback = string;
        runOnUiThread(() -> m28lambda$importItems$22$comopedreadMainActivity(arrayList, feedback));
    }

    /* JADX INFO: renamed from: lambda$importItems$21$com-opedread-MainActivity, reason: not valid java name */
    /* synthetic */ void m27lambda$importItems$21$comopedreadMainActivity(int i, List list) {
        setFeedback(AppLanguage.text("正在导入 ") + i + " / " + list.size());
    }

    /* JADX INFO: renamed from: lambda$importItems$22$com-opedread-MainActivity, reason: not valid java name */
    /* synthetic */ void m28lambda$importItems$22$comopedreadMainActivity(List list, String str) {
        this.importing = false;
        this.encodingRetries = list;
        setFeedback(str);
        refreshShelf();
    }

    void addSample() {
        BookStore.IO.execute(new MainActivity$$ExternalSyntheticLambda1(this));
    }

    /* JADX INFO: renamed from: lambda$addSample$26$com-opedread-MainActivity, reason: not valid java name */
    /* synthetic */ void m25lambda$addSample$26$comopedreadMainActivity() {
        try {
            runOnUiThread(new MainActivity$$ExternalSyntheticLambda8(this, this.store.books(), this.store.add(getAssets().open(AppLanguage.sampleAsset()), AppLanguage.sampleFilename(), true)));
        } catch (Exception unused) {
            runOnUiThread(() -> m24lambda$addSample$25$comopedreadMainActivity());
        }
    }

    /* JADX INFO: renamed from: lambda$addSample$24$com-opedread-MainActivity, reason: not valid java name */
    /* synthetic */ void m23lambda$addSample$24$comopedreadMainActivity(List list, BookStore.Import r3) {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        this.books = list;
        openBook(r3.book.id, -1);
    }

    /* JADX INFO: renamed from: lambda$addSample$25$com-opedread-MainActivity, reason: not valid java name */
    /* synthetic */ void m24lambda$addSample$25$comopedreadMainActivity() {
        toast(AppLanguage.text("无法打开试读小说"));
    }

    void recode(BookStore.Book book, String str) {
        SpeechService.State state = SpeechService.state();
        if (state.book == book.id && state.status != SpeechService.Status.IDLE) {
            speak("stop", book.id, 0);
        }
        toast(AppLanguage.text("正在重新解码…"));
        BookStore.IO.execute(() -> m45lambda$recode$29$comopedreadMainActivity(book, str));
    }

    /* JADX INFO: renamed from: lambda$recode$29$com-opedread-MainActivity, reason: not valid java name */
    /* synthetic */ void m45lambda$recode$29$comopedreadMainActivity(BookStore.Book book, String str) {
        try {
            BookStore.Book book2 = this.store.book(book.id);
            if (book2 == null) {
                return;
            }
            this.store.recode(book2, str);
            runOnUiThread(() -> m43lambda$recode$27$comopedreadMainActivity(book));
        } catch (Exception unused) {
            runOnUiThread(() -> m44lambda$recode$28$comopedreadMainActivity());
        }
    }

    /* JADX INFO: renamed from: lambda$recode$27$com-opedread-MainActivity, reason: not valid java name */
    /* synthetic */ void m43lambda$recode$27$comopedreadMainActivity(BookStore.Book book) {
        Reader reader = this.reader;
        if (reader == null || reader.book.id != book.id) {
            refreshShelf();
        } else {
            openBook(book.id, -1);
        }
    }

    /* JADX INFO: renamed from: lambda$recode$28$com-opedread-MainActivity, reason: not valid java name */
    /* synthetic */ void m44lambda$recode$28$comopedreadMainActivity() {
        toast(AppLanguage.text("此编码无法解码该文件"));
    }

    void removeBook(BookStore.Book book) {
        SpeechService.State state = SpeechService.state();
        if (state.book == book.id && state.status != SpeechService.Status.IDLE) {
            speak("stop", book.id, 0);
        }
        BookStore.IO.execute(() -> m49lambda$removeBook$31$comopedreadMainActivity(book));
    }

    /* JADX INFO: renamed from: lambda$removeBook$31$com-opedread-MainActivity, reason: not valid java name */
    /* synthetic */ void m49lambda$removeBook$31$comopedreadMainActivity(BookStore.Book book) {
        this.store.remove(book);
        runOnUiThread(() -> m48lambda$removeBook$30$comopedreadMainActivity(book));
    }

    /* JADX INFO: renamed from: lambda$removeBook$30$com-opedread-MainActivity, reason: not valid java name */
    /* synthetic */ void m48lambda$removeBook$30$comopedreadMainActivity(BookStore.Book book) {
        setFeedback(AppLanguage.text("已从书架移除"));
        Reader reader = this.reader;
        if (reader == null || reader.book.id != book.id) {
            refreshShelf();
        } else {
            showShelf();
        }
    }

    void speak(String str, long j, int i) {
        try {
            SpeechService.command(this, str, j, i);
        } catch (RuntimeException unused) {
            toast(AppLanguage.text("暂时无法操作朗读"));
        }
    }

    void reloadSpeech() {
        SpeechService.State state = SpeechService.state();
        if (state.active()) {
            speak("reload", state.book, state.position);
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
            startActivity(new Intent("android.settings.APPLICATION_DETAILS_SETTINGS", Uri.fromParts("package", getPackageName(), null)).addFlags(268435456));
        } catch (ActivityNotFoundException unused) {
            toast(AppLanguage.text("请在系统设置的应用管理中打开 OpedRead 的应用信息"));
        }
    }

    private void warmSpeech() {
        if (!this.inFront || this.reader == null || SpeechService.state().active()) {
            return;
        }
        String strLanguage = Synthesis.language(this.preferences, this.reader.book);
        String strSource = Synthesis.source(this.packs, this.preferences, strLanguage);
        if (LocalVoice.isLocal(strSource)) {
            LocalVoice localVoice = LocalVoice.get(this);
            VoicePacks voicePacks = this.packs;
            SharedPreferences sharedPreferences = this.preferences;
            LocalOpening.schedule(strLanguage, strSource, localVoice, Synthesis.voice(voicePacks, sharedPreferences, strSource, strLanguage), sharedPreferences, this.reader);
        }
    }

    static void check(Runnable runnable) {
        CHECKS.execute(runnable);
    }

    void toast(String str) {
        String strMessage = AppLanguage.message(str);
        if (isFinishing() || isDestroyed()) {
            return;
        }
        Toast.makeText(this, strMessage, 0).show();
    }

    private void setFeedback(String str) {
        this.feedback = AppLanguage.message(str);
        setFeedbackText();
    }

    private void setFeedbackText() {
        TextView textView = this.feedbackView;
        if (textView == null) {
            return;
        }
        textView.setVisibility(this.feedback.isEmpty() ? 8 : 0);
        this.feedbackView.setText(this.feedback);
        if (!this.feedback.isEmpty()) {
            this.ui.padding(this.feedbackView, 0.0f, 12.0f, 0.0f, 2.0f);
        }
        if (this.encodingRetries.isEmpty()) {
            this.feedbackView.setOnClickListener(null);
            this.feedbackView.setClickable(false);
        } else {
            this.feedbackView.setMinHeight(this.ui.d(48.0f));
            this.feedbackView.setOnClickListener((View.OnClickListener) (callback020) -> m53lambda$setFeedbackText$32$comopedreadMainActivity(callback020));
        }
    }

    /* JADX INFO: renamed from: lambda$setFeedbackText$32$com-opedread-MainActivity, reason: not valid java name */
    /* synthetic */ void m53lambda$setFeedbackText$32$comopedreadMainActivity(View view) {
        this.panels.retryEncoding(this.encodingRetries);
    }
}
