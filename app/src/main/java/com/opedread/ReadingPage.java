package com.opedread;

import android.os.Build;
import android.text.Layout;
import android.text.SpannableString;
import android.text.StaticLayout;
import android.text.TextDirectionHeuristics;
import android.text.TextPaint;
import android.text.style.AbsoluteSizeSpan;
import android.text.style.StyleSpan;
import java.util.HashMap;
import java.util.Map;

/* JADX INFO: loaded from: classes.dex */
final class ReadingPage {
    final CharSequence content;
    final int end;
    final int start;

    ReadingPage(int i, int i2, CharSequence charSequence) {
        this.start = i;
        this.end = i2;
        this.content = charSequence;
    }

    static final class Paginator {
        private final BookStore.Book book;
        private final int height;
        private final float lineGap;
        private final TextPaint paint;
        private final boolean rtl;
        private final String text;
        private final int width;
        private final Map<Integer, Integer> previous = new HashMap();
        private final Map<Integer, Integer> stopAt = new HashMap();

        Paginator(BookStore.Book book, String str, TextPaint textPaint, int i, int i2, float f, boolean z) {
            this.book = book;
            this.text = str;
            this.paint = new TextPaint(textPaint);
            this.width = Math.max(1, i);
            this.height = Math.max(1, i2);
            this.lineGap = f;
            this.rtl = z;
        }

        ReadingPage page(int i) {
            int iMax = Math.max(0, Math.min(i, this.text.length()));
            if (iMax == this.text.length()) {
                iMax = previousStart(iMax);
            }
            while (true) {
                int i2 = iMax + 1;
                if (i2 >= this.text.length() || this.text.charAt(iMax) != '\n') {
                    break;
                }
                iMax = i2;
            }
            if (iMax > 0 && Character.isLowSurrogate(this.text.charAt(iMax))) {
                iMax--;
            }
            int iChapterAt = this.book.chapterAt(iMax);
            int i3 = iChapterAt + 1;
            int length = i3 < this.book.chapters.size() ? this.book.chapters.get(i3).start : this.text.length();
            int iMin = Math.min(length, Math.min(this.stopAt.getOrDefault(Integer.valueOf(iMax), Integer.valueOf(length)).intValue(), iMax + 9000));
            if (iMin < this.text.length() && iMin > iMax + 1 && Character.isLowSurrogate(this.text.charAt(iMin))) {
                iMin--;
            }
            StaticLayout staticLayoutLayout = layout(style(iMax, iMin, iChapterAt));
            int lineCount = staticLayoutLayout.getLineCount();
            int i4 = 0;
            for (int i5 = 0; i5 < lineCount && staticLayoutLayout.getLineBottom(i5) <= this.height; i5++) {
                i4++;
            }
            int iMin2 = Math.min(iMin, staticLayoutLayout.getLineEnd(Math.max(0, i4 - 1)) + iMax);
            if (iMin2 <= iMax) {
                iMin2 = Math.min(iMin, Character.charCount(this.text.codePointAt(iMax)) + iMax);
            }
            if (iMin2 < this.text.length() && Character.isLowSurrogate(this.text.charAt(iMin2))) {
                iMin2--;
            }
            if (iMin2 <= iMax) {
                iMin2 = Math.min(this.text.length(), Character.charCount(this.text.codePointAt(iMax)) + iMax);
            }
            while (iMin2 < length && this.text.charAt(iMin2) == '\n') {
                iMin2++;
            }
            if (this.previous.size() > 1800) {
                this.previous.clear();
                this.stopAt.clear();
            }
            this.previous.put(Integer.valueOf(iMin2), Integer.valueOf(iMax));
            return new ReadingPage(iMax, iMin2, style(iMax, displayEnd(iMax, iMin2), iChapterAt));
        }

        int previousStart(int i) {
            Integer num = this.previous.get(Integer.valueOf(i));
            if (num != null) {
                return num.intValue();
            }
            if (i <= 0) {
                return 0;
            }
            int iChapterAt = this.book.chapterAt(i - 1);
            int iMax = Math.max(this.book.chapters.get(iChapterAt).start, i - 6500);
            if (iMax > 0 && Character.isLowSurrogate(this.text.charAt(iMax))) {
                iMax--;
            }
            StaticLayout staticLayoutLayout = layout(style(iMax, displayEnd(iMax, i), iChapterAt));
            int lineCount = staticLayoutLayout.getLineCount() - 1;
            int lineBottom = staticLayoutLayout.getLineBottom(lineCount);
            while (lineCount > 0 && lineBottom - staticLayoutLayout.getLineTop(lineCount - 1) <= this.height) {
                lineCount--;
            }
            int lineStart = staticLayoutLayout.getLineStart(lineCount) + iMax;
            while (lineStart < i && this.text.charAt(lineStart) == '\n') {
                lineStart++;
            }
            if (lineStart == i) {
                return iMax;
            }
            this.stopAt.put(Integer.valueOf(lineStart), Integer.valueOf(i));
            return lineStart;
        }

        private StaticLayout layout(CharSequence charSequence) {
            StaticLayout.Builder hyphenationFrequency = StaticLayout.Builder.obtain(charSequence, 0, charSequence.length(), this.paint, this.width).setIncludePad(false).setAlignment(Layout.Alignment.ALIGN_NORMAL).setTextDirection(this.rtl ? TextDirectionHeuristics.FIRSTSTRONG_RTL : TextDirectionHeuristics.FIRSTSTRONG_LTR).setLineSpacing(this.lineGap, 1.0f).setBreakStrategy(0).setHyphenationFrequency(0);
            if (Build.VERSION.SDK_INT >= 28) {
                hyphenationFrequency.setUseLineSpacingFromFallbacks(true);
            }
            return hyphenationFrequency.build();
        }

        private int displayEnd(int i, int i2) {
            while (i2 > i) {
                int i3 = i2 - 1;
                if (this.text.charAt(i3) != '\n' && this.text.charAt(i3) != '\r') {
                    break;
                }
                i2--;
            }
            return i2;
        }

        private CharSequence style(int i, int i2, int i3) {
            String strSubstring = this.text.substring(i, i2);
            TextTools.Chapter chapter = this.book.chapters.get(i3);
            if (chapter.start == i && !chapter.title.equals("正文") && !chapter.title.equals("卷首") && !strSubstring.isEmpty()) {
                int iIndexOf = strSubstring.indexOf(10);
                if (iIndexOf < 0) {
                    iIndexOf = strSubstring.length();
                }
                if (iIndexOf != 0) {
                    SpannableString spannableString = new SpannableString(strSubstring);
                    spannableString.setSpan(new AbsoluteSizeSpan((int) (this.paint.getTextSize() * 1.32f)), 0, iIndexOf, 33);
                    spannableString.setSpan(new StyleSpan(1), 0, iIndexOf, 33);
                    return spannableString;
                }
            }
            return strSubstring;
        }
    }
}
