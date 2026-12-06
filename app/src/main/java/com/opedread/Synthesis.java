package com.opedread;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.util.Base64;
import com.ibm.icu.impl.number.Padder;
import com.ibm.icu.impl.units.UnitsData;
import com.ibm.icu.lang.UCharacter;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.text.BreakIterator;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import org.json.JSONArray;
import org.json.JSONObject;

/* JADX INFO: loaded from: classes.dex */
final class Synthesis {
    static final String AUTO = "auto";
    private static final String KEY = "opedread.voice-studio";
    private static final int MAX_AUDIO = 25165824;
    static final String SERVER = "server";
    static final String SYSTEM = "system";
    private final Context context;
    private final AtomicReference<VoiceStudioConnection> openRequest = new AtomicReference<>();
    private static final String[] AUTOMATIC_VOICE_PACKS = {"kokoro-multi-int8", "supertonic3-int8"};
    private static final String[] KOKORO_FEMALE = "001 002 003 004 005 006 007 008 017 018 019 021 022 023 024 026 027 028 032 036 038 039 040 042 043 044 046 047 048 049 051 059 060 067 070 071 072 073 074 075 076 077 078 079 083 084 085 086 087 088 090 092 093 094 099".split(Padder.FALLBACK_PADDING_STRING);
    private static final String[] KOKORO_MALE = "009 010 011 012 013 014 015 016 020 025 029 030 031 033 034 035 037 041 045 050 052 053 054 055 056 057 058 061 062 063 064 065 066 068 069 080 081 082 089 091 095 096 097 098 100".split(Padder.FALLBACK_PADDING_STRING);

    private static String selectedSource(SharedPreferences sharedPreferences) {
        String string = sharedPreferences.getString("source", AUTO);
        if (AUTO.equals(string) || SYSTEM.equals(string) || SERVER.equals(string) || LocalVoice.isLocal(string)) {
            return string;
        }
        sharedPreferences.edit().remove("source").apply();
        return AUTO;
    }

    Synthesis(Context context) {
        this.context = context.getApplicationContext();
    }

    static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("reader", 0);
    }

    static String language(SharedPreferences sharedPreferences, BookStore.Book book) {
        return sharedPreferences.getString("language." + book.id, book.language);
    }

    static String source(VoicePacks voicePacks, SharedPreferences sharedPreferences, String str) {
        String strSelectedSource = selectedSource(sharedPreferences);
        String language = Locale.forLanguageTag(str).getLanguage();
        boolean zEquals = "ja".equals(language);
        if (!AUTO.equals(strSelectedSource) && (!"voicevox".equals(strSelectedSource) || (zEquals && voicePacks.supportsVoiceVox))) {
            return strSelectedSource;
        }
        if (zEquals && voicePacks.voiceVox.ready(voicePacks)) {
            return "voicevox";
        }
        for (String str2 : AUTOMATIC_VOICE_PACKS) {
            VoicePacks.Pack packFind = voicePacks.find(str2);
            if (packFind != null && packFind.languages.contains(language) && voicePacks.ready(packFind)) {
                return str2;
            }
        }
        return SYSTEM;
    }

    static String sourceLabel(String str) {
        if (SYSTEM.equals(str)) {
            return AppLanguage.text("系统语音");
        }
        if (SERVER.equals(str)) {
            return AppLanguage.text("VoiceStudio · 电脑");
        }
        if ("kokoro-multi-int8".equals(str)) {
            return "VoiceStudio · Kokoro";
        }
        if ("supertonic3-int8".equals(str)) {
            return "VoiceStudio · Supertonic 3";
        }
        return "voicevox".equals(str) ? "VoiceStudio · VOICEVOX" : AppLanguage.text("VoiceStudio 优先");
    }

    static String voiceKey(String str, String str2) {
        return "voice." + str + "." + str2;
    }

    static String defaultVoice(String str, String str2) {
        if ("voicevox".equals(str)) {
            return "2";
        }
        if ("kokoro-multi-int8".equals(str)) {
            return str2.startsWith("zh") ? "3" : "0";
        }
        if ("supertonic3-int8".equals(str)) {
            return "0";
        }
        return SERVER.equals(str) ? UnitsData.Constants.DEFAULT_USAGE : "";
    }

    static String voice(VoicePacks voicePacks, SharedPreferences sharedPreferences, String str, String str2) {
        String string = sharedPreferences.getString(voiceKey(str, str2), defaultVoice(str, str2));
        return "voicevox".equals(str) ? voicePacks.voiceVox.selected(voicePacks, string) : string;
    }

    static final class Choice {
        final String name;
        final String value;

        Choice(String str, String str2) {
            this.value = str;
            this.name = str2;
        }
    }

    static List<Choice> localVoices(String str, String str2) {
        ArrayList arrayList = new ArrayList();
        int i = 0;
        if ("kokoro-multi-int8".equals(str)) {
            if (str2.startsWith("zh")) {
                String[] strArr = KOKORO_FEMALE;
                int length = strArr.length;
                int i2 = 3;
                int i3 = 0;
                while (i3 < length) {
                    String str3 = strArr[i3];
                    int i4 = i2 + 1;
                    arrayList.add(new Choice(Integer.toString(i2), AppLanguage.text("女声 ") + str3));
                    i3++;
                    i2 = i4;
                }
                String[] strArr2 = KOKORO_MALE;
                int length2 = strArr2.length;
                int i5 = 0;
                while (i5 < length2) {
                    String str4 = strArr2[i5];
                    int i6 = i2 + 1;
                    arrayList.add(new Choice(Integer.toString(i2), AppLanguage.text("男声 ") + str4));
                    i5++;
                    i2 = i6;
                }
            } else {
                arrayList.add(new Choice("0", AppLanguage.text("Maple · 美式英语")));
                arrayList.add(new Choice("1", AppLanguage.text("Sol · 美式英语")));
                arrayList.add(new Choice("2", AppLanguage.text("Vale · 英式英语")));
            }
        }
        if ("supertonic3-int8".equals(str)) {
            while (i < 10) {
                String string = Integer.toString(i);
                StringBuilder sb = new StringBuilder();
                sb.append(i < 5 ? AppLanguage.text("女声 F") : AppLanguage.text("男声 M"));
                sb.append((i % 5) + 1);
                arrayList.add(new Choice(string, sb.toString()));
                i++;
            }
        }
        return arrayList;
    }

    static final class Chunk {
        final int end;
        final int start;
        final String words;

        Chunk(int i, int i2, String str) {
            this.start = i;
            this.end = i2;
            this.words = str;
        }
    }

    static Chunk next(String str, BookStore.Book book, int i, String str2) {
        int iMax = Math.max(0, Math.min(i, str.length()));
        while (iMax < str.length() && (Character.isWhitespace(str.charAt(iMax)) || Character.isSpaceChar(str.charAt(iMax)))) {
            iMax++;
        }
        if (iMax >= str.length()) {
            return null;
        }
        int iChapterAt = book.chapterAt(iMax) + 1;
        int length = iChapterAt == book.chapters.size() ? str.length() : book.chapters.get(iChapterAt).start;
        Locale localeForLanguageTag = Locale.forLanguageTag(str2);
        String language = localeForLanguageTag.getLanguage();
        boolean z = language.equals("zh") || language.equals("ja") || language.equals("ko");
        int i2 = z ? 105 : UCharacter.UnicodeBlock.MEROITIC_HIEROGLYPHS_ID;
        int iMin = Math.min(length, iMax + i2 + (z ? 32 : 60));
        if (iMin < str.length() && Character.isLowSurrogate(str.charAt(iMin))) {
            iMin--;
        }
        String strSubstring = str.substring(iMax, iMin);
        BreakIterator sentenceInstance = BreakIterator.getSentenceInstance(localeForLanguageTag);
        sentenceInstance.setText(strSubstring);
        sentenceInstance.first();
        int iPreceding = 0;
        int i3 = 0;
        while (true) {
            int next = sentenceInstance.next();
            if (next == -1 || (next == strSubstring.length() && iMin < length)) {
                break;
            }
            if (iPreceding == 0) {
                iPreceding = next;
            }
            if (next > i2 && i3 > 0) {
                break;
            }
            if (next >= i2 || (z && next >= 53)) {
                i3 = next;
                break;
            }
            i3 = next;
        }
        if (i3 != 0) {
            iPreceding = i3;
        }
        if (iPreceding == 0 || (iMin < length && iPreceding < i2 / 4 && strSubstring.substring(0, iPreceding).trim().isEmpty())) {
            for (int iMin2 = Math.min(i2, strSubstring.length() - 1); iMin2 > i2 / 3; iMin2--) {
                char cCharAt = strSubstring.charAt(iMin2);
                if ("。！？；，：、,;:\n—".indexOf(cCharAt) >= 0 || (!z && Character.isWhitespace(cCharAt))) {
                    iPreceding = iMin2 + 1;
                    break;
                }
            }
        }
        if (iPreceding == 0) {
            BreakIterator characterInstance = BreakIterator.getCharacterInstance(localeForLanguageTag);
            characterInstance.setText(strSubstring);
            iPreceding = characterInstance.preceding(Math.min(strSubstring.length(), i2 + 1));
            if (iPreceding < 1) {
                iPreceding = strSubstring.length();
            }
        }
        return new Chunk(iMax, iPreceding + iMax, strSubstring.substring(0, iPreceding).trim());
    }

    File makeRemote(String str, String str2, float f, String str3) throws Exception {
        File file = new File(this.context.getCacheDir(), "narration");
        if (!file.isDirectory() && !file.mkdirs()) {
            throw new IOException("无法保存音频");
        }
        File file2 = new File(file, UUID.randomUUID() + ".wav");
        try {
            remote(file2, str, str2, f, str3);
            return file2;
        } catch (Throwable th) {
            file2.delete();
            throw th;
        }
    }

    void cancelRemote() {
        VoiceStudioConnection request = openRequest.getAndSet(null);
        if (request != null) {
            new Thread(request::close, "Cancel speech request").start();
        }
    }

    static boolean allowsLanHttp(SharedPreferences preferences, String endpoint) {
        return endpoint.equals(preferences.getString("host.http-consent", ""));
    }

    static void saveServer(SharedPreferences preferences, String endpoint, String token, boolean allowLanHttp)
            throws Exception {
        String address = VoiceStudioConnection.normalize(endpoint);
        boolean cleartext = address.startsWith("http://");
        if (cleartext && !allowLanHttp) {
            throw new IOException(VoiceStudioConnection.CONFIRM_HTTP);
        }
        String encryptedToken = "";
        if (!token.isEmpty()) {
            KeyStore keyStore = KeyStore.getInstance("AndroidKeyStore");
            keyStore.load(null);
            if (!keyStore.containsAlias(KEY)) {
                KeyGenerator generator = KeyGenerator.getInstance("AES", "AndroidKeyStore");
                generator.init(new KeyGenParameterSpec.Builder(KEY, 3).setBlockModes("GCM")
                        .setEncryptionPaddings("NoPadding").build());
                generator.generateKey();
            }
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, (SecretKey) keyStore.getKey(KEY, null));
            encryptedToken = Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP) + "."
                    + Base64.encodeToString(cipher.doFinal(token.getBytes(StandardCharsets.UTF_8)), Base64.NO_WRAP);
        }
        SharedPreferences.Editor editor = preferences.edit()
                .putString("host", address).putString("host.token", encryptedToken);
        if (cleartext) {
            editor.putString("host.http-consent", address);
        } else {
            editor.remove("host.http-consent");
        }
        editor.apply();
    }

    static String savedToken(SharedPreferences preferences, String endpoint) throws Exception {
        Map<String, ?> values = preferences.getAll();
        String savedAddress = setting(values, "host", "");
        return endpoint.equals(savedAddress) ? decryptToken(setting(values, "host.token", "")) : "";
    }

    private static String decryptToken(String encrypted) throws Exception {
        if (encrypted.isEmpty()) {
            return "";
        }
        String[] parts = encrypted.split("\\.", -1);
        if (parts.length != 2) {
            throw new IOException("VoiceStudio 拒绝连接，请检查密钥");
        }
        KeyStore keyStore = KeyStore.getInstance("AndroidKeyStore");
        keyStore.load(null);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, (SecretKey) keyStore.getKey(KEY, null),
                new GCMParameterSpec(128, Base64.decode(parts[0], Base64.NO_WRAP)));
        return new String(cipher.doFinal(Base64.decode(parts[1], Base64.NO_WRAP)), StandardCharsets.UTF_8);
    }

    private static String setting(Map<String, ?> values, String key, String fallback) {
        Object value = values.get(key);
        return value instanceof String ? (String) value : fallback;
    }

    static List<Choice> catalogue(SharedPreferences preferences, boolean voices) throws Exception {
        Map<String, ?> values = preferences.getAll();
        String endpoint = setting(values, "host", "");
        boolean allowLanHttp = endpoint.equals(setting(values, "host.http-consent", ""));
        return catalogue(endpoint, decryptToken(setting(values, "host.token", "")), voices, allowLanHttp);
    }

    static List<Choice> catalogue(String endpoint, String token, boolean voices, boolean allowLanHttp) throws Exception {
        String path = voices ? "/v1/audio/voices" : "/v1/models";
        JSONArray entries;
        try (VoiceStudioConnection request = new VoiceStudioConnection(endpoint, path, allowLanHttp)) {
            int response = request.send(token, null);
            if (voices && response == 404) {
                try (VoiceStudioConnection legacy =
                             new VoiceStudioConnection(endpoint, "/v1/voices", allowLanHttp)) {
                    status(legacy.send(token, null));
                    entries = readCatalogue(legacy, true);
                }
            } else {
                status(response);
                entries = readCatalogue(request, voices);
            }
        }
        List<Choice> choices = new ArrayList<>();
        for (int index = 0; index < Math.min(entries.length(), 200); index++) {
            JSONObject entry = entries.optJSONObject(index);
            if (entry != null) {
                String id = entry.optString(voices ? "voice_id" : "id");
                if (!id.isEmpty() && !id.equals(voices ? UnitsData.Constants.DEFAULT_USAGE : "tts-1")) {
                    choices.add(new Choice(id, entry.optString("name", id)));
                }
            }
        }
        return choices;
    }

    private static JSONArray readCatalogue(VoiceStudioConnection request, boolean voices) throws Exception {
        byte[] body = BookStore.read(request.response(), 1024 * 1024);
        JSONArray entries = new JSONObject(new String(body, StandardCharsets.UTF_8))
                .optJSONArray(voices ? "voices" : "data");
        if (entries == null) {
            throw new IOException("地址未返回 VoiceStudio 列表");
        }
        return entries;
    }

    private void remote(File file, String voice, String language, float speed, String text) throws Exception {
        Map<String, ?> values = prefs(context).getAll();
        String endpoint = setting(values, "host", "");
        if (endpoint.isEmpty()) {
            throw new IOException("请先连接 VoiceStudio");
        }
        String token = decryptToken(setting(values, "host.token", ""));
        boolean allowLanHttp = endpoint.equals(setting(values, "host.http-consent", ""));
        JSONObject body = new JSONObject();
        body.put("input", text);
        body.put("model", setting(values, "host.model", "tts-1"));
        body.put("voice", voice);
        body.put("language", Locale.forLanguageTag(language).getLanguage());
        body.put("speed", speed);
        body.put("response_format", "wav");
        VoiceStudioConnection request = new VoiceStudioConnection(endpoint, "/v1/audio/speech", allowLanHttp);
        openRequest.set(request);
        try (VoiceStudioConnection connection = request) {
            status(connection.send(token, body.toString().getBytes(StandardCharsets.UTF_8)));
            saveWave(connection.response(), file);
        } finally {
            openRequest.compareAndSet(request, null);
        }
    }

    private static void saveWave(InputStream input, File file) throws IOException {
        try (DataInputStream audio = new DataInputStream(input);
             FileOutputStream output = new FileOutputStream(file)) {
            byte[] header = new byte[12];
            try {
                audio.readFully(header);
            } catch (IOException failure) {
                throw new IOException("服务器未返回有效音频");
            }
            if (!"RIFF".equals(new String(header, 0, 4, StandardCharsets.US_ASCII))
                    || !"WAVE".equals(new String(header, 8, 4, StandardCharsets.US_ASCII))) {
                throw new IOException("服务器未返回 WAV 音频");
            }
            output.write(header);
            byte[] buffer = new byte[32768];
            int remaining = MAX_AUDIO - header.length;
            int count;
            while ((count = audio.read(buffer)) != -1) {
                if (count > remaining) {
                    throw new IOException("返回的音频过长");
                }
                output.write(buffer, 0, count);
                remaining -= count;
            }
        }
    }

    private static void status(int response) throws IOException {
        if (response == 200) {
            return;
        }
        if (response == 401 || response == 403) {
            throw new IOException("VoiceStudio 拒绝连接，请检查密钥");
        }
        if (response == 429 || response == 503) {
            throw new IOException("VoiceStudio 正忙，点按重试");
        }
        throw new IOException("VoiceStudio 请求失败（" + response + "）");
    }
}
