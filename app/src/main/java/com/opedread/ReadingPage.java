package com.opedread;

import android.graphics.text.LineBreaker;
import android.os.Build;
import android.text.Layout;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.StaticLayout;
import android.text.TextDirectionHeuristics;
import android.text.TextPaint;
import android.text.style.AbsoluteSizeSpan;
import android.text.style.AlignmentSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import java.util.HashMap;
import java.util.Map;
import java.util.NavigableMap;

final class ReadingPage {
    final CharSequence content;
    final int end;
    final int start;

    ReadingPage(int start, int end, CharSequence charSequence) {
        this.start = start;
        this.end = end;
        this.content = charSequence;
    }

    static int breakStrategy() {
        return Build.VERSION.SDK_INT >= 29
                ? LineBreaker.BREAK_STRATEGY_SIMPLE : Layout.BREAK_STRATEGY_SIMPLE;
    }

    IllustrationSpan[] illustrations() {
        if (content instanceof Spanned) {
            Spanned styled = (Spanned) content;
            IllustrationSpan[] spans = styled.getSpans(0, content.length(), IllustrationSpan.class);
            // Replacing a fitted span can change Android's insertion order.
            java.util.Arrays.sort(spans, java.util.Comparator.comparingInt(styled::getSpanStart));
            return spans;
        }
        return new IllustrationSpan[0];
    }

    static final class Paginator {
        private final BookStore.Book book;
        private final NavigableMap<Integer, Illustration> pictures;
        private final int height;
        private final float lineGap;
        private final TextPaint paint;
        private final boolean rtl;
        private final String text;
        private final int width;
        private final Map<Integer, Integer> previous = new HashMap();
        private final Map<Integer, Integer> stopAt = new HashMap();

        Paginator(BookStore.Reading reading, TextPaint textPaint, int width, int height, float lineGap, boolean rtl) {
            this.book = reading.book;
            this.text = reading.text;
            this.pictures = reading.pictures;
            this.paint = new TextPaint();
            this.paint.set(textPaint);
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
            CharSequence styled = style(pageStart, layoutLimit, chapterIndex);
            StaticLayout measured = fitLastFigure(pageStart, styled, layout(styled));
            int visible = visibleLines(measured);
            int lastVisibleOffset = Math.min(layoutLimit, measured.getLineEnd(Math.max(0, visible - 1)) + pageStart);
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
            // Move a figure with its caption if the pair fits on a fresh page.
            Map.Entry<Integer, Illustration> last = pictures.lowerEntry(lastVisibleOffset);
            if (last != null && last.getKey() > pageStart && last.getValue().captionLength > 0) {
                int pictureStart = last.getKey();
                int captionEnd = pictureStart + 2 + last.getValue().captionLength;
                if (lastVisibleOffset < captionEnd && captionEnd <= length
                        && layout(style(pictureStart, captionEnd, chapterIndex)).getHeight() <= height) {
                    lastVisibleOffset = pictureStart;
                }
            }
            if (this.previous.size() > 1800) {
                this.previous.clear();
                this.stopAt.clear();
            }
            this.previous.put(Integer.valueOf(lastVisibleOffset), Integer.valueOf(pageStart));
            int end = displayEnd(pageStart, lastVisibleOffset) - pageStart;
            return new ReadingPage(pageStart, lastVisibleOffset, styled.subSequence(0, end));
        }

        private int visibleLines(StaticLayout measured) {
            int lines = 0;
            while (lines < measured.getLineCount() && measured.getLineBottom(lines) <= height) {
                lines++;
            }
            return lines;
        }

        // If an illustration or its caption just crosses the bottom margin,
        // modestly scale the whole image. Never squeeze a plate into a sliver.
        private StaticLayout fitLastFigure(int start, CharSequence styled, StaticLayout measured) {
            if (pictures.isEmpty() || !(styled instanceof SpannableString) || measured.getHeight() <= height) {
                return measured;
            }
            int overflow = measured.getLineStart(visibleLines(measured));
            Map.Entry<Integer, Illustration> entry = pictures.floorEntry(start + overflow);
            if (entry == null || entry.getKey() < start) {
                return measured;
            }
            Illustration picture = entry.getValue();
            int offset = entry.getKey() - start;
            int end = offset + (picture.captionLength > 0 ? 2 + picture.captionLength : 1);
            if (picture.placement != Illustration.Placement.BLOCK || overflow >= end || end > styled.length()) {
                return measured;
            }
            SpannableString page = (SpannableString) styled;
            IllustrationSpan[] spans = page.getSpans(offset, offset + 1, IllustrationSpan.class);
            if (spans.length != 1) {
                return measured;
            }
            IllustrationSpan original = spans[0];
            int bottom = measured.getLineBottom(measured.getLineForOffset(end - 1));
            int target = original.imageHeight - (bottom - height) - 2;
            if (target < original.imageHeight * 0.62f || target < paint.getTextSize() * 2) {
                return measured;
            }
            IllustrationSpan fitted = new IllustrationSpan(picture, paint, width, height, lineGap, false, target);
            page.removeSpan(original);
            page.setSpan(fitted, offset, offset + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            return layout(page);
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
            StaticLayout.Builder builder = StaticLayout.Builder.obtain(charSequence, 0, charSequence.length(), paint, width)
                    .setIncludePad(false)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setTextDirection(rtl ? TextDirectionHeuristics.FIRSTSTRONG_RTL : TextDirectionHeuristics.FIRSTSTRONG_LTR)
                    .setLineSpacing(lineGap, 1.0f)
                    .setBreakStrategy(breakStrategy())
                    .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE);
            if (Build.VERSION.SDK_INT >= 28) {
                builder.setUseLineSpacingFromFallbacks(true);
            }
            return builder.build();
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

        private CharSequence style(int start, int end, int chapterIndex) {
            String content = text.substring(start, end);
            TextTools.Chapter chapter = book.chapters.get(chapterIndex);
            boolean hasHeading = chapter.start == start && !chapter.title.equals("正文")
                    && !chapter.title.equals("卷首") && !content.isEmpty() && !pictures.containsKey(start);
            NavigableMap<Integer, Illustration> onPage = pictures.subMap(start, true, end, false);
            if (!hasHeading && onPage.isEmpty()) {
                return content;
            }
            // Whitespace in the narration text becomes a non-breaking object
            // only for display. Neither the book nor the speech offsets change.
            if (!onPage.isEmpty()) {
                char[] characters = content.toCharArray();
                for (Map.Entry<Integer, Illustration> entry : onPage.entrySet()) {
                    if (entry.getValue().placement != Illustration.Placement.INITIAL) {
                        characters[entry.getKey() - start] = '\uFFFC';
                    }
                }
                content = new String(characters);
            }
            SpannableString styled = new SpannableString(content);
            if (hasHeading) {
                int newline = content.indexOf('\n');
                int titleEnd = newline == -1 ? content.length() : newline;
                if (titleEnd > 0) {
                    styled.setSpan(new AbsoluteSizeSpan((int) (paint.getTextSize() * 1.32f)), 0,
                            titleEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    styled.setSpan(new StyleSpan(android.graphics.Typeface.BOLD), 0,
                            titleEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
            }
            int chapterEnd = chapterIndex + 1 < book.chapters.size()
                    ? book.chapters.get(chapterIndex + 1).start : text.length();
            for (Map.Entry<Integer, Illustration> entry : onPage.entrySet()) {
                int offset = entry.getKey() - start;
                Illustration picture = entry.getValue();
                if (offset + picture.length() > styled.length()) {
                    continue;
                }
                boolean standalone = entry.getKey() == chapter.start
                        && displayEnd(chapter.start, chapterEnd) == chapter.start + 1;
                IllustrationSpan span = new IllustrationSpan(picture, paint, width, height, lineGap, standalone);
                styled.setSpan(span, offset, offset + picture.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                if (picture.captionLength > 0 && offset + 2 < styled.length()) {
                    int captionStart = offset + 2;
                    int captionEnd = Math.min(styled.length(), captionStart + picture.captionLength);
                    styled.setSpan(new RelativeSizeSpan(0.83f), captionStart, captionEnd,
                            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    styled.setSpan(new AlignmentSpan.Standard(Layout.Alignment.ALIGN_CENTER),
                            captionStart, captionEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
            }
            return styled;
        }
    }
}
