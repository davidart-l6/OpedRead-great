package com.opedread;

import android.content.Context;
import com.ibm.icu.charset.CharsetProviderICU;
import com.ibm.icu.text.CharsetDetector;
import com.ibm.icu.text.CharsetMatch;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.NavigableMap;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

final class TextTools {
    private static final String[][] COMMON_WORDS;
    static final int MAX_INPUT_BYTES = 50331648;
    private static final Map<Character.UnicodeScript, String> SCRIPTS;
    private static final Pattern SPACE = Pattern.compile("[\\p{Z}\\s]+");
    private static final Pattern TERM = Pattern.compile("^(?:(?:chapt(?:er|re)|chapitre|cap[ií]tulo|capitolo|kapitel|hoofdstuk|rozdzia[łl]|kapitola|kapitel|глава|розділ|раздел|باب|الفصل|فصل|अध्याय|บทที่|chương|bab|장|제\\s*\\p{N}+\\s*장|目次)\\s*|(?:第\\s*[\\p{N}〇零一二三四五六七八九十百千万兩两壹贰叁肆伍陆柒捌玖拾]+\\s*[章节節卷回部篇話话幕集]))", 66);
    private static final Pattern NUMBERED = Pattern.compile("^(?:[\\p{N}]{1,5}|[IVXLCDMivxlcdm]{1,8})(?:[.．、:：)）\\-–—]|\\s*$)");
    private static final Pattern TERM_NUMBER = Pattern.compile("^(?:(?:[^\\p{N}\\s]{1,18})\\s*)?(?:[\\p{N}]{1,7}|[IVXLCDMivxlcdm]{1,9})(?=$|[\\s.：:、．—–\\-])");
    private static final Pattern STANDALONE = Pattern.compile("^(?:prologue|epilogue|preface|interlude|afterword|foreword|序章|序言|楔子|引子|尾声|尾聲|终章|終章|后记|後記|番外(?:篇)?|序幕|結語|结语|序|跋|プロローグ|エピローグ|프롤로그|에필로그|предисловие|пролог|эпилог|prolog|epilog|pr[oó]logo|ep[ií]logo|pr[eé]face|[eé]pilogue|مقدمة|خاتمة)(?=$|[\\s:：、．.\\-—])", 66);

    static final class Decoded {
        final List<Chapter> chapters;
        final NavigableMap<Integer, Illustration> illustrations;
        final String charset;
        final String text;
        final String title;

        Decoded(String text, String charset) {
            this(text, charset, null, null);
        }

        Decoded(String text, String charset, String title, List<Chapter> list) {
            this(text, charset, title, list, Collections.emptyNavigableMap());
        }

        Decoded(String text, String charset, String title, List<Chapter> list,
                NavigableMap<Integer, Illustration> illustrations) {
            this.illustrations = illustrations;
            this.text = text;
            this.charset = charset;
            this.title = title;
            this.chapters = list;
        }
    }

    TextTools() {
    }

    static {
        HashMap map = new HashMap();
        SCRIPTS = map;
        map.put(Character.UnicodeScript.HANGUL, "ko");
        map.put(Character.UnicodeScript.HIRAGANA, "ja");
        map.put(Character.UnicodeScript.KATAKANA, "ja");
        map.put(Character.UnicodeScript.THAI, "th");
        map.put(Character.UnicodeScript.ARABIC, "ar");
        map.put(Character.UnicodeScript.HEBREW, "he");
        map.put(Character.UnicodeScript.DEVANAGARI, "hi");
        map.put(Character.UnicodeScript.BENGALI, "bn");
        map.put(Character.UnicodeScript.TAMIL, "ta");
        map.put(Character.UnicodeScript.TELUGU, "te");
        map.put(Character.UnicodeScript.MALAYALAM, "ml");
        map.put(Character.UnicodeScript.KANNADA, "kn");
        map.put(Character.UnicodeScript.GUJARATI, "gu");
        map.put(Character.UnicodeScript.GURMUKHI, "pa");
        map.put(Character.UnicodeScript.GREEK, "el");
        map.put(Character.UnicodeScript.GEORGIAN, "ka");
        map.put(Character.UnicodeScript.ARMENIAN, "hy");
        map.put(Character.UnicodeScript.ETHIOPIC, "am");
        map.put(Character.UnicodeScript.KHMER, "km");
        map.put(Character.UnicodeScript.MYANMAR, "my");
        map.put(Character.UnicodeScript.SINHALA, "si");
        map.put(Character.UnicodeScript.LAO, "lo");
        map.put(Character.UnicodeScript.CYRILLIC, "ru");
        map.put(Character.UnicodeScript.HAN, "zh");
        map.put(Character.UnicodeScript.LATIN, "en");
        COMMON_WORDS = new String[][]{new String[]{"en", "the and was were with she said from their of into there had they at one"}, new String[]{"es", "que los las para una ella dijo del como pero desde estaba había cuando él"}, new String[]{"fr", "les des une était elle dans avec pour mais par que est avait lui sur vous"}, new String[]{"de", "der die das und mit ein eine sie war sich den nicht von auf ich sagte"}, new String[]{"pt", "que uma dos das estava não com dele pelo nas para então quando isso"}, new String[]{"it", "che una della nel con gli non disse dalla aveva come quando nella"}, new String[]{"nl", "het een van voor met zij naar maar niet zijn toen alsof werd zich"}, new String[]{"sv", "och det att hon som inte från hade sedan med ett till var när"}, new String[]{"da", "og det var hun ikke fra med til sin havde havde deres hvilken"}, new String[]{"fi", "että oli kuin hän sen sitä mutta kanssa jälkeen joita hänen ollut"}, new String[]{"tr", "bir için ile ama sonra gibi dedi diye onlar önce onun olan daha"}, new String[]{"id", "yang dan dengan dari untuk pada tidak tetapi ketika telah begitu karena"}, new String[]{"vi", "của một không trong với những người được này đó nhưng và đang phải"}, new String[]{"pl", "się jest nie jej przez tego była który jego oraz było gdzie kiedy"}, new String[]{"cs", "který jako jsem bylo není měla když toho jeho však ještě řekl"}, new String[]{"ro", "care din este mai fost când avea doar după fără asta într pentru"}};
    }

    private static Charset charset(String charsetName) {
        try {
            return Charset.forName(charsetName);
        } catch (IllegalArgumentException unused) {
            return new CharsetProviderICU().charsetForName(charsetName);
        }
    }

    static List<String> encodings() {
        TreeSet treeSet = new TreeSet(String.CASE_INSENSITIVE_ORDER);
        treeSet.addAll(Charset.availableCharsets().keySet());
        Iterator<Charset> itCharsets = new CharsetProviderICU().charsets();
        while (itCharsets.hasNext()) {
            treeSet.add(itCharsets.next().name());
        }
        LinkedHashSet linkedHashSet = new LinkedHashSet(Arrays.asList("UTF-8", "GB18030", "GBK", "Big5", "UTF-16LE", "UTF-16BE", "UTF-32LE", "UTF-32BE", "windows-1252", "Shift_JIS", "EUC-JP", "EUC-KR", "windows-1251", "windows-1256", "ISO-8859-1", "KOI8-R", "TIS-620"));
        linkedHashSet.addAll(treeSet);
        return new ArrayList(linkedHashSet);
    }

    static Decoded decode(byte[] bytes, String charsetOverride) throws IOException {
        Decoded decodedAttempt;
        Decoded decodedAttempt2;
        if (bytes.length == 0) {
            throw new IOException("文件没有正文");
        }
        if (charsetOverride != null) {
            return clean(strict(bytes, charsetOverride), charsetOverride);
        }
        String bomCharset = bom(bytes);
        if (bomCharset != null) {
            return clean(strict(bytes, bomCharset), bomCharset);
        }
        int sampleLength = Math.min(bytes.length, 16384);
        int evenNulls = 0;
        int oddNulls = 0;
        for (int sampleOffset = 0; sampleOffset < sampleLength; sampleOffset++) {
            if (bytes[sampleOffset] == 0) {
                if ((sampleOffset & 1) == 0) {
                    oddNulls++;
                } else {
                    evenNulls++;
                }
            }
        }
        int nullThreshold = sampleLength / 8;
        if (evenNulls > nullThreshold && oddNulls * 3 < evenNulls && (decodedAttempt2 = attempt(bytes, "UTF-16LE")) != null) {
            return decodedAttempt2;
        }
        if (oddNulls > nullThreshold && evenNulls * 3 < oddNulls && (decodedAttempt = attempt(bytes, "UTF-16BE")) != null) {
            return decodedAttempt;
        }
        Decoded decodedAttempt3 = attempt(bytes, "UTF-8");
        if (decodedAttempt3 != null) {
            return decodedAttempt3;
        }
        CharsetMatch[] charsetMatchArrDetectAll = new CharsetDetector().setText(bytes.length <= 65536 ? bytes : Arrays.copyOf(bytes, 65536)).detectAll();
        LinkedHashSet linkedHashSet = new LinkedHashSet();
        for (CharsetMatch charsetMatch : charsetMatchArrDetectAll) {
            if (!charsetMatch.getName().startsWith("UTF-16") || oddNulls + evenNulls != 0 || charsetMatch.getConfidence() >= 50) {
                linkedHashSet.add(charsetMatch.getName());
            }
        }
        linkedHashSet.addAll(Arrays.asList("GB18030", "Big5", "Shift_JIS", "windows-1252", "ISO-8859-1"));
        Iterator charsetIterator = linkedHashSet.iterator();
        while (charsetIterator.hasNext()) {
            Decoded decodedAttempt4 = attempt(bytes, (String) charsetIterator.next());
            if (decodedAttempt4 != null) {
                return decodedAttempt4;
            }
        }
        throw new IOException("无法识别文字编码");
    }

    private static String bom(byte[] bytes) {
        if (starts(bytes, 0, 0, 254, 255)) {
            return "UTF-32BE";
        }
        if (starts(bytes, 255, 254, 0, 0)) {
            return "UTF-32LE";
        }
        if (starts(bytes, 239, 187, 191)) {
            return "UTF-8";
        }
        if (starts(bytes, 254, 255)) {
            return "UTF-16BE";
        }
        if (starts(bytes, 255, 254)) {
            return "UTF-16LE";
        }
        if (starts(bytes, 43, 47, 118, 56) || starts(bytes, 43, 47, 118, 57) || starts(bytes, 43, 47, 118, 43) || starts(bytes, 43, 47, 118, 47)) {
            return "UTF-7";
        }
        return null;
    }

    private static boolean starts(byte[] bytes, int... signature) {
        if (bytes.length < signature.length) {
            return false;
        }
        for (int index = 0; index < signature.length; index++) {
            if ((bytes[index] & 255) != signature[index]) {
                return false;
            }
        }
        return true;
    }

    private static Decoded attempt(byte[] bytes, String charsetName) {
        try {
            return clean(strict(bytes, charsetName), charsetName);
        } catch (IOException | IllegalArgumentException unused) {
            return null;
        }
    }

    private static String strict(byte[] bytes, String charsetName) throws IOException {
        Charset charset = charset(charsetName);
        if (charset == null) {
            throw new IOException("无法使用该编码");
        }
        try {
            return charset.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException e) {
            throw new IOException("此编码无法正确解码文件", e);
        }
    }

    private static Decoded clean(String decodedText, String charsetName) throws IOException {
        int sampleLength = Math.min(decodedText.length(), 30000);
        int nulls = 0;
        int controls = 0;
        for (int offset = 0; offset < sampleLength; offset++) {
            char cCharAt = decodedText.charAt(offset);
            if (cCharAt == 0 || (Character.isISOControl(cCharAt) && cCharAt != '\r' && cCharAt != '\n' && cCharAt != '\t' && cCharAt != '\f' && cCharAt != 133)) {
                nulls++;
            }
            if (Character.isLetterOrDigit(cCharAt) || Character.getType(cCharAt) == 28) {
                controls++;
            }
        }
        if (nulls > Math.max(0, sampleLength / 70) || controls == 0) {
            throw new IOException("文件没有可读取的纯文本");
        }
        if (!decodedText.isEmpty() && decodedText.charAt(0) == 65279) {
            decodedText = decodedText.substring(1);
        }
        String cleanedText = decodedText.replace("\r\n", "\n").replace('\r', '\n').replace('\f', '\n').replace((char) 133, '\n').replace((char) 8232, '\n').replace("\u2029", "\n\n").replace("\u0000", "").trim();
        if (cleanedText.isEmpty()) {
            throw new IOException("文件没有正文");
        }
        return new Decoded(cleanedText, charsetName);
    }

    static final class Chapter {
        final int start;
        final String title;

        Chapter(int start, String title) {
            this.start = start;
            this.title = title;
        }
    }

    static final class ChapterModel {
        private final double bias;
        private final double cutoff;
        private final double[] weight;

        private static int bit(boolean present) {
            return present ? 1 : 0;
        }

        ChapterModel(Context context) throws IOException {
            try {
                JSONObject metadata = new JSONObject(new String(BookStore.read(context.getAssets().open("chapters.json"), 8192), StandardCharsets.UTF_8));
                JSONArray entries = metadata.getJSONArray("weights");
                if (entries.length() != 10) {
                    throw new IOException("章节模型无法加载");
                }
                this.weight = new double[entries.length()];
                int i = 0;
                while (true) {
                    double[] dArr = this.weight;
                    if (i >= dArr.length) {
                        this.bias = metadata.getDouble("bias");
                        this.cutoff = metadata.getDouble("cutoff");
                        return;
                    } else {
                        dArr[i] = entries.getDouble(i);
                        i++;
                    }
                }
            } catch (JSONException e) {
                throw new IOException("章节模型无法加载", e);
            }
        }

        List<Chapter> classify(String text) {
            int lineEnd;
            ArrayList arrayList = new ArrayList();
            boolean blankBefore = true;
            for (int lineStart = 0; lineStart < text.length(); lineStart = lineEnd + 1) {
                lineEnd = text.indexOf(10, lineStart);
                if (lineEnd < 0) {
                    lineEnd = text.length();
                }
                if (lineEnd - lineStart > 165) {
                    blankBefore = false;
                } else {
                    String heading = text.substring(lineStart, lineEnd).trim();
                    if (heading.isEmpty() || heading.codePoints().allMatch(Character::isSpaceChar)) {
                        blankBefore = true;
                    } else {
                        int nextLineStart = lineEnd + 1;
                        boolean blankAfter = nextLineStart >= text.length();
                        if (!blankAfter) {
                            while (nextLineStart < text.length() && (text.charAt(nextLineStart) == ' ' || text.charAt(nextLineStart) == '\t' || text.charAt(nextLineStart) == 12288)) {
                                nextLineStart++;
                            }
                            blankAfter = nextLineStart == text.length() || text.charAt(nextLineStart) == '\n';
                        }
                        if (heading.length() <= 125 && arrayList.size() < 12000 && isHeading(heading, blankBefore, blankAfter)) {
                            arrayList.add(new Chapter(lineStart, TextTools.SPACE.matcher(heading).replaceAll(" ")));
                        }
                        blankBefore = false;
                    }
                }
            }
            if (arrayList.isEmpty()) {
                return Collections.singletonList(new Chapter(0, "正文"));
            }
            if (((Chapter) arrayList.get(0)).start > 0) {
                arrayList.add(0, new Chapter(0, "卷首"));
            }
            return arrayList;
        }

        private boolean isHeading(String line, boolean blankBefore, boolean blankAfter) {
            Matcher matcher = TextTools.TERM.matcher(line);
            boolean hasChapterTerm = matcher.find();
            boolean hasExplicitChapterNumber = (hasChapterTerm && line.startsWith("第")) || (hasChapterTerm && TextTools.TERM_NUMBER.matcher(line.substring(matcher.end()).trim()).find());
            boolean standaloneHeading = TextTools.STANDALONE.matcher(line).find();
            boolean numberedHeading = TextTools.NUMBERED.matcher(line).find();
            boolean endsInPunctuation = "。！？!?；;".indexOf(line.charAt(line.length() - 1)) >= 0;
            boolean startsWithQuote = "“‘「『\"'«¿".indexOf(line.charAt(0)) >= 0;
            boolean containsEllipsis = line.contains("...") || line.contains("……");
            double score = this.bias + (this.weight[0] * ((double) bit(hasChapterTerm))) + (this.weight[1] * ((double) bit(hasExplicitChapterNumber))) + (this.weight[2] * ((double) bit(standaloneHeading))) + (this.weight[3] * ((double) bit(numberedHeading))) + (this.weight[4] * ((double) bit(blankBefore))) + (this.weight[5] * ((double) bit(blankAfter))) + (this.weight[6] * ((double) bit(line.length() <= 40))) + (this.weight[7] * ((double) bit(endsInPunctuation))) + (this.weight[8] * ((double) bit(startsWithQuote))) + (this.weight[9] * ((double) bit(containsEllipsis)));
            return score >= this.cutoff || (numberedHeading && blankBefore && blankAfter && line.length() <= 30 && !endsInPunctuation && !containsEllipsis && !startsWithQuote && score >= this.cutoff - 0.8d);
        }
    }

    static String language(String text) {
        String lowerCase = text.substring(0, Math.min(text.length(), 18000)).toLowerCase(Locale.ROOT);
        Map<String, Integer> scriptCounts = new HashMap<>();
        for (int offset = 0; offset < lowerCase.length();) {
            int codePoint = lowerCase.codePointAt(offset);
            offset += Character.charCount(codePoint);
            if (Character.isLetter(codePoint)) {
                String scriptLanguage = SCRIPTS.get(Character.UnicodeScript.of(codePoint));
                if (scriptLanguage != null) {
                    scriptCounts.merge(scriptLanguage, 1, Integer::sum);
                }
            }
        }
        int mostLetters = 0;
        String dominantLanguage = "en";
        for (Map.Entry<String, Integer> entry : scriptCounts.entrySet()) {
            if (entry.getValue() > mostLetters) {
                mostLetters = entry.getValue();
                dominantLanguage = entry.getKey();
            }
        }
        if ((dominantLanguage.equals("zh") || dominantLanguage.equals("ja")) && scriptCounts.getOrDefault("ja", 0) > 5) {
            return "ja";
        }
        if (dominantLanguage.equals("ru") && lowerCase.matches("(?s).*[іїєґ].*") && !lowerCase.matches("(?s).*[ыъэ].*")) {
            return "uk";
        }
        if (dominantLanguage.equals("ar") && lowerCase.matches("(?s).*[پچژگ].*")) {
            return "fa";
        }
        if (!dominantLanguage.equals("en")) {
            return dominantLanguage;
        }
        Map<String, Integer> wordCounts = new HashMap<>();
        for (String word : lowerCase.split("[^\\p{L}\\p{M}]+")) {
            wordCounts.merge(word, 1, Integer::sum);
        }
        String matchingLanguage = "en";
        int highestWordScore = 0;
        for (String[] languageAndWords : COMMON_WORDS) {
            int wordScore = 0;
            for (String commonWord : languageAndWords[1].split(" ")) {
                wordScore += Math.min(8, wordCounts.getOrDefault(commonWord, 0));
            }
            if (wordScore > highestWordScore) {
                matchingLanguage = languageAndWords[0];
                highestWordScore = wordScore;
            }
        }
        return matchingLanguage;
    }

    static String languageName(String languageTag) {
        String displayName = Locale.forLanguageTag(languageTag).getDisplayName(AppLanguage.displayLocale());
        return displayName.isEmpty() ? languageTag : displayName;
    }
}
