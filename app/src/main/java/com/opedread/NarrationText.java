package com.opedread;

import com.ibm.icu.lang.UCharacter;
import com.ibm.icu.text.DateFormat;
import java.text.BreakIterator;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/* JADX INFO: loaded from: classes.dex */
final class NarrationText {
    private static final Set<String> ABBREVIATIONS = new HashSet(Arrays.asList("mr", "mrs", DateFormat.MINUTE_SECOND, "dr", "prof", "st", "sr", "jr", "vs", "etc", "no", "mme", "mlle", DateFormat.MINUTE, "dra", "srta", "sra", "ud", "pág", "av", "fig", "z.b", "bzw", "d.h", "bspw"));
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
        CLAUSE(UCharacter.UnicodeBlock.TAKRI_ID, 1.0f),
        SENTENCE(255, 1.0f),
        QUESTION(UCharacter.UnicodeBlock.LISU_SUPPLEMENT_ID, 0.985f),
        EMPHASIS(UCharacter.UnicodeBlock.KANA_EXTENDED_A_ID, 1.018f),
        ELLIPSIS(510, 0.965f),
        PARAGRAPH(435, 1.0f),
        CHAPTER(590, 1.0f);

        final float pace;
        final int pauseMs;

        Break(int i, float f) {
            this.pauseMs = i;
            this.pace = f;
        }
    }

    static final class Section {
        final Synthesis.Chunk chunk;
        final int pauseMs;
        final Break tone;

        Section(int i, int i2, String str, Break r5, int i3) {
            this.chunk = new Synthesis.Chunk(i, i2, str);
            this.tone = r5;
            this.pauseMs = i3;
        }

        float speed(float f) {
            return Math.max(0.5f, Math.min(1.8f, f * this.tone.pace));
        }
    }

    NarrationText(String str, BookStore.Book book, int i, String str2) {
        boolean z = true;
        this.text = str;
        this.book = book;
        this.offset = Math.max(0, Math.min(str.length(), i));
        Locale localeForLanguageTag = Locale.forLanguageTag(str2);
        this.locale = localeForLanguageTag;
        if (!"zh".equals(localeForLanguageTag.getLanguage()) && !"ja".equals(localeForLanguageTag.getLanguage()) && !"ko".equals(localeForLanguageTag.getLanguage())) {
            z = false;
        }
        this.cjk = z;
    }

    void skipThrough(int i) {
        this.offset = i;
        this.opening = false;
    }

    Section next() {
        int iSkipSpace;
        while (this.offset < this.text.length() && (iSkipSpace = skipSpace(this.offset, this.text.length())) != this.text.length()) {
            if (iSkipSpace > 0 && Character.isLowSurrogate(this.text.charAt(iSkipSpace))) {
                iSkipSpace--;
            }
            int iChapterAt = this.book.chapterAt(iSkipSpace);
            int i = iChapterAt + 1;
            Section section = section(iSkipSpace, i < this.book.chapters.size() ? this.book.chapters.get(i).start : this.text.length(), this.book.chapters.get(iChapterAt));
            this.offset = section.chunk.end;
            if (section.chunk.words.codePoints().anyMatch(new NarrationText$$ExternalSyntheticLambda0())) {
                this.opening = false;
                return section;
            }
        }
        return null;
    }

    /* JADX WARN: Code duplicated, block: B:65:0x00f9 A[EDGE_INSN: B:65:0x00f9->B:78:0x0117 BREAK  A[LOOP:0: B:43:0x00b2->B:77:0x0114]] */
    private Section section(int i, int i2, TextTools.Chapter chapter) {
        int iIndexOf = this.text.indexOf(10, i);
        int i3 = 70;
        if (chapter.start == i && !chapter.title.equals("正文") && !chapter.title.equals("卷首") && iIndexOf > i && iIndexOf < i2 && iIndexOf - i <= 70) {
            String strTrim = this.text.substring(i, iIndexOf).trim();
            if (terminalAt(endOfSpeech(i, iIndexOf) - 1) == Break.WORD) {
                StringBuilder sb = new StringBuilder();
                sb.append(strTrim);
                sb.append(this.cjk ? "。" : ".");
                strTrim = sb.toString();
            }
            return new Section(i, iIndexOf, strTrim, Break.CHAPTER, Break.CHAPTER.pauseMs);
        }
        boolean z = this.cjk;
        boolean z2 = this.opening;
        int i4 = z ? z2 ? 22 : 46 : z2 ? 58 : 122;
        if (!z) {
            i3 = this.opening ? 118 : 186;
        } else if (this.opening) {
            i3 = 47;
        }
        int iMin = Math.min(i2, i + i3);
        if (iMin < this.text.length() && Character.isLowSurrogate(this.text.charAt(iMin))) {
            iMin--;
        }
        Break breakTerminalAt = Break.WORD;
        int iPunctuationEnd = -1;
        int i5 = -1;
        for (int i6 = i; i6 < iMin; i6++) {
            if (this.text.charAt(i6) == '\n' && i6 > i) {
                breakTerminalAt = terminalAt(endOfSpeech(i, i6) - 1);
                iPunctuationEnd = i6;
                break;
            }
            Break breakTerminalAt2 = terminalAt(i6);
            if (breakTerminalAt2 == Break.COMMA || breakTerminalAt2 == Break.CLAUSE) {
                int i7 = i6 - i;
                boolean z3 = this.cjk;
                if (i7 >= (z3 ? 7 : 16)) {
                    if (i7 <= (z3 ? 8 : 18) + i4) {
                        i5 = i6 + 1;
                    }
                }
            } else if (breakTerminalAt2 != Break.WORD) {
                iPunctuationEnd = punctuationEnd(i6, iMin);
                if (this.opening && i5 > i) {
                    if (iPunctuationEnd - i > (this.cjk ? 8 : 22) + i4) {
                        breakTerminalAt = terminalAt(i5 - 1);
                        iPunctuationEnd = i5;
                        break;
                    }
                    breakTerminalAt = strongest(i6, iPunctuationEnd);
                    break;
                }
                breakTerminalAt = strongest(i6, iPunctuationEnd);
                break;
            }
        }
        if (iPunctuationEnd <= i) {
            if (iMin == i2) {
                breakTerminalAt = terminalAt(endOfSpeech(i, iMin) - 1);
            } else if (i5 > i) {
                breakTerminalAt = terminalAt(i5 - 1);
                iPunctuationEnd = i5;
            } else {
                iMin = safeWordBreak(i, iMin, i4);
            }
            iPunctuationEnd = iMin;
        }
        Break r7 = breakTerminalAt;
        int iMax = r7.pauseMs;
        int iSkipSpace = skipSpace(iPunctuationEnd, i2);
        if (iSkipSpace != i2) {
            int i8 = 0;
            for (int i9 = iPunctuationEnd; i9 < iSkipSpace; i9++) {
                if (this.text.charAt(i9) == '\n') {
                    i8++;
                }
            }
            if (i8 >= 2) {
                iMax = Math.max(iMax, Break.PARAGRAPH.pauseMs);
            } else if (i8 == 1) {
                iMax = Math.max(iMax, Break.CLAUSE.pauseMs);
            }
        } else if (i2 < this.text.length()) {
            iMax = Math.max(iMax, Break.CHAPTER.pauseMs);
        }
        return new Section(i, iPunctuationEnd, this.text.substring(i, iPunctuationEnd).trim(), r7, iMax);
    }

    private int safeWordBreak(int i, int i2, int i3) {
        String strSubstring = this.text.substring(i, i2);
        BreakIterator characterInstance = this.cjk ? BreakIterator.getCharacterInstance(this.locale) : BreakIterator.getWordInstance(this.locale);
        characterInstance.setText(strSubstring);
        int iMin = Math.min(strSubstring.length(), i3);
        int iPreceding = characterInstance.preceding(Math.min(strSubstring.length(), iMin + 1));
        if (iPreceding >= Math.min(iMin, this.cjk ? 7 : 18)) {
            return i + iPreceding;
        }
        int iFollowing = characterInstance.following(Math.min(strSubstring.length() - 1, iMin));
        return iFollowing > 0 ? i + iFollowing : i2;
    }

    private Break terminalAt(int i) {
        int i2;
        if (i < 0) {
            return Break.WORD;
        }
        char cCharAt = this.text.charAt(i);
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
            int i3 = i + 2;
            if ((i3 < this.text.length() && this.text.charAt(i + 1) == '.' && this.text.charAt(i3) == '.') || (i >= 2 && this.text.charAt(i - 1) == '.' && this.text.charAt(i - 2) == '.')) {
                return Break.ELLIPSIS;
            }
            int i4 = i + 1;
            if ((i4 >= this.text.length() || space(this.text.charAt(i4)) || CLOSERS.indexOf(this.text.charAt(i4)) >= 0) && !abbreviation(i)) {
                return Break.SENTENCE;
            }
            return Break.WORD;
        }
        if (cCharAt == ',' && i > 0 && (i2 = i + 1) < this.text.length() && Character.isDigit(this.text.charAt(i - 1)) && Character.isDigit(this.text.charAt(i2))) {
            return Break.WORD;
        }
        if (",，、،".indexOf(cCharAt) >= 0) {
            return Break.COMMA;
        }
        return ";；:：—".indexOf(cCharAt) >= 0 ? Break.CLAUSE : Break.WORD;
    }

    private boolean abbreviation(int i) {
        int i2 = i;
        while (i2 > 0 && i - i2 < 6) {
            char cCharAt = this.text.charAt(i2 - 1);
            if ((cCharAt >= 128 || !Character.isLetter(cCharAt)) && cCharAt != '.') {
                break;
            }
            i2--;
        }
        if (i2 == i) {
            return false;
        }
        String strSubstring = this.text.substring(i2, i);
        return ABBREVIATIONS.contains(strSubstring.toLowerCase(Locale.ROOT)) || strSubstring.matches("[A-Z](\\.[A-Z])*");
    }

    private int punctuationEnd(int i, int i2) {
        while (true) {
            i++;
            if (i >= i2 || (".…。｡!?！？؟".indexOf(this.text.charAt(i)) < 0 && CLOSERS.indexOf(this.text.charAt(i)) < 0)) {
                break;
            }
        }
        return i;
    }

    private Break strongest(int i, int i2) {
        Break breakTerminalAt = terminalAt(i);
        while (true) {
            i++;
            if (i >= i2) {
                return breakTerminalAt;
            }
            Break breakTerminalAt2 = terminalAt(i);
            if (breakTerminalAt2 == Break.QUESTION || (breakTerminalAt2 == Break.EMPHASIS && breakTerminalAt != Break.QUESTION)) {
                breakTerminalAt = breakTerminalAt2;
            }
        }
    }

    private int endOfSpeech(int i, int i2) {
        while (i2 > i) {
            int i3 = i2 - 1;
            if (!space(this.text.charAt(i3)) && CLOSERS.indexOf(this.text.charAt(i3)) < 0) {
                break;
            }
            i2--;
        }
        return i2;
    }

    private int skipSpace(int i, int i2) {
        while (i < i2 && space(this.text.charAt(i))) {
            i++;
        }
        return i;
    }

    private static boolean space(char c) {
        return Character.isWhitespace(c) || Character.isSpaceChar(c);
    }
}
