package com.opedread;

import static org.junit.Assert.*;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.SystemClock;
import android.text.Spanned;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;

import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

@RunWith(AndroidJUnit4.class)
public class IllustratedEpubTest {
    private final Context context = ApplicationProvider.getApplicationContext();
    private final BookStore store = BookStore.get(context);

    @Test
    public void importsReopensRebuildsAndRemovesTheIndex() throws Exception {
        byte[] bytes = fixture();
        BookStore.Book original = add(bytes);
        File text = new File(context.getFilesDir(), "novels/" + original.textFile);
        File index = Illustration.indexFile(text);
        try {
            assertTrue(index.isFile());
            BookStore.Reading reading = store.open(original.id);
            assertEquals(4, reading.pictures.size());
            assertEquals(3, reading.book.chapters.size());
            assertEquals("Images/morning sea.jpg", reading.pictures.firstEntry().getValue().path);
            assertEquals(960, reading.pictures.firstEntry().getValue().size.width);
            assertEquals("At low tide.", reading.text.substring(reading.pictures.firstKey() + 2,
                    reading.pictures.firstKey() + 2 + reading.pictures.firstEntry().getValue().captionLength));
            int bookmark = reading.text.indexOf("The keeper");
            store.savePosition(original, bookmark);
            BookStore.write(index, new byte[]{1, 2, 3});
            BookStore.Reading rebuilt = store.open(original.id);
            assertEquals(bookmark, rebuilt.book.position);
            assertEquals(reading.text, rebuilt.text);
            assertEquals(reading.pictures.keySet(), rebuilt.pictures.keySet());
            assertFalse(store.add(new ByteArrayInputStream(bytes), "Copy.epub", false).added);
            assertEquals(4, Illustration.load(text, rebuilt.text).size());
        } finally {
            store.remove(original);
        }
        assertFalse(index.exists());
        assertFalse(text.exists());
    }

    @Test
    public void paginatesPortraitLandscapeAndLargeTypeWithoutLosingAFigure() throws Exception {
        BookStore.Book book = add(fixture());
        try {
            BookStore.Reading reading = store.open(book.id);
            for (int[] layout : new int[][]{{390, 660, 20}, {720, 335, 22}, {318, 405, 34},
                    {640, 1050, 26}, {774, 1411, 45}}) {
                verifyLayout(reading, layout[0], layout[1], layout[2]);
            }
        } finally {
            store.remove(book);
        }
    }

    private void verifyLayout(BookStore.Reading reading, int width, int height, int font) {
        TextPaint paint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        paint.setTextSize(font);
        paint.density = 2f;
        ReadingPage.Paginator paginator = new ReadingPage.Paginator(reading, paint, width, height, 6, false);
        List<Integer> found = new ArrayList<>();
        int offset = 0;
        int previousStart = -1;
        int pageCount = 0;
        while (offset < reading.text.length()) {
            assertTrue(++pageCount < 150);
            ReadingPage page = paginator.page(offset);
            assertTrue(page.end > offset);
            assertEquals(offset, page.start);
            if (previousStart >= 0) {
                assertEquals(previousStart, paginator.previousStart(page.start));
            }
            StaticLayout layout = StaticLayout.Builder.obtain(page.content, 0, page.content.length(),
                    paint, width).setIncludePad(false).setLineSpacing(6, 1).build();
            assertTrue("Clipping at " + width + " x " + height + ", offset " + offset
                    + ", content " + layout.getHeight(), layout.getHeight() <= height);
            for (IllustrationSpan span : page.illustrations()) {
                int index = ((Spanned) page.content).getSpanStart(span);
                found.add(page.start + index);
                assertTrue(span.imageWidth <= width && span.imageHeight <= height);
                if (span.picture.captionLength > 0) {
                    assertTrue(page.content.toString().contains("At low tide."));
                }
            }
            previousStart = page.start;
            offset = page.end;
        }
        assertEquals(new ArrayList<>(reading.pictures.keySet()), found);
    }

    @Test
    public void narrationPassesOverIllustrationsAndReadsTheCaptionOnce() throws Exception {
        BookStore.Book book = add(fixture());
        try {
            BookStore.Reading reading = store.open(book.id);
            NarrationText speech = new NarrationText(reading.text, book, 0, "en");
            StringBuilder narration = new StringBuilder();
            NarrationText.Section section;
            int last = 0;
            while ((section = speech.next()) != null) {
                assertTrue(section.chunk.start >= last);
                assertTrue(section.chunk.end > section.chunk.start);
                last = section.chunk.end;
                narration.append(section.chunk.words).append(' ');
            }
            String words = narration.toString();
            assertFalse(words.contains("Picture alternative"));
            assertFalse(words.contains("tall.png"));
            assertFalse(words.contains("\uFFFC"));
            assertTrue(words.contains("At low tide."));
            assertEquals(words.indexOf("At low tide."), words.lastIndexOf("At low tide."));
            assertTrue(words.contains("The keeper"));
            assertTrue(words.contains("After the chart"));
        } finally {
            store.remove(book);
        }
    }

    @Test
    public void adaptsOnlyMonochromeInkToPaperAndRetainsTheOriginalPixels() {
        Bitmap sample = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888);
        sample.eraseColor(Color.WHITE);
        Canvas canvas = new Canvas(sample);
        Paint stroke = new Paint();
        stroke.setColor(Color.BLACK);
        canvas.drawRect(10, 10, 30, 70, stroke);
        assertTrue(IllustrationLoader.isLineArt(sample));
        Illustration picture = new Illustration("art.png", "Figure", new Illustration.Size(96, 96),
                Illustration.Placement.BLOCK, 0);
        TextPaint paint = new TextPaint();
        paint.setTextSize(18);
        IllustrationSpan span = new IllustrationSpan(picture, paint, 96, 200, 0, false);
        int paper = 0xff171d1a;
        int ink = 0xffe6f0e9;
        span.setBitmap(sample, true, paper, ink);
        Bitmap rendered = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888);
        span.draw(new Canvas(rendered), " ", 0, 1, 0, 0, 96, 100, paint);
        assertEquals(paper, rendered.getPixel(50, 50));
        assertEquals(ink, rendered.getPixel(18, 50));
        assertEquals(Color.WHITE, sample.getPixel(50, 50));
        stroke.setColor(0xffae3c24);
        canvas.drawRect(18, 18, 44, 44, stroke);
        assertFalse(IllustrationLoader.isLineArt(sample));
    }

    @Test
    public void twoFingerGestureEnlargesThePictureWithoutEditingTheOriginal() throws Exception {
        BookStore.Book book = add(fixture());
        BookStore.Reading reading = store.open(book.id);
        IllustrationLoader loader = new IllustrationLoader(reading.original);
        Dialog[] dialog = new Dialog[1];
        try (ActivityScenario<MainActivity> activity = ActivityScenario.launch(MainActivity.class)) {
            activity.onActivity(screen -> {
                Illustration plate = reading.pictures.firstEntry().getValue();
                IllustrationSpan span = new IllustrationSpan(plate, new TextPaint(), 380, 600, 5, false);
                Bitmap sample = Bitmap.createBitmap(plate.size.width, plate.size.height, Bitmap.Config.ARGB_8888);
                sample.eraseColor(0xff227260);
                span.setBitmap(sample, false, Color.WHITE, Color.BLACK);
                dialog[0] = IllustrationPreview.show(screen, span, loader);
            });
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            activity.onActivity(screen -> {
                try {
                    IllustrationPreview preview = findPreview(dialog[0].getWindow().getDecorView());
                    assertNotNull(preview);
                    assertTrue(preview.isShown() && preview.getWidth() > 0);
                    Bitmap before = render(preview);
                    long now = SystemClock.uptimeMillis();
                    pointer(preview, now, 0, MotionEvent.ACTION_DOWN, 1, .16f);
                    pointer(preview, now, 18, MotionEvent.ACTION_POINTER_DOWN | (1 << 8), 2, .16f);
                    for (int step = 1; step <= 10; step++) {
                        pointer(preview, now, 18 + step * 16, MotionEvent.ACTION_MOVE, 2, .16f + step * .027f);
                    }
                    pointer(preview, now, 201, MotionEvent.ACTION_POINTER_UP | (1 << 8), 2, .43f);
                    pointer(preview, now, 219, MotionEvent.ACTION_UP, 1, .43f);
                    assertFalse("Pinch did not change the visible area", before.sameAs(render(preview)));
                    assertTrue(dialog[0].isShowing());
                } finally {
                    dialog[0].dismiss();
                }
            });
            assertEquals(book.hash, BookStore.hash(java.nio.file.Files.readAllBytes(reading.original.toPath())));
        } finally {
            loader.close();
            store.remove(book);
        }
    }

    private static IllustrationPreview findPreview(View view) {
        if (view instanceof IllustrationPreview) {
            return (IllustrationPreview) view;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int index = 0; index < group.getChildCount(); index++) {
                IllustrationPreview found = findPreview(group.getChildAt(index));
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static Bitmap render(View preview) {
        Bitmap sample = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(sample);
        canvas.scale(256f / preview.getWidth(), 256f / preview.getHeight());
        preview.draw(canvas);
        return sample;
    }

    private static void pointer(View view, long start, int elapsed, int action, int count, float radius) {
        MotionEvent.PointerProperties[] ids = new MotionEvent.PointerProperties[count];
        MotionEvent.PointerCoords[] points = new MotionEvent.PointerCoords[count];
        for (int index = 0; index < count; index++) {
            ids[index] = new MotionEvent.PointerProperties();
            ids[index].id = index;
            ids[index].toolType = MotionEvent.TOOL_TYPE_FINGER;
            points[index] = new MotionEvent.PointerCoords();
            points[index].x = view.getWidth() * (index == 0 ? 0.5f - radius : 0.5f + radius);
            points[index].y = view.getHeight() / 2f;
            points[index].size = 1;
            points[index].pressure = 1;
        }
        MotionEvent event = MotionEvent.obtain(start, start + elapsed, action, count, ids, points,
                0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0);
        view.dispatchTouchEvent(event);
        event.recycle();
    }

    private BookStore.Book add(byte[] bytes) throws IOException {
        return store.add(new ByteArrayInputStream(bytes), "Pictures.epub", false).book;
    }

    private static byte[] fixture() throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(buffer)) {
            entry(zip, "mimetype", "application/epub+zip");
            entry(zip, "META-INF/container.xml", "<container><rootfiles><rootfile full-path='package.opf' "
                    + "media-type='application/oebps-package+xml'/></rootfiles></container>");
            entry(zip, "package.opf", "<package><metadata><dc:title>" + UUID.randomUUID() + "</dc:title>"
                    + "</metadata><manifest><item id='a' href='Text/start.xhtml' media-type='application/xhtml+xml'/>"
                    + "<item id='b' href='Text/chart.xhtml' media-type='application/xhtml+xml'/>"
                    + "<item id='c' href='Text/end.xhtml' media-type='application/xhtml+xml'/></manifest>"
                    + "<spine><itemref idref='a'/><itemref idref='b'/><itemref idref='c'/></spine></package>");
            entry(zip, "Text/start.xhtml", "<h1>Morning</h1><p>The water had just turned. A ferry left "
                    + "the harbour and slipped behind the rocks. The wind blew from the east.</p>"
                    + "<figure><img src='../Images/morning%20sea.jpg' alt='Picture alternative'/>"
                    + "<figcaption>At low tide.</figcaption></figure><p>The keeper lit a lamp.</p>"
                    + "<img src='../Images/tall.png'/><p>A little later the boat returned.</p>");
            entry(zip, "Text/chart.xhtml", "<svg><image xlink:href='../Images/tall.png'/></svg>");
            entry(zip, "Text/end.xhtml", "<h1>After the chart</h1><img src='../Images/evening.webp'/>"
                    + "<p>The last ferry returned home.</p>");
            bitmap(zip, "Images/morning sea.jpg", 960, 500, Bitmap.CompressFormat.JPEG);
            bitmap(zip, "Images/tall.png", 200, 2200, Bitmap.CompressFormat.PNG);
            bitmap(zip, "Images/evening.webp", 540, 360, Bitmap.CompressFormat.WEBP);
        }
        return buffer.toByteArray();
    }

    private static void entry(ZipOutputStream zip, String name, String text) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(text.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private static void bitmap(ZipOutputStream zip, String name, int w, int h,
                               Bitmap.CompressFormat format) throws IOException {
        Bitmap art = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        art.eraseColor(0xff227260);
        zip.putNextEntry(new ZipEntry(name));
        assertTrue(art.compress(format, 94, zip));
        zip.closeEntry();
        art.recycle();
    }
}
