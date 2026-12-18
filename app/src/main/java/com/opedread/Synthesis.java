package com.opedread;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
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

final class Synthesis {
    static final String AUTO = "auto";
    private static final String KEY = "opedread.voice-studio";
    private static final int MAX_AUDIO = 25165824;
    static final String SERVER = "server";
    static final String DEFAULT_STUDIO_VOICE = "default";
    static final String SYSTEM = "system";
    static final String VOICEVOX = "voicevox";
    static final String PREF_SOURCE = "source";
    private final Context context;
    private final AtomicReference<VoiceStudioConnection> openRequest = new AtomicReference<>();
    private static final String[] AUTOMATIC_VOICE_PACKS = {"kokoro-multi-int8", "supertonic3-int8"};
    private static final String[] KOKORO_FEMALE = "001 002 003 004 005 006 007 008 017 018 019 021 022 023 024 026 027 028 032 036 038 039 040 042 043 044 046 047 048 049 051 059 060 067 070 071 072 073 074 075 076 077 078 079 083 084 085 086 087 088 090 092 093 094 099".split(" ");
    private static final String[] KOKORO_MALE = "009 010 011 012 013 014 015 016 020 025 029 030 031 033 034 035 037 041 045 050 052 053 054 055 056 057 058 061 062 063 064 065 066 068 069 080 081 082 089 091 095 096 097 098 100".split(" ");

    private static String selectedSource(SharedPreferences sharedPreferences) {
        String source = sharedPreferences.getString(PREF_SOURCE, AUTO);
        if (AUTO.equals(source) || SYSTEM.equals(source) || SERVER.equals(source) || LocalVoice.isLocal(source)) {
            return source;
        }
        sharedPreferences.edit().remove(PREF_SOURCE).apply();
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

    static String source(VoicePacks voicePacks, SharedPreferences sharedPreferences, String languageTag) {
        String configuredSource = selectedSource(sharedPreferences);
        String language = Locale.forLanguageTag(languageTag).getLanguage();
        boolean isJapanese = "ja".equals(language);
        if (!AUTO.equals(configuredSource) && (!VOICEVOX.equals(configuredSource) || (isJapanese && voicePacks.supportsVoiceVox))) {
            return configuredSource;
        }
        if (isJapanese && voicePacks.voiceVox.ready(voicePacks)) {
            return VOICEVOX;
        }
        for (String packId : AUTOMATIC_VOICE_PACKS) {
            VoicePacks.Pack packFind = voicePacks.find(packId);
            if (packFind != null && packFind.languages.contains(language) && voicePacks.ready(packFind)) {
                return packId;
            }
        }
        return SYSTEM;
    }

    static String sourceLabel(String source) {
        if (SYSTEM.equals(source)) {
            return AppLanguage.text("系统语音");
        }
        if (SERVER.equals(source)) {
            return AppLanguage.text("VoiceStudio · 电脑");
        }
        if ("kokoro-multi-int8".equals(source)) {
            return "VoiceStudio · Kokoro";
        }
        if ("supertonic3-int8".equals(source)) {
            return "VoiceStudio · Supertonic 3";
        }
        return VOICEVOX.equals(source) ? "VoiceStudio · VOICEVOX" : AppLanguage.text("VoiceStudio 优先");
    }

    static String voiceKey(String source, String languageTag) {
        return "voice." + source + "." + languageTag;
    }

    static String defaultVoice(String source, String languageTag) {
        if (VOICEVOX.equals(source)) {
            return "2";
        }
        if ("kokoro-multi-int8".equals(source)) {
            return languageTag.startsWith("zh") ? "3" : "0";
        }
        if ("supertonic3-int8".equals(source)) {
            return "0";
        }
        return SERVER.equals(source) ? DEFAULT_STUDIO_VOICE : "";
    }

    static String voice(VoicePacks voicePacks, SharedPreferences sharedPreferences, String source, String languageTag) {
        String savedVoice = sharedPreferences.getString(voiceKey(source, languageTag), defaultVoice(source, languageTag));
        return VOICEVOX.equals(source) ? voicePacks.voiceVox.selected(voicePacks, savedVoice) : savedVoice;
    }

    static final class Choice {
        final String name;
        final String value;

        Choice(String value, String name) {
            this.value = value;
            this.name = name;
        }
    }

    static List<Choice> localVoices(String source, String languageTag) {
        ArrayList arrayList = new ArrayList();
        int voiceIndex = 0;
        if ("kokoro-multi-int8".equals(source)) {
            if (languageTag.startsWith("zh")) {
                String[] femaleVoiceIds = KOKORO_FEMALE;
                int length = femaleVoiceIds.length;
                int slot = 3;
                int femaleIndex = 0;
                while (femaleIndex < length) {
                    String femaleVoiceId = femaleVoiceIds[femaleIndex];
                    int nextFemaleSlot = slot + 1;
                    arrayList.add(new Choice(Integer.toString(slot), AppLanguage.text("女声 ") + femaleVoiceId));
                    femaleIndex++;
                    slot = nextFemaleSlot;
                }
                String[] maleVoiceIds = KOKORO_MALE;
                int length2 = maleVoiceIds.length;
                int maleIndex = 0;
                while (maleIndex < length2) {
                    String maleVoiceId = maleVoiceIds[maleIndex];
                    int nextMaleSlot = slot + 1;
                    arrayList.add(new Choice(Integer.toString(slot), AppLanguage.text("男声 ") + maleVoiceId));
                    maleIndex++;
                    slot = nextMaleSlot;
                }
            } else {
                arrayList.add(new Choice("0", AppLanguage.text("Maple · 美式英语")));
                arrayList.add(new Choice("1", AppLanguage.text("Sol · 美式英语")));
                arrayList.add(new Choice("2", AppLanguage.text("Vale · 英式英语")));
            }
        }
        if ("supertonic3-int8".equals(source)) {
            while (voiceIndex < 10) {
                String voiceId = Integer.toString(voiceIndex);
                StringBuilder voiceLabel = new StringBuilder();
                voiceLabel.append(voiceIndex < 5 ? AppLanguage.text("女声 F") : AppLanguage.text("男声 M"));
                voiceLabel.append((voiceIndex % 5) + 1);
                arrayList.add(new Choice(voiceId, voiceLabel.toString()));
                voiceIndex++;
            }
        }
        return arrayList;
    }

    static final class Chunk {
        final int end;
        final int start;
        final String words;

        Chunk(int start, int end, String words) {
            this.start = start;
            this.end = end;
            this.words = words;
        }
    }

    static Chunk next(String text, BookStore.Book book, int offset, String languageTag) {
        int start = Math.max(0, Math.min(offset, text.length()));
        while (start < text.length() && (Character.isWhitespace(text.charAt(start)) || Character.isSpaceChar(text.charAt(start)))) {
            start++;
        }
        if (start >= text.length()) {
            return null;
        }
        int nextChapterIndex = book.chapterAt(start) + 1;
        int length = nextChapterIndex == book.chapters.size() ? text.length() : book.chapters.get(nextChapterIndex).start;
        Locale localeForLanguageTag = Locale.forLanguageTag(languageTag);
        String language = localeForLanguageTag.getLanguage();
        boolean eastAsian = language.equals("zh") || language.equals("ja") || language.equals("ko");
        int targetLength = eastAsian ? 105 : 215;
        int limit = Math.min(length, start + targetLength + (eastAsian ? 32 : 60));
        if (limit < text.length() && Character.isLowSurrogate(text.charAt(limit))) {
            limit--;
        }
        String passage = text.substring(start, limit);
        BreakIterator sentenceInstance = BreakIterator.getSentenceInstance(localeForLanguageTag);
        sentenceInstance.setText(passage);
        sentenceInstance.first();
        int boundary = 0;
        int cursor = 0;
        while (true) {
            int next = sentenceInstance.next();
            if (next == -1 || (next == passage.length() && limit < length)) {
                break;
            }
            if (boundary == 0) {
                boundary = next;
            }
            if (next > targetLength && cursor > 0) {
                break;
            }
            if (next >= targetLength || (eastAsian && next >= 53)) {
                cursor = next;
                break;
            }
            cursor = next;
        }
        if (cursor != 0) {
            boundary = cursor;
        }
        if (boundary == 0 || (limit < length && boundary < targetLength / 4 && passage.substring(0, boundary).trim().isEmpty())) {
            for (int preferredEnd = Math.min(targetLength, passage.length() - 1); preferredEnd > targetLength / 3; preferredEnd--) {
                char cCharAt = passage.charAt(preferredEnd);
                if ("。！？；，：、,;:\n—".indexOf(cCharAt) >= 0 || (!eastAsian && Character.isWhitespace(cCharAt))) {
                    boundary = preferredEnd + 1;
                    break;
                }
            }
        }
        if (boundary == 0) {
            BreakIterator characterInstance = BreakIterator.getCharacterInstance(localeForLanguageTag);
            characterInstance.setText(passage);
            boundary = characterInstance.preceding(Math.min(passage.length(), targetLength + 1));
            if (boundary < 1) {
                boundary = passage.length();
            }
        }
        return new Chunk(start, boundary + start, passage.substring(0, boundary).trim());
    }

    File makeRemote(String voice, String languageTag, float speed, String words) throws Exception {
        File file = new File(this.context.getCacheDir(), "narration");
        if (!file.isDirectory() && !file.mkdirs()) {
            throw new IOException("无法保存音频");
        }
        File audioFile = new File(file, UUID.randomUUID() + ".wav");
        try {
            remote(audioFile, voice, languageTag, speed, words);
            return audioFile;
        } catch (Throwable th) {
            audioFile.delete();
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
                generator.init(new KeyGenParameterSpec.Builder(KEY,
                        KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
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
                if (!id.isEmpty() && !id.equals(voices ? DEFAULT_STUDIO_VOICE : "tts-1")) {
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
