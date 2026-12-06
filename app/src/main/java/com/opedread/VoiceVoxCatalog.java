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

        private Terms(JSONObject metadata) throws JSONException {
            this.credit = metadata.getString("credit");
            this.note = metadata.getString("note");
            this.url = metadata.getString("terms");
        }
    }

    static final class Style {
        final int id;
        final String name;
        final VoicePacks.Pack pack;
        final String role;

        private Style(JSONObject metadata, VoicePacks.Pack pack) throws JSONException {
            this.id = Integer.parseInt(metadata.getString("id"));
            this.name = metadata.getString("character") + " · " + metadata.getString("style");
            this.role = metadata.getString("role");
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

    private VoiceVoxCatalog(JSONObject metadata) throws JSONException {
        this.dictionary = new VoicePacks.Pack(metadata.getJSONObject("dictionary"));
        this.dictionaryData = new VoiceVoxDictionary(metadata.getJSONObject("dictionaryFiles"));
        this.styles = new LinkedHashMap();
        this.roles = new LinkedHashMap();
        ArrayList arrayList = new ArrayList();
        JSONArray entries = metadata.getJSONArray("models");
        for (int index = 0; index < entries.length(); index++) {
            JSONObject jSONObject2 = entries.getJSONObject(index);
            VoicePacks.Pack pack = new VoicePacks.Pack(jSONObject2);
            arrayList.add(pack);
            JSONArray jSONArray2 = jSONObject2.getJSONArray("styles");
            for (int styleIndex = 0; styleIndex < jSONArray2.length(); styleIndex++) {
                Style style = new Style(jSONArray2.getJSONObject(styleIndex), pack);
                this.styles.put(Integer.toString(style.id), style);
            }
        }
        this.models = Collections.unmodifiableList(arrayList);
        JSONObject jSONObject3 = metadata.getJSONObject("roles");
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

    static boolean isDictionary(String packId) {
        return DICTIONARY_ID.equals(packId);
    }

    static boolean isModel(String packId) {
        return packId.startsWith(MODEL_PREFIX);
    }

    static boolean isPack(String packId) {
        return isDictionary(packId) || isModel(packId);
    }

    Style style(String styleId) {
        return this.styles.get(styleId);
    }

    Terms terms(String characterName) {
        return this.roles.get(characterName);
    }

    VoicePacks.Pack find(String packId) {
        if (isDictionary(packId)) {
            return this.dictionary;
        }
        for (VoicePacks.Pack pack : this.models) {
            if (pack.id.equals(packId)) {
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
            Iterator<VoicePacks.Pack> modelsIterator = this.models.iterator();
            while (modelsIterator.hasNext()) {
                if (voicePacks.ready(modelsIterator.next())) {
                    return true;
                }
            }
        }
        return false;
    }

    String selected(VoicePacks voicePacks, String styleId) {
        Style style = style(styleId);
        if (style == null || !voicePacks.ready(style.pack)) {
            List<Synthesis.Choice> listAvailable = available(voicePacks);
            if (!listAvailable.isEmpty()) {
                return listAvailable.get(0).value;
            }
        }
        return styleId;
    }
}
