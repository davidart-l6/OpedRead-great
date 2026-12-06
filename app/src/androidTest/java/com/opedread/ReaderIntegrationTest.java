package com.opedread;

import static org.junit.Assert.*;

import android.app.LocaleManager;
import android.content.Context;
import android.os.Build;
import android.os.LocaleList;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.UUID;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class ReaderIntegrationTest {
    @Test
    public void importsTxtClassifiesChaptersAndReopensSavedProgress() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        BookStore store = BookStore.get(context);
        String text = "Chapter 1 The Harbor\n\nThe harbor was still.\n\n"
                + "Chapter 2 The Lantern\n\nThe keeper opened her notebook.\n\n" + UUID.randomUUID();
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        BookStore.Import imported = store.add(new ByteArrayInputStream(bytes), "QA Text.txt", false);
        try {
            assertTrue(imported.added);
            assertEquals(2, imported.book.chapters.size());
            BookStore.Import second = store.add(new ByteArrayInputStream(bytes), "QA Copy.txt", false);
            assertFalse(second.added);
            assertEquals(imported.book.id, second.book.id);
            BookStore.Book book = imported.book;
            store.savePosition(book, book.chapters.get(1).start);
            store.close();
            BookStore.Book reopened = store.book(book.id);
            assertEquals(book.chapters.get(1).start, reopened.position);
            assertEquals(1, reopened.chapterAt(reopened.position));
            assertEquals(1, store.getReadableDatabase().getVersion());
            assertEquals(text, store.text(reopened));

            NarrationText narration = new NarrationText(store.text(reopened), reopened, 0, "en");
            NarrationText.Section first = narration.next();
            assertEquals(NarrationText.Break.CHAPTER, first.tone);
            assertTrue(first.chunk.words.startsWith("Chapter 1"));
            assertTrue(narration.next().chunk.words.startsWith("The harbor"));
        } finally {
            store.remove(imported.book);
        }
    }

    @Test
    public void validatesModelBytesAndCancellation() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        byte[] bytes = "Fixture model bytes".getBytes(StandardCharsets.UTF_8);
        JSONObject entry = new JSONObject().put("path", "fixture.bin").put("size", bytes.length)
                .put("sha256", BookStore.hash(bytes));
        VoicePacks.Entry expected = new VoicePacks.Entry(entry);
        File file = File.createTempFile("opedread-qa-model-", ".bin", context.getCacheDir());
        try {
            Files.write(file.toPath(), bytes);
            assertTrue(VoicePacks.matches(file, expected, () -> false));
            assertThrows(IOException.class, () -> VoicePacks.matches(file, expected, () -> true));
            bytes[0] = 'X';
            Files.write(file.toPath(), bytes);
            assertFalse(VoicePacks.matches(file, expected, () -> false));
        } finally {
            file.delete();
        }
    }

    @Test
    public void languageSwitchPersistsAcrossRecreation() {
        Context app = ApplicationProvider.getApplicationContext();
        if (Build.VERSION.SDK_INT >= 33) {
            app.getSystemService(LocaleManager.class).setApplicationLocales(LocaleList.forLanguageTags("en"));
        } else {
            app.getSharedPreferences("app_language", Context.MODE_PRIVATE).edit().putString("tag", "en").commit();
        }
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(activity -> {
                View button = findText(activity.getWindow().getDecorView(), "中");
                assertNotNull(button);
                assertTrue(button.performClick());
            });
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            scenario.recreate();
            scenario.onActivity(activity -> assertNotNull(findText(activity.getWindow().getDecorView(), "EN")));
        } finally {
            if (Build.VERSION.SDK_INT >= 33) {
                app.getSystemService(LocaleManager.class).setApplicationLocales(LocaleList.getEmptyLocaleList());
            } else {
                app.getSharedPreferences("app_language", Context.MODE_PRIVATE).edit().remove("tag").apply();
            }
        }
    }

    private static View findText(View view, String value) {
        if (view instanceof TextView && value.contentEquals(((TextView) view).getText())) {
            return view;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View match = findText(group.getChildAt(i), value);
                if (match != null) {
                    return match;
                }
            }
        }
        return null;
    }
}
