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
