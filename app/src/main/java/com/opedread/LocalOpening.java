package com.opedread;

import android.content.SharedPreferences;
import android.util.Log;
import java.io.IOException;

final class LocalOpening implements Runnable {
    private static Prepared ready;

    private final LocalVoice engine;
    private final BookStore.Book book;
    private final String text;
    private final int position;
    private final String source;
    private final String language;
    private final String voice;
    private final float speed;

    private LocalOpening(LocalVoice engine, Reader reader, String source, String language, String voice, float speed) {
        this.engine = engine;
        this.book = reader.book;
        this.text = reader.narrationText();
        this.position = reader.position();
        this.source = source;
        this.language = language;
        this.voice = voice;
        this.speed = speed;
    }

    static void schedule(String language, String source, LocalVoice engine, String voice,
                         SharedPreferences preferences, Reader reader) {
        if ("voicevox".equals(source)) {
            engine.warm(source, language, voice);
            return;
        }
        float speed = preferences.getFloat("speed", 1.0f);
        engine.warmOpening(new LocalOpening(engine, reader, source, language, voice, speed));
    }

    @Override
    public void run() {
        try {
            NarrationText.Section section = new NarrationText(text, book, position, language).next();
            if (section == null || matches(source, voice, language, speed, section)) {
                return;
            }
            LocalVoice.Clip clip = engine.render(source, voice, language, speed, section, null, () -> false);
            ready = new Prepared(source, voice, language, speed, section, clip);
        } catch (IOException | RuntimeException | LinkageError error) {
            Log.w("OpedRead", "Opening narration", error);
        } finally {
            engine.retainWarmEngine();
        }
    }

    static LocalVoice.Clip take(VoicePacks packs, String source, String voice, String language,
                                float speed, NarrationText.Section section) {
        if (!matches(source, voice, language, speed, section)) {
            return null;
        }
        if (!packs.ready(packs.find(source))) {
            clear();
            return null;
        }
        LocalVoice.Clip clip = ready.clip;
        clear();
        SpeechTiming.mark("opening_audio_reused", "offset=" + section.chunk.start);
        return clip;
    }

    static void clear() {
        ready = null;
    }

    private static boolean matches(String source, String voice, String language, float speed,
                                   NarrationText.Section section) {
        if (ready == null || !ready.source.equals(source) || !ready.voice.equals(voice)
                || !ready.language.equals(language) || Float.compare(ready.speed, speed) != 0) {
            return false;
        }
        NarrationText.Section saved = ready.section;
        return saved.tone == section.tone && saved.pauseMs == section.pauseMs
                && saved.chunk.start == section.chunk.start && saved.chunk.end == section.chunk.end
                && saved.chunk.words.equals(section.chunk.words);
    }

    private static final class Prepared {
        final String source;
        final String voice;
        final String language;
        final float speed;
        final NarrationText.Section section;
        final LocalVoice.Clip clip;

        Prepared(String source, String voice, String language, float speed, NarrationText.Section section,
                 LocalVoice.Clip clip) {
            this.source = source;
            this.voice = voice;
            this.language = language;
            this.speed = speed;
            this.section = section;
            this.clip = clip;
        }
    }
}
