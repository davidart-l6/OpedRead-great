package com.opedread;

import java.text.BreakIterator;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

final class NarrationText {
    private static final Set<String> ABBREVIATIONS = new HashSet<>(Arrays.asList(
            "mr", "mrs", "ms", "dr", "prof", "st", "sr", "jr", "vs", "etc", "no",
            "mme", "mlle", "m", "dra", "srta", "sra", "ud", "pág", "av", "fig", "z.b", "bzw", "d.h", "bspw"));
    private static final String CLOSERS = "\"'”’»）)]}」』》】〉";
    private final BookStore.Book book;
    private final boolean cjk;
    private final Locale locale;
    private int offset;
    private boolean opening = true;
    private final String text;

    enum Break {
        WORD(85, 1.0f),
        COMMA(155, 1.0f),
        CLAUSE(220, 1.0f),
        SENTENCE(255, 1.0f),
        QUESTION(305, 0.985f),
        EMPHASIS(275, 1.018f),
        ELLIPSIS(510, 0.965f),
        PARAGRAPH(435, 1.0f),
        CHAPTER(590, 1.0f);

        final float pace;
        final int pauseMs;

        Break(int pauseMs, float pace) {
            this.pauseMs = pauseMs;
            this.pace = pace;
        }
    }

    static final class Section {
        final Synthesis.Chunk chunk;
        final int pauseMs;
        final Break tone;

        Section(int start, int end, String words, Break tone, int pauseMs) {
            this.chunk = new Synthesis.Chunk(start, end, words);
            this.tone = tone;
            this.pauseMs = pauseMs;
        }

        float speed(float requestedSpeed) {
            return Math.max(0.5f, Math.min(1.8f, requestedSpeed * this.tone.pace));
        }
    }

    NarrationText(String text, BookStore.Book book, int i, String languageTag) {
        boolean z = true;
        this.text = text;
        this.book = book;
        this.offset = Math.max(0, Math.min(text.length(), i));
        Locale localeForLanguageTag = Locale.forLanguageTag(languageTag);
        this.locale = localeForLanguageTag;
        if (!"zh".equals(localeForLanguageTag.getLanguage()) && !"ja".equals(localeForLanguageTag.getLanguage()) && !"ko".equals(localeForLanguageTag.getLanguage())) {
            z = false;
        }
        this.cjk = z;
    }

    void skipThrough(int endOffset) {
        this.offset = endOffset;
        this.opening = false;
    }

    Section next() {
        int sectionStart;
        while (this.offset < this.text.length() && (sectionStart = skipSpace(this.offset, this.text.length())) != this.text.length()) {
            if (sectionStart > 0 && Character.isLowSurrogate(this.text.charAt(sectionStart))) {
                sectionStart--;
            }
            int chapterIndex = this.book.chapterAt(sectionStart);
            int nextChapterIndex = chapterIndex + 1;
            Section section = section(sectionStart, nextChapterIndex < this.book.chapters.size() ? this.book.chapters.get(nextChapterIndex).start : this.text.length(), this.book.chapters.get(chapterIndex));
            this.offset = section.chunk.end;
            if (section.chunk.words.codePoints().anyMatch(Character::isLetterOrDigit)) {
                this.opening = false;
                return section;
            }
        }
        return null;
    }

    private Section section(int start, int limit, TextTools.Chapter chapter) {
        int lineEnd = text.indexOf('\n', start);
        if (chapter.start == start && !chapter.title.equals("正文") && !chapter.title.equals("卷首")
                && lineEnd > start && lineEnd < limit && lineEnd - start <= 70) {
            String heading = text.substring(start, lineEnd).trim();
            if (terminalAt(endOfSpeech(start, lineEnd) - 1) == Break.WORD) {
                heading += cjk ? "。" : ".";
            }
            return new Section(start, lineEnd, heading, Break.CHAPTER, Break.CHAPTER.pauseMs);
        }

        int targetLength = cjk ? (opening ? 22 : 46) : (opening ? 58 : 122);
        int maxLength = cjk ? (opening ? 47 : 70) : (opening ? 118 : 186);
        int hardEnd = Math.min(limit, start + maxLength);
        if (hardEnd < text.length() && Character.isLowSurrogate(text.charAt(hardEnd))) {
            hardEnd--;
        }
        Break boundaryTone = Break.WORD;
        int end = -1;
        int clauseBoundary = -1;
        for (int cursor = start; cursor < hardEnd; cursor++) {
            if (text.charAt(cursor) == '\n' && cursor > start) {
                boundaryTone = terminalAt(endOfSpeech(start, cursor) - 1);
                end = cursor;
                break;
            }
            Break punctuation = terminalAt(cursor);
            if (punctuation == Break.COMMA || punctuation == Break.CLAUSE) {
                int distance = cursor - start;
                if (distance >= (cjk ? 7 : 16) && distance <= targetLength + (cjk ? 8 : 18)) {
                    clauseBoundary = cursor + 1;
                }
            } else if (punctuation != Break.WORD) {
                end = punctuationEnd(cursor, hardEnd);
                if (opening && clauseBoundary > start && end - start > targetLength + (cjk ? 8 : 22)) {
                    end = clauseBoundary;
                    boundaryTone = terminalAt(end - 1);
                } else {
                    boundaryTone = strongest(cursor, end);
                }
                break;
            }
        }
        if (end <= start) {
            if (hardEnd == limit) {
                boundaryTone = terminalAt(endOfSpeech(start, hardEnd) - 1);
            } else if (clauseBoundary > start) {
                boundaryTone = terminalAt(clauseBoundary - 1);
            } else {
                hardEnd = safeWordBreak(start, hardEnd, targetLength);
            }
            end = hardEnd;
        }

        int pauseMs = pauseAfter(end, limit, boundaryTone.pauseMs);
        return new Section(start, end, text.substring(start, end).trim(), boundaryTone, pauseMs);
    }

    private int pauseAfter(int sectionEnd, int chapterEnd, int basePauseMs) {
        int nextWord = skipSpace(sectionEnd, chapterEnd);
        if (nextWord == chapterEnd) {
            return chapterEnd < text.length() ? Math.max(basePauseMs, Break.CHAPTER.pauseMs) : basePauseMs;
        }
        int lineBreaks = 0;
        for (int index = sectionEnd; index < nextWord; index++) {
            if (text.charAt(index) == '\n') {
                lineBreaks++;
            }
        }
        if (lineBreaks >= 2) {
            return Math.max(basePauseMs, Break.PARAGRAPH.pauseMs);
        }
        return lineBreaks == 1 ? Math.max(basePauseMs, Break.CLAUSE.pauseMs) : basePauseMs;
    }

    private int safeWordBreak(int start, int limit, int preferredLength) {
        String passage = this.text.substring(start, limit);
        BreakIterator characterInstance = this.cjk ? BreakIterator.getCharacterInstance(this.locale) : BreakIterator.getWordInstance(this.locale);
        characterInstance.setText(passage);
        int preferredEnd = Math.min(passage.length(), preferredLength);
        int precedingBoundary = characterInstance.preceding(Math.min(passage.length(), preferredEnd + 1));
        if (precedingBoundary >= Math.min(preferredEnd, this.cjk ? 7 : 18)) {
            return start + precedingBoundary;
        }
        int followingBoundary = characterInstance.following(Math.min(passage.length() - 1, preferredEnd));
        return followingBoundary > 0 ? start + followingBoundary : limit;
    }

    private Break terminalAt(int offset) {
        int followingDigit;
        if (offset < 0) {
            return Break.WORD;
        }
        char cCharAt = this.text.charAt(offset);
        if ("？?؟".indexOf(cCharAt) >= 0) {
            return Break.QUESTION;
        }
        if ("！!".indexOf(cCharAt) >= 0) {
            return Break.EMPHASIS;
        }
        if (cCharAt == 8230) {
            return Break.ELLIPSIS;
        }
        if ("。｡।॥".indexOf(cCharAt) >= 0) {
            return Break.SENTENCE;
        }
        if (cCharAt == '.') {
            int afterEllipsis = offset + 2;
            if ((afterEllipsis < this.text.length() && this.text.charAt(offset + 1) == '.' && this.text.charAt(afterEllipsis) == '.') || (offset >= 2 && this.text.charAt(offset - 1) == '.' && this.text.charAt(offset - 2) == '.')) {
                return Break.ELLIPSIS;
            }
            int followingCharacter = offset + 1;
            if ((followingCharacter >= this.text.length() || space(this.text.charAt(followingCharacter)) || CLOSERS.indexOf(this.text.charAt(followingCharacter)) >= 0) && !abbreviation(offset)) {
                return Break.SENTENCE;
            }
            return Break.WORD;
        }
        if (cCharAt == ',' && offset > 0 && (followingDigit = offset + 1) < this.text.length() && Character.isDigit(this.text.charAt(offset - 1)) && Character.isDigit(this.text.charAt(followingDigit))) {
            return Break.WORD;
        }
        if (",，、،".indexOf(cCharAt) >= 0) {
            return Break.COMMA;
        }
        return ";；:：—".indexOf(cCharAt) >= 0 ? Break.CLAUSE : Break.WORD;
    }

    private boolean abbreviation(int periodOffset) {
        int wordStart = periodOffset;
        while (wordStart > 0 && periodOffset - wordStart < 6) {
            char cCharAt = this.text.charAt(wordStart - 1);
            if ((cCharAt >= 128 || !Character.isLetter(cCharAt)) && cCharAt != '.') {
                break;
            }
            wordStart--;
        }
        if (wordStart == periodOffset) {
            return false;
        }
        String word = this.text.substring(wordStart, periodOffset);
        return ABBREVIATIONS.contains(word.toLowerCase(Locale.ROOT)) || word.matches("[A-Z](\\.[A-Z])*");
    }

    private int punctuationEnd(int offset, int limit) {
        while (true) {
            offset++;
            if (offset >= limit || (".…。｡!?！？؟".indexOf(this.text.charAt(offset)) < 0 && CLOSERS.indexOf(this.text.charAt(offset)) < 0)) {
                break;
            }
        }
        return offset;
    }

    private Break strongest(int start, int limit) {
        Break breakTerminalAt = terminalAt(start);
        while (true) {
            start++;
            if (start >= limit) {
                return breakTerminalAt;
            }
            Break breakTerminalAt2 = terminalAt(start);
            if (breakTerminalAt2 == Break.QUESTION || (breakTerminalAt2 == Break.EMPHASIS && breakTerminalAt != Break.QUESTION)) {
                breakTerminalAt = breakTerminalAt2;
            }
        }
    }

    private int endOfSpeech(int start, int end) {
        while (end > start) {
            int lastCharacter = end - 1;
            if (!space(this.text.charAt(lastCharacter)) && CLOSERS.indexOf(this.text.charAt(lastCharacter)) < 0) {
                break;
            }
            end--;
        }
        return end;
    }

    private int skipSpace(int offset, int limit) {
        while (offset < limit && space(this.text.charAt(offset))) {
            offset++;
        }
        return offset;
    }

    private static boolean space(char c) {
        return Character.isWhitespace(c) || Character.isSpaceChar(c);
    }
}
