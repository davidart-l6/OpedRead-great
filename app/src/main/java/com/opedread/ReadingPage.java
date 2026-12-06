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

final class ReadingPage {
    final CharSequence content;
    final int end;
    final int start;

    ReadingPage(int start, int end, CharSequence charSequence) {
        this.start = start;
        this.end = end;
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

        Paginator(BookStore.Book book, String text, TextPaint textPaint, int width, int height, float lineGap, boolean rtl) {
            this.book = book;
            this.text = text;
            this.paint = new TextPaint(textPaint);
            this.width = Math.max(1, width);
            this.height = Math.max(1, height);
            this.lineGap = lineGap;
            this.rtl = rtl;
        }

        ReadingPage page(int requestedOffset) {
            int pageStart = Math.max(0, Math.min(requestedOffset, this.text.length()));
            if (pageStart == this.text.length()) {
                pageStart = previousStart(pageStart);
            }
            while (true) {
                int pageEnd = pageStart + 1;
                if (pageEnd >= this.text.length() || this.text.charAt(pageStart) != '\n') {
                    break;
                }
                pageStart = pageEnd;
            }
            if (pageStart > 0 && Character.isLowSurrogate(this.text.charAt(pageStart))) {
                pageStart--;
            }
            int chapterIndex = this.book.chapterAt(pageStart);
            int nextChapterIndex = chapterIndex + 1;
            int length = nextChapterIndex < this.book.chapters.size() ? this.book.chapters.get(nextChapterIndex).start : this.text.length();
            int layoutLimit = Math.min(length, Math.min(this.stopAt.getOrDefault(Integer.valueOf(pageStart), Integer.valueOf(length)).intValue(), pageStart + 9000));
            if (layoutLimit < this.text.length() && layoutLimit > pageStart + 1 && Character.isLowSurrogate(this.text.charAt(layoutLimit))) {
                layoutLimit--;
            }
            StaticLayout staticLayoutLayout = layout(style(pageStart, layoutLimit, chapterIndex));
            int lineCount = staticLayoutLayout.getLineCount();
            int visibleLines = 0;
            for (int contentHeight = 0; contentHeight < lineCount && staticLayoutLayout.getLineBottom(contentHeight) <= this.height; contentHeight++) {
                visibleLines++;
            }
            int lastVisibleOffset = Math.min(layoutLimit, staticLayoutLayout.getLineEnd(Math.max(0, visibleLines - 1)) + pageStart);
            if (lastVisibleOffset <= pageStart) {
                lastVisibleOffset = Math.min(layoutLimit, Character.charCount(this.text.codePointAt(pageStart)) + pageStart);
            }
            if (lastVisibleOffset < this.text.length() && Character.isLowSurrogate(this.text.charAt(lastVisibleOffset))) {
                lastVisibleOffset--;
            }
            if (lastVisibleOffset <= pageStart) {
                lastVisibleOffset = Math.min(this.text.length(), Character.charCount(this.text.codePointAt(pageStart)) + pageStart);
            }
            while (lastVisibleOffset < length && this.text.charAt(lastVisibleOffset) == '\n') {
                lastVisibleOffset++;
            }
            if (this.previous.size() > 1800) {
                this.previous.clear();
                this.stopAt.clear();
            }
            this.previous.put(Integer.valueOf(lastVisibleOffset), Integer.valueOf(pageStart));
            return new ReadingPage(pageStart, lastVisibleOffset, style(pageStart, displayEnd(pageStart, lastVisibleOffset), chapterIndex));
        }

        int previousStart(int currentPageStart) {
            Integer num = this.previous.get(Integer.valueOf(currentPageStart));
            if (num != null) {
                return num.intValue();
            }
            if (currentPageStart <= 0) {
                return 0;
            }
            int chapterIndex = this.book.chapterAt(currentPageStart - 1);
            int searchStart = Math.max(this.book.chapters.get(chapterIndex).start, currentPageStart - 6500);
            if (searchStart > 0 && Character.isLowSurrogate(this.text.charAt(searchStart))) {
                searchStart--;
            }
            StaticLayout staticLayoutLayout = layout(style(searchStart, displayEnd(searchStart, currentPageStart), chapterIndex));
            int lineCount = staticLayoutLayout.getLineCount() - 1;
            int lineBottom = staticLayoutLayout.getLineBottom(lineCount);
            while (lineCount > 0 && lineBottom - staticLayoutLayout.getLineTop(lineCount - 1) <= this.height) {
                lineCount--;
            }
            int lineStart = staticLayoutLayout.getLineStart(lineCount) + searchStart;
            while (lineStart < currentPageStart && this.text.charAt(lineStart) == '\n') {
                lineStart++;
            }
            if (lineStart == currentPageStart) {
                return searchStart;
            }
            this.stopAt.put(Integer.valueOf(lineStart), Integer.valueOf(currentPageStart));
            return lineStart;
        }

        private StaticLayout layout(CharSequence charSequence) {
            StaticLayout.Builder hyphenationFrequency = StaticLayout.Builder.obtain(charSequence, 0, charSequence.length(), this.paint, this.width).setIncludePad(false).setAlignment(Layout.Alignment.ALIGN_NORMAL).setTextDirection(this.rtl ? TextDirectionHeuristics.FIRSTSTRONG_RTL : TextDirectionHeuristics.FIRSTSTRONG_LTR).setLineSpacing(this.lineGap, 1.0f).setBreakStrategy(0).setHyphenationFrequency(0);
            if (Build.VERSION.SDK_INT >= 28) {
                hyphenationFrequency.setUseLineSpacingFromFallbacks(true);
            }
            return hyphenationFrequency.build();
        }

        private int displayEnd(int pageStart, int pageEnd) {
            while (pageEnd > pageStart) {
                int lastCharacter = pageEnd - 1;
                if (this.text.charAt(lastCharacter) != '\n' && this.text.charAt(lastCharacter) != '\r') {
                    break;
                }
                pageEnd--;
            }
            return pageEnd;
        }

        private CharSequence style(int pageStart, int pageEnd, int chapterIndex) {
            String pageText = this.text.substring(pageStart, pageEnd);
            TextTools.Chapter chapter = this.book.chapters.get(chapterIndex);
            if (chapter.start == pageStart && !chapter.title.equals("正文") && !chapter.title.equals("卷首") && !pageText.isEmpty()) {
                int titleLineEnd = pageText.indexOf(10);
                if (titleLineEnd < 0) {
                    titleLineEnd = pageText.length();
                }
                if (titleLineEnd != 0) {
                    SpannableString spannableString = new SpannableString(pageText);
                    spannableString.setSpan(new AbsoluteSizeSpan((int) (this.paint.getTextSize() * 1.32f)), 0, titleLineEnd, 33);
                    spannableString.setSpan(new StyleSpan(1), 0, titleLineEnd, 33);
                    return spannableString;
                }
            }
            return pageText;
        }
    }
}
