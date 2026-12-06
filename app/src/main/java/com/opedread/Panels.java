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
import android.view.View;
import android.view.ViewGroup;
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
import com.ibm.icu.impl.number.Padder;
import com.ibm.icu.impl.units.UnitsData;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Collection;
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

/* JADX INFO: loaded from: classes.dex */
final class Panels {
    private final MainActivity activity;
    private final SharedPreferences prefs;
    private final Ui ui;

    /* JADX INFO: Access modifiers changed from: private */
    interface Format {
        String value(int i);
    }

    public static /* synthetic */ void $r8$lambda$Oprr6BkRLGcz3XOfQh22FTwqU08(Panels panels) {
        panels.customTimer();
    }

    static /* synthetic */ void lambda$valueSlider$84() {
    }

    static /* synthetic */ LinearLayout access$000(Panels panels, String str, String str2, String str3, boolean z, boolean z2, Runnable runnable) {
        return panels.makeRow(str, str2, str3, z, z2, runnable);
    }

    Panels(MainActivity mainActivity) {
        this.activity = mainActivity;
        this.ui = mainActivity.ui;
        this.prefs = mainActivity.preferences;
    }

    void importMenu() {
        Sheet sheet = this.activity.sheet(AppLanguage.text("导入小说"));
        row(sheet.body, "folder", AppLanguage.text("选择文件夹"), AppLanguage.text("勾选目录，批量导入小说"), () -> m85lambda$importMenu$0$comopedreadPanels(sheet));
        row(sheet.body, "file", AppLanguage.text("选择 TXT 或 EPUB"), AppLanguage.text("可同时选择多本"), () -> m86lambda$importMenu$1$comopedreadPanels(sheet));
        sheet.show();
    }

    /* JADX INFO: renamed from: lambda$importMenu$0$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m85lambda$importMenu$0$comopedreadPanels(Sheet sheet) {
        sheet.dialog.dismiss();
        this.activity.chooseFolder();
    }

    /* JADX INFO: renamed from: lambda$importMenu$1$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m86lambda$importMenu$1$comopedreadPanels(Sheet sheet) {
        sheet.dialog.dismiss();
        this.activity.chooseFiles();
    }

    void folders(NovelFiles.Folder folder) {
        Sheet sheet = this.activity.sheet(AppLanguage.text("选择小说目录"));
        small(sheet.body, folder.name);
        ArrayList arrayList = new ArrayList();
        ArrayList arrayList2 = new ArrayList();
        boolean zIsEmpty = folder.direct.isEmpty();
        String strText = AppLanguage.text(" 本");
        if (!zIsEmpty) {
            arrayList.add(folder.direct);
            arrayList2.add(check(sheet.body, AppLanguage.text("当前文件夹  ·  ") + folder.direct.size() + strText, true));
        }
        for (NovelFiles.Folder folder2 : folder.children) {
            ArrayList arrayList3 = new ArrayList();
            folder2.files(arrayList3);
            arrayList.add(arrayList3);
            arrayList2.add(check(sheet.body, folder2.name + "  ·  " + folder2.count + strText, true));
        }
        TextView textViewPill = this.ui.pill(AppLanguage.text("导入 ") + folder.count + strText, true, () -> m84lambda$folders$2$comopedreadPanels(arrayList2, arrayList, sheet));
        Iterator it = arrayList2.iterator();
        while (it.hasNext()) {
            ((CheckBox) it.next()).setOnCheckedChangeListener((CompoundButton.OnCheckedChangeListener) (callback084, callback184) -> Panels.lambda$folders$3(arrayList2, arrayList, textViewPill, callback084, callback184));
        }
        TextView textViewPill2 = this.ui.pill(AppLanguage.text("全选 / 取消全选"), false, () -> Panels.lambda$folders$4(arrayList2));
        if (arrayList2.size() > 1) {
            sheet.foot(textViewPill2);
        }
        sheet.foot(textViewPill);
        sheet.show();
    }

    /* JADX INFO: renamed from: lambda$folders$2$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m84lambda$folders$2$comopedreadPanels(List list, List list2, Sheet sheet) {
        ArrayList arrayList = new ArrayList();
        for (int i = 0; i < list.size(); i++) {
            if (((CheckBox) list.get(i)).isChecked()) {
                arrayList.addAll((Collection) list2.get(i));
            }
        }
        if (arrayList.isEmpty()) {
            return;
        }
        sheet.dialog.dismiss();
        this.activity.importItems(arrayList, 0);
    }

    static /* synthetic */ void lambda$folders$3(List list, List list2, TextView textView, CompoundButton compoundButton, boolean z) {
        int size = 0;
        for (int i = 0; i < list.size(); i++) {
            if (((CheckBox) list.get(i)).isChecked()) {
                size += ((List) list2.get(i)).size();
            }
        }
        textView.setText(size == 0 ? AppLanguage.text("请选择目录") : AppLanguage.text("导入 ") + size + AppLanguage.text(" 本"));
        textView.setContentDescription(textView.getText());
        textView.setEnabled(size > 0);
        textView.setAlpha(size > 0 ? 1.0f : 0.55f);
    }

    static /* synthetic */ void lambda$folders$4(List list) {
        Iterator it = list.iterator();
        boolean zIsChecked = true;
        while (it.hasNext()) {
            zIsChecked &= ((CheckBox) it.next()).isChecked();
        }
        Iterator it2 = list.iterator();
        while (it2.hasNext()) {
            ((CheckBox) it2.next()).setChecked(!zIsChecked);
        }
    }

    void chapters(Reader reader) {
        Sheet sheet = this.activity.sheet(AppLanguage.text("章节目录"));
        ArrayList arrayList = new ArrayList();
        for (TextTools.Chapter chapter : reader.book.chapters) {
            arrayList.add(new Synthesis.Choice(Integer.toString(chapter.start), AppLanguage.text(chapter.title)));
        }
        int iChapterAt = reader.book.chapterAt(reader.position());
        ListView listViewOptionList = optionList(sheet, arrayList, Integer.toString(reader.book.chapters.get(iChapterAt).start), (Consumer) (callback076) -> Panels.lambda$chapters$5(sheet, reader, (String) callback076));
        sheet.show();
        listViewOptionList.setSelection(Math.max(0, iChapterAt - 1));
    }

    static /* synthetic */ void lambda$chapters$5(Sheet sheet, Reader reader, String str) {
        sheet.dialog.dismiss();
        reader.selectChapter(Integer.parseInt(str));
    }

    void appearance(Reader reader) {
        int iC;
        Panels panels = this;
        Sheet sheet = panels.activity.sheet(AppLanguage.text("阅读外观"));
        float f = panels.prefs.getFloat("brightness", -1.0f);
        panels.label(sheet.body, AppLanguage.text("亮度"));
        LinearLayout linearLayoutRow = panels.ui.row();
        Ui ui = panels.ui;
        linearLayoutRow.addView(ui.icon("sun", ui.paint.muted, 18.0f), new LinearLayout.LayoutParams(panels.ui.d(33.0f), panels.ui.d(45.0f)));
        SeekBar seekBarSeek = panels.seek(91, f < 0.0f ? 45 : Math.round(f * 100.0f) - 9, new Panels$$ExternalSyntheticLambda48(panels, sheet));
        seekBarSeek.setContentDescription(AppLanguage.text("阅读亮度"));
        linearLayoutRow.addView(seekBarSeek, new LinearLayout.LayoutParams(0, panels.ui.d(48.0f), 1.0f));
        sheet.body.addView(linearLayoutRow, panels.ui.line(-2));
        sheet.body.addView(panels.ui.pill(AppLanguage.text("跟随系统亮度"), false, new Panels$$ExternalSyntheticLambda49(panels, sheet, seekBarSeek)), panels.ui.line(-2));
        panels.toggler(sheet.body, AppLanguage.text("阅读时保持亮屏"), panels.prefs.getBoolean("stay.awake", false), new Panels$$ExternalSyntheticLambda50(panels));
        LinearLayout linearLayout = sheet.body;
        View viewRule = panels.ui.rule();
        Ui ui2 = panels.ui;
        boolean z = true;
        linearLayout.addView(viewRule, ui2.line(Math.max(1, ui2.d(0.6f))));
        sheet.body.addView(panels.ui.space(11.0f));
        panels.label(sheet.body, AppLanguage.text("页面"));
        LinearLayout linearLayoutRow2 = panels.ui.row();
        String string = panels.prefs.getString("page.theme", "system");
        String[] strArr = {AppLanguage.text("跟随系统"), AppLanguage.text("暖纸"), AppLanguage.text("夜间")};
        String[] strArr2 = {"system", "paper", "dark"};
        int[] iArr = {panels.ui.paint.paper, Ui.c("#F5EFDF"), Ui.c("#171D1A")};
        int i = 3;
        TextView[] textViewArr = new TextView[3];
        int i2 = 0;
        while (i2 < i) {
            String str = strArr2[i2];
            int i3 = i;
            Ui ui3 = panels.ui;
            String str2 = strArr[i2];
            if (i2 == 2) {
                iC = Ui.c("#E6F0E9");
            } else {
                iC = i2 == 1 ? Ui.c("#342D20") : ui3.paint.ink;
            }
            TextView textViewText = ui3.text(str2, 13.0f, iC, z);
            textViewArr[i2] = textViewText;
            textViewText.setGravity(17);
            textViewText.setMinHeight(panels.ui.d(46.0f));
            panels.ui.padding(textViewText, 4.0f, 8.0f, 4.0f, 8.0f);
            boolean zEquals = string.equals(str);
            textViewText.setSelected(zEquals);
            StringBuilder sb = new StringBuilder();
            sb.append(strArr[i2]);
            sb.append(zEquals ? " ✓" : "");
            textViewText.setText(sb.toString());
            int i4 = i2;
            panels = this;
            panels.ui.interactive(textViewText, iArr[i2], 13.0f, () -> m65lambda$appearance$9$comopedreadPanels(str, strArr2, textViewArr, strArr, reader));
            panels.ui.a11yButton(textViewText, strArr[i4]);
            LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(0, -2, 1.0f);
            if (i4 > 0) {
                layoutParams.leftMargin = panels.ui.d(6.0f);
            }
            linearLayoutRow2.addView(textViewText, layoutParams);
            i2 = i4 + 1;
            i = i3;
            z = true;
        }
        sheet.body.addView(linearLayoutRow2, panels.ui.line(-2));
        sheet.body.addView(panels.ui.space(13.0f));
        panels.valueSlider(sheet.body, AppLanguage.text("字号"), 22, panels.prefs.getInt("font", 20) - 14, new Panels$$ExternalSyntheticLambda52(), new Panels$$ExternalSyntheticLambda53(panels, reader));
        panels.valueSlider(sheet.body, AppLanguage.text("行距"), 12, panels.prefs.getInt("spacing", 8) - 3, new Panels$$ExternalSyntheticLambda54(), new Panels$$ExternalSyntheticLambda55(panels, reader));
        panels.toggler(sheet.body, AppLanguage.text("衬线字体"), panels.prefs.getBoolean("serif", true), new Panels$$ExternalSyntheticLambda56(panels, reader));
        LinearLayout linearLayout2 = sheet.body;
        StringBuilder sb2 = new StringBuilder();
        String str3 = reader.book.charset;
        if (!EpubBook.isFormat(str3)) {
            sb2.append(str3);
            sb2.append(AppLanguage.text(" · 可手动重选"));
            panels.row(linearLayout2, "file", AppLanguage.text("文字编码"), sb2.toString(), new Panels$$ExternalSyntheticLambda57(panels, reader));
        }
        sheet.show();
    }

    /* JADX INFO: renamed from: lambda$appearance$6$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m62lambda$appearance$6$comopedreadPanels(Sheet sheet, int i) {
        float f = (i + 9) / 100.0f;
        this.prefs.edit().putFloat("brightness", f).apply();
        this.activity.brighten(f);
        if (sheet.dialog.getWindow() != null) {
            WindowManager.LayoutParams attributes = sheet.dialog.getWindow().getAttributes();
            attributes.screenBrightness = f;
            sheet.dialog.getWindow().setAttributes(attributes);
        }
    }

    /* JADX INFO: renamed from: lambda$appearance$7$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m63lambda$appearance$7$comopedreadPanels(Sheet sheet, SeekBar seekBar) {
        this.prefs.edit().remove("brightness").apply();
        this.activity.brighten(-1.0f);
        if (sheet.dialog.getWindow() != null) {
            WindowManager.LayoutParams attributes = sheet.dialog.getWindow().getAttributes();
            attributes.screenBrightness = -1.0f;
            sheet.dialog.getWindow().setAttributes(attributes);
        }
        seekBar.setProgress(45);
    }

    /* JADX INFO: renamed from: lambda$appearance$8$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m64lambda$appearance$8$comopedreadPanels(Boolean bool) {
        this.prefs.edit().putBoolean("stay.awake", bool.booleanValue()).apply();
        this.activity.readingWindow();
    }

    /* JADX INFO: renamed from: lambda$appearance$9$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m65lambda$appearance$9$comopedreadPanels(String str, String[] strArr, TextView[] textViewArr, String[] strArr2, Reader reader) {
        this.prefs.edit().putString("page.theme", str).apply();
        for (int i = 0; i < strArr.length; i++) {
            boolean zEquals = str.equals(strArr[i]);
            textViewArr[i].setSelected(zEquals);
            TextView textView = textViewArr[i];
            StringBuilder sb = new StringBuilder();
            sb.append(strArr2[i]);
            sb.append(zEquals ? " ✓" : "");
            textView.setText(sb.toString());
        }
        reader.appearance();
    }

    static /* synthetic */ String lambda$appearance$10(int i) {
        return (i + 14) + " sp";
    }

    /* JADX INFO: renamed from: lambda$appearance$11$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m58lambda$appearance$11$comopedreadPanels(Reader reader, int i) {
        this.prefs.edit().putInt("font", i + 14).apply();
        reader.appearance();
    }

    static /* synthetic */ String lambda$appearance$12(int i) {
        return (i + 3) + " dp";
    }

    /* JADX INFO: renamed from: lambda$appearance$13$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m59lambda$appearance$13$comopedreadPanels(Reader reader, int i) {
        this.prefs.edit().putInt("spacing", i + 3).apply();
        reader.appearance();
    }

    /* JADX INFO: renamed from: lambda$appearance$14$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m60lambda$appearance$14$comopedreadPanels(Reader reader, Boolean bool) {
        this.prefs.edit().putBoolean("serif", bool.booleanValue()).apply();
        reader.appearance();
    }

    /* JADX INFO: renamed from: lambda$appearance$15$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m61lambda$appearance$15$comopedreadPanels(Reader reader) {
        encodings(reader.book);
    }

    void bookDetails(BookStore.Book book) {
        Sheet sheet = this.activity.sheet(AppLanguage.text("书籍选项"));
        label(sheet.body, book.title);
        LinearLayout linearLayout = sheet.body;
        String str = book.charset;
        if (!EpubBook.isFormat(str)) {
            row(linearLayout, "file", AppLanguage.text("文字编码"), str, new Panels$$ExternalSyntheticLambda1(this, book));
        }
        row(sheet.body, "close", AppLanguage.text("从书架移除"), "", new Panels$$ExternalSyntheticLambda2(this, book));
        sheet.show();
    }

    /* JADX INFO: renamed from: lambda$bookDetails$16$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m66lambda$bookDetails$16$comopedreadPanels(BookStore.Book book) {
        encodings(book);
    }

    /* JADX INFO: renamed from: lambda$bookDetails$17$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m67lambda$bookDetails$17$comopedreadPanels(BookStore.Book book) {
        confirmRemove(book);
    }

    private void confirmRemove(BookStore.Book book) {
        Sheet sheet = this.activity.sheet(AppLanguage.text("移除这本小说"));
        small(sheet.body, AppLanguage.text("将移除《") + book.title + AppLanguage.text("》在 OpedRead 中的副本和阅读进度。"));
        sheet.foot(this.ui.pill(AppLanguage.text("移除"), true, () -> m68lambda$confirmRemove$18$comopedreadPanels(sheet, book)));
        sheet.show();
    }

    /* JADX INFO: renamed from: lambda$confirmRemove$18$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m68lambda$confirmRemove$18$comopedreadPanels(Sheet sheet, BookStore.Book book) {
        sheet.dialog.dismiss();
        this.activity.removeBook(book);
    }

    private void encodings(BookStore.Book book) {
        encodingChooser(AppLanguage.text("当前编码 · ") + book.charset, book.charset, (Consumer) (callback059) -> m82lambda$encodings$19$comopedreadPanels(book, (String) callback059));
    }

    /* JADX INFO: renamed from: lambda$encodings$19$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m82lambda$encodings$19$comopedreadPanels(BookStore.Book book, String str) {
        if (str.equalsIgnoreCase(book.charset)) {
            return;
        }
        this.activity.recode(book, str);
    }

    void retryEncoding(List<NovelFiles.Item> list) {
        encodingChooser(AppLanguage.text("为 ") + list.size() + AppLanguage.text(" 本小说指定编码"), "", (Consumer) (callback065) -> m95lambda$retryEncoding$20$comopedreadPanels(list, (String) callback065));
    }

    /* JADX INFO: renamed from: lambda$retryEncoding$20$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m95lambda$retryEncoding$20$comopedreadPanels(List list, String str) {
        this.activity.importItems(list, 0, str);
    }

    private void encodingChooser(String str, String str2, Consumer<String> consumer) {
        Sheet sheet = this.activity.sheet(AppLanguage.text("文字编码"));
        small(sheet.body, str);
        TextView textViewSmall = small(sheet.body, AppLanguage.text("正在加载编码…"));
        sheet.show();
        MainActivity.check(() -> m81lambda$encodingChooser$22$comopedreadPanels(sheet, textViewSmall, str2, consumer));
    }

    /* JADX INFO: renamed from: lambda$encodingChooser$22$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m81lambda$encodingChooser$22$comopedreadPanels(Sheet sheet, TextView textView, String str, Consumer consumer) {
        ArrayList arrayList = new ArrayList();
        for (String str2 : TextTools.encodings()) {
            arrayList.add(new Synthesis.Choice(str2, str2));
        }
        this.activity.runOnUiThread(() -> m80lambda$encodingChooser$21$comopedreadPanels(sheet, textView, arrayList, str, consumer));
    }

    /* JADX INFO: renamed from: lambda$encodingChooser$21$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m80lambda$encodingChooser$21$comopedreadPanels(Sheet sheet, TextView textView, List list, String str, Consumer consumer) {
        if (this.activity.openSheet != sheet) {
            return;
        }
        sheet.body.removeView(textView);
        searchOptions(sheet, list, str, AppLanguage.text("搜索编码"), consumer);
    }

    void voice(Reader reader) {
        String strSourceLabel;
        VoiceVoxCatalog.Terms terms;
        Sheet sheet = this.activity.sheet(AppLanguage.text("朗读"));
        String strLanguage = Synthesis.language(this.prefs, reader.book);
        String strSource = Synthesis.source(this.activity.packs, this.prefs, strLanguage);
        String string = this.prefs.getString("source", "auto");
        LinearLayout linearLayout = sheet.body;
        if ("auto".equals(string)) {
            strSourceLabel = AppLanguage.text("自动  ·  ") + Synthesis.sourceLabel(strSource);
        } else {
            strSourceLabel = Synthesis.sourceLabel(strSource);
        }
        row(linearLayout, "wave", AppLanguage.text("语音来源"), strSourceLabel, () -> m108lambda$voice$23$comopedreadPanels(reader));
        row(sheet.body, null, AppLanguage.text("声音"), voiceName(strSource, strLanguage), () -> m109lambda$voice$24$comopedreadPanels(reader, strSource, strLanguage));
        row(sheet.body, null, AppLanguage.text("朗读语言"), TextTools.languageName(strLanguage), () -> m110lambda$voice$25$comopedreadPanels(reader));
        LinearLayout linearLayout2 = sheet.body;
        int iRound = Math.round(this.prefs.getFloat("speed", 1.0f) * 20.0f) - 10;
        Panels$$ExternalSyntheticLambda24 panels$$ExternalSyntheticLambda24 = new Panels$$ExternalSyntheticLambda24();
        Panels$$ExternalSyntheticLambda25 panels$$ExternalSyntheticLambda25 = new Panels$$ExternalSyntheticLambda25(this);
        MainActivity mainActivity = this.activity;
        Objects.requireNonNull(mainActivity);
        valueSlider(linearLayout2, AppLanguage.text("语速"), 26, iRound, panels$$ExternalSyntheticLambda24, panels$$ExternalSyntheticLambda25, new Panels$$ExternalSyntheticLambda8(mainActivity));
        if ("voicevox".equals(strSource)) {
            row(sheet.body, "wave", AppLanguage.text("音调与语调"), "VOICEVOX", () -> m112lambda$voice$28$comopedreadPanels(reader));
            VoiceVoxCatalog.Style style = this.activity.packs.voiceVox.style(Synthesis.voice(this.activity.packs, this.prefs, strSource, strLanguage));
            if (style != null && (terms = this.activity.packs.voiceVox.terms(style.role)) != null) {
                row(sheet.body, "file", AppLanguage.text("角色使用条款"), terms.credit, () -> m114lambda$voice$30$comopedreadPanels(style, reader));
            }
        }
        row(sheet.body, "folder", AppLanguage.text("端侧语音包"), AppLanguage.text("下载后可离线朗读"), () -> m115lambda$voice$31$comopedreadPanels(reader));
        row(sheet.body, "volume", AppLanguage.text("环境音提示"), this.prefs.getBoolean("monitor", false) ? AppLanguage.text("已开启") : AppLanguage.text("已关闭"), () -> listeningExtras());
        sheet.show();
    }

    /* JADX INFO: renamed from: lambda$voice$23$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m108lambda$voice$23$comopedreadPanels(Reader reader) {
        sources(reader);
    }

    /* JADX INFO: renamed from: lambda$voice$24$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m109lambda$voice$24$comopedreadPanels(Reader reader, String str, String str2) {
        voices(reader, str, str2);
    }

    /* JADX INFO: renamed from: lambda$voice$25$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m110lambda$voice$25$comopedreadPanels(Reader reader) {
        languages(reader);
    }

    static /* synthetic */ String lambda$voice$26(int i) {
        return String.format(Locale.ROOT, "%.2f×", Float.valueOf((i + 10) / 20.0f));
    }

    /* JADX INFO: renamed from: lambda$voice$27$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m111lambda$voice$27$comopedreadPanels(int i) {
        this.prefs.edit().putFloat("speed", (i + 10) / 20.0f).apply();
    }

    /* JADX INFO: renamed from: lambda$voice$28$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m112lambda$voice$28$comopedreadPanels(Reader reader) {
        voiceVoxTuning(reader);
    }

    /* JADX INFO: renamed from: lambda$voice$29$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m113lambda$voice$29$comopedreadPanels(Reader reader) {
        voice(reader);
    }

    /* JADX INFO: renamed from: lambda$voice$30$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m114lambda$voice$30$comopedreadPanels(VoiceVoxCatalog.Style style, Reader reader) {
        terms(style.pack, () -> m113lambda$voice$29$comopedreadPanels(reader));
    }

    /* JADX INFO: renamed from: lambda$voice$31$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m115lambda$voice$31$comopedreadPanels(Reader reader) {
        packs(reader);
    }

    private String voiceName(String str, String str2) {
        String strVoice = Synthesis.voice(this.activity.packs, this.prefs, str, str2);
        if ("voicevox".equals(str)) {
            VoiceVoxCatalog.Style style = this.activity.packs.voiceVox.style(strVoice);
            return (style == null || !this.activity.packs.ready(style.pack)) ? AppLanguage.text("下载角色语音") : style.name;
        }
        for (Synthesis.Choice choice : Synthesis.localVoices(str, str2)) {
            if (choice.value.equals(strVoice)) {
                return choice.name;
            }
        }
        if (strVoice.isEmpty() || strVoice.equals(UnitsData.Constants.DEFAULT_USAGE)) {
            return AppLanguage.text("默认声音");
        }
        if ("system".equals(str)) {
            return AppLanguage.text("已选择系统声音");
        }
        return this.prefs.getString(Synthesis.voiceKey(str, str2) + ".name", strVoice);
    }

    private void sources(Reader reader) {
        String strText;
        Sheet sheet = this.activity.sheet(AppLanguage.text("语音来源"));
        String string = this.prefs.getString("source", "auto");
        choiceRow(sheet.body, AppLanguage.text("自动"), AppLanguage.text("有兼容端侧语音包时优先使用"), "auto".equals(string), () -> m99lambda$sources$32$comopedreadPanels(reader));
        choiceRow(sheet.body, AppLanguage.text("系统语音"), AppLanguage.text("使用设备已安装的语音"), "system".equals(string), () -> m100lambda$sources$33$comopedreadPanels(reader));
        if (this.activity.packs.supportsVoiceVox && this.activity.packs.voiceVox.dictionary != null) {
            boolean yVar = this.activity.packs.voiceVox.ready(this.activity.packs);
            choiceRow(sheet.body, Synthesis.sourceLabel("voicevox"), yVar ? AppLanguage.text("日语 · 已安装") : AppLanguage.text("日语 · 需要下载语音包"), "voicevox".equals(string), () -> m101lambda$sources$34$comopedreadPanels(yVar, reader));
        }
        for (VoicePacks.Pack pack : this.activity.packs.list()) {
            boolean zContains = pack.languages.contains(Locale.forLanguageTag(Synthesis.language(this.prefs, reader.book)).getLanguage());
            if (this.activity.packs.ready(pack)) {
                strText = zContains ? AppLanguage.text("已安装") : AppLanguage.text("不支持当前语言");
            } else {
                strText = AppLanguage.text("需要下载语音包");
            }
            choiceRow(sheet.body, Synthesis.sourceLabel(pack.id), strText, pack.id.equals(string), () -> m102lambda$sources$35$comopedreadPanels(pack, reader, zContains));
        }
        choiceRow(sheet.body, AppLanguage.text("VoiceStudio · 电脑"), this.prefs.getString("host", "").isEmpty() ? AppLanguage.text("连接自己的 VoiceStudio 服务") : AppLanguage.text("已配置"), "server".equals(string), () -> m103lambda$sources$36$comopedreadPanels(reader));
        row(sheet.body, null, AppLanguage.text("电脑连接设置"), "", () -> m104lambda$sources$37$comopedreadPanels(reader));
        sheet.show();
    }

    /* JADX INFO: renamed from: lambda$sources$32$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m99lambda$sources$32$comopedreadPanels(Reader reader) {
        selectSource(reader, "auto");
    }

    /* JADX INFO: renamed from: lambda$sources$33$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m100lambda$sources$33$comopedreadPanels(Reader reader) {
        selectSource(reader, "system");
    }

    /* JADX INFO: renamed from: lambda$sources$34$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m101lambda$sources$34$comopedreadPanels(boolean z, Reader reader) {
        if (!z) {
            packList(reader, true);
        } else if ("ja".equals(Locale.forLanguageTag(Synthesis.language(this.prefs, reader.book)).getLanguage())) {
            selectSource(reader, "voicevox");
        } else {
            this.activity.toast(AppLanguage.text("请先把这本书的朗读语言设为日语"));
        }
    }

    /* JADX INFO: renamed from: lambda$sources$35$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m102lambda$sources$35$comopedreadPanels(VoicePacks.Pack pack, Reader reader, boolean z) {
        if (!this.activity.packs.ready(pack)) {
            packs(reader);
        } else if (!z) {
            this.activity.toast(AppLanguage.text("请先选择此语音包支持的朗读语言"));
        } else {
            selectSource(reader, pack.id);
        }
    }

    /* JADX INFO: renamed from: lambda$sources$36$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m103lambda$sources$36$comopedreadPanels(Reader reader) {
        if (this.prefs.getString("host", "").isEmpty()) {
            connection(reader);
        } else {
            selectSource(reader, "server");
        }
    }

    /* JADX INFO: renamed from: lambda$sources$37$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m104lambda$sources$37$comopedreadPanels(Reader reader) {
        connection(reader);
    }

    private void selectSource(Reader reader, String str) {
        this.prefs.edit().putString("source", str).apply();
        this.activity.reloadSpeech();
        voice(reader);
    }

    private void voices(Reader reader, String str, String str2) {
        if ("voicevox".equals(str)) {
            Sheet sheet = this.activity.sheet(AppLanguage.text("VOICEVOX 音色"));
            List<Synthesis.Choice> listAvailable = this.activity.packs.voiceVox.available(this.activity.packs);
            String strVoice = Synthesis.voice(this.activity.packs, this.prefs, str, str2);
            if (listAvailable.isEmpty()) {
                small(sheet.body, AppLanguage.text("下载日语字典及一个角色语音包后即可选择音色。"));
            } else if (listAvailable.size() > 12) {
                searchOptions(sheet, listAvailable, strVoice, AppLanguage.text("搜索角色或音色"), new Panels$$ExternalSyntheticLambda68(this, sheet, reader, str, str2));
                sheet = sheet;
            } else {
                optionList(sheet, listAvailable, strVoice, new Panels$$ExternalSyntheticLambda69(this, sheet, reader, str, str2));
            }
            sheet.foot(this.ui.pill(AppLanguage.text("管理角色语音包"), false, () -> m121lambda$voices$40$comopedreadPanels(reader)));
            sheet.show();
            return;
        }
        Sheet sheet2 = this.activity.sheet(AppLanguage.text("声音"));
        String string = this.prefs.getString(Synthesis.voiceKey(str, str2), Synthesis.defaultVoice(str, str2));
        if ("system".equals(str)) {
            TextView textViewSmall = small(sheet2.body, AppLanguage.text("正在查找设备声音…"));
            sheet2.show();
            TextToSpeech[] textToSpeechArr = new TextToSpeech[1];
            textToSpeechArr[0] = new TextToSpeech(this.activity.getApplicationContext(), (callback071) -> m125lambda$voices$44$comopedreadPanels(textToSpeechArr, sheet2, textViewSmall, str2, string, reader, str, callback071));
            return;
        }
        if ("server".equals(str)) {
            TextView textViewSmall2 = small(sheet2.body, AppLanguage.text("正在获取 VoiceStudio 声音…"));
            sheet2.foot(this.ui.pill(AppLanguage.text("输入声音 ID"), false, () -> m126lambda$voices$45$comopedreadPanels(reader, str2)));
            sheet2.show();
            MainActivity.check(() -> m129lambda$voices$48$comopedreadPanels(sheet2, textViewSmall2, string, reader, str, str2));
            return;
        }
        optionList(sheet2, Synthesis.localVoices(str, str2), string, (Consumer) (callback074) -> m130lambda$voices$49$comopedreadPanels(sheet2, reader, str, str2, (String) callback074));
        sheet2.show();
    }

    /* JADX INFO: renamed from: lambda$voices$38$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m119lambda$voices$38$comopedreadPanels(Sheet sheet, Reader reader, String str, String str2, String str3) {
        chooseVoice(sheet, reader, str, str2, str3, "");
    }

    /* JADX INFO: renamed from: lambda$voices$39$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m120lambda$voices$39$comopedreadPanels(Sheet sheet, Reader reader, String str, String str2, String str3) {
        chooseVoice(sheet, reader, str, str2, str3, "");
    }

    /* JADX INFO: renamed from: lambda$voices$40$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m121lambda$voices$40$comopedreadPanels(Reader reader) {
        packList(reader, true);
    }

    /* JADX INFO: renamed from: lambda$voices$44$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m125lambda$voices$44$comopedreadPanels(TextToSpeech[] textToSpeechArr, Sheet sheet, TextView textView, String str, String str2, Reader reader, String str3, int i) {
        this.activity.root.post(new Panels$$ExternalSyntheticLambda5(this, textToSpeechArr, sheet, textView, i, str, str2, reader, str3));
    }

    /* JADX INFO: renamed from: lambda$voices$43$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m124lambda$voices$43$comopedreadPanels(TextToSpeech[] textToSpeechArr, Sheet sheet, TextView textView, int i, String str, String str2, Reader reader, String str3) {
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
            Set<Voice> voices = (textToSpeech == null || i != 0) ? null : textToSpeech.getVoices();
            Locale localeForLanguageTag = Locale.forLanguageTag(str);
            if (voices != null) {
                ArrayList<Voice> arrayList2 = new ArrayList();
                for (Voice voice : voices) {
                    if (voice.getLocale().getLanguage().equals(localeForLanguageTag.getLanguage()) && (localeForLanguageTag.getCountry().isEmpty() || voice.getLocale().getCountry().equals(localeForLanguageTag.getCountry()))) {
                        arrayList2.add(voice);
                    }
                }
                arrayList2.sort(Comparator.comparing((Voice voice) -> voice.getLocale().toString())
                        .thenComparing(Voice::isNetworkConnectionRequired)
                        .thenComparing(Voice::getName));
                for (Voice voice2 : arrayList2) {
                    if (voice2.getFeatures() == null || !voice2.getFeatures().contains("notInstalled")) {
                        String displayCountry = voice2.getLocale().getDisplayCountry(AppLanguage.displayLocale());
                        String strText = voice2.isNetworkConnectionRequired() ? AppLanguage.text("需联网") : AppLanguage.text("离线");
                        String name = voice2.getName();
                        StringBuilder sb = new StringBuilder();
                        sb.append(displayCountry.isEmpty() ? "" : displayCountry + " · ");
                        sb.append(strText);
                        sb.append(" · ");
                        sb.append(voice2.getName());
                        arrayList.add(new Synthesis.Choice(name, sb.toString()));
                    }
                }
            }
            if (arrayList.size() == 1) {
                small(sheet.body, AppLanguage.text("未找到已安装的同语言声音。"));
            }
            optionList(sheet, arrayList, str2, (Consumer) (callback043) -> m122lambda$voices$41$comopedreadPanels(sheet, reader, str3, str, (String) callback043));
            sheet.foot(this.ui.pill(AppLanguage.text("安装系统语音数据"), false, () -> m123lambda$voices$42$comopedreadPanels()));
        } finally {
            if (textToSpeech != null) {
                textToSpeech.shutdown();
            }
        }
    }

    /* JADX INFO: renamed from: lambda$voices$41$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m122lambda$voices$41$comopedreadPanels(Sheet sheet, Reader reader, String str, String str2, String str3) {
        chooseVoice(sheet, reader, str, str2, str3, "");
    }

    /* JADX INFO: renamed from: lambda$voices$42$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m123lambda$voices$42$comopedreadPanels() {
        try {
            this.activity.startActivity(new Intent("android.speech.tts.engine.INSTALL_TTS_DATA"));
        } catch (ActivityNotFoundException unused) {
            this.activity.toast(AppLanguage.text("请在系统设置中安装文字转语音引擎"));
        }
    }

    /* JADX INFO: renamed from: lambda$voices$45$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m126lambda$voices$45$comopedreadPanels(Reader reader, String str) {
        customVoice(reader, str);
    }

    /* JADX INFO: renamed from: lambda$voices$48$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m129lambda$voices$48$comopedreadPanels(Sheet sheet, TextView textView, String str, Reader reader, String str2, String str3) {
        ArrayList arrayList = new ArrayList();
        arrayList.add(new Synthesis.Choice(UnitsData.Constants.DEFAULT_USAGE, AppLanguage.text("默认声音")));
        String strText = "";
        try {
            arrayList.addAll(Synthesis.catalogue(this.prefs, true));
        } catch (Exception unused) {
            strText = AppLanguage.text("无法获取声音列表，可以输入已知的声音 ID");
        }
        this.activity.runOnUiThread(new Panels$$ExternalSyntheticLambda47(this, sheet, textView, strText, arrayList, str, reader, str2, str3));
    }

    /* JADX INFO: renamed from: lambda$voices$47$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m128lambda$voices$47$comopedreadPanels(Sheet sheet, TextView textView, String str, List list, String str2, Reader reader, String str3, String str4) {
        if (this.activity.openSheet != sheet) {
            return;
        }
        sheet.body.removeView(textView);
        if (!str.isEmpty()) {
            small(sheet.body, str);
        }
        optionList(sheet, list, str2, (Consumer) (callback092) -> m127lambda$voices$46$comopedreadPanels(list, sheet, reader, str3, str4, (String) callback092));
    }

    /* JADX INFO: renamed from: lambda$voices$46$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m127lambda$voices$46$comopedreadPanels(List list, Sheet sheet, Reader reader, String str, String str2, String str3) {
        Synthesis.Choice choice;
        Iterator it = list.iterator();
        String str4 = "";
        while (true) {
            String str5 = str4;
            do {
                if (!it.hasNext()) {
                    chooseVoice(sheet, reader, str, str2, str3, str5);
                    return;
                }
                choice = (Synthesis.Choice) it.next();
            } while (!choice.value.equals(str3));
            str4 = choice.name;
        }
    }

    /* JADX INFO: renamed from: lambda$voices$49$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m130lambda$voices$49$comopedreadPanels(Sheet sheet, Reader reader, String str, String str2, String str3) {
        chooseVoice(sheet, reader, str, str2, str3, "");
    }

    private void voiceVoxTuning(Reader reader) {
        String strText;
        Sheet sheet = this.activity.sheet(AppLanguage.text("音调与语调"));
        VoiceVoxEngine.Tuning tuning = VoiceVoxEngine.Tuning.read(this.prefs);
        LinearLayout linearLayout = sheet.body;
        int iRound = Math.round(tuning.pitch * 100.0f) + 15;
        Panels$$ExternalSyntheticLambda6 panels$$ExternalSyntheticLambda6 = new Panels$$ExternalSyntheticLambda6();
        Panels$$ExternalSyntheticLambda7 panels$$ExternalSyntheticLambda7 = new Panels$$ExternalSyntheticLambda7(this);
        MainActivity mainActivity = this.activity;
        Objects.requireNonNull(mainActivity);
        valueSlider(linearLayout, AppLanguage.text("音调"), 30, iRound, panels$$ExternalSyntheticLambda6, panels$$ExternalSyntheticLambda7, new Panels$$ExternalSyntheticLambda8(mainActivity));
        LinearLayout linearLayout2 = sheet.body;
        int iRound2 = Math.round(tuning.intonation * 20.0f);
        Panels$$ExternalSyntheticLambda9 panels$$ExternalSyntheticLambda9 = new Panels$$ExternalSyntheticLambda9();
        Panels$$ExternalSyntheticLambda10 panels$$ExternalSyntheticLambda10 = new Panels$$ExternalSyntheticLambda10(this);
        MainActivity mainActivity2 = this.activity;
        Objects.requireNonNull(mainActivity2);
        valueSlider(linearLayout2, AppLanguage.text("语调强度"), 40, iRound2, panels$$ExternalSyntheticLambda9, panels$$ExternalSyntheticLambda10, new Panels$$ExternalSyntheticLambda8(mainActivity2));
        double dVoiceVoxRealtimeFactor = LocalVoice.get(this.activity).voiceVoxRealtimeFactor();
        String strText2 = AppLanguage.text("首次朗读需要加载模型。进入书页后会在设备空闲时提前加载。");
        if (dVoiceVoxRealtimeFactor > 0.0d) {
            StringBuilder sb = new StringBuilder(strText2);
            if (dVoiceVoxRealtimeFactor > 1.0d) {
                strText = AppLanguage.text(" 最近一段生成比播放慢，连续朗读可能短暂停顿。");
            } else {
                strText = String.format(Locale.ROOT, AppLanguage.text(" 最近一段约以 %.1f 倍实时速度生成。"), Double.valueOf(1.0d / dVoiceVoxRealtimeFactor));
            }
            sb.append(strText);
            strText2 = sb.toString();
        }
        small(sheet.body, strText2);
        sheet.foot(this.ui.pill(AppLanguage.text("恢复默认"), false, () -> m118lambda$voiceVoxTuning$54$comopedreadPanels(reader)));
        sheet.show();
    }

    static /* synthetic */ String lambda$voiceVoxTuning$50(int i) {
        return String.format(Locale.ROOT, "%+.2f", Float.valueOf((i - 15) / 100.0f));
    }

    /* JADX INFO: renamed from: lambda$voiceVoxTuning$51$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m116lambda$voiceVoxTuning$51$comopedreadPanels(int i) {
        this.prefs.edit().putFloat("voicevox.pitch", (i - 15) / 100.0f).apply();
    }

    static /* synthetic */ String lambda$voiceVoxTuning$52(int i) {
        return String.format(Locale.ROOT, "%.2f×", Float.valueOf(i / 20.0f));
    }

    /* JADX INFO: renamed from: lambda$voiceVoxTuning$53$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m117lambda$voiceVoxTuning$53$comopedreadPanels(int i) {
        this.prefs.edit().putFloat("voicevox.intonation", i / 20.0f).apply();
    }

    /* JADX INFO: renamed from: lambda$voiceVoxTuning$54$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m118lambda$voiceVoxTuning$54$comopedreadPanels(Reader reader) {
        this.prefs.edit().remove("voicevox.pitch").remove("voicevox.intonation").apply();
        this.activity.reloadSpeech();
        voiceVoxTuning(reader);
    }

    private void chooseVoice(Sheet sheet, Reader reader, String str, String str2, String str3, String str4) {
        this.prefs.edit().putString(Synthesis.voiceKey(str, str2), str3).putString(Synthesis.voiceKey(str, str2) + ".name", str4).apply();
        sheet.dialog.dismiss();
        this.activity.reloadSpeech();
        voice(reader);
    }

    private void customVoice(Reader reader, String str) {
        Sheet sheet = this.activity.sheet(AppLanguage.text("VoiceStudio 声音 ID"));
        EditText editTextField = field(AppLanguage.text("声音 ID 或名称"), 1);
        editTextField.setText(this.prefs.getString(Synthesis.voiceKey("server", str), UnitsData.Constants.DEFAULT_USAGE));
        sheet.body.addView(editTextField, this.ui.line(-2));
        sheet.foot(this.ui.pill(AppLanguage.text("使用此声音"), true, () -> m79lambda$customVoice$55$comopedreadPanels(editTextField, sheet, reader, str)));
        sheet.show();
    }

    /* JADX INFO: renamed from: lambda$customVoice$55$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m79lambda$customVoice$55$comopedreadPanels(EditText editText, Sheet sheet, Reader reader, String str) {
        String strTrim = editText.getText().toString().trim();
        if (strTrim.isEmpty() || strTrim.length() > 160) {
            editText.setError(AppLanguage.text("请输入有效的声音 ID"));
        } else {
            chooseVoice(sheet, reader, "server", str, strTrim, strTrim);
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
        for (String str : linkedHashSet) {
            arrayList.add(new Synthesis.Choice(str, TextTools.languageName(str) + " · " + str));
        }
        arrayList.sort(new Panels$$ExternalSyntheticLambda16(Collator.getInstance(Locale.SIMPLIFIED_CHINESE)));
        arrayList.add(0, new Synthesis.Choice("", AppLanguage.text("自动识别 · ") + TextTools.languageName(reader.book.language)));
        searchOptions(sheet, arrayList, this.prefs.getString("language." + reader.book.id, ""), AppLanguage.text("搜索语言或代码"), (Consumer) (callback017) -> m90lambda$languages$57$comopedreadPanels(reader, (String) callback017));
        sheet.foot(this.ui.pill(AppLanguage.text("输入语言代码"), false, () -> m91lambda$languages$58$comopedreadPanels(reader)));
        sheet.show();
    }

    static /* synthetic */ int lambda$languages$56(Collator collator, Synthesis.Choice choice, Synthesis.Choice choice2) {
        return collator.compare(choice.name, choice2.name);
    }

    /* JADX INFO: renamed from: lambda$languages$57$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m90lambda$languages$57$comopedreadPanels(Reader reader, String str) {
        setLanguage(reader, str);
    }

    /* JADX INFO: renamed from: lambda$languages$58$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m91lambda$languages$58$comopedreadPanels(Reader reader) {
        enterLanguage(reader);
    }

    private void setLanguage(Reader reader, String str) {
        SharedPreferences.Editor editorEdit = this.prefs.edit();
        if (str.isEmpty()) {
            editorEdit.remove("language." + reader.book.id);
        } else {
            editorEdit.putString("language." + reader.book.id, str);
        }
        editorEdit.apply();
        reader.appearance();
        this.activity.reloadSpeech();
        voice(reader);
    }

    private void enterLanguage(Reader reader) {
        Sheet sheet = this.activity.sheet(AppLanguage.text("语言代码"));
        EditText editTextField = field(AppLanguage.text("例如 en-GB"), 1);
        sheet.body.addView(editTextField, this.ui.line(-2));
        sheet.foot(this.ui.pill(AppLanguage.text("应用"), true, () -> m83lambda$enterLanguage$59$comopedreadPanels(editTextField, reader)));
        sheet.show();
    }

    /* JADX INFO: renamed from: lambda$enterLanguage$59$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m83lambda$enterLanguage$59$comopedreadPanels(EditText editText, Reader reader) {
        String strReplace = editText.getText().toString().trim().replace('_', '-');
        Locale localeForLanguageTag = Locale.forLanguageTag(strReplace);
        if (localeForLanguageTag.getLanguage().isEmpty() || !strReplace.matches("[A-Za-z]{2,8}(-[A-Za-z0-9]{1,8})*")) {
            editText.setError(AppLanguage.text("请输入有效的语言代码"));
        } else {
            setLanguage(reader, localeForLanguageTag.toLanguageTag());
        }
    }

    void listeningExtras() {
        Sheet sheet = this.activity.sheet(AppLanguage.text("环境音提示"));
        LinearLayout linearLayout = sheet.body;
        boolean z = this.prefs.getBoolean("monitor", false);
        MainActivity mainActivity = this.activity;
        Objects.requireNonNull(mainActivity);
        toggler(linearLayout, AppLanguage.text("朗读时检测环境音量"), z, (Consumer) (callback012) -> mainActivity.enableMonitor(((Boolean) callback012).booleanValue()));
        small(sheet.body, AppLanguage.text("只在阅读页显示时测量音量强度，声音在本机处理。持续吵闹时会提示你选择是否调高媒体音量。"));
        sheet.show();
    }

    void timer() {
        Sheet sheet = this.activity.sheet(AppLanguage.text("定时停止"));
        long j = SpeechService.state().timer;
        int i = this.prefs.getInt("pending.timer", 0);
        String strText = AppLanguage.text(" 分钟");
        if (j > 0) {
            small(sheet.body, AppLanguage.text("剩余约 ") + Math.max(1L, ((j - SystemClock.elapsedRealtime()) + 59999) / 60000) + strText);
        }
        if (j > 0) {
            i = -1;
        }
        int i2 = i;
        int[] iArr = {0, 10, 15, 30, 45, 60, 90};
        for (int i3 = 0; i3 < 7; i3++) {
            int i4 = iArr[i3];
            choiceRow(sheet.body, i4 == 0 ? AppLanguage.text("不定时") : i4 + strText, "", i2 == i4, new Panels$$ExternalSyntheticLambda3(this, sheet, i4));
        }
        row(sheet.body, null, AppLanguage.text("自定义时长"), "", new Panels$$ExternalSyntheticLambda4(this));
        sheet.show();
    }

    /* JADX INFO: renamed from: lambda$timer$60$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m107lambda$timer$60$comopedreadPanels(Sheet sheet, int i) {
        setTimer(sheet, i);
    }

    private void customTimer() {
        Sheet sheet = this.activity.sheet(AppLanguage.text("自定义时长"));
        EditText editTextField = field(AppLanguage.text("分钟（1–240）"), 2);
        sheet.body.addView(editTextField, this.ui.line(-2));
        sheet.foot(this.ui.pill(AppLanguage.text("设置定时"), true, () -> m78lambda$customTimer$61$comopedreadPanels(editTextField, sheet)));
        sheet.show();
    }

    /* JADX INFO: renamed from: lambda$customTimer$61$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m78lambda$customTimer$61$comopedreadPanels(EditText editText, Sheet sheet) {
        try {
            int i = Integer.parseInt(editText.getText().toString().trim());
            if (i < 1 || i > 240) {
                throw new NumberFormatException();
            }
            setTimer(sheet, i);
        } catch (NumberFormatException unused) {
            editText.setError(AppLanguage.text("请输入 1 到 240 分钟"));
        }
    }

    private void setTimer(Sheet sheet, int i) {
        SpeechService.State state = SpeechService.state();
        if (state.active() || state.timer > 0) {
            SpeechService.timer(this.activity, i);
        } else {
            this.prefs.edit().putInt("pending.timer", i).apply();
        }
        if (this.activity.reader != null) {
            this.activity.reader.updateSpeech();
        }
        sheet.dialog.dismiss();
    }

    void packs(Reader reader) {
        packList(reader, false);
    }

    private void packList(Reader reader, boolean z) {
        Sheet sheet = this.activity.sheet(z ? AppLanguage.text("VOICEVOX 日语语音包") : AppLanguage.text("端侧语音包"));
        ArrayList arrayList = new ArrayList();
        if (z) {
            arrayList.add(this.activity.packs.voiceVox.dictionary);
            arrayList.addAll(this.activity.packs.voiceVox.models);
        } else {
            arrayList.addAll(this.activity.packs.list());
        }
        Panels$$ExternalSyntheticLambda79 panels$$ExternalSyntheticLambda79 = new Panels$$ExternalSyntheticLambda79(this, sheet, z, arrayList, reader);
        VoicePacks.Send sendSubscription = this.activity.packs.subscription(panels$$ExternalSyntheticLambda79);
        Objects.requireNonNull(sendSubscription);
        sheet.cleanup = () -> sendSubscription.close();
        panels$$ExternalSyntheticLambda79.run();
        sheet.show();
    }

    /* JADX INFO: renamed from: lambda$packList$65$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m94lambda$packList$65$comopedreadPanels(Sheet sheet, boolean z, List list, Reader reader) {
        String strText;
        String strNames;
        String str;
        if (this.activity.openSheet != sheet) {
            return;
        }
        int scrollY = sheet.scroll.getScrollY();
        sheet.body.removeAllViews();
        VoicePacks.Transfer transfer = this.activity.packs.transfer();
        if (z) {
            small(sheet.body, AppLanguage.text("字典可供所有角色共用。下载语音包后，在语音来源中选择 VOICEVOX。"));
        }
        Iterator it = list.iterator();
        while (it.hasNext()) {
            VoicePacks.Pack pack = (VoicePacks.Pack) it.next();
            boolean yVar = this.activity.packs.ready(pack);
            String string = Math.round(pack.downloadBytes / 1048576.0d) + " MB";
            if (pack.languages.size() <= 2) {
                strNames = names(pack);
            } else {
                strNames = pack.languages.size() + AppLanguage.text(" 种语言");
            }
            if (yVar) {
                string = AppLanguage.text("已安装");
            }
            if (pack.id.equals(transfer.pack) && !AppLanguage.message(transfer.message).isEmpty()) {
                StringBuilder sb = new StringBuilder();
                sb.append(AppLanguage.message(transfer.message));
                if (transfer.active) {
                    str = Padder.FALLBACK_PADDING_STRING + transfer.percent + "%";
                } else {
                    str = "";
                }
                sb.append(str);
                string = sb.toString();
            }
            VoicePacks.Transfer transfer2 = transfer;
            row(sheet.body, "wave", AppLanguage.packName(pack.name), strNames + "  ·  " + string, new Panels$$ExternalSyntheticLambda31(this, transfer, pack, yVar, reader));
            if (transfer2.active && pack.id.equals(transfer2.pack)) {
                Ui.Progress progress = new Ui.Progress(this.activity, this.ui.paint.separator, this.ui.paint.accent);
                progress.progress(transfer2.percent);
                Ui ui = this.ui;
                LinearLayout.LayoutParams layoutParamsLine = ui.line(ui.d(3.0f));
                layoutParamsLine.setMargins(this.ui.d(9.0f), 0, this.ui.d(9.0f), this.ui.d(6.0f));
                sheet.body.addView(progress, layoutParamsLine);
            }
            transfer = transfer2;
        }
        VoicePacks.Transfer transfer3 = transfer;
        if (!z && this.activity.packs.supportsVoiceVox && this.activity.packs.voiceVox.dictionary != null) {
            if (VoiceVoxCatalog.isPack(transfer3.pack) && transfer3.active) {
                strText = AppLanguage.text("正在下载");
            } else {
                strText = this.activity.packs.voiceVox.ready(this.activity.packs) ? AppLanguage.text("日语 · 已安装") : AppLanguage.text("日语 · 按角色下载");
            }
            row(sheet.body, "folder", AppLanguage.text("VOICEVOX 日语语音包"), strText, () -> m93lambda$packList$63$comopedreadPanels(reader));
        }
        if (list.isEmpty()) {
            small(sheet.body, AppLanguage.text("暂时无法读取语音包列表"));
        } else if (!z) {
            small(sheet.body, AppLanguage.text("下载完成后可离线朗读。建议设备至少有 3 GB 内存。"));
        }
        if (scrollY > 0) {
            sheet.scroll.post(() -> Panels.lambda$packList$64(sheet, scrollY));
        }
    }

    /* JADX INFO: renamed from: lambda$packList$62$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m92lambda$packList$62$comopedreadPanels(VoicePacks.Transfer transfer, VoicePacks.Pack pack, boolean z, Reader reader) {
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

    /* JADX INFO: renamed from: lambda$packList$63$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m93lambda$packList$63$comopedreadPanels(Reader reader) {
        packList(reader, true);
    }

    static /* synthetic */ void lambda$packList$64(Sheet sheet, int i) {
        sheet.scroll.scrollTo(0, i);
    }

    private void installed(Reader reader, VoicePacks.Pack pack) {
        Sheet sheet = this.activity.sheet(AppLanguage.packName(pack.name));
        small(sheet.body, names(pack));
        row(sheet.body, null, AppLanguage.text("查看模型许可"), AppLanguage.text(pack.terms), () -> m88lambda$installed$67$comopedreadPanels(pack, reader));
        row(sheet.body, "close", AppLanguage.text("移除语音包"), AppLanguage.text("释放设备存储空间"), () -> m89lambda$installed$68$comopedreadPanels(pack, reader));
        sheet.show();
    }

    /* JADX INFO: renamed from: lambda$installed$66$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m87lambda$installed$66$comopedreadPanels(Reader reader, VoicePacks.Pack pack) {
        installed(reader, pack);
    }

    /* JADX INFO: renamed from: lambda$installed$67$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m88lambda$installed$67$comopedreadPanels(VoicePacks.Pack pack, Reader reader) {
        terms(pack, () -> m87lambda$installed$66$comopedreadPanels(reader, pack));
    }

    /* JADX INFO: renamed from: lambda$installed$68$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m89lambda$installed$68$comopedreadPanels(VoicePacks.Pack pack, Reader reader) {
        SpeechService.State state = SpeechService.state();
        boolean zIsPack = VoiceVoxCatalog.isPack(pack.id);
        if ((state.source.equals(pack.id) || (zIsPack && "voicevox".equals(state.source))) && state.status != SpeechService.Status.IDLE) {
            this.activity.speak("stop", state.book, 0);
        }
        if (pack.id.equals(this.prefs.getString("source", "auto"))) {
            this.prefs.edit().putString("source", "auto").apply();
        }
        LocalVoice.get(this.activity).packRemoved(pack.id);
        this.activity.packs.remove(pack);
        packList(reader, zIsPack);
    }

    private void consent(Reader reader, VoicePacks.Pack pack) {
        Sheet sheet = this.activity.sheet(AppLanguage.text("下载 ") + AppLanguage.packName(pack.name));
        small(sheet.body, names(pack));
        boolean zIsPack = VoiceVoxCatalog.isPack(pack.id);
        VoicePacks.Pack pack2 = this.activity.packs.voiceVox.dictionary;
        boolean z = VoiceVoxCatalog.isModel(pack.id) && !this.activity.packs.ready(pack2);
        long j = pack.downloadBytes + (z ? pack2.downloadBytes : 0L);
        small(sheet.body, AppLanguage.text("将下载约 ") + Math.round(j / 1048576.0d) + AppLanguage.text(" MB。下载后进行文件校验，可离线使用。"));
        if (z) {
            small(sheet.body, AppLanguage.text("首次会同时下载共用字典，解压后字典约占 103 MB。"));
        }
        row(sheet.body, "file", AppLanguage.text("查看模型许可"), AppLanguage.text(pack.terms), () -> m76lambda$consent$70$comopedreadPanels(pack, reader));
        sheet.foot(this.ui.pill(AppLanguage.text("同意并下载"), true, () -> m77lambda$consent$71$comopedreadPanels(pack, reader, zIsPack)));
        sheet.show();
    }

    /* JADX INFO: renamed from: lambda$consent$69$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m75lambda$consent$69$comopedreadPanels(Reader reader, VoicePacks.Pack pack) {
        consent(reader, pack);
    }

    /* JADX INFO: renamed from: lambda$consent$70$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m76lambda$consent$70$comopedreadPanels(VoicePacks.Pack pack, Reader reader) {
        terms(pack, () -> m75lambda$consent$69$comopedreadPanels(reader, pack));
    }

    /* JADX INFO: renamed from: lambda$consent$71$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m77lambda$consent$71$comopedreadPanels(VoicePacks.Pack pack, Reader reader, boolean z) {
        this.prefs.edit().putString("license." + pack.id, pack.revision).apply();
        this.activity.packs.start(pack);
        packList(reader, z);
    }

    private String names(VoicePacks.Pack pack) {
        ArrayList arrayList = new ArrayList();
        Iterator<String> it = pack.languages.iterator();
        while (it.hasNext()) {
            arrayList.add(TextTools.languageName(it.next()));
        }
        arrayList.sort(Collator.getInstance(Locale.SIMPLIFIED_CHINESE));
        return String.join(AppLanguage.text("、"), arrayList);
    }

    private void terms(VoicePacks.Pack pack, Runnable runnable) {
        String[] strArr;
        Sheet sheet = this.activity.sheet(AppLanguage.text("模型许可"));
        boolean zIsModel = VoiceVoxCatalog.isModel(pack.id);
        String strText = AppLanguage.text("返回");
        if (zIsModel) {
            row(sheet.body, "file", AppLanguage.text("VOICEVOX 音声模型利用规约"), AppLanguage.text("官方条款"), () -> m105lambda$terms$72$comopedreadPanels(pack));
            for (String str : this.activity.packs.voiceVox.roles(pack)) {
                VoiceVoxCatalog.Terms terms = this.activity.packs.voiceVox.terms(str);
                if (terms != null) {
                    row(sheet.body, null, str, terms.credit, () -> m106lambda$terms$73$comopedreadPanels(terms));
                    small(sheet.body, terms.note);
                }
            }
            sheet.foot(this.ui.pill(strText, false, runnable));
            sheet.show();
            return;
        }
        if (pack.id.equals("kokoro-multi-int8")) {
            strArr = new String[]{"Kokoro-Apache-2.0.txt", "native-espeak-ng-for-piper.txt"};
        } else {
            strArr = VoiceVoxCatalog.isDictionary(pack.id) ? new String[]{"Open-JTalk-1.11-COPYING.txt"} : new String[]{"Supertonic-OpenRAIL-M.txt", "Supertonic-conversion-MIT.txt"};
        }
        for (String str2 : strArr) {
            try {
                small(sheet.body, new String(BookStore.read(this.activity.getAssets().open("licenses/" + str2), 180000), StandardCharsets.UTF_8).trim());
            } catch (IOException unused) {
                small(sheet.body, AppLanguage.text(pack.terms));
            }
        }
        sheet.foot(this.ui.pill(strText, false, runnable));
        sheet.show();
    }

    /* JADX INFO: renamed from: lambda$terms$72$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m105lambda$terms$72$comopedreadPanels(VoicePacks.Pack pack) {
        openTerms(pack.source);
    }

    /* JADX INFO: renamed from: lambda$terms$73$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m106lambda$terms$73$comopedreadPanels(VoiceVoxCatalog.Terms terms) {
        openTerms(terms.url);
    }

    private void openTerms(String str) {
        try {
            this.activity.startActivity(new Intent("android.intent.action.VIEW", Uri.parse(str)));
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
                .putString("source", "auto").apply();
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
                        selectSource(reader, "server");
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
        TextView textViewSmall = small(sheet.body, AppLanguage.text("正在获取已安装模型…"));
        sheet.show();
        MainActivity.check(() -> m98lambda$serverModels$82$comopedreadPanels(sheet, textViewSmall, reader));
    }

    /* JADX INFO: renamed from: lambda$serverModels$82$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m98lambda$serverModels$82$comopedreadPanels(Sheet sheet, TextView textView, Reader reader) {
        ArrayList arrayList = new ArrayList();
        arrayList.add(new Synthesis.Choice("tts-1", AppLanguage.text("使用电脑当前的模型")));
        String strText = "";
        try {
            arrayList.addAll(Synthesis.catalogue(this.prefs, false));
        } catch (Exception unused) {
            strText = AppLanguage.text("无法获取模型列表");
        }
        this.activity.runOnUiThread(new Panels$$ExternalSyntheticLambda36(this, sheet, textView, strText, arrayList, reader));
    }

    /* JADX INFO: renamed from: lambda$serverModels$81$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m97lambda$serverModels$81$comopedreadPanels(Sheet sheet, TextView textView, String str, List list, Reader reader) {
        if (this.activity.openSheet != sheet) {
            return;
        }
        sheet.body.removeView(textView);
        if (!str.isEmpty()) {
            small(sheet.body, str);
        }
        optionList(sheet, list, this.prefs.getString("host.model", "tts-1"), (Consumer) (callback034) -> m96lambda$serverModels$80$comopedreadPanels(reader, (String) callback034));
    }

    /* JADX INFO: renamed from: lambda$serverModels$80$com-opedread-Panels, reason: not valid java name */
    /* synthetic */ void m96lambda$serverModels$80$comopedreadPanels(Reader reader, String str) {
        this.prefs.edit().putString("host.model", str).apply();
        this.activity.reloadSpeech();
        voice(reader);
    }

    private void label(LinearLayout linearLayout, String str) {
        Ui ui = this.ui;
        TextView textViewText = ui.text(str, 15.0f, ui.paint.ink, true);
        this.ui.padding(textViewText, 2.0f, 4.0f, 2.0f, 6.0f);
        linearLayout.addView(textViewText, this.ui.line(-2));
    }

    private TextView small(LinearLayout linearLayout, String str) {
        Ui ui = this.ui;
        TextView textViewText = ui.text(str, 13.0f, ui.paint.muted, false);
        textViewText.setLineSpacing(this.ui.d(3.0f), 1.0f);
        this.ui.padding(textViewText, 2.0f, 7.0f, 2.0f, 8.0f);
        linearLayout.addView(textViewText, this.ui.line(-2));
        return textViewText;
    }

    private void row(LinearLayout linearLayout, String str, String str2, String str3, Runnable runnable) {
        linearLayout.addView(makeRow(str, str2, str3, false, false, runnable), this.ui.line(-2));
    }

    private void choiceRow(LinearLayout linearLayout, String str, String str2, boolean z, Runnable runnable) {
        linearLayout.addView(makeRow(null, str, str2, true, z, runnable), this.ui.line(-2));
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
    private LinearLayout makeRow(String str, String str2, String str3, boolean z, boolean z2, Runnable runnable) {
        String str4;
        LinearLayout linearLayoutRow = this.ui.row();
        linearLayoutRow.setMinimumHeight(this.ui.d(50.0f));
        this.ui.padding(linearLayoutRow, 10.0f, 8.0f, 8.0f, 8.0f);
        if (str != null) {
            Ui ui = this.ui;
            Ui.Icon icon = ui.icon(str, ui.paint.accent, 19.0f);
            icon.setImportantForAccessibility(2);
            Ui ui2 = this.ui;
            icon.setBackground(ui2.round(ui2.paint.tint, 10.0f));
            linearLayoutRow.addView(icon, new LinearLayout.LayoutParams(this.ui.d(34.0f), this.ui.d(34.0f)));
            linearLayoutRow.addView(this.ui.space(12.0f));
        }
        LinearLayout linearLayoutColumn = this.ui.column();
        Ui ui3 = this.ui;
        linearLayoutColumn.addView(ui3.text(str2, 16.0f, ui3.paint.ink, true), this.ui.line(-2));
        if (!str3.isEmpty()) {
            linearLayoutColumn.addView(this.ui.space(4.0f));
            Ui ui4 = this.ui;
            linearLayoutColumn.addView(ui4.text(str3, 13.0f, ui4.paint.muted, false), this.ui.line(-2));
        }
        linearLayoutRow.addView(linearLayoutColumn, new LinearLayout.LayoutParams(0, -2, 1.0f));
        if (!z || z2) {
            Ui ui5 = this.ui;
            Ui.Icon icon2 = ui5.icon(z ? "check" : "next", ui5.paint.accent, 18.0f);
            icon2.setImportantForAccessibility(2);
            linearLayoutRow.addView(icon2, new LinearLayout.LayoutParams(this.ui.d(27.0f), this.ui.d(32.0f)));
        }
        Ui ui6 = this.ui;
        ui6.interactive(linearLayoutRow, z2 ? ui6.paint.tint : 0, 13.0f, runnable);
        linearLayoutRow.setSelected(z2);
        Ui ui7 = this.ui;
        StringBuilder sb = new StringBuilder();
        sb.append(str2);
        if (str3.isEmpty()) {
            str4 = "";
        } else {
            str4 = AppLanguage.text("，") + str3;
        }
        sb.append(str4);
        sb.append(z2 ? AppLanguage.text("，已选中") : "");
        ui7.a11yButton(linearLayoutRow, sb.toString());
        linearLayoutColumn.setImportantForAccessibility(4);
        return linearLayoutRow;
    }

    private CheckBox check(LinearLayout linearLayout, String str, boolean z) {
        CheckBox checkBox = new CheckBox(this.activity);
        checkBox.setText(str);
        checkBox.setTextSize(15.0f);
        checkBox.setTextColor(this.ui.paint.ink);
        checkBox.setMinHeight(this.ui.d(48.0f));
        checkBox.setButtonTintList(new ColorStateList(new int[][]{new int[]{android.R.attr.state_checked}, new int[0]}, new int[]{this.ui.paint.accent, this.ui.paint.muted}));
        checkBox.setChecked(z);
        linearLayout.addView(checkBox, this.ui.line(-2));
        return checkBox;
    }

    private void toggler(LinearLayout linearLayout, String str, boolean z, Consumer<Boolean> consumer) {
        Switch r1 = new Switch(this.activity);
        r1.setShowText(false);
        r1.setText(str);
        r1.setTextColor(this.ui.paint.ink);
        r1.setTextSize(15.0f);
        r1.setSwitchPadding(this.ui.d(10.0f));
        r1.setMinHeight(this.ui.d(49.0f));
        this.ui.padding(r1, 2.0f, 2.0f, 2.0f, 2.0f);
        r1.setChecked(z);
        r1.setThumbTintList(new ColorStateList(new int[][]{new int[]{android.R.attr.state_checked}, new int[0]}, new int[]{this.ui.paint.accent, this.ui.paint.muted}));
        r1.setTrackTintList(new ColorStateList(new int[][]{new int[]{android.R.attr.state_checked}, new int[0]}, new int[]{this.ui.paint.tint, this.ui.paint.separator}));
        r1.setOnCheckedChangeListener((CompoundButton.OnCheckedChangeListener) (callback019, callback119) -> Panels.lambda$toggler$83(consumer, callback019, callback119));
        linearLayout.addView(r1, this.ui.line(-2));
    }

    static /* synthetic */ void lambda$toggler$83(Consumer consumer, CompoundButton compoundButton, boolean z) {
        consumer.accept(Boolean.valueOf(z));
    }

    private SeekBar seek(int i, int i2, IntConsumer intConsumer) {
        SeekBar seekBar = new SeekBar(this.activity);
        seekBar.setMax(i);
        seekBar.setProgress(Math.max(0, Math.min(i, i2)));
        seekBar.setProgressTintList(ColorStateList.valueOf(this.ui.paint.accent));
        seekBar.setProgressBackgroundTintList(ColorStateList.valueOf(this.ui.paint.separator));
        seekBar.setThumbTintList(ColorStateList.valueOf(this.ui.paint.accent));
        seekBar.setOnSeekBarChangeListener(new AnonymousClass1(intConsumer));
        return seekBar;
    }

    /* JADX INFO: renamed from: com.opedread.Panels$1, reason: invalid class name */
    class AnonymousClass1 implements SeekBar.OnSeekBarChangeListener {
        final /* synthetic */ IntConsumer val$update;

        @Override // android.widget.SeekBar.OnSeekBarChangeListener
        public void onStartTrackingTouch(SeekBar seekBar) {
        }

        @Override // android.widget.SeekBar.OnSeekBarChangeListener
        public void onStopTrackingTouch(SeekBar seekBar) {
        }

        AnonymousClass1(IntConsumer intConsumer) {
            this.val$update = intConsumer;
        }

        @Override // android.widget.SeekBar.OnSeekBarChangeListener
        public void onProgressChanged(SeekBar seekBar, int i, boolean z) {
            if (z) {
                this.val$update.accept(i);
            }
        }
    }

    private void valueSlider(LinearLayout linearLayout, String str, int i, int i2, Format format, IntConsumer intConsumer) {
        valueSlider(linearLayout, str, i, i2, format, intConsumer, () -> Panels.lambda$valueSlider$84());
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
    private void valueSlider(LinearLayout linearLayout, String str, int i, int i2, Format format, IntConsumer intConsumer, Runnable runnable) {
        LinearLayout linearLayoutRow = this.ui.row();
        Ui ui = this.ui;
        TextView textViewText = ui.text(str, 15.0f, ui.paint.ink, true);
        TextView textViewText2 = this.ui.text(format.value(i2), 13.0f, this.ui.paint.muted, false);
        linearLayoutRow.addView(textViewText, new LinearLayout.LayoutParams(0, -2, 1.0f));
        linearLayoutRow.addView(textViewText2);
        this.ui.padding(linearLayoutRow, 2.0f, 4.0f, 2.0f, 0.0f);
        linearLayout.addView(linearLayoutRow, this.ui.line(-2));
        SeekBar seekBarSeek = seek(i, i2, intConsumer);
        seekBarSeek.setContentDescription(str);
        seekBarSeek.setOnSeekBarChangeListener(new AnonymousClass2(textViewText2, format, intConsumer, runnable));
        Ui ui2 = this.ui;
        linearLayout.addView(seekBarSeek, ui2.line(ui2.d(43.0f)));
    }

    /* JADX INFO: renamed from: com.opedread.Panels$2, reason: invalid class name */
    class AnonymousClass2 implements SeekBar.OnSeekBarChangeListener {
        boolean streaming;
        final /* synthetic */ Runnable val$commit;
        final /* synthetic */ TextView val$current;
        final /* synthetic */ Format val$display;
        final /* synthetic */ IntConsumer val$update;

        AnonymousClass2(TextView textView, Format format, IntConsumer intConsumer, Runnable runnable) {
            this.val$current = textView;
            this.val$display = format;
            this.val$update = intConsumer;
            this.val$commit = runnable;
        }

        @Override // android.widget.SeekBar.OnSeekBarChangeListener
        public void onProgressChanged(SeekBar seekBar, int i, boolean z) {
            this.val$current.setText(this.val$display.value(i));
            if (z) {
                this.val$update.accept(i);
                if (this.streaming) {
                    return;
                }
                this.val$commit.run();
            }
        }

        @Override // android.widget.SeekBar.OnSeekBarChangeListener
        public void onStartTrackingTouch(SeekBar seekBar) {
            this.streaming = true;
        }

        @Override // android.widget.SeekBar.OnSeekBarChangeListener
        public void onStopTrackingTouch(SeekBar seekBar) {
            this.streaming = false;
            this.val$commit.run();
        }
    }

    private EditText field(String str, int i) {
        EditText editText = new EditText(this.activity);
        editText.setSingleLine(true);
        editText.setTextSize(15.0f);
        editText.setInputType(i);
        editText.setTextColor(this.ui.paint.ink);
        editText.setHintTextColor(this.ui.paint.muted);
        editText.setHint(str);
        Ui ui = this.ui;
        editText.setBackground(ui.round(ui.paint.canvas, 13.0f));
        this.ui.padding(editText, 12.0f, 11.0f, 12.0f, 11.0f);
        return editText;
    }

    private void searchOptions(Sheet sheet, List<Synthesis.Choice> list, String str, String str2, Consumer<String> consumer) {
        EditText editTextField = field(str2, 1);
        sheet.body.addView(editTextField, this.ui.line(-2));
        sheet.body.addView(this.ui.space(5.0f));
        editTextField.addTextChangedListener(new AnonymousClass3(list, optionList(sheet, list, str, (Consumer) (callback077) -> Panels.lambda$searchOptions$85(sheet, consumer, (String) callback077))));
    }

    static /* synthetic */ void lambda$searchOptions$85(Sheet sheet, Consumer consumer, String str) {
        sheet.dialog.dismiss();
        consumer.accept(str);
    }

    /* JADX INFO: renamed from: com.opedread.Panels$3, reason: invalid class name */
    class AnonymousClass3 implements TextWatcher {
        final /* synthetic */ ListView val$entries;
        final List<Synthesis.Choice> val$values;

        @Override // android.text.TextWatcher
        public void afterTextChanged(Editable editable) {
        }

        @Override // android.text.TextWatcher
        public void beforeTextChanged(CharSequence charSequence, int i, int i2, int i3) {
        }

        AnonymousClass3(List list, ListView listView) {
            this.val$values = list;
            this.val$entries = listView;
        }

        @Override // android.text.TextWatcher
        public void onTextChanged(CharSequence charSequence, int i, int i2, int i3) {
            String strTrim = charSequence.toString().toLowerCase(Locale.ROOT).trim();
            ArrayList arrayList = new ArrayList();
            for (Synthesis.Choice choice : this.val$values) {
                if (choice.name.toLowerCase(Locale.ROOT).contains(strTrim) || choice.value.toLowerCase(Locale.ROOT).contains(strTrim)) {
                    arrayList.add(choice);
                }
            }
            OptionAdapter optionAdapter = (OptionAdapter) this.val$entries.getAdapter();
            optionAdapter.values = arrayList;
            optionAdapter.notifyDataSetChanged();
            this.val$entries.setSelection(0);
        }
    }

    private ListView optionList(Sheet sheet, List<Synthesis.Choice> list, String str, Consumer<String> consumer) {
        ListView listView = new ListView(this.activity);
        listView.setDivider(null);
        listView.setSelector(new ColorDrawable(0));
        listView.setNestedScrollingEnabled(true);
        listView.setAdapter((ListAdapter) new OptionAdapter(list, str, consumer));
        sheet.body.addView(listView, this.ui.line(Math.min(Math.round(this.activity.getResources().getDisplayMetrics().heightPixels * 0.42f), Math.max(this.ui.d(54.0f), list.size() * this.ui.d(54.0f)))));
        return listView;
    }

    /* JADX INFO: Access modifiers changed from: private */
    final class OptionAdapter extends BaseAdapter {
        private final Consumer<String> choose;
        private final String selected;
        List<Synthesis.Choice> values;

        @Override // android.widget.Adapter
        public long getItemId(int i) {
            return i;
        }

        OptionAdapter(List<Synthesis.Choice> list, String str, Consumer<String> consumer) {
            this.values = list;
            this.selected = str;
            this.choose = consumer;
        }

        @Override // android.widget.Adapter
        public int getCount() {
            return this.values.size();
        }

        @Override // android.widget.Adapter
        public Synthesis.Choice getItem(int i) {
            return this.values.get(i);
        }

        @Override // android.widget.Adapter
        public View getView(int i, View view, ViewGroup viewGroup) {
            Synthesis.Choice item = getItem(i);
            return Panels.access$000(Panels.this, null, item.name, "", true, this.selected.equals(item.value), new Panels$OptionAdapter$$ExternalSyntheticLambda0(this, item));
        }

        /* JADX INFO: renamed from: lambda$getView$0$com-opedread-Panels$OptionAdapter, reason: not valid java name */
        /* synthetic */ void m131lambda$getView$0$comopedreadPanels$OptionAdapter(Synthesis.Choice choice) {
            this.choose.accept(choice.value);
        }
    }
}
