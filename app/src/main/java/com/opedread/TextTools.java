package com.opedread;

import android.content.Context;
import com.ibm.icu.charset.CharsetProviderICU;
import com.ibm.icu.impl.number.Padder;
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
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/* JADX INFO: loaded from: classes.dex */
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
        final String charset;
        final String text;
        final String title;

        Decoded(String str, String str2) {
            this(str, str2, null, null);
        }

        Decoded(String str, String str2, String str3, List<Chapter> list) {
            this.text = str;
            this.charset = str2;
            this.title = str3;
            this.chapters = list;
        }
    }

    TextTools() {
    }

    static /* synthetic */ Pattern access$000() {
        return SPACE;
    }

    static /* synthetic */ Pattern access$100() {
        return TERM;
    }

    static /* synthetic */ Pattern access$200() {
        return TERM_NUMBER;
    }

    static /* synthetic */ Pattern access$300() {
        return STANDALONE;
    }

    static /* synthetic */ Pattern access$400() {
        return NUMBERED;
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

    private static Charset charset(String str) {
        try {
            return Charset.forName(str);
        } catch (IllegalArgumentException unused) {
            return new CharsetProviderICU().charsetForName(str);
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

    static Decoded decode(byte[] bArr, String str) throws IOException {
        Decoded decodedAttempt;
        Decoded decodedAttempt2;
        if (bArr.length == 0) {
            throw new IOException("文件没有正文");
        }
        if (str != null) {
            return clean(strict(bArr, str), str);
        }
        String strBom = bom(bArr);
        if (strBom != null) {
            return clean(strict(bArr, strBom), strBom);
        }
        int iMin = Math.min(bArr.length, 16384);
        int i = 0;
        int i2 = 0;
        for (int i3 = 0; i3 < iMin; i3++) {
            if (bArr[i3] == 0) {
                if ((i3 & 1) == 0) {
                    i2++;
                } else {
                    i++;
                }
            }
        }
        int i4 = iMin / 8;
        if (i > i4 && i2 * 3 < i && (decodedAttempt2 = attempt(bArr, "UTF-16LE")) != null) {
            return decodedAttempt2;
        }
        if (i2 > i4 && i * 3 < i2 && (decodedAttempt = attempt(bArr, "UTF-16BE")) != null) {
            return decodedAttempt;
        }
        Decoded decodedAttempt3 = attempt(bArr, "UTF-8");
        if (decodedAttempt3 != null) {
            return decodedAttempt3;
        }
        CharsetMatch[] charsetMatchArrDetectAll = new CharsetDetector().setText(bArr.length <= 65536 ? bArr : Arrays.copyOf(bArr, 65536)).detectAll();
        LinkedHashSet linkedHashSet = new LinkedHashSet();
        for (CharsetMatch charsetMatch : charsetMatchArrDetectAll) {
            if (!charsetMatch.getName().startsWith("UTF-16") || i2 + i != 0 || charsetMatch.getConfidence() >= 50) {
                linkedHashSet.add(charsetMatch.getName());
            }
        }
        linkedHashSet.addAll(Arrays.asList("GB18030", "Big5", "Shift_JIS", "windows-1252", "ISO-8859-1"));
        Iterator it = linkedHashSet.iterator();
        while (it.hasNext()) {
            Decoded decodedAttempt4 = attempt(bArr, (String) it.next());
            if (decodedAttempt4 != null) {
                return decodedAttempt4;
            }
        }
        throw new IOException("无法识别文字编码");
    }

    private static String bom(byte[] bArr) {
        if (starts(bArr, 0, 0, 254, 255)) {
            return "UTF-32BE";
        }
        if (starts(bArr, 255, 254, 0, 0)) {
            return "UTF-32LE";
        }
        if (starts(bArr, 239, 187, 191)) {
            return "UTF-8";
        }
        if (starts(bArr, 254, 255)) {
            return "UTF-16BE";
        }
        if (starts(bArr, 255, 254)) {
            return "UTF-16LE";
        }
        if (starts(bArr, 43, 47, 118, 56) || starts(bArr, 43, 47, 118, 57) || starts(bArr, 43, 47, 118, 43) || starts(bArr, 43, 47, 118, 47)) {
            return "UTF-7";
        }
        return null;
    }

    private static boolean starts(byte[] bArr, int... iArr) {
        if (bArr.length < iArr.length) {
            return false;
        }
        for (int i = 0; i < iArr.length; i++) {
            if ((bArr[i] & 255) != iArr[i]) {
                return false;
            }
        }
        return true;
    }

    private static Decoded attempt(byte[] bArr, String str) {
        try {
            return clean(strict(bArr, str), str);
        } catch (IOException | IllegalArgumentException unused) {
            return null;
        }
    }

    private static String strict(byte[] bArr, String str) throws IOException {
        Charset charset = charset(str);
        if (charset == null) {
            throw new IOException("无法使用该编码");
        }
        try {
            return charset.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bArr)).toString();
        } catch (CharacterCodingException e) {
            throw new IOException("此编码无法正确解码文件", e);
        }
    }

    private static Decoded clean(String str, String str2) throws IOException {
        int iMin = Math.min(str.length(), 30000);
        int i = 0;
        int i2 = 0;
        for (int i3 = 0; i3 < iMin; i3++) {
            char cCharAt = str.charAt(i3);
            if (cCharAt == 0 || (Character.isISOControl(cCharAt) && cCharAt != '\r' && cCharAt != '\n' && cCharAt != '\t' && cCharAt != '\f' && cCharAt != 133)) {
                i++;
            }
            if (Character.isLetterOrDigit(cCharAt) || Character.getType(cCharAt) == 28) {
                i2++;
            }
        }
        if (i > Math.max(0, iMin / 70) || i2 == 0) {
            throw new IOException("文件没有可读取的纯文本");
        }
        if (!str.isEmpty() && str.charAt(0) == 65279) {
            str = str.substring(1);
        }
        String strTrim = str.replace("\r\n", "\n").replace('\r', '\n').replace('\f', '\n').replace((char) 133, '\n').replace((char) 8232, '\n').replace("\u2029", "\n\n").replace("\u0000", "").trim();
        if (strTrim.isEmpty()) {
            throw new IOException("文件没有正文");
        }
        return new Decoded(strTrim, str2);
    }

    static final class Chapter {
        final int start;
        final String title;

        Chapter(int i, String str) {
            this.start = i;
            this.title = str;
        }
    }

    static final class ChapterModel {
        private final double bias;
        private final double cutoff;
        private final double[] weight;

        private static int bit(boolean z) {
            return z ? 1 : 0;
        }

        ChapterModel(Context context) throws IOException {
            try {
                JSONObject jSONObject = new JSONObject(new String(BookStore.read(context.getAssets().open("chapters.json"), 8192), StandardCharsets.UTF_8));
                JSONArray jSONArray = jSONObject.getJSONArray("weights");
                if (jSONArray.length() != 10) {
                    throw new IOException("章节模型无法加载");
                }
                this.weight = new double[jSONArray.length()];
                int i = 0;
                while (true) {
                    double[] dArr = this.weight;
                    if (i >= dArr.length) {
                        this.bias = jSONObject.getDouble("bias");
                        this.cutoff = jSONObject.getDouble("cutoff");
                        return;
                    } else {
                        dArr[i] = jSONArray.getDouble(i);
                        i++;
                    }
                }
            } catch (JSONException e) {
                throw new IOException("章节模型无法加载", e);
            }
        }

        List<Chapter> classify(String str) {
            int iIndexOf;
            ArrayList arrayList = new ArrayList();
            boolean z = true;
            for (int i = 0; i < str.length(); i = iIndexOf + 1) {
                iIndexOf = str.indexOf(10, i);
                if (iIndexOf < 0) {
                    iIndexOf = str.length();
                }
                if (iIndexOf - i > 165) {
                    z = false;
                } else {
                    String strTrim = str.substring(i, iIndexOf).trim();
                    if (strTrim.isEmpty() || strTrim.codePoints().allMatch(new TextTools$ChapterModel$$ExternalSyntheticLambda0())) {
                        z = true;
                    } else {
                        int i2 = iIndexOf + 1;
                        boolean z2 = i2 >= str.length();
                        if (!z2) {
                            while (i2 < str.length() && (str.charAt(i2) == ' ' || str.charAt(i2) == '\t' || str.charAt(i2) == 12288)) {
                                i2++;
                            }
                            z2 = i2 == str.length() || str.charAt(i2) == '\n';
                        }
                        if (strTrim.length() <= 125 && arrayList.size() < 12000 && isHeading(strTrim, z, z2)) {
                            arrayList.add(new Chapter(i, TextTools.access$000().matcher(strTrim).replaceAll(Padder.FALLBACK_PADDING_STRING)));
                        }
                        z = false;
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

        private boolean isHeading(String str, boolean z, boolean z2) {
            Matcher matcher = TextTools.access$100().matcher(str);
            boolean zFind = matcher.find();
            boolean z3 = (zFind && str.startsWith("第")) || (zFind && TextTools.access$200().matcher(str.substring(matcher.end()).trim()).find());
            boolean zFind2 = TextTools.access$300().matcher(str).find();
            boolean zFind3 = TextTools.access$400().matcher(str).find();
            boolean z4 = "。！？!?；;".indexOf(str.charAt(str.length() - 1)) >= 0;
            boolean z5 = "“‘「『\"'«¿".indexOf(str.charAt(0)) >= 0;
            boolean z6 = str.contains("...") || str.contains("……");
            double dBit = this.bias + (this.weight[0] * ((double) bit(zFind))) + (this.weight[1] * ((double) bit(z3))) + (this.weight[2] * ((double) bit(zFind2))) + (this.weight[3] * ((double) bit(zFind3))) + (this.weight[4] * ((double) bit(z))) + (this.weight[5] * ((double) bit(z2))) + (this.weight[6] * ((double) bit(str.length() <= 40))) + (this.weight[7] * ((double) bit(z4))) + (this.weight[8] * ((double) bit(z5))) + (this.weight[9] * ((double) bit(z6)));
            return dBit >= this.cutoff || (zFind3 && z && z2 && str.length() <= 30 && !z4 && !z6 && !z5 && dBit >= this.cutoff - 0.8d);
        }
    }

    static String language(String str) {
        String str2;
        String lowerCase = str.substring(0, Math.min(str.length(), 18000)).toLowerCase(Locale.ROOT);
        Map<String, Integer> map = new HashMap<>();
        int iCharCount = 0;
        while (iCharCount < lowerCase.length()) {
            int iCodePointAt = lowerCase.codePointAt(iCharCount);
            iCharCount += Character.charCount(iCodePointAt);
            if (Character.isLetter(iCodePointAt) && (str2 = SCRIPTS.get(Character.UnicodeScript.of(iCodePointAt))) != null) {
                map.merge(str2, 1, new TextTools$$ExternalSyntheticLambda0());
            }
        }
        String str3 = "en";
        int iIntValue = 0;
        String str4 = "en";
        for (Map.Entry entry : map.entrySet()) {
            if (((Integer) entry.getValue()).intValue() > iIntValue) {
                iIntValue = ((Integer) entry.getValue()).intValue();
                str4 = (String) entry.getKey();
            }
        }
        if ((str4.equals("zh") || str4.equals("ja")) && ((Integer) map.getOrDefault("ja", 0)).intValue() > 5) {
            return "ja";
        }
        if (str4.equals("ru") && lowerCase.matches("(?s).*[іїєґ].*") && !lowerCase.matches("(?s).*[ыъэ].*")) {
            return "uk";
        }
        if (str4.equals("ar") && lowerCase.matches("(?s).*[پچژگ].*")) {
            return "fa";
        }
        if (!str4.equals("en")) {
            return str4;
        }
        HashMap map2 = new HashMap();
        for (String str5 : lowerCase.split("[^\\p{L}\\p{M}]+")) {
            map2.merge(str5, 1, new TextTools$$ExternalSyntheticLambda0());
        }
        int i = 0;
        for (String[] strArr : COMMON_WORDS) {
            int iMin = 0;
            for (String str6 : strArr[1].split(Padder.FALLBACK_PADDING_STRING)) {
                iMin += Math.min(8, ((Integer) map2.getOrDefault(str6, 0)).intValue());
            }
            if (iMin > i) {
                str3 = strArr[0];
                i = iMin;
            }
        }
        return str3;
    }

    static String languageName(String str) {
        String displayName = Locale.forLanguageTag(str).getDisplayName(AppLanguage.displayLocale());
        return displayName.isEmpty() ? str : displayName;
    }
}
