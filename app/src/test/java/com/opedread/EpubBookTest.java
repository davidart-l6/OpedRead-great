package com.opedread;

import static org.junit.Assert.*;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class EpubBookTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder(new File("build"));

    private static final String BODY = "<h1 id='start'>潮の港 🌊</h1><p>مرحبا — Good evening.</p>";
    private static final String SECTION = "<item id='section' href='content.xhtml' media-type='application/xhtml+xml'/>";

    @Test
    public void readsEpub3NavAndMultipleAnchors() throws Exception {
        Map<String, String> entries = book(SECTION +
                "<item id='nav' href='nav.xhtml' media-type='application/xhtml+xml' properties='nav'/>");
        entries.put("Text/nav.xhtml", "<nav epub:type='toc'><a href='content.xhtml#start'>At the harbor</a>"
                + "<a href='content.xhtml#later'>灯台</a></nav>");
        entries.put("Text/content.xhtml", BODY + "<h2 id='later'>灯台へ</h2><p>Next part.</p>");
        TextTools.Decoded book = EpubBook.read(zip(entries), "fixture.epub");
        assertEquals("EPUB", book.charset);
        assertEquals("港の物語", book.title);
        assertEquals(2, book.chapters.size());
        assertEquals("At the harbor", book.chapters.get(0).title);
        assertEquals("灯台", book.chapters.get(1).title);
        assertTrue(book.text.substring(book.chapters.get(1).start).startsWith("灯台へ"));
        assertTrue(book.text.contains("مرحبا"));
        assertTrue(book.text.contains("🌊"));
    }

    @Test
    public void readsEpub2NcxWithInertDoctype() throws Exception {
        Map<String, String> entries = book(SECTION + "<item id='ncx' href='toc.ncx' media-type='application/x-dtbncx+xml'/>");
        entries.put("Text/toc.ncx", "<?xml version='1.0'?><!DOCTYPE ncx SYSTEM 'https://example.invalid/ncx.dtd'>"
                + "<ncx><navMap><navPoint><navLabel><text>The Harbor</text></navLabel>"
                + "<content src='content.xhtml#start'/></navPoint></navMap></ncx>");
        TextTools.Decoded book = EpubBook.read(zip(entries), "fixture.epub");
        assertEquals("The Harbor", book.chapters.get(0).title);
        assertEquals(0, book.chapters.get(0).start);
    }

    @Test
    public void missingAndInvalidNavFallsBackToHeading() throws Exception {
        Map<String, String> entries = book(SECTION +
                "<item id='nav' href='not-found.xhtml' media-type='application/xhtml+xml' properties='nav'/>");
        entries.put("Text/content.xhtml", "<h1>First cold evening<p>Unclosed XHTML is readable.");
        TextTools.Decoded book = EpubBook.read(zip(entries), "fixture.epub");
        assertTrue(book.chapters.get(0).title.startsWith("First cold evening"));
        assertTrue(book.text.contains("Unclosed XHTML is readable."));
    }

    @Test
    public void skipsScriptsAndExternalReferences() throws Exception {
        Map<String, String> entries = book(SECTION);
        entries.put("Text/content.xhtml", BODY
                + "<script>inert-script-marker</script><iframe src='https://example.invalid/book'></iframe>"
                + "<img src='https://example.invalid/cover' alt='Lantern illustration'>");
        TextTools.Decoded book = EpubBook.read(zip(entries), "fixture.epub");
        assertFalse(book.text.contains("inert-script-marker"));
        assertFalse(book.text.contains("https:"));
        assertTrue(book.text.contains("Lantern illustration"));
    }

    @Test
    public void rejectsBrokenArchiveAndIncompletePackage() throws Exception {
        File broken = temp.newFile();
        Files.write(broken.toPath(), new byte[]{'P', 'K', 3, 4});
        assertThrows(IOException.class, () -> EpubBook.read(broken, "broken.epub"));
        Map<String, String> entries = book(SECTION);
        entries.put("Text/package.opf", "<package><metadata><title>Missing package items</title></metadata></package>");
        File missing = zip(entries);
        assertThrows(IOException.class, () -> EpubBook.read(missing, "missing.epub"));
    }

    @Test
    public void rejectsReferencesOutsideArchiveRoot() throws Exception {
        for (String invalid : new String[]{"../../outside.xhtml", "%2e%2e/%2e%2e/outside.xhtml",
                "https://example.invalid/book", "content.xhtml?mode=remote"}) {
            Map<String, String> entries = book(SECTION.replace("content.xhtml", invalid));
            File archive = zip(entries);
            assertThrows(invalid, IOException.class, () -> EpubBook.read(archive, "outside.epub"));
        }
    }

    @Test
    public void rejectsCompressedSectionOverByteLimit() throws Exception {
        Map<String, String> entries = book(SECTION);
        entries.put("Text/content.xhtml", "<p>" + "a".repeat(8 * 1024 * 1024) + "</p>");
        File archive = zip(entries);
        assertTrue(archive.length() < 32 * 1024);
        IOException error = assertThrows(IOException.class, () -> EpubBook.read(archive, "large.epub"));
        assertTrue(error.getMessage().contains("size"));
    }

    @Test
    public void rejectsEncryptedTextButIgnoresObfuscatedFonts() throws Exception {
        Map<String, String> entries = book(SECTION);
        String encryption = "<encryption><EncryptedData><CipherData><CipherReference URI='%s'/>"
                + "</CipherData></EncryptedData></encryption>";
        entries.put("META-INF/encryption.xml", String.format(encryption, "Text/content.xhtml"));
        File protectedBook = zip(entries);
        assertThrows(IOException.class, () -> EpubBook.read(protectedBook, "protected.epub"));
        entries.put("META-INF/encryption.xml", String.format(encryption, "Fonts/body.otf"));
        assertTrue(EpubBook.read(zip(entries), "font.epub").text.contains("Good evening"));
    }

    @Test
    public void keepsPicturesCaptionsAndAnchorsAtTheirTextOffsets() throws Exception {
        Map<String, String> entries = book(SECTION
                + "<item id='nav' href='nav.xhtml' media-type='application/xhtml+xml' properties='nav'/>");
        entries.put("Text/nav.xhtml", "<nav epub:type='toc'><a href='content.xhtml#pic'>Harbor</a>"
                + "<a href='content.xhtml#next'>Second part</a></nav>");
        entries.put("Text/content.xhtml", "<h1>Sea 🌊</h1><figure id='pic'>"
                + "<img src='../Images/blue%20sea.png' alt='A blue sea'>"
                + "<figcaption>The first <em>ferry</em>.</figcaption></figure>"
                + "<h2 id='next'>The crossing</h2><img src='../Images/blue sea.png'/>");
        entries.put("Images/blue sea.png", "fixture");
        int[] probes = {0};
        TextTools.Decoded result = EpubBook.read(zip(entries), "book.epub", in -> {
            probes[0]++;
            assertEquals('f', in.read());
            return new Illustration.Size(1280, 720);
        });
        assertEquals(1, probes[0]);
        assertEquals(2, result.illustrations.size());
        int offset = result.illustrations.firstKey();
        assertEquals(offset, result.chapters.get(1).start);
        assertEquals(result.text.indexOf("The crossing"), result.chapters.get(2).start);
        Illustration picture = result.illustrations.get(offset);
        assertEquals("Images/blue sea.png", picture.path);
        assertEquals("A blue sea", picture.alt);
        assertEquals("The first ferry.", result.text.substring(offset + 2, offset + 2 + picture.captionLength));
        assertFalse(result.text.contains("A blue sea"));
        assertFalse(result.text.contains("\uFFFC"));
        assertEquals(' ', result.text.charAt(offset));
    }

    @Test
    public void keepsBitmapOnlyCoversAndIgnoresSvgScripts() throws Exception {
        Map<String, String> entries = book(SECTION);
        entries.put("Text/content.xhtml", "<svg><title>Storm at sea</title><script>hidden</script>"
                + "<image xlink:href='../Images/cover.jpg'/></svg>");
        entries.put("Images/cover.jpg", "cover");
        TextTools.Decoded cover = EpubBook.read(zip(entries), "book.epub", in -> new Illustration.Size(900, 1400));
        assertEquals(" ", cover.text);
        assertEquals(1, cover.chapters.size());
        assertEquals("Storm at sea", cover.illustrations.get(0).alt);
    }

    @Test
    public void preservesSpokenWordAcrossFloatingInitialsAndInlineIcons() throws Exception {
        Map<String, String> entries = book(SECTION);
        entries.put("Text/content.xhtml", "<h1>Ferry</h1><div class='figleft'><img alt='A' src='A.png'/></div>"
                + "<div class='unindent'>LICE went to sea.</div>"
                + "<p>North<img src='star.png' alt='Compass'/>bound.</p>");
        entries.put("Text/A.png", "A");
        entries.put("Text/star.png", "B");
        TextTools.Decoded result = EpubBook.read(zip(entries), "book.epub", in -> new Illustration.Size(70, 75));
        assertTrue(result.text.contains("ALICE went to sea."));
        assertTrue(result.text.contains("North bound."));
        assertEquals(Illustration.Placement.INITIAL, result.illustrations.firstEntry().getValue().placement);
        assertEquals(Illustration.Placement.INLINE, result.illustrations.lastEntry().getValue().placement);
    }

    @Test
    public void filtersUnsafeMissingEncryptedAndBrokenImagesWithoutLosingProse() throws Exception {
        Map<String, String> entries = book(SECTION);
        entries.put("Text/content.xhtml", BODY + "<img alt='Missing' src='no.png'/>"
                + "<img src='https://example.invalid/i.png' alt='Remote'/>"
                + "<img src='//example.invalid/i.png' alt='Remote host'/>"
                + "<img src='data:image/png;base64,ABC' alt='Embedded'/>"
                + "<img src='../../i.png' alt='Outside'/>"
                + "<img src='%2e%2e/%2e%2e/i.png' alt='Encoded'/>"
                + "<img src='i.png' alt='Encrypted'/>"
                + "<img hidden src='hidden.png' alt='Invisible'/>"
                + "<img src='oversize.png' alt='Oversize'/>"
                + "<img src='broken.png' alt='Broken'/><p>Keep reading.</p>");
        entries.put("META-INF/encryption.xml", "<encryption><CipherReference URI='Text/i.png'/></encryption>");
        entries.put("i.png", "outside");
        entries.put("Text/i.png", "locked");
        entries.put("Text/hidden.png", "hidden");
        entries.put("Text/oversize.png", "large");
        entries.put("Text/broken.png", "incomplete");
        int[] probes = {0};
        TextTools.Decoded result = EpubBook.read(zip(entries), "book.epub", in -> {
            probes[0]++;
            if (in.read() == 'l') {
                return new Illustration.Size(20000, 20000);
            }
            throw new IOException("No image");
        });
        assertEquals(2, probes[0]);
        assertTrue(result.illustrations.isEmpty());
        assertFalse(result.text.contains("Invisible"));
        assertTrue(result.text.contains("Encrypted"));
        assertTrue(result.text.contains("Broken"));
        assertTrue(result.text.contains("Keep reading."));
    }

    @Test
    public void remapsSavedPositionAroundAddedCoversAndRemovedDescriptions() {
        String oldText = "Cover art\n\nThe Last Ferry\n\nA blue painting of the sea\n\nThe tide turned at six.";
        String current = " \n\nThe Last Ferry\n \nThe tide turned at six.";
        assertEquals(0, BookStore.remapPosition(oldText, current, 0));
        assertEquals(current.length(), BookStore.remapPosition(oldText, current, oldText.length()));
        assertEquals(current.indexOf("The tide"), BookStore.remapPosition(oldText, current, oldText.indexOf("The tide")));
    }

    @Test
    public void limitsDecodeMemoryAndHandlesVeryTallArt() {
        assertEquals(1, IllustrationLoader.sampleSize(new Illustration.Size(180, 90), 200, 100, 1_000_000));
        assertEquals(4, IllustrationLoader.sampleSize(new Illustration.Size(4000, 3000), 980, 740, 2_500_000));
        assertEquals(8, IllustrationLoader.sampleSize(new Illustration.Size(10, 32768), 10, 950, 2_500_000));
    }

    @Test
    public void followsLocalSvgCoversObjectsAndImageSpineEntries() throws Exception {
        Map<String, String> entries = book(SECTION
                + "<item id='plate' href='../Art/plate.jpg' media-type='image/jpeg'/>");
        entries.put("Text/package.opf", entries.get("Text/package.opf")
                .replace("</spine>", "<itemref idref='plate'/></spine>"));
        entries.put("Text/content.xhtml", "<h1>The sea</h1><img src='../Art/wrap.svg' alt='Cover'/>"
                + "<object type='image/jpeg' data='../Art/plate.jpg'>No plate</object>"
                + "<object type='image/jpeg' data='missing.jpg'>Missing plate</object>"
                + "<img src='../Art/remote.svg' alt='Not local'/>");
        entries.put("Art/wrap.svg", "<svg><image xlink:href='plate.jpg'/></svg>");
        entries.put("Art/remote.svg", "<svg><image href='https://example.invalid/file.png'/></svg>");
        entries.put("Art/plate.jpg", "picture");
        TextTools.Decoded book = EpubBook.read(zip(entries), "book.epub", in -> new Illustration.Size(600, 900));
        assertEquals(3, book.illustrations.size());
        for (Illustration picture : book.illustrations.values()) {
            assertEquals("Art/plate.jpg", picture.path);
        }
        assertEquals(2, book.chapters.size());
        assertEquals(book.chapters.get(1).start, book.illustrations.lastKey().intValue());
        assertFalse(book.text.contains("No plate"));
        assertTrue(book.text.contains("Missing plate"));
        assertTrue(book.text.contains("Not local"));
    }

    @Test
    public void skipsBrokenPictureButKeepsItsAlternativeInTheSavedText() throws Exception {
        Map<String, String> entries = book(SECTION);
        entries.put("Text/content.xhtml", "<p>First</p><img src='wrong.jpg' alt='The beacon'/>"
                + "<p>Last</p><img src='bad.svg' alt='Diagram'/>");
        entries.put("Text/wrong.jpg", "not an image");
        entries.put("Text/bad.svg", "<svg><image href='bad.svg'/></svg>");
        TextTools.Decoded result = EpubBook.read(zip(entries), "book.epub", in -> null);
        assertTrue(result.illustrations.isEmpty());
        assertTrue(result.text.contains("The beacon"));
        assertTrue(result.text.contains("Diagram"));
        assertTrue(result.text.indexOf("First") < result.text.indexOf("Last"));
    }

    private static Map<String, String> book(String manifest) {
        Map<String, String> entries = new LinkedHashMap<>();
        entries.put("mimetype", "application/epub+zip");
        entries.put("META-INF/container.xml", "<container><rootfiles><rootfile full-path='Text/package.opf'"
                + " media-type='application/oebps-package+xml'/></rootfiles></container>");
        entries.put("Text/package.opf", "<package><metadata><dc:title>港の物語</dc:title></metadata>"
                + "<manifest>" + manifest + "</manifest><spine toc='ncx'>"
                + "<itemref idref='section'/></spine></package>");
        entries.put("Text/content.xhtml", BODY);
        return entries;
    }

    private File zip(Map<String, String> entries) throws Exception {
        File archive = temp.newFile();
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(archive.toPath()))) {
            for (Map.Entry<String, String> entry : entries.entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey()));
                zip.write(entry.getValue().getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        return archive;
    }
}
