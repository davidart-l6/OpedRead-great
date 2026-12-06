package com.opedread;

import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.SystemClock;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.BaseAdapter;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListAdapter;
import android.widget.ListView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

final class Panels {
    private final MainActivity activity;
    private final SharedPreferences prefs;
    private final Ui ui;

    interface Format {
        String value(int i);
    }

    static void ignoreSliderRelease() {
    }

    Panels(MainActivity mainActivity) {
        this.activity = mainActivity;
        this.ui = mainActivity.ui;
        this.prefs = mainActivity.preferences;
    }

    void importMenu() {
        Sheet sheet = this.activity.sheet(AppLanguage.text("导入小说"));
        row(sheet.body, "folder", AppLanguage.text("选择文件夹"), AppLanguage.text("勾选目录，批量导入小说"), () -> browseForImportFolder(sheet));
        row(sheet.body, "file", AppLanguage.text("选择 TXT 或 EPUB"), AppLanguage.text("可同时选择多本"), () -> browseForImportFiles(sheet));
        sheet.show();
    }

    void browseForImportFolder(Sheet sheet) {
        sheet.dialog.dismiss();
        this.activity.chooseFolder();
    }

    void browseForImportFiles(Sheet sheet) {
        sheet.dialog.dismiss();
        this.activity.chooseFiles();
    }

    void folders(NovelFiles.Folder folder) {
        Sheet sheet = activity.sheet(AppLanguage.text("选择小说目录"));
        small(sheet.body, folder.name);
        List<FolderSelection> selections = new ArrayList<>();
        String booksLabel = AppLanguage.text(" 本");
        if (!folder.direct.isEmpty()) {
            CheckBox checkbox = check(sheet.body, AppLanguage.text("当前文件夹  ·  ") + folder.direct.size() + booksLabel, true);
            selections.add(new FolderSelection(checkbox, folder.direct));
        }
        for (NovelFiles.Folder child : folder.children) {
            List<NovelFiles.Item> files = new ArrayList<>();
            child.files(files);
            CheckBox checkbox = check(sheet.body, child.name + "  ·  " + child.count + booksLabel, true);
            selections.add(new FolderSelection(checkbox, files));
        }
        TextView importButton = ui.pill(AppLanguage.text("导入 ") + folder.count + booksLabel, true,
                () -> importSelectedFolders(sheet, selections));
        for (FolderSelection selection : selections) {
            selection.checkbox.setOnCheckedChangeListener((button, checked) -> updateSelectedBookCount(importButton, selections));
        }
        if (selections.size() > 1) {
            sheet.foot(ui.pill(AppLanguage.text("全选 / 取消全选"), false, () -> toggleAllFolders(selections)));
        }
        sheet.foot(importButton);
        sheet.show();
    }

    private static final class FolderSelection {
        final CheckBox checkbox;
        final List<NovelFiles.Item> files;

        FolderSelection(CheckBox checkbox, List<NovelFiles.Item> files) {
            this.checkbox = checkbox;
            this.files = files;
        }
    }

    private void importSelectedFolders(Sheet sheet, List<FolderSelection> selections) {
        List<NovelFiles.Item> selectedFiles = new ArrayList<>();
        for (FolderSelection selection : selections) {
            if (selection.checkbox.isChecked()) {
                selectedFiles.addAll(selection.files);
            }
        }
        if (!selectedFiles.isEmpty()) {
            sheet.dialog.dismiss();
            activity.importItems(selectedFiles, 0);
        }
    }

    private static void updateSelectedBookCount(TextView importButton, List<FolderSelection> selections) {
        int selectedBooks = 0;
        for (FolderSelection selection : selections) {
            if (selection.checkbox.isChecked()) {
                selectedBooks += selection.files.size();
            }
        }
        boolean hasSelection = selectedBooks > 0;
        importButton.setText(hasSelection ? AppLanguage.text("导入 ") + selectedBooks + AppLanguage.text(" 本")
                : AppLanguage.text("请选择目录"));
        importButton.setContentDescription(importButton.getText());
        importButton.setEnabled(hasSelection);
        importButton.setAlpha(hasSelection ? 1.0f : 0.55f);
    }

    private static void toggleAllFolders(List<FolderSelection> selections) {
        boolean allChecked = true;
        for (FolderSelection selection : selections) {
            allChecked &= selection.checkbox.isChecked();
        }
        for (FolderSelection selection : selections) {
            selection.checkbox.setChecked(!allChecked);
        }
    }

    void chapters(Reader reader) {
        Sheet sheet = this.activity.sheet(AppLanguage.text("章节目录"));
        List<Synthesis.Choice> chapters = new ArrayList<>();
        for (TextTools.Chapter chapter : reader.book.chapters) {
            chapters.add(new Synthesis.Choice(Integer.toString(chapter.start), AppLanguage.text(chapter.title)));
        }
        int currentChapter = reader.book.chapterAt(reader.position());
        String selectedOffset = Integer.toString(reader.book.chapters.get(currentChapter).start);
        ListView chapterList = optionList(sheet, chapters, selectedOffset, chapterOffset -> {
            sheet.dialog.dismiss();
            reader.selectChapter(Integer.parseInt(chapterOffset));
        });
        sheet.show();
        chapterList.setSelection(Math.max(0, currentChapter - 1));
    }

    void appearance(Reader reader) {
        Sheet sheet = activity.sheet(AppLanguage.text("阅读外观"));
        addBrightnessControls(sheet);
        sheet.body.addView(ui.rule(), ui.line(Math.max(1, ui.d(0.6f))));
        sheet.body.addView(ui.space(11.0f));
        addThemeChoices(sheet, reader);
        sheet.body.addView(ui.space(13.0f));
        addTypographyControls(sheet, reader);
        String charset = reader.book.charset;
        if (!EpubBook.isFormat(charset)) {
            row(sheet.body, "file", AppLanguage.text("文字编码"), charset + AppLanguage.text(" · 可手动重选"),
                    () -> encodings(reader.book));
        }
        sheet.show();
    }

    private void addBrightnessControls(Sheet sheet) {
        label(sheet.body, AppLanguage.text("亮度"));
        LinearLayout brightnessRow = ui.row();
        brightnessRow.addView(ui.icon("sun", ui.paint.muted, 18.0f),
                new LinearLayout.LayoutParams(ui.d(33.0f), ui.d(45.0f)));
        float savedBrightness = prefs.getFloat("brightness", -1.0f);
        int initialProgress = savedBrightness < 0.0f ? 45 : Math.round(savedBrightness * 100.0f) - 9;
        SeekBar brightnessSlider = seek(91, initialProgress, progress -> {
            float brightness = (progress + 9) / 100.0f;
            prefs.edit().putFloat("brightness", brightness).apply();
            previewBrightness(sheet, brightness);
        });
        brightnessSlider.setContentDescription(AppLanguage.text("阅读亮度"));
        brightnessRow.addView(brightnessSlider, new LinearLayout.LayoutParams(0, ui.d(48.0f), 1.0f));
        sheet.body.addView(brightnessRow, ui.line(-2));
        sheet.body.addView(ui.pill(AppLanguage.text("跟随系统亮度"), false, () -> {
            prefs.edit().remove("brightness").apply();
            previewBrightness(sheet, -1.0f);
            brightnessSlider.setProgress(45);
        }), ui.line(-2));
        toggler(sheet.body, AppLanguage.text("阅读时保持亮屏"), prefs.getBoolean("stay.awake", false), keepAwake -> {
            prefs.edit().putBoolean("stay.awake", keepAwake).apply();
            activity.readingWindow();
        });
    }

    private void previewBrightness(Sheet sheet, float brightness) {
        activity.brighten(brightness);
        Window window = sheet.dialog.getWindow();
        if (window != null) {
            WindowManager.LayoutParams attributes = window.getAttributes();
            attributes.screenBrightness = brightness;
            window.setAttributes(attributes);
        }
    }

    private void addThemeChoices(Sheet sheet, Reader reader) {
        label(sheet.body, AppLanguage.text("页面"));
        LinearLayout themeRow = ui.row();
        String selectedTheme = prefs.getString("page.theme", "system");
        String[] themeIds = {"system", "paper", "dark"};
        String[] labels = {AppLanguage.text("跟随系统"), AppLanguage.text("暖纸"), AppLanguage.text("夜间")};
        int[] backgrounds = {ui.paint.paper, Ui.c("#F5EFDF"), Ui.c("#171D1A")};
        int[] foregrounds = {ui.paint.ink, Ui.c("#342D20"), Ui.c("#E6F0E9")};
        TextView[] buttons = new TextView[themeIds.length];
        for (int index = 0; index < themeIds.length; index++) {
            String themeId = themeIds[index];
            String label = labels[index];
            TextView button = ui.text(label, 13.0f, foregrounds[index], true);
            buttons[index] = button;
            button.setGravity(Gravity.CENTER);
            button.setMinHeight(ui.d(46.0f));
            ui.padding(button, 4.0f, 8.0f, 4.0f, 8.0f);
            markThemeChoice(button, label, themeId.equals(selectedTheme));
            ui.interactive(button, backgrounds[index], 13.0f, () -> {
                prefs.edit().putString("page.theme", themeId).apply();
                for (int choice = 0; choice < buttons.length; choice++) {
                    markThemeChoice(buttons[choice], labels[choice], themeId.equals(themeIds[choice]));
                }
                reader.appearance();
            });
            ui.a11yButton(button, label);
            LinearLayout.LayoutParams placement = new LinearLayout.LayoutParams(0, -2, 1.0f);
            if (index > 0) {
                placement.leftMargin = ui.d(6.0f);
            }
            themeRow.addView(button, placement);
        }
        sheet.body.addView(themeRow, ui.line(-2));
    }

    private static void markThemeChoice(TextView button, String label, boolean selected) {
        button.setSelected(selected);
        button.setText(label + (selected ? " ✓" : ""));
    }

    private void addTypographyControls(Sheet sheet, Reader reader) {
        int minFontSize = 14;
        valueSlider(sheet.body, AppLanguage.text("字号"), 22, prefs.getInt("font", 20) - minFontSize,
                progress -> (progress + minFontSize) + " sp", progress -> {
                    prefs.edit().putInt("font", progress + minFontSize).apply();
                    reader.appearance();
                });
        int minLineSpacing = 3;
        valueSlider(sheet.body, AppLanguage.text("行距"), 12, prefs.getInt("spacing", 8) - minLineSpacing,
                progress -> (progress + minLineSpacing) + " dp", progress -> {
                    prefs.edit().putInt("spacing", progress + minLineSpacing).apply();
                    reader.appearance();
                });
        toggler(sheet.body, AppLanguage.text("衬线字体"), prefs.getBoolean("serif", true), serif -> {
            prefs.edit().putBoolean("serif", serif).apply();
            reader.appearance();
        });
    }

    void bookDetails(BookStore.Book book) {
        Sheet sheet = this.activity.sheet(AppLanguage.text("书籍选项"));
        label(sheet.body, book.title);
        LinearLayout linearLayout = sheet.body;
        String charset = book.charset;
        if (!EpubBook.isFormat(charset)) {
            row(linearLayout, "file", AppLanguage.text("文字编码"), charset, () -> this.chooseBookEncoding(book));
        }
        row(sheet.body, "close", AppLanguage.text("从书架移除"), "", () -> this.askToRemoveBook(book));
        sheet.show();
    }

    void chooseBookEncoding(BookStore.Book book) {
        encodings(book);
    }

    void askToRemoveBook(BookStore.Book book) {
        confirmRemove(book);
    }

    private void confirmRemove(BookStore.Book book) {
        Sheet sheet = this.activity.sheet(AppLanguage.text("移除这本小说"));
        small(sheet.body, AppLanguage.text("将移除《") + book.title + AppLanguage.text("》在 OpedRead 中的副本和阅读进度。"));
        sheet.foot(this.ui.pill(AppLanguage.text("移除"), true, () -> removeConfirmedBook(sheet, book)));
        sheet.show();
    }

    void removeConfirmedBook(Sheet sheet, BookStore.Book book) {
        sheet.dialog.dismiss();
        this.activity.removeBook(book);
    }

    private void encodings(BookStore.Book book) {
        encodingChooser(AppLanguage.text("当前编码 · ") + book.charset, book.charset,
                selectedCharset -> applyBookEncoding(book, selectedCharset));
    }

    void applyBookEncoding(BookStore.Book book, String selectedCharset) {
        if (selectedCharset.equalsIgnoreCase(book.charset)) {
            return;
        }
        this.activity.recode(book, selectedCharset);
    }

    void retryEncoding(List<NovelFiles.Item> files) {
        encodingChooser(AppLanguage.text("为 ") + files.size() + AppLanguage.text(" 本小说指定编码"), "",
                charset -> activity.importItems(files, 0, charset));
    }

    private void encodingChooser(String description, String currentCharset, Consumer<String> consumer) {
        Sheet sheet = this.activity.sheet(AppLanguage.text("文字编码"));
        small(sheet.body, description);
        TextView loadingLabel = small(sheet.body, AppLanguage.text("正在加载编码…"));
        sheet.show();
        MainActivity.check(() -> loadEncodingChoices(sheet, loadingLabel, currentCharset, consumer));
    }

    private void loadEncodingChoices(Sheet sheet, TextView loadingLabel, String currentCharset, Consumer<String> consumer) {
        List<Synthesis.Choice> choices = new ArrayList<>();
        for (String charsetName : TextTools.encodings()) {
            choices.add(new Synthesis.Choice(charsetName, charsetName));
        }
        activity.runOnUiThread(() -> showEncodingChoices(sheet, loadingLabel, choices, currentCharset, consumer));
    }

    private void showEncodingChoices(Sheet sheet, TextView loadingLabel, List<Synthesis.Choice> choices,
                                     String currentCharset, Consumer<String> consumer) {
        if (this.activity.openSheet != sheet) {
            return;
        }
        sheet.body.removeView(loadingLabel);
        searchOptions(sheet, choices, currentCharset, AppLanguage.text("搜索编码"), consumer);
    }

    void voice(Reader reader) {
        String strSourceLabel;
        VoiceVoxCatalog.Terms terms;
        Sheet sheet = this.activity.sheet(AppLanguage.text("朗读"));
        String readingLanguage = Synthesis.language(this.prefs, reader.book);
        String activeEngine = Synthesis.source(this.activity.packs, this.prefs, readingLanguage);
        String selectedEngine = this.prefs.getString(Synthesis.PREF_SOURCE, Synthesis.AUTO);
        LinearLayout linearLayout = sheet.body;
        if (Synthesis.AUTO.equals(selectedEngine)) {
            strSourceLabel = AppLanguage.text("自动  ·  ") + Synthesis.sourceLabel(activeEngine);
        } else {
            strSourceLabel = Synthesis.sourceLabel(activeEngine);
        }
        row(linearLayout, "wave", AppLanguage.text("语音来源"), strSourceLabel, () -> showNarrationSources(reader));
        row(sheet.body, null, AppLanguage.text("声音"), voiceName(activeEngine, readingLanguage), () -> showNarrationVoices(reader, activeEngine, readingLanguage));
        row(sheet.body, null, AppLanguage.text("朗读语言"), TextTools.languageName(readingLanguage), () -> showNarrationLanguages(reader));
        LinearLayout controls = sheet.body;
        int speedProgress = Math.round(this.prefs.getFloat("speed", 1.0f) * 20.0f) - 10;
        Format speedLabel = progress -> Panels.formatNarrationSpeed(progress);
        IntConsumer changeSpeed = progress -> this.saveNarrationSpeed(progress);
        MainActivity mainActivity = this.activity;
        Objects.requireNonNull(mainActivity);
        valueSlider(controls, AppLanguage.text("语速"), 26, speedProgress, speedLabel, changeSpeed, () -> mainActivity.reloadSpeech());
        if (Synthesis.VOICEVOX.equals(activeEngine)) {
            row(sheet.body, "wave", AppLanguage.text("音调与语调"), "VOICEVOX", () -> showJapaneseVoiceTuning(reader));
            VoiceVoxCatalog.Style style = this.activity.packs.voiceVox.style(Synthesis.voice(this.activity.packs, this.prefs, activeEngine, readingLanguage));
            if (style != null && (terms = this.activity.packs.voiceVox.terms(style.role)) != null) {
                row(sheet.body, "file", AppLanguage.text("角色使用条款"), terms.credit, () -> showJapaneseCharacterTerms(style, reader));
            }
        }
        row(sheet.body, "folder", AppLanguage.text("端侧语音包"), AppLanguage.text("下载后可离线朗读"), () -> showOfflineVoicePacks(reader));
        row(sheet.body, "volume", AppLanguage.text("环境音提示"), this.prefs.getBoolean("monitor", false) ? AppLanguage.text("已开启") : AppLanguage.text("已关闭"), () -> listeningExtras());
        sheet.show();
    }

    void showNarrationSources(Reader reader) {
        sources(reader);
    }

    void showNarrationVoices(Reader reader, String engine, String languageTag) {
        voices(reader, engine, languageTag);
    }

    void showNarrationLanguages(Reader reader) {
        languages(reader);
    }

    static String formatNarrationSpeed(int progress) {
        return String.format(Locale.ROOT, "%.2f×", Float.valueOf((progress + 10) / 20.0f));
    }

    void saveNarrationSpeed(int progress) {
        this.prefs.edit().putFloat("speed", (progress + 10) / 20.0f).apply();
    }

    void showJapaneseVoiceTuning(Reader reader) {
        voiceVoxTuning(reader);
    }

    void reopenNarrationSettings(Reader reader) {
        voice(reader);
    }

    void showJapaneseCharacterTerms(VoiceVoxCatalog.Style style, Reader reader) {
        terms(style.pack, () -> reopenNarrationSettings(reader));
    }

    void showOfflineVoicePacks(Reader reader) {
        packs(reader);
    }

    private String voiceName(String engine, String languageTag) {
        String voiceId = Synthesis.voice(this.activity.packs, this.prefs, engine, languageTag);
        if (Synthesis.VOICEVOX.equals(engine)) {
            VoiceVoxCatalog.Style style = this.activity.packs.voiceVox.style(voiceId);
            return (style == null || !this.activity.packs.ready(style.pack)) ? AppLanguage.text("下载角色语音") : style.name;
        }
        for (Synthesis.Choice choice : Synthesis.localVoices(engine, languageTag)) {
            if (choice.value.equals(voiceId)) {
                return choice.name;
            }
        }
        if (voiceId.isEmpty() || voiceId.equals(Synthesis.DEFAULT_STUDIO_VOICE)) {
            return AppLanguage.text("默认声音");
        }
        if (Synthesis.SYSTEM.equals(engine)) {
            return AppLanguage.text("已选择系统声音");
        }
        return this.prefs.getString(Synthesis.voiceKey(engine, languageTag) + ".name", voiceId);
    }

    private void sources(Reader reader) {
        String packAvailability;
        Sheet sheet = this.activity.sheet(AppLanguage.text("语音来源"));
        String selectedEngine = this.prefs.getString(Synthesis.PREF_SOURCE, Synthesis.AUTO);
        choiceRow(sheet.body, AppLanguage.text("自动"), AppLanguage.text("有兼容端侧语音包时优先使用"), Synthesis.AUTO.equals(selectedEngine), () -> selectAutomaticSource(reader));
        choiceRow(sheet.body, AppLanguage.text("系统语音"), AppLanguage.text("使用设备已安装的语音"), Synthesis.SYSTEM.equals(selectedEngine), () -> selectSystemSource(reader));
        if (this.activity.packs.supportsVoiceVox && this.activity.packs.voiceVox.dictionary != null) {
            boolean yVar = this.activity.packs.voiceVox.ready(this.activity.packs);
            choiceRow(sheet.body, Synthesis.sourceLabel(Synthesis.VOICEVOX), yVar ? AppLanguage.text("日语 · 已安装") : AppLanguage.text("日语 · 需要下载语音包"), Synthesis.VOICEVOX.equals(selectedEngine), () -> selectJapaneseSource(yVar, reader));
        }
        for (VoicePacks.Pack pack : this.activity.packs.list()) {
            boolean matchesLanguage = pack.languages.contains(Locale.forLanguageTag(Synthesis.language(this.prefs, reader.book)).getLanguage());
            if (this.activity.packs.ready(pack)) {
                packAvailability = matchesLanguage ? AppLanguage.text("已安装") : AppLanguage.text("不支持当前语言");
            } else {
                packAvailability = AppLanguage.text("需要下载语音包");
            }
            choiceRow(sheet.body, Synthesis.sourceLabel(pack.id), packAvailability, pack.id.equals(selectedEngine), () -> selectOfflineSource(pack, reader, matchesLanguage));
        }
        choiceRow(sheet.body, AppLanguage.text("VoiceStudio · 电脑"), this.prefs.getString("host", "").isEmpty() ? AppLanguage.text("连接自己的 VoiceStudio 服务") : AppLanguage.text("已配置"), Synthesis.SERVER.equals(selectedEngine), () -> selectVoiceStudioSource(reader));
        row(sheet.body, null, AppLanguage.text("电脑连接设置"), "", () -> showVoiceStudioConnection(reader));
        sheet.show();
    }

    void selectAutomaticSource(Reader reader) {
        selectSource(reader, Synthesis.AUTO);
    }

    void selectSystemSource(Reader reader) {
        selectSource(reader, Synthesis.SYSTEM);
    }

    void selectJapaneseSource(boolean installed, Reader reader) {
        if (!installed) {
            packList(reader, true);
        } else if ("ja".equals(Locale.forLanguageTag(Synthesis.language(this.prefs, reader.book)).getLanguage())) {
            selectSource(reader, Synthesis.VOICEVOX);
        } else {
            this.activity.toast(AppLanguage.text("请先把这本书的朗读语言设为日语"));
        }
    }

    void selectOfflineSource(VoicePacks.Pack pack, Reader reader, boolean matchesLanguage) {
        if (!this.activity.packs.ready(pack)) {
            packs(reader);
        } else if (!matchesLanguage) {
            this.activity.toast(AppLanguage.text("请先选择此语音包支持的朗读语言"));
        } else {
            selectSource(reader, pack.id);
        }
    }

    void selectVoiceStudioSource(Reader reader) {
        if (this.prefs.getString("host", "").isEmpty()) {
            connection(reader);
        } else {
            selectSource(reader, Synthesis.SERVER);
        }
    }

    void showVoiceStudioConnection(Reader reader) {
        connection(reader);
    }

    private void selectSource(Reader reader, String engine) {
        this.prefs.edit().putString(Synthesis.PREF_SOURCE, engine).apply();
        this.activity.reloadSpeech();
        voice(reader);
    }

    private void voices(Reader reader, String engine, String languageTag) {
        if (Synthesis.VOICEVOX.equals(engine)) {
            Sheet sheet = this.activity.sheet(AppLanguage.text("VOICEVOX 音色"));
            List<Synthesis.Choice> listAvailable = this.activity.packs.voiceVox.available(this.activity.packs);
            String currentCharacterVoice = Synthesis.voice(this.activity.packs, this.prefs, engine, languageTag);
            if (listAvailable.isEmpty()) {
                small(sheet.body, AppLanguage.text("下载日语字典及一个角色语音包后即可选择音色。"));
            } else if (listAvailable.size() > 12) {
                searchOptions(sheet, listAvailable, currentCharacterVoice, AppLanguage.text("搜索角色或音色"), selectedValue -> this.selectCharacterVoiceFromSearch(sheet, reader, engine, languageTag, (String) selectedValue));
            } else {
                optionList(sheet, listAvailable, currentCharacterVoice, selectedValue -> this.selectCharacterVoiceFromList(sheet, reader, engine, languageTag, (String) selectedValue));
            }
            sheet.foot(this.ui.pill(AppLanguage.text("管理角色语音包"), false, () -> showMissingCharacterPacks(reader)));
            sheet.show();
            return;
        }
        Sheet sheet2 = this.activity.sheet(AppLanguage.text("声音"));
        String currentVoice = this.prefs.getString(Synthesis.voiceKey(engine, languageTag), Synthesis.defaultVoice(engine, languageTag));
        if (Synthesis.SYSTEM.equals(engine)) {
            TextView systemLoadingLabel = small(sheet2.body, AppLanguage.text("正在查找设备声音…"));
            sheet2.show();
            TextToSpeech[] textToSpeechArr = new TextToSpeech[1];
            textToSpeechArr[0] = new TextToSpeech(this.activity.getApplicationContext(), (initStatus) -> postSystemVoiceChoices(textToSpeechArr, sheet2, systemLoadingLabel, languageTag, currentVoice, reader, engine, initStatus));
            return;
        }
        if (Synthesis.SERVER.equals(engine)) {
            TextView serverLoadingLabel = small(sheet2.body, AppLanguage.text("正在获取 VoiceStudio 声音…"));
            sheet2.foot(this.ui.pill(AppLanguage.text("输入声音 ID"), false, () -> showCustomVoiceEntry(reader, languageTag)));
            sheet2.show();
            MainActivity.check(() -> loadVoiceStudioVoices(sheet2, serverLoadingLabel, currentVoice, reader, engine, languageTag));
            return;
        }
        optionList(sheet2, Synthesis.localVoices(engine, languageTag), currentVoice, (voiceId) -> applyOfflineVoice(sheet2, reader, engine, languageTag, (String) voiceId));
        sheet2.show();
    }

    void selectCharacterVoiceFromSearch(Sheet sheet, Reader reader, String engine, String languageTag, String voiceId) {
        chooseVoice(sheet, reader, engine, languageTag, voiceId, "");
    }

    void selectCharacterVoiceFromList(Sheet sheet, Reader reader, String engine, String languageTag, String voiceId) {
        chooseVoice(sheet, reader, engine, languageTag, voiceId, "");
    }

    void showMissingCharacterPacks(Reader reader) {
        packList(reader, true);
    }

    void postSystemVoiceChoices(TextToSpeech[] textToSpeechArr, Sheet sheet, TextView textView, String languageTag, String currentVoice, Reader reader, String engine, int initStatus) {
        this.activity.root.post(() -> this.showSystemVoiceChoices(textToSpeechArr, sheet, textView, initStatus, languageTag, currentVoice, reader, engine));
    }

    void showSystemVoiceChoices(TextToSpeech[] textToSpeechArr, Sheet sheet, TextView textView, int initStatus, String languageTag, String currentVoice, Reader reader, String engine) {
        TextToSpeech textToSpeech = textToSpeechArr[0];
        try {
            if (this.activity.openSheet != sheet) {
                if (textToSpeech != null) {
                    return;
                } else {
                    return;
                }
            }
            sheet.body.removeView(textView);
            ArrayList arrayList = new ArrayList();
            arrayList.add(new Synthesis.Choice("", AppLanguage.text("默认声音")));
            Set<Voice> voices = (textToSpeech == null || initStatus != 0) ? null : textToSpeech.getVoices();
            Locale localeForLanguageTag = Locale.forLanguageTag(languageTag);
            if (voices != null) {
                ArrayList<Voice> matchingVoices = new ArrayList();
                for (Voice voice : voices) {
                    if (voice.getLocale().getLanguage().equals(localeForLanguageTag.getLanguage()) && (localeForLanguageTag.getCountry().isEmpty() || voice.getLocale().getCountry().equals(localeForLanguageTag.getCountry()))) {
                        matchingVoices.add(voice);
                    }
                }
                matchingVoices.sort(Comparator.comparing((Voice voice) -> voice.getLocale().toString())
                        .thenComparing(Voice::isNetworkConnectionRequired)
                        .thenComparing(Voice::getName));
                for (Voice installedVoice : matchingVoices) {
                    if (installedVoice.getFeatures() == null || !installedVoice.getFeatures().contains("notInstalled")) {
                        String displayCountry = installedVoice.getLocale().getDisplayCountry(AppLanguage.displayLocale());
                        String connectionLabel = installedVoice.isNetworkConnectionRequired() ? AppLanguage.text("需联网") : AppLanguage.text("离线");
                        String name = installedVoice.getName();
                        StringBuilder voiceLabel = new StringBuilder();
                        voiceLabel.append(displayCountry.isEmpty() ? "" : displayCountry + " · ");
                        voiceLabel.append(connectionLabel);
                        voiceLabel.append(" · ");
                        voiceLabel.append(installedVoice.getName());
                        arrayList.add(new Synthesis.Choice(name, voiceLabel.toString()));
                    }
                }
            }
            if (arrayList.size() == 1) {
                small(sheet.body, AppLanguage.text("未找到已安装的同语言声音。"));
            }
            optionList(sheet, arrayList, currentVoice, (voiceId) -> applySystemVoice(sheet, reader, engine, languageTag, (String) voiceId));
            sheet.foot(this.ui.pill(AppLanguage.text("安装系统语音数据"), false, () -> openSystemVoiceDataInstaller()));
        } finally {
            if (textToSpeech != null) {
                textToSpeech.shutdown();
            }
        }
    }

    void applySystemVoice(Sheet sheet, Reader reader, String engine, String languageTag, String voiceId) {
        chooseVoice(sheet, reader, engine, languageTag, voiceId, "");
    }

    void openSystemVoiceDataInstaller() {
        try {
            this.activity.startActivity(new Intent("android.speech.tts.engine.INSTALL_TTS_DATA"));
        } catch (ActivityNotFoundException unused) {
            this.activity.toast(AppLanguage.text("请在系统设置中安装文字转语音引擎"));
        }
    }

    void showCustomVoiceEntry(Reader reader, String languageTag) {
        customVoice(reader, languageTag);
    }

    void loadVoiceStudioVoices(Sheet sheet, TextView textView, String currentVoice, Reader reader, String engine, String languageTag) {
        List<Synthesis.Choice> choices = new ArrayList<>();
        choices.add(new Synthesis.Choice(Synthesis.DEFAULT_STUDIO_VOICE, AppLanguage.text("默认声音")));
        String listingError = "";
        try {
            choices.addAll(Synthesis.catalogue(this.prefs, true));
        } catch (Exception unused) {
            listingError = AppLanguage.text("无法获取声音列表，可以输入已知的声音 ID");
        }
        String loadWarning = listingError;
        this.activity.runOnUiThread(() -> showVoiceStudioVoiceChoices(sheet, textView, loadWarning, choices, currentVoice, reader, engine, languageTag));
    }

    private void showVoiceStudioVoiceChoices(Sheet sheet, TextView textView, String listingError, List<Synthesis.Choice> choices,
                                             String currentVoice, Reader reader, String engine, String languageTag) {
        if (this.activity.openSheet != sheet) {
            return;
        }
        sheet.body.removeView(textView);
        if (!listingError.isEmpty()) {
            small(sheet.body, listingError);
        }
        optionList(sheet, choices, currentVoice, voiceId -> applyVoiceStudioVoice(choices, sheet, reader, engine, languageTag, voiceId));
    }

    private void applyVoiceStudioVoice(List<Synthesis.Choice> choices, Sheet sheet, Reader reader, String engine,
                                       String languageTag, String voiceId) {
        String voiceLabel = "";
        for (Synthesis.Choice choice : choices) {
            if (choice.value.equals(voiceId)) {
                voiceLabel = choice.name;
            }
        }
        chooseVoice(sheet, reader, engine, languageTag, voiceId, voiceLabel);
    }

    void applyOfflineVoice(Sheet sheet, Reader reader, String engine, String languageTag, String voiceId) {
        chooseVoice(sheet, reader, engine, languageTag, voiceId, "");
    }

    private void voiceVoxTuning(Reader reader) {
        String performanceWarning;
        Sheet sheet = this.activity.sheet(AppLanguage.text("音调与语调"));
        VoiceVoxEngine.Tuning tuning = VoiceVoxEngine.Tuning.read(this.prefs);
        LinearLayout linearLayout = sheet.body;
        int pitchProgress = Math.round(tuning.pitch * 100.0f) + 15;
        Format pitchLabel = progress -> Panels.formatJapanesePitch(progress);
        IntConsumer changePitch = progress -> this.saveJapanesePitch(progress);
        MainActivity mainActivity = this.activity;
        Objects.requireNonNull(mainActivity);
        valueSlider(linearLayout, AppLanguage.text("音调"), 30, pitchProgress, pitchLabel, changePitch, () -> mainActivity.reloadSpeech());
        LinearLayout controls = sheet.body;
        int intonationProgress = Math.round(tuning.intonation * 20.0f);
        Format intonationLabel = progress -> Panels.formatJapaneseIntonation(progress);
        IntConsumer changeIntonation = progress -> this.saveJapaneseIntonation(progress);
        MainActivity mainActivity2 = this.activity;
        Objects.requireNonNull(mainActivity2);
        valueSlider(controls, AppLanguage.text("语调强度"), 40, intonationProgress, intonationLabel, changeIntonation, () -> mainActivity2.reloadSpeech());
        double realtimeFactor = LocalVoice.get(this.activity).voiceVoxRealtimeFactor();
        String startupHint = AppLanguage.text("首次朗读需要加载模型。进入书页后会在设备空闲时提前加载。");
        if (realtimeFactor > 0.0d) {
            StringBuilder performanceHint = new StringBuilder(startupHint);
            if (realtimeFactor > 1.0d) {
                performanceWarning = AppLanguage.text(" 最近一段生成比播放慢，连续朗读可能短暂停顿。");
            } else {
                performanceWarning = String.format(Locale.ROOT, AppLanguage.text(" 最近一段约以 %.1f 倍实时速度生成。"), Double.valueOf(1.0d / realtimeFactor));
            }
            performanceHint.append(performanceWarning);
            startupHint = performanceHint.toString();
        }
        small(sheet.body, startupHint);
        sheet.foot(this.ui.pill(AppLanguage.text("恢复默认"), false, () -> resetJapaneseVoiceTuning(reader)));
        sheet.show();
    }

    static String formatJapanesePitch(int progress) {
        return String.format(Locale.ROOT, "%+.2f", Float.valueOf((progress - 15) / 100.0f));
    }

    void saveJapanesePitch(int progress) {
        this.prefs.edit().putFloat("voicevox.pitch", (progress - 15) / 100.0f).apply();
    }

    static String formatJapaneseIntonation(int progress) {
        return String.format(Locale.ROOT, "%.2f×", Float.valueOf(progress / 20.0f));
    }

    void saveJapaneseIntonation(int progress) {
        this.prefs.edit().putFloat("voicevox.intonation", progress / 20.0f).apply();
    }

    void resetJapaneseVoiceTuning(Reader reader) {
        this.prefs.edit().remove("voicevox.pitch").remove("voicevox.intonation").apply();
        this.activity.reloadSpeech();
        voiceVoxTuning(reader);
    }

    private void chooseVoice(Sheet sheet, Reader reader, String engine, String languageTag, String voiceId, String voiceLabel) {
        this.prefs.edit().putString(Synthesis.voiceKey(engine, languageTag), voiceId).putString(Synthesis.voiceKey(engine, languageTag) + ".name", voiceLabel).apply();
        sheet.dialog.dismiss();
        this.activity.reloadSpeech();
        voice(reader);
    }

    private void customVoice(Reader reader, String languageTag) {
        Sheet sheet = this.activity.sheet(AppLanguage.text("VoiceStudio 声音 ID"));
        EditText voiceInput = field(AppLanguage.text("声音 ID 或名称"), 1);
        voiceInput.setText(this.prefs.getString(Synthesis.voiceKey(Synthesis.SERVER, languageTag), Synthesis.DEFAULT_STUDIO_VOICE));
        sheet.body.addView(voiceInput, this.ui.line(-2));
        sheet.foot(this.ui.pill(AppLanguage.text("使用此声音"), true, () -> applyCustomVoice(voiceInput, sheet, reader, languageTag)));
        sheet.show();
    }

    void applyCustomVoice(EditText editText, Sheet sheet, Reader reader, String languageTag) {
        String voiceId = editText.getText().toString().trim();
        if (voiceId.isEmpty() || voiceId.length() > 160) {
            editText.setError(AppLanguage.text("请输入有效的声音 ID"));
        } else {
            chooseVoice(sheet, reader, Synthesis.SERVER, languageTag, voiceId, voiceId);
        }
    }

    private void languages(Reader reader) {
        Sheet sheet = this.activity.sheet(AppLanguage.text("朗读语言"));
        ArrayList arrayList = new ArrayList();
        LinkedHashSet<String> linkedHashSet = new LinkedHashSet();
        Collections.addAll(linkedHashSet, "zh-CN", "zh-TW", "zh-HK", "yue-HK", "en-US", "en-GB", "pt-BR", "pt-PT", "es-419", "es-ES", "fr-CA", "fr-FR", "ar-SA", "fil-PH");
        Collections.addAll(linkedHashSet, Locale.getISOLanguages());
        for (Locale locale : Locale.getAvailableLocales()) {
            if (!locale.getLanguage().isEmpty() && !locale.getCountry().isEmpty()) {
                linkedHashSet.add(locale.toLanguageTag());
            }
        }
        for (String languageTag : linkedHashSet) {
            arrayList.add(new Synthesis.Choice(languageTag, TextTools.languageName(languageTag) + " · " + languageTag));
        }
        Collator languageCollator = Collator.getInstance(Locale.SIMPLIFIED_CHINESE);
        arrayList.sort((left, right) -> Panels.compareLanguageLabels(languageCollator, (Synthesis.Choice) left, (Synthesis.Choice) right));
        arrayList.add(0, new Synthesis.Choice("", AppLanguage.text("自动识别 · ") + TextTools.languageName(reader.book.language)));
        searchOptions(sheet, arrayList, this.prefs.getString("language." + reader.book.id, ""), AppLanguage.text("搜索语言或代码"), (selectedLanguage) -> applySelectedLanguage(reader, (String) selectedLanguage));
        sheet.foot(this.ui.pill(AppLanguage.text("输入语言代码"), false, () -> showCustomLanguageEntry(reader)));
        sheet.show();
    }

    static int compareLanguageLabels(Collator collator, Synthesis.Choice choice, Synthesis.Choice choice2) {
        return collator.compare(choice.name, choice2.name);
    }

    void applySelectedLanguage(Reader reader, String languageTag) {
        setLanguage(reader, languageTag);
    }

    void showCustomLanguageEntry(Reader reader) {
        enterLanguage(reader);
    }

    private void setLanguage(Reader reader, String languageTag) {
        SharedPreferences.Editor editorEdit = this.prefs.edit();
        if (languageTag.isEmpty()) {
            editorEdit.remove("language." + reader.book.id);
        } else {
            editorEdit.putString("language." + reader.book.id, languageTag);
        }
        editorEdit.apply();
        reader.appearance();
        this.activity.reloadSpeech();
        voice(reader);
    }

    private void enterLanguage(Reader reader) {
        Sheet sheet = this.activity.sheet(AppLanguage.text("语言代码"));
        EditText languageInput = field(AppLanguage.text("例如 en-GB"), 1);
        sheet.body.addView(languageInput, this.ui.line(-2));
        sheet.foot(this.ui.pill(AppLanguage.text("应用"), true, () -> applyCustomLanguage(languageInput, reader)));
        sheet.show();
    }

    void applyCustomLanguage(EditText editText, Reader reader) {
        String languageTag = editText.getText().toString().trim().replace('_', '-');
        Locale localeForLanguageTag = Locale.forLanguageTag(languageTag);
        if (localeForLanguageTag.getLanguage().isEmpty() || !languageTag.matches("[A-Za-z]{2,8}(-[A-Za-z0-9]{1,8})*")) {
            editText.setError(AppLanguage.text("请输入有效的语言代码"));
        } else {
            setLanguage(reader, localeForLanguageTag.toLanguageTag());
        }
    }

    void listeningExtras() {
        Sheet sheet = this.activity.sheet(AppLanguage.text("环境音提示"));
        LinearLayout linearLayout = sheet.body;
        boolean monitorEnabled = this.prefs.getBoolean("monitor", false);
        MainActivity mainActivity = this.activity;
        Objects.requireNonNull(mainActivity);
        toggler(linearLayout, AppLanguage.text("朗读时检测环境音量"), monitorEnabled, (enabled) -> mainActivity.enableMonitor(((Boolean) enabled).booleanValue()));
        small(sheet.body, AppLanguage.text("只在阅读页显示时测量音量强度，声音在本机处理。持续吵闹时会提示你选择是否调高媒体音量。"));
        sheet.show();
    }

    void timer() {
        Sheet sheet = this.activity.sheet(AppLanguage.text("定时停止"));
        long deadlineMillis = SpeechService.state().timer;
        int remainingMinutes = this.prefs.getInt("pending.timer", 0);
        String minutesLabel = AppLanguage.text(" 分钟");
        if (deadlineMillis > 0) {
            small(sheet.body, AppLanguage.text("剩余约 ") + Math.max(1L, ((deadlineMillis - SystemClock.elapsedRealtime()) + 59999) / 60000) + minutesLabel);
        }
        if (deadlineMillis > 0) {
            remainingMinutes = -1;
        }
        int selectedMinutes = remainingMinutes;
        int[] timerPresets = {0, 10, 15, 30, 45, 60, 90};
        for (int index = 0; index < 7; index++) {
            int presetMinutes = timerPresets[index];
            choiceRow(sheet.body, presetMinutes == 0 ? AppLanguage.text("不定时") : presetMinutes + minutesLabel, "", selectedMinutes == presetMinutes, () -> this.applyTimerPreset(sheet, presetMinutes));
        }
        row(sheet.body, null, AppLanguage.text("自定义时长"), "", () -> this.customTimer());
        sheet.show();
    }

    void applyTimerPreset(Sheet sheet, int minutes) {
        setTimer(sheet, minutes);
    }

    private void customTimer() {
        Sheet sheet = this.activity.sheet(AppLanguage.text("自定义时长"));
        EditText minutesInput = field(AppLanguage.text("分钟（1–240）"), 2);
        sheet.body.addView(minutesInput, this.ui.line(-2));
        sheet.foot(this.ui.pill(AppLanguage.text("设置定时"), true, () -> applyCustomTimer(minutesInput, sheet)));
        sheet.show();
    }

    void applyCustomTimer(EditText editText, Sheet sheet) {
        try {
            int minutes = Integer.parseInt(editText.getText().toString().trim());
            if (minutes < 1 || minutes > 240) {
                throw new NumberFormatException();
            }
            setTimer(sheet, minutes);
        } catch (NumberFormatException unused) {
            editText.setError(AppLanguage.text("请输入 1 到 240 分钟"));
        }
    }

    private void setTimer(Sheet sheet, int minutes) {
        SpeechService.State state = SpeechService.state();
        if (state.active() || state.timer > 0) {
            SpeechService.timer(this.activity, minutes);
        } else {
            this.prefs.edit().putInt("pending.timer", minutes).apply();
        }
        if (this.activity.reader != null) {
            this.activity.reader.updateSpeech();
        }
        sheet.dialog.dismiss();
    }

    void packs(Reader reader) {
        packList(reader, false);
    }

    private void packList(Reader reader, boolean japaneseOnly) {
        Sheet sheet = this.activity.sheet(japaneseOnly ? AppLanguage.text("VOICEVOX 日语语音包") : AppLanguage.text("端侧语音包"));
        List<VoicePacks.Pack> shownPacks = new ArrayList<>();
        if (japaneseOnly) {
            shownPacks.add(this.activity.packs.voiceVox.dictionary);
            shownPacks.addAll(this.activity.packs.voiceVox.models);
        } else {
            shownPacks.addAll(this.activity.packs.list());
        }
        Runnable refreshVoicePacks = () -> renderVoicePackList(sheet, japaneseOnly, shownPacks, reader);
        VoicePacks.Send sendSubscription = this.activity.packs.subscription(refreshVoicePacks);
        Objects.requireNonNull(sendSubscription);
        sheet.cleanup = () -> sendSubscription.close();
        refreshVoicePacks.run();
        sheet.show();
    }

    private void renderVoicePackList(Sheet sheet, boolean japaneseOnly, List<VoicePacks.Pack> shownPacks, Reader reader) {
        String headerHint;
        String languageList;
        String progressSuffix;
        if (this.activity.openSheet != sheet) {
            return;
        }
        int scrollY = sheet.scroll.getScrollY();
        sheet.body.removeAllViews();
        VoicePacks.Transfer transfer = this.activity.packs.transfer();
        if (japaneseOnly) {
            small(sheet.body, AppLanguage.text("字典可供所有角色共用。下载语音包后，在语音来源中选择 VOICEVOX。"));
        }
        for (VoicePacks.Pack pack : shownPacks) {
            boolean yVar = this.activity.packs.ready(pack);
            String packStatus = Math.round(pack.downloadBytes / 1048576.0d) + " MB";
            if (pack.languages.size() <= 2) {
                languageList = names(pack);
            } else {
                languageList = pack.languages.size() + AppLanguage.text(" 种语言");
            }
            if (yVar) {
                packStatus = AppLanguage.text("已安装");
            }
            if (pack.id.equals(transfer.pack) && !AppLanguage.message(transfer.message).isEmpty()) {
                StringBuilder statusText = new StringBuilder();
                statusText.append(AppLanguage.message(transfer.message));
                if (transfer.active) {
                    progressSuffix = " " + transfer.percent + "%";
                } else {
                    progressSuffix = "";
                }
                statusText.append(progressSuffix);
                packStatus = statusText.toString();
            }
            VoicePacks.Transfer transfer2 = transfer;
            row(sheet.body, "wave", AppLanguage.packName(pack.name), languageList + "  ·  " + packStatus, () -> handlePackSelection(transfer2, pack, yVar, reader));
            if (transfer2.active && pack.id.equals(transfer2.pack)) {
                Ui.Progress progress = new Ui.Progress(this.activity, this.ui.paint.separator, this.ui.paint.accent);
                progress.progress(transfer2.percent);
                Ui ui = this.ui;
                LinearLayout.LayoutParams progressPlacement = ui.line(ui.d(3.0f));
                progressPlacement.setMargins(this.ui.d(9.0f), 0, this.ui.d(9.0f), this.ui.d(6.0f));
                sheet.body.addView(progress, progressPlacement);
            }
            transfer = transfer2;
        }
        VoicePacks.Transfer transfer3 = transfer;
        if (!japaneseOnly && this.activity.packs.supportsVoiceVox && this.activity.packs.voiceVox.dictionary != null) {
            if (VoiceVoxCatalog.isPack(transfer3.pack) && transfer3.active) {
                headerHint = AppLanguage.text("正在下载");
            } else {
                headerHint = this.activity.packs.voiceVox.ready(this.activity.packs) ? AppLanguage.text("日语 · 已安装") : AppLanguage.text("日语 · 按角色下载");
            }
            row(sheet.body, "folder", AppLanguage.text("VOICEVOX 日语语音包"), headerHint, () -> showJapanesePacks(reader));
        }
        if (shownPacks.isEmpty()) {
            small(sheet.body, AppLanguage.text("暂时无法读取语音包列表"));
        } else if (!japaneseOnly) {
            small(sheet.body, AppLanguage.text("下载完成后可离线朗读。建议设备至少有 3 GB 内存。"));
        }
        if (scrollY > 0) {
            sheet.scroll.post(() -> Panels.restorePackListScroll(sheet, scrollY));
        }
    }

    void handlePackSelection(VoicePacks.Transfer transfer, VoicePacks.Pack pack, boolean z, Reader reader) {
        if (transfer.active && pack.id.equals(transfer.pack)) {
            this.activity.packs.pause();
        } else if (z) {
            installed(reader, pack);
        } else {
            if (transfer.active) {
                return;
            }
            consent(reader, pack);
        }
    }

    void showJapanesePacks(Reader reader) {
        packList(reader, true);
    }

    static void restorePackListScroll(Sheet sheet, int previousScrollY) {
        sheet.scroll.scrollTo(0, previousScrollY);
    }

    private void installed(Reader reader, VoicePacks.Pack pack) {
        Sheet sheet = this.activity.sheet(AppLanguage.packName(pack.name));
        small(sheet.body, names(pack));
        row(sheet.body, null, AppLanguage.text("查看模型许可"), AppLanguage.text(pack.terms), () -> showInstalledPackTerms(pack, reader));
        row(sheet.body, "close", AppLanguage.text("移除语音包"), AppLanguage.text("释放设备存储空间"), () -> removeInstalledPack(pack, reader));
        sheet.show();
    }

    void reopenInstalledPack(Reader reader, VoicePacks.Pack pack) {
        installed(reader, pack);
    }

    void showInstalledPackTerms(VoicePacks.Pack pack, Reader reader) {
        terms(pack, () -> reopenInstalledPack(reader, pack));
    }

    void removeInstalledPack(VoicePacks.Pack pack, Reader reader) {
        SpeechService.State state = SpeechService.state();
        boolean isJapanesePack = VoiceVoxCatalog.isPack(pack.id);
        if ((state.source.equals(pack.id) || (isJapanesePack && Synthesis.VOICEVOX.equals(state.source))) && state.status != SpeechService.Status.IDLE) {
            this.activity.speak(SpeechService.STOP, state.book, 0);
        }
        if (pack.id.equals(this.prefs.getString(Synthesis.PREF_SOURCE, Synthesis.AUTO))) {
            this.prefs.edit().putString(Synthesis.PREF_SOURCE, Synthesis.AUTO).apply();
        }
        LocalVoice.get(this.activity).packRemoved(pack.id);
        this.activity.packs.remove(pack);
        packList(reader, isJapanesePack);
    }

    private void consent(Reader reader, VoicePacks.Pack pack) {
        Sheet sheet = this.activity.sheet(AppLanguage.text("下载 ") + AppLanguage.packName(pack.name));
        small(sheet.body, names(pack));
        boolean isJapanesePack = VoiceVoxCatalog.isPack(pack.id);
        VoicePacks.Pack pack2 = this.activity.packs.voiceVox.dictionary;
        boolean needsDictionary = VoiceVoxCatalog.isModel(pack.id) && !this.activity.packs.ready(pack2);
        long totalDownloadBytes = pack.downloadBytes + (needsDictionary ? pack2.downloadBytes : 0L);
        small(sheet.body, AppLanguage.text("将下载约 ") + Math.round(totalDownloadBytes / 1048576.0d) + AppLanguage.text(" MB。下载后进行文件校验，可离线使用。"));
        if (needsDictionary) {
            small(sheet.body, AppLanguage.text("首次会同时下载共用字典，解压后字典约占 103 MB。"));
        }
        row(sheet.body, "file", AppLanguage.text("查看模型许可"), AppLanguage.text(pack.terms), () -> showTermsBeforeDownload(pack, reader));
        sheet.foot(this.ui.pill(AppLanguage.text("同意并下载"), true, () -> startConsentedDownload(pack, reader, isJapanesePack)));
        sheet.show();
    }

    void reopenDownloadConsent(Reader reader, VoicePacks.Pack pack) {
        consent(reader, pack);
    }

    void showTermsBeforeDownload(VoicePacks.Pack pack, Reader reader) {
        terms(pack, () -> reopenDownloadConsent(reader, pack));
    }

    void startConsentedDownload(VoicePacks.Pack pack, Reader reader, boolean japaneseOnly) {
        this.prefs.edit().putString("license." + pack.id, pack.revision).apply();
        this.activity.packs.start(pack);
        packList(reader, japaneseOnly);
    }

    private String names(VoicePacks.Pack pack) {
        ArrayList arrayList = new ArrayList();
        Iterator<String> languageIterator = pack.languages.iterator();
        while (languageIterator.hasNext()) {
            arrayList.add(TextTools.languageName(languageIterator.next()));
        }
        arrayList.sort(Collator.getInstance(Locale.SIMPLIFIED_CHINESE));
        return String.join(AppLanguage.text("、"), arrayList);
    }

    private void terms(VoicePacks.Pack pack, Runnable runnable) {
        String[] licenseFiles;
        Sheet sheet = this.activity.sheet(AppLanguage.text("模型许可"));
        boolean isCharacterModel = VoiceVoxCatalog.isModel(pack.id);
        String backLabel = AppLanguage.text("返回");
        if (isCharacterModel) {
            row(sheet.body, "file", AppLanguage.text("VOICEVOX 音声模型利用规约"), AppLanguage.text("官方条款"), () -> openPackSource(pack));
            for (String characterName : this.activity.packs.voiceVox.roles(pack)) {
                VoiceVoxCatalog.Terms terms = this.activity.packs.voiceVox.terms(characterName);
                if (terms != null) {
                    row(sheet.body, null, characterName, terms.credit, () -> openCharacterTerms(terms));
                    small(sheet.body, terms.note);
                }
            }
            sheet.foot(this.ui.pill(backLabel, false, runnable));
            sheet.show();
            return;
        }
        if (pack.id.equals("kokoro-multi-int8")) {
            licenseFiles = new String[]{"Kokoro-Apache-2.0.txt", "native-espeak-ng-for-piper.txt"};
        } else {
            licenseFiles = VoiceVoxCatalog.isDictionary(pack.id) ? new String[]{"Open-JTalk-1.11-COPYING.txt"} : new String[]{"Supertonic-OpenRAIL-M.txt", "Supertonic-conversion-MIT.txt"};
        }
        for (String licenseFile : licenseFiles) {
            try {
                small(sheet.body, new String(BookStore.read(this.activity.getAssets().open("licenses/" + licenseFile), 180000), StandardCharsets.UTF_8).trim());
            } catch (IOException unused) {
                small(sheet.body, AppLanguage.text(pack.terms));
            }
        }
        sheet.foot(this.ui.pill(backLabel, false, runnable));
        sheet.show();
    }

    void openPackSource(VoicePacks.Pack pack) {
        openTerms(pack.source);
    }

    void openCharacterTerms(VoiceVoxCatalog.Terms terms) {
        openTerms(terms.url);
    }

    private void openTerms(String termsUrl) {
        try {
            this.activity.startActivity(new Intent("android.intent.action.VIEW", Uri.parse(termsUrl)));
        } catch (ActivityNotFoundException unused) {
            this.activity.toast(AppLanguage.text("此设备无法打开条款网页"));
        }
    }

    private void connection(Reader reader) {
        Sheet sheet = activity.sheet(AppLanguage.text("连接 VoiceStudio"));
        small(sheet.body, AppLanguage.text("填写你自己的电脑服务地址。使用电脑朗读时，当前朗读的文本会发给这个地址。"));
        String savedAddress = prefs.getString("host", "");
        EditText address = field(AppLanguage.text("HTTPS 地址或 http://局域网 IP:端口"), 17);
        address.setText(savedAddress);
        sheet.body.addView(address, ui.line(-2));
        sheet.body.addView(ui.space(9.0f));
        EditText key = field(savedAddress.isEmpty() ? AppLanguage.text("API 密钥（如需要）")
                : AppLanguage.text("留空沿用已保存的 API 密钥"), 129);
        sheet.body.addView(key, ui.line(-2));
        TextView status = small(sheet.body, "");
        if (!savedAddress.isEmpty()) {
            row(sheet.body, null, AppLanguage.text("选择电脑模型"), prefs.getString("host.model", "tts-1"),
                    () -> serverModels(reader));
            row(sheet.body, null, AppLanguage.text("移除连接"), "", () -> removeConnection(reader));
        }
        TextView connect = ui.pill(AppLanguage.text("测试并连接"), true, () -> {});
        connect.setOnClickListener(view -> {
            String endpoint;
            try {
                endpoint = VoiceStudioConnection.normalize(address.getText().toString());
            } catch (IOException failure) {
                status.setText(AppLanguage.message(failure.getMessage()));
                return;
            }
            boolean isLanHttp = endpoint.startsWith("http://");
            String token = key.getText().toString().trim();
            Runnable test = () -> testConnection(sheet, reader, connect, status, endpoint, token,
                    savedAddress, isLanHttp);
            if (isLanHttp && !Synthesis.allowsLanHttp(prefs, endpoint)) {
                new AlertDialog.Builder(activity)
                        .setTitle(AppLanguage.text("连接局域网 HTTP"))
                        .setMessage(AppLanguage.text("此连接未加密。朗读文本和 API 密钥将发送到以下地址。") + "\n\n" + endpoint)
                        .setNegativeButton(AppLanguage.text("取消"), null)
                        .setPositiveButton(AppLanguage.text("使用 HTTP"), (dialog, which) -> test.run())
                        .show();
            } else {
                test.run();
            }
        });
        sheet.foot(connect);
        sheet.show();
    }

    private void removeConnection(Reader reader) {
        prefs.edit().remove("host").remove("host.token").remove("host.model").remove("host.http-consent")
                .putString(Synthesis.PREF_SOURCE, Synthesis.AUTO).apply();
        activity.reloadSpeech();
        voice(reader);
    }

    private void testConnection(Sheet sheet, Reader reader, TextView connect, TextView status,
                                String endpoint, String token, String savedAddress, boolean allowLanHttp) {
        if (activity.openSheet != sheet) {
            return;
        }
        connect.setEnabled(false);
        status.setText(AppLanguage.text("正在连接…"));
        MainActivity.check(() -> {
            try {
                String testToken = token.isEmpty() ? Synthesis.savedToken(prefs, endpoint) : token;
                Synthesis.catalogue(endpoint, testToken, false, allowLanHttp);
                activity.runOnUiThread(() -> {
                    if (activity.openSheet != sheet) {
                        return;
                    }
                    try {
                        Synthesis.saveServer(prefs, endpoint, testToken, allowLanHttp);
                        if (!endpoint.equals(savedAddress)) {
                            prefs.edit().remove("host.model").apply();
                        }
                        selectSource(reader, Synthesis.SERVER);
                    } catch (Exception failure) {
                        connect.setEnabled(true);
                        status.setText(AppLanguage.text("无法保存连接，请重试"));
                    }
                });
            } catch (Exception failure) {
                activity.runOnUiThread(() -> {
                    if (activity.openSheet == sheet) {
                        connect.setEnabled(true);
                        status.setText(AppLanguage.text("无法连接，请检查地址和网络"));
                    }
                });
            }
        });
    }

    private void serverModels(Reader reader) {
        Sheet sheet = this.activity.sheet(AppLanguage.text("VoiceStudio 电脑模型"));
        TextView loadingLabel = small(sheet.body, AppLanguage.text("正在获取已安装模型…"));
        sheet.show();
        MainActivity.check(() -> loadVoiceStudioModels(sheet, loadingLabel, reader));
    }

    void loadVoiceStudioModels(Sheet sheet, TextView textView, Reader reader) {
        ArrayList arrayList = new ArrayList();
        arrayList.add(new Synthesis.Choice("tts-1", AppLanguage.text("使用电脑当前的模型")));
        String listingError = "";
        try {
            arrayList.addAll(Synthesis.catalogue(this.prefs, false));
        } catch (Exception unused) {
            listingError = AppLanguage.text("无法获取模型列表");
        }
        String loadWarning = listingError;
        this.activity.runOnUiThread(() -> showVoiceStudioModelChoices(sheet, textView, loadWarning, arrayList, reader));
    }

    void showVoiceStudioModelChoices(Sheet sheet, TextView textView, String listingError, List list, Reader reader) {
        if (this.activity.openSheet != sheet) {
            return;
        }
        sheet.body.removeView(textView);
        if (!listingError.isEmpty()) {
            small(sheet.body, listingError);
        }
        optionList(sheet, list, this.prefs.getString("host.model", "tts-1"), (modelId) -> applyVoiceStudioModel(reader, (String) modelId));
    }

    void applyVoiceStudioModel(Reader reader, String modelId) {
        this.prefs.edit().putString("host.model", modelId).apply();
        this.activity.reloadSpeech();
        voice(reader);
    }

    private void label(LinearLayout linearLayout, String str) {
        Ui ui = this.ui;
        TextView labelView = ui.text(str, 15.0f, ui.paint.ink, true);
        this.ui.padding(labelView, 2.0f, 4.0f, 2.0f, 6.0f);
        linearLayout.addView(labelView, this.ui.line(-2));
    }

    private TextView small(LinearLayout linearLayout, String message) {
        Ui ui = this.ui;
        TextView messageView = ui.text(message, 13.0f, ui.paint.muted, false);
        messageView.setLineSpacing(this.ui.d(3.0f), 1.0f);
        this.ui.padding(messageView, 2.0f, 7.0f, 2.0f, 8.0f);
        linearLayout.addView(messageView, this.ui.line(-2));
        return messageView;
    }

    private void row(LinearLayout linearLayout, String iconName, String title, String subtitle, Runnable runnable) {
        linearLayout.addView(makeRow(iconName, title, subtitle, false, false, runnable), this.ui.line(-2));
    }

    private void choiceRow(LinearLayout linearLayout, String title, String subtitle, boolean selected, Runnable runnable) {
        linearLayout.addView(makeRow(null, title, subtitle, true, selected, runnable), this.ui.line(-2));
    }

    private LinearLayout makeRow(String iconName, String title, String subtitle, boolean selectable, boolean selected, Runnable runnable) {
        String subtitleDescription;
        LinearLayout optionRow = this.ui.row();
        optionRow.setMinimumHeight(this.ui.d(50.0f));
        this.ui.padding(optionRow, 10.0f, 8.0f, 8.0f, 8.0f);
        if (iconName != null) {
            Ui ui = this.ui;
            Ui.Icon icon = ui.icon(iconName, ui.paint.accent, 19.0f);
            icon.setImportantForAccessibility(2);
            Ui ui2 = this.ui;
            icon.setBackground(ui2.round(ui2.paint.tint, 10.0f));
            optionRow.addView(icon, new LinearLayout.LayoutParams(this.ui.d(34.0f), this.ui.d(34.0f)));
            optionRow.addView(this.ui.space(12.0f));
        }
        LinearLayout textColumn = this.ui.column();
        Ui ui3 = this.ui;
        textColumn.addView(ui3.text(title, 16.0f, ui3.paint.ink, true), this.ui.line(-2));
        if (!subtitle.isEmpty()) {
            textColumn.addView(this.ui.space(4.0f));
            Ui ui4 = this.ui;
            textColumn.addView(ui4.text(subtitle, 13.0f, ui4.paint.muted, false), this.ui.line(-2));
        }
        optionRow.addView(textColumn, new LinearLayout.LayoutParams(0, -2, 1.0f));
        if (!selectable || selected) {
            Ui ui5 = this.ui;
            Ui.Icon icon2 = ui5.icon(selectable ? "check" : "next", ui5.paint.accent, 18.0f);
            icon2.setImportantForAccessibility(2);
            optionRow.addView(icon2, new LinearLayout.LayoutParams(this.ui.d(27.0f), this.ui.d(32.0f)));
        }
        Ui ui6 = this.ui;
        ui6.interactive(optionRow, selected ? ui6.paint.tint : 0, 13.0f, runnable);
        optionRow.setSelected(selected);
        Ui ui7 = this.ui;
        StringBuilder accessibilityLabel = new StringBuilder();
        accessibilityLabel.append(title);
        if (subtitle.isEmpty()) {
            subtitleDescription = "";
        } else {
            subtitleDescription = AppLanguage.text("，") + subtitle;
        }
        accessibilityLabel.append(subtitleDescription);
        accessibilityLabel.append(selected ? AppLanguage.text("，已选中") : "");
        ui7.a11yButton(optionRow, accessibilityLabel.toString());
        textColumn.setImportantForAccessibility(4);
        return optionRow;
    }

    private CheckBox check(LinearLayout linearLayout, String label, boolean checked) {
        CheckBox checkBox = new CheckBox(this.activity);
        checkBox.setText(label);
        checkBox.setTextSize(15.0f);
        checkBox.setTextColor(this.ui.paint.ink);
        checkBox.setMinHeight(this.ui.d(48.0f));
        checkBox.setButtonTintList(new ColorStateList(new int[][]{new int[]{android.R.attr.state_checked}, new int[0]}, new int[]{this.ui.paint.accent, this.ui.paint.muted}));
        checkBox.setChecked(checked);
        linearLayout.addView(checkBox, this.ui.line(-2));
        return checkBox;
    }

    private void toggler(LinearLayout linearLayout, String label, boolean checked, Consumer<Boolean> consumer) {
        Switch toggle = new Switch(this.activity);
        toggle.setShowText(false);
        toggle.setText(label);
        toggle.setTextColor(this.ui.paint.ink);
        toggle.setTextSize(15.0f);
        toggle.setSwitchPadding(this.ui.d(10.0f));
        toggle.setMinHeight(this.ui.d(49.0f));
        this.ui.padding(toggle, 2.0f, 2.0f, 2.0f, 2.0f);
        toggle.setChecked(checked);
        toggle.setThumbTintList(new ColorStateList(new int[][]{new int[]{android.R.attr.state_checked}, new int[0]}, new int[]{this.ui.paint.accent, this.ui.paint.muted}));
        toggle.setTrackTintList(new ColorStateList(new int[][]{new int[]{android.R.attr.state_checked}, new int[0]}, new int[]{this.ui.paint.tint, this.ui.paint.separator}));
        toggle.setOnCheckedChangeListener((button, enabled) -> Panels.applyToggle(consumer, button, enabled));
        linearLayout.addView(toggle, this.ui.line(-2));
    }

    static void applyToggle(Consumer consumer, CompoundButton compoundButton, boolean checked) {
        consumer.accept(Boolean.valueOf(checked));
    }

    private SeekBar seek(int maxProgress, int initialProgress, IntConsumer intConsumer) {
        SeekBar seekBar = new SeekBar(this.activity);
        seekBar.setMax(maxProgress);
        seekBar.setProgress(Math.max(0, Math.min(maxProgress, initialProgress)));
        seekBar.setProgressTintList(ColorStateList.valueOf(this.ui.paint.accent));
        seekBar.setProgressBackgroundTintList(ColorStateList.valueOf(this.ui.paint.separator));
        seekBar.setThumbTintList(ColorStateList.valueOf(this.ui.paint.accent));
        seekBar.setOnSeekBarChangeListener(new ProgressListener(intConsumer));
        return seekBar;
    }

    class ProgressListener implements SeekBar.OnSeekBarChangeListener {
        final IntConsumer onUpdate;

        @Override
        public void onStartTrackingTouch(SeekBar seekBar) {
        }

        @Override
        public void onStopTrackingTouch(SeekBar seekBar) {
        }

        ProgressListener(IntConsumer intConsumer) {
            this.onUpdate = intConsumer;
        }

        @Override
        public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
            if (fromUser) {
                this.onUpdate.accept(progress);
            }
        }
    }

    private void valueSlider(LinearLayout linearLayout, String label, int maxProgress, int initialProgress, Format format, IntConsumer intConsumer) {
        valueSlider(linearLayout, label, maxProgress, initialProgress, format, intConsumer, () -> Panels.ignoreSliderRelease());
    }

    private void valueSlider(LinearLayout linearLayout, String label, int maxProgress, int initialProgress, Format format, IntConsumer intConsumer, Runnable runnable) {
        LinearLayout labelRow = this.ui.row();
        Ui ui = this.ui;
        TextView titleView = ui.text(label, 15.0f, ui.paint.ink, true);
        TextView valueView = this.ui.text(format.value(initialProgress), 13.0f, this.ui.paint.muted, false);
        labelRow.addView(titleView, new LinearLayout.LayoutParams(0, -2, 1.0f));
        labelRow.addView(valueView);
        this.ui.padding(labelRow, 2.0f, 4.0f, 2.0f, 0.0f);
        linearLayout.addView(labelRow, this.ui.line(-2));
        SeekBar slider = seek(maxProgress, initialProgress, intConsumer);
        slider.setContentDescription(label);
        slider.setOnSeekBarChangeListener(new LabeledSliderListener(valueView, format, intConsumer, runnable));
        Ui ui2 = this.ui;
        linearLayout.addView(slider, ui2.line(ui2.d(43.0f)));
    }

    class LabeledSliderListener implements SeekBar.OnSeekBarChangeListener {
        boolean streaming;
        final Runnable onCommit;
        final TextView currentLabel;
        final Format formatter;
        final IntConsumer onUpdate;

        LabeledSliderListener(TextView textView, Format format, IntConsumer intConsumer, Runnable runnable) {
            this.currentLabel = textView;
            this.formatter = format;
            this.onUpdate = intConsumer;
            this.onCommit = runnable;
        }

        @Override
        public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
            this.currentLabel.setText(this.formatter.value(progress));
            if (fromUser) {
                this.onUpdate.accept(progress);
                if (this.streaming) {
                    return;
                }
                this.onCommit.run();
            }
        }

        @Override
        public void onStartTrackingTouch(SeekBar seekBar) {
            this.streaming = true;
        }

        @Override
        public void onStopTrackingTouch(SeekBar seekBar) {
            this.streaming = false;
            this.onCommit.run();
        }
    }

    private EditText field(String hint, int inputType) {
        EditText editText = new EditText(this.activity);
        editText.setSingleLine(true);
        editText.setTextSize(15.0f);
        editText.setInputType(inputType);
        editText.setTextColor(this.ui.paint.ink);
        editText.setHintTextColor(this.ui.paint.muted);
        editText.setHint(hint);
        Ui ui = this.ui;
        editText.setBackground(ui.round(ui.paint.canvas, 13.0f));
        this.ui.padding(editText, 12.0f, 11.0f, 12.0f, 11.0f);
        return editText;
    }

    private void searchOptions(Sheet sheet, List<Synthesis.Choice> list, String selectedId, String searchHint, Consumer<String> consumer) {
        EditText searchBox = field(searchHint, 1);
        sheet.body.addView(searchBox, this.ui.line(-2));
        sheet.body.addView(this.ui.space(5.0f));
        ListView optionsView = optionList(sheet, list, selectedId, choiceId -> {
            sheet.dialog.dismiss();
            consumer.accept(choiceId);
        });
        searchBox.addTextChangedListener(new OptionFilter(list, optionsView));
    }

    private static final class OptionFilter implements TextWatcher {
        private final ListView optionsView;
        private final List<Synthesis.Choice> allOptions;

        @Override
        public void afterTextChanged(Editable editable) {
        }

        @Override
        public void beforeTextChanged(CharSequence charSequence, int start, int removedCount, int addedCount) {
        }

        OptionFilter(List<Synthesis.Choice> choices, ListView optionsView) {
            this.allOptions = choices;
            this.optionsView = optionsView;
        }

        @Override
        public void onTextChanged(CharSequence charSequence, int start, int previousCount, int currentCount) {
            String filter = charSequence.toString().toLowerCase(Locale.ROOT).trim();
            List<Synthesis.Choice> matches = new ArrayList<>();
            for (Synthesis.Choice choice : this.allOptions) {
                if (choice.name.toLowerCase(Locale.ROOT).contains(filter) || choice.value.toLowerCase(Locale.ROOT).contains(filter)) {
                    matches.add(choice);
                }
            }
            OptionAdapter optionAdapter = (OptionAdapter) this.optionsView.getAdapter();
            optionAdapter.values = matches;
            optionAdapter.notifyDataSetChanged();
            this.optionsView.setSelection(0);
        }
    }

    private ListView optionList(Sheet sheet, List<Synthesis.Choice> list, String selectedId, Consumer<String> consumer) {
        ListView listView = new ListView(this.activity);
        listView.setDivider(null);
        listView.setSelector(new ColorDrawable(0));
        listView.setNestedScrollingEnabled(true);
        listView.setAdapter((ListAdapter) new OptionAdapter(list, selectedId, consumer));
        sheet.body.addView(listView, this.ui.line(Math.min(Math.round(this.activity.getResources().getDisplayMetrics().heightPixels * 0.42f), Math.max(this.ui.d(54.0f), list.size() * this.ui.d(54.0f)))));
        return listView;
    }

    final class OptionAdapter extends BaseAdapter {
        private final Consumer<String> choose;
        private final String selected;
        List<Synthesis.Choice> values;

        @Override
        public long getItemId(int index) {
            return index;
        }

        OptionAdapter(List<Synthesis.Choice> list, String selected, Consumer<String> consumer) {
            this.values = list;
            this.selected = selected;
            this.choose = consumer;
        }

        @Override
        public int getCount() {
            return this.values.size();
        }

        @Override
        public Synthesis.Choice getItem(int index) {
            return this.values.get(index);
        }

        @Override
        public View getView(int index, View view, ViewGroup parent) {
            Synthesis.Choice item = getItem(index);
            return Panels.this.makeRow(null, item.name, "", true, this.selected.equals(item.value), () -> this.chooseListOption(item));
        }

         void chooseListOption(Synthesis.Choice choice) {
            this.choose.accept(choice.value);
        }
    }
}
