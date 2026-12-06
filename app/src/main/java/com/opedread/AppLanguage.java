package com.opedread;

import android.app.Activity;
import android.app.LocaleManager;
import android.content.Context;
import android.graphics.Color;
import android.os.Build;
import android.os.LocaleList;
import android.util.JsonReader;
import android.util.Log;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class AppLanguage {
    private static final String LANGUAGE_PREFERENCES = "app_language";
    private static final String LANGUAGE_TAG = "tag";
    private static final Pattern CHARACTER_PACK = Pattern.compile("(.+?) 等 (\\d+) 个角色");
    private static volatile Context context;
    private static volatile Map<String, String> englishText;

    static void init(Context application) {
        context = application.getApplicationContext();
    }

    private static boolean english() {
        Context app = context;
        if (app != null && Build.VERSION.SDK_INT < 33) {
            String choice = app.getSharedPreferences(LANGUAGE_PREFERENCES, Context.MODE_PRIVATE)
                    .getString(LANGUAGE_TAG, "");
            if (!choice.isEmpty()) {
                return "en".equals(choice);
            }
        }
        Locale active = app == null ? null : app.getResources().getConfiguration().getLocales().get(0);
        if (active == null) {
            active = Locale.getDefault();
        }
        return !"zh".equals(active.getLanguage());
    }

    static void addShelfSwitch(Activity activity, Ui ui, LinearLayout toolbar) {
        boolean showingEnglish = english();
        String targetLocale = showingEnglish ? "zh-Hans" : "en";
        TextView button = ui.text(showingEnglish ? "中" : "EN", 14.0f, ui.paint.muted, true);
        button.setGravity(Gravity.CENTER);
        button.setMinWidth(ui.d(48.0f));
        button.setMinHeight(ui.d(48.0f));
        ui.padding(button, 8.0f, 0.0f, 8.0f, 0.0f);
        ui.interactive(button, Color.TRANSPARENT, 24.0f, () -> setLanguage(activity, targetLocale));
        String action = showingEnglish ? "Switch app language to Chinese" : "将界面语言切换为英文";
        ui.a11yButton(button, action);
        button.setTooltipText(action);
        toolbar.addView(button, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private static void setLanguage(Activity activity, String languageTag) {
        if (Build.VERSION.SDK_INT >= 33) {
            activity.getSystemService(LocaleManager.class)
                    .setApplicationLocales(LocaleList.forLanguageTags(languageTag));
        } else {
            activity.getSharedPreferences(LANGUAGE_PREFERENCES, Context.MODE_PRIVATE)
                    .edit().putString(LANGUAGE_TAG, languageTag).apply();
            activity.recreate();
        }
    }

    static Locale displayLocale() {
        return english() ? Locale.ENGLISH : Locale.SIMPLIFIED_CHINESE;
    }

    static String text(String value) {
        if (value == null || value.isEmpty() || !english() || context == null) {
            return value;
        }
        return translations().getOrDefault(value, value);
    }

    static String message(String value) {
        if (value != null && english() && value.endsWith("）")) {
            for (String prefix : new String[]{"音频输出已中断（", "VoiceStudio 请求失败（"}) {
                if (value.startsWith(prefix)) {
                    return text(prefix) + value.substring(prefix.length(), value.length() - 1) + ")";
                }
            }
        }
        return text(value);
    }

    static String packName(String value) {
        if (english()) {
            Matcher group = CHARACTER_PACK.matcher(value);
            if (group.matches()) {
                return group.group(1) + " and others (" + group.group(2) + " characters)";
            }
        }
        return text(value);
    }

    static String sampleAsset() {
        return english() ? "sample-en.txt" : "sample.txt";
    }

    static String sampleFilename() {
        return english() ? "Letters at Low Tide.txt" : "潮汐来信.txt";
    }

    static String bookCount(int count) {
        return english() ? count + (count == 1 ? " book" : " books") : count + " 本";
    }

    private static Map<String, String> translations() {
        Map<String, String> cached = englishText;
        return cached != null ? cached : loadTranslations();
    }

    private static synchronized Map<String, String> loadTranslations() {
        if (englishText != null) {
            return englishText;
        }
        Map<String, String> loaded = new HashMap<>();
        try (JsonReader reader = new JsonReader(new InputStreamReader(
                context.getAssets().open("ui-en.json"), StandardCharsets.UTF_8))) {
            reader.beginObject();
            while (reader.hasNext()) {
                loaded.put(reader.nextName(), reader.nextString());
            }
            reader.endObject();
        } catch (IOException e) {
            Log.e("OpedRead", "Could not load English strings", e);
            return Collections.emptyMap();
        }
        englishText = Collections.unmodifiableMap(loaded);
        return englishText;
    }
}
