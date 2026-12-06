package com.opedread;

import android.content.res.AssetManager;
import android.util.Log;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/* JADX INFO: loaded from: classes.dex */
final class VoiceVoxCatalog {
    private static final String DICTIONARY_ID = "voicevox-open-jtalk";
    private static final String MODEL_PREFIX = "voicevox-vvm-";
    static final String SOURCE = "voicevox";
    final VoicePacks.Pack dictionary;
    final VoiceVoxDictionary dictionaryData;
    final List<VoicePacks.Pack> models;
    private final Map<String, Terms> roles;
    private final Map<String, Style> styles;

    static final class Terms {
        final String credit;
        final String note;
        final String url;

        private Terms(JSONObject jSONObject) throws JSONException {
            this.credit = jSONObject.getString("credit");
            this.note = jSONObject.getString("note");
            this.url = jSONObject.getString("terms");
        }
    }

    static final class Style {
        final int id;
        final String name;
        final VoicePacks.Pack pack;
        final String role;

        private Style(JSONObject jSONObject, VoicePacks.Pack pack) throws JSONException {
            this.id = Integer.parseInt(jSONObject.getString("id"));
            this.name = jSONObject.getString("character") + " · " + jSONObject.getString("style");
            this.role = jSONObject.getString("role");
            this.pack = pack;
        }
    }

    private VoiceVoxCatalog() {
        this.dictionary = null;
        this.dictionaryData = null;
        this.models = Collections.EMPTY_LIST;
        this.styles = Collections.EMPTY_MAP;
        this.roles = Collections.EMPTY_MAP;
    }

    private VoiceVoxCatalog(JSONObject jSONObject) throws JSONException {
        this.dictionary = new VoicePacks.Pack(jSONObject.getJSONObject("dictionary"));
        this.dictionaryData = new VoiceVoxDictionary(jSONObject.getJSONObject("dictionaryFiles"));
        this.styles = new LinkedHashMap();
        this.roles = new LinkedHashMap();
        ArrayList arrayList = new ArrayList();
        JSONArray jSONArray = jSONObject.getJSONArray("models");
        for (int i = 0; i < jSONArray.length(); i++) {
            JSONObject jSONObject2 = jSONArray.getJSONObject(i);
            VoicePacks.Pack pack = new VoicePacks.Pack(jSONObject2);
            arrayList.add(pack);
            JSONArray jSONArray2 = jSONObject2.getJSONArray("styles");
            for (int i2 = 0; i2 < jSONArray2.length(); i2++) {
                Style style = new Style(jSONArray2.getJSONObject(i2), pack);
                this.styles.put(Integer.toString(style.id), style);
            }
        }
        this.models = Collections.unmodifiableList(arrayList);
        JSONObject jSONObject3 = jSONObject.getJSONObject("roles");
        Iterator<String> itKeys = jSONObject3.keys();
        while (itKeys.hasNext()) {
            String next = itKeys.next();
            this.roles.put(next, new Terms(jSONObject3.getJSONObject(next)));
        }
    }

    static VoiceVoxCatalog load(AssetManager assetManager) {
        try {
            return new VoiceVoxCatalog(new JSONObject(new String(BookStore.read(assetManager.open("voicevox-catalog.json"), 98304), StandardCharsets.UTF_8)));
        } catch (IOException | IllegalArgumentException | JSONException e) {
            Log.e("OpedRead", "Unable to read VOICEVOX catalog", e);
            return new VoiceVoxCatalog();
        }
    }

    static boolean isDictionary(String str) {
        return DICTIONARY_ID.equals(str);
    }

    static boolean isModel(String str) {
        return str.startsWith(MODEL_PREFIX);
    }

    static boolean isPack(String str) {
        return isDictionary(str) || isModel(str);
    }

    Style style(String str) {
        return this.styles.get(str);
    }

    Terms terms(String str) {
        return this.roles.get(str);
    }

    VoicePacks.Pack find(String str) {
        if (isDictionary(str)) {
            return this.dictionary;
        }
        for (VoicePacks.Pack pack : this.models) {
            if (pack.id.equals(str)) {
                return pack;
            }
        }
        return null;
    }

    List<String> roles(VoicePacks.Pack pack) {
        ArrayList arrayList = new ArrayList();
        for (Style style : this.styles.values()) {
            if (style.pack == pack && !arrayList.contains(style.role)) {
                arrayList.add(style.role);
            }
        }
        return arrayList;
    }

    List<Synthesis.Choice> available(VoicePacks voicePacks) {
        ArrayList arrayList = new ArrayList();
        if (voicePacks.supportsVoiceVox && voicePacks.ready(this.dictionary)) {
            for (VoicePacks.Pack pack : this.models) {
                if (voicePacks.ready(pack)) {
                    for (Style style : this.styles.values()) {
                        if (style.pack == pack) {
                            arrayList.add(new Synthesis.Choice(Integer.toString(style.id), style.name));
                        }
                    }
                }
            }
        }
        return arrayList;
    }

    boolean ready(VoicePacks voicePacks) {
        if (voicePacks.supportsVoiceVox && voicePacks.ready(this.dictionary)) {
            Iterator<VoicePacks.Pack> it = this.models.iterator();
            while (it.hasNext()) {
                if (voicePacks.ready(it.next())) {
                    return true;
                }
            }
        }
        return false;
    }

    String selected(VoicePacks voicePacks, String str) {
        Style style = style(str);
        if (style == null || !voicePacks.ready(style.pack)) {
            List<Synthesis.Choice> listAvailable = available(voicePacks);
            if (!listAvailable.isEmpty()) {
                return listAvailable.get(0).value;
            }
        }
        return str;
    }
}
