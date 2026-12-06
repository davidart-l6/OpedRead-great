package com.opedread;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;
import org.jsoup.parser.Parser;
import org.jsoup.select.NodeTraversor;
import org.jsoup.select.NodeVisitor;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

final class EpubBook {
    private static final String FORMAT = "EPUB";
    private static final String MIME_TYPE = "application/epub+zip";
    private static final String PACKAGE_TYPE = "application/oebps-package+xml";
    private static final String NCX_TYPE = "application/x-dtbncx+xml";
    private static final int MAX_METADATA_BYTES = 2 * 1024 * 1024;
    private static final int MAX_SECTION_BYTES = 8 * 1024 * 1024;
    private static final int MAX_TEXT_CHARACTERS = 12 * 1024 * 1024;
    private static final int MAX_ARCHIVE_ENTRIES = 50_000;

    private final ZipFile zip;
    private int remainingBytes = 64 * 1024 * 1024;

    private EpubBook(ZipFile zip) {
        this.zip = zip;
    }

    static boolean supported(String filename, String mimeType) {
        return filename.toLowerCase(Locale.ROOT).endsWith(".epub") || MIME_TYPE.equals(mimeType);
    }

    static boolean isFormat(String format) {
        return FORMAT.equals(format);
    }

    static boolean hasArchiveHeader(BufferedInputStream source) throws IOException {
        source.mark(4);
        try {
            return source.read() == 'P' && source.read() == 'K' && source.read() == 3 && source.read() == 4;
        } finally {
            source.reset();
        }
    }

    static TextTools.Decoded read(File archive, String filename) throws IOException {
        try (ZipFile zip = new ZipFile(archive)) {
            if (zip.size() > MAX_ARCHIVE_ENTRIES) {
                throw new IOException("EPUB contents exceed the supported size");
            }
            return new EpubBook(zip).read(filename);
        }
    }

    private TextTools.Decoded read(String filename) throws IOException {
        String packagePath = packagePath();
        Set<String> protectedFiles = protectedFiles();
        if (protectedFiles.contains(packagePath)) {
            throw new IOException("The EPUB package is encrypted");
        }
        Element packageDocument = required(parse(packagePath, true), "package");
        Element metadata = child(packageDocument, "metadata");
        Element titleElement = metadata == null ? null : child(metadata, "title");
        String title = cleanTitle(titleElement == null ? "" : titleElement.text());
        if (title.isEmpty()) {
            title = cleanTitle(filename.replaceFirst("(?i)\\.epub$", ""));
        }

        Map<String, Element> manifest = new LinkedHashMap<>();
        for (Element item : required(packageDocument, "manifest").children()) {
            if ("item".equals(localName(item)) && !item.attr("id").isEmpty()) {
                manifest.put(item.attr("id"), item);
            }
        }
        Element spine = required(packageDocument, "spine");
        List<String> primary = new ArrayList<>();
        List<String> supplementary = new ArrayList<>();
        for (Element itemRef : spine.children()) {
            if (!"itemref".equals(localName(itemRef))) {
                continue;
            }
            Link section = readableItem(packagePath, manifest, itemRef.attr("idref"));
            if (section != null) {
                List<String> readingOrder = "no".equalsIgnoreCase(itemRef.attr("linear"))
                        ? supplementary : primary;
                readingOrder.add(section.path);
            }
        }

        Map<String, List<TocLink>> toc = tableOfContents(packagePath, manifest, spine, protectedFiles);
        StringBuilder bookText = new StringBuilder();
        List<TextTools.Chapter> chapters = new ArrayList<>();
        for (String path : primary.isEmpty() ? supplementary : primary) {
            if (protectedFiles.contains(path)) {
                throw new IOException("The EPUB contains encrypted reading sections");
            }
            Document document = parse(path, false);
            List<TocLink> links = toc.getOrDefault(path, Collections.emptyList());
            Passage passage = new Passage();
            NodeTraversor.traverse(passage, document.body());
            appendSection(bookText, chapters, passage, links, document.title(), title);
        }
        if (chapters.isEmpty()) {
            throw new IOException("The EPUB has no readable text");
        }
        return new TextTools.Decoded(bookText.toString(), FORMAT, title.isEmpty() ? null : title, chapters);
    }

    private String packagePath() throws IOException {
        Document container = parse("META-INF/container.xml", true);
        Element rootFiles = required(container, "rootfiles");
        for (Element item : rootFiles.children()) {
            if ("rootfile".equals(localName(item)) && PACKAGE_TYPE.equals(item.attr("media-type"))) {
                Link target = link("", item.attr("full-path"));
                if (target != null && zip.getEntry(target.path) != null) {
                    return target.path;
                }
            }
        }
        throw new IOException("The EPUB package document is missing");
    }

    private Set<String> protectedFiles() throws IOException {
        Set<String> result = new HashSet<>();
        if (zip.getEntry("META-INF/encryption.xml") == null) {
            return result;
        }
        Document encryption = parse("META-INF/encryption.xml", true);
        for (Element item : encryption.getAllElements()) {
            if ("cipherreference".equals(localName(item))) {
                Link target = link("", item.attr("URI"));
                if (target != null) {
                    result.add(target.path);
                }
            }
        }
        return result;
    }

    private Map<String, List<TocLink>> tableOfContents(String packagePath, Map<String, Element> manifest,
                                                       Element spine, Set<String> protectedFiles) throws IOException {
        Map<String, List<TocLink>> links = new HashMap<>();
        Element ncx = manifest.get(spine.attr("toc"));
        for (Element item : manifest.values()) {
            if (ncx == null && NCX_TYPE.equals(item.attr("media-type"))) {
                ncx = item;
            }
            if (!hasToken(item.attr("properties"), "nav")) {
                continue;
            }
            Link source = link(packagePath, item.attr("href"));
            if (!available(source, protectedFiles)) {
                continue;
            }
            for (Element nav : parse(source.path, false).getElementsByTag("nav")) {
                if (hasToken(nav.attr("epub:type"), "toc") || hasToken(nav.attr("role"), "doc-toc")) {
                    for (Element anchor : nav.getElementsByTag("a")) {
                        addTocLink(links, link(source.path, anchor.attr("href")), anchor.text());
                    }
                    if (!links.isEmpty()) {
                        return links;
                    }
                }
            }
        }

        Link source = ncx == null ? null : link(packagePath, ncx.attr("href"));
        if (available(source, protectedFiles)) {
            for (Element point : parse(source.path, true).getAllElements()) {
                if (!"navpoint".equals(localName(point))) {
                    continue;
                }
                Element label = child(point, "navlabel");
                Element content = child(point, "content");
                if (label != null && content != null) {
                    addTocLink(links, link(source.path, content.attr("src")), label.text());
                }
            }
        }
        return links;
    }

    private boolean available(Link source, Set<String> protectedFiles) {
        return source != null && zip.getEntry(source.path) != null && !protectedFiles.contains(source.path);
    }

    private static Link readableItem(String packagePath, Map<String, Element> manifest, String id) {
        Set<String> seen = new HashSet<>();
        while (seen.add(id)) {
            Element item = manifest.get(id);
            if (item == null) {
                break;
            }
            String type = item.attr("media-type");
            if (("application/xhtml+xml".equals(type) || "text/html".equals(type))
                    && !hasToken(item.attr("properties"), "nav")) {
                Link source = link(packagePath, item.attr("href"));
                if (source != null) {
                    return source;
                }
            }
            id = item.attr("fallback");
        }
        return null;
    }

    private static void addTocLink(Map<String, List<TocLink>> links, Link target, String rawTitle) {
        String title = cleanTitle(rawTitle);
        if (target != null && !title.isEmpty()) {
            links.computeIfAbsent(target.path, key -> new ArrayList<>()).add(new TocLink(target.fragment, title));
        }
    }

    private static void appendSection(StringBuilder bookText, List<TextTools.Chapter> chapters, Passage passage,
                                      List<TocLink> links, String documentTitle, String bookTitle) throws IOException {
        String section = passage.text.toString();
        if (section.isEmpty()) {
            return;
        }
        if (bookText.length() + section.length() + 2 > MAX_TEXT_CHARACTERS) {
            throw new IOException("EPUB text exceeds the supported size");
        }
        if (bookText.length() > 0) {
            bookText.append("\n\n");
        }
        int start = bookText.length();
        bookText.append(section);

        Map<Integer, String> positions = new TreeMap<>();
        for (TocLink link : links) {
            Integer offset = link.fragment == null ? Integer.valueOf(0) : passage.anchors.get(link.fragment);
            if (offset == null) {
                continue;
            }
            int position = offset;
            while (position < section.length() && Character.isWhitespace(section.charAt(position))) {
                position++;
            }
            if (position < section.length()) {
                positions.putIfAbsent(position, link.title);
            }
        }
        String sectionTitle = passage.heading;
        if (sectionTitle.isEmpty() && !documentTitle.trim().equalsIgnoreCase(bookTitle)) {
            sectionTitle = cleanTitle(documentTitle);
        }
        if (sectionTitle.isEmpty()) {
            sectionTitle = AppLanguage.text("章节") + " " + (chapters.size() + 1);
        }
        positions.putIfAbsent(0, sectionTitle);
        for (Map.Entry<Integer, String> entry : positions.entrySet()) {
            chapters.add(new TextTools.Chapter(start + entry.getKey(), entry.getValue()));
        }
    }

    private Document parse(String path, boolean xml) throws IOException {
        ZipEntry entry = zip.getEntry(path);
        int limit = Math.min(remainingBytes, xml ? MAX_METADATA_BYTES : MAX_SECTION_BYTES);
        if (entry == null || entry.isDirectory()) {
            throw new IOException("The EPUB references a missing document");
        }
        if (entry.getSize() > limit || limit <= 0) {
            throw new IOException("EPUB contents exceed the supported size");
        }
        byte[] bytes = BookStore.read(zip.getInputStream(entry), limit);
        remainingBytes -= bytes.length;
        // Jsoup tokenizes local bytes, including legacy NCX doctypes, without
        // resolving DTDs or fetching any external resources.
        Parser parser = xml ? Parser.xmlParser() : Parser.htmlParser();
        return Jsoup.parse(new ByteArrayInputStream(bytes), null, "", parser);
    }

    private static String localName(Element element) {
        String name = element.normalName();
        return name.substring(name.lastIndexOf(':') + 1).toLowerCase(Locale.ROOT);
    }

    private static Element child(Element parent, String name) {
        for (Element element : parent.children()) {
            if (name.equals(localName(element))) {
                return element;
            }
        }
        return null;
    }

    private static Element required(Element root, String name) throws IOException {
        for (Element item : root.getAllElements()) {
            if (name.equals(localName(item))) {
                return item;
            }
        }
        throw new IOException("The EPUB metadata is incomplete");
    }

    private static boolean hasToken(String words, String token) {
        for (String word : words.split("\\s+")) {
            if (token.equals(word)) {
                return true;
            }
        }
        return false;
    }

    private static String cleanTitle(String value) {
        String title = value.replaceAll("[\\p{Cc}\\s]+", " ").trim();
        return title.codePointCount(0, title.length()) > 160
                ? title.substring(0, title.offsetByCodePoints(0, 160)).trim() : title;
    }

    private static Link link(String basePath, String reference) {
        if (reference.trim().isEmpty()) {
            return null;
        }
        try {
            URI requested = new URI(reference.trim().replace(" ", "%20"));
            if (requested.isAbsolute() || requested.getRawAuthority() != null || requested.getRawQuery() != null) {
                return null;
            }
            URI resolved = new URI(null, null, "/" + basePath, null).resolve(requested).normalize();
            String path = resolved.getPath();
            if (path == null || !path.startsWith("/") || path.indexOf('\\') >= 0 || path.indexOf(0) >= 0) {
                return null;
            }
            for (String segment : path.split("/")) {
                if ("..".equals(segment) || ".".equals(segment)) {
                    return null;
                }
            }
            return new Link(path.substring(1), resolved.getFragment());
        } catch (URISyntaxException failure) {
            return null;
        }
    }

    private static final class Link {
        final String path;
        final String fragment;

        Link(String path, String fragment) {
            this.path = path;
            this.fragment = fragment == null || fragment.isEmpty() ? null : fragment;
        }
    }

    private static final class TocLink {
        final String fragment;
        final String title;

        TocLink(String fragment, String title) {
            this.fragment = fragment;
            this.title = title;
        }
    }

    private static final class Passage implements NodeVisitor {
        final StringBuilder text = new StringBuilder();
        final Map<String, Integer> anchors = new HashMap<>();
        String heading = "";
        private int hiddenDepth = -1;
        private int pendingBreaks;
        private boolean pendingSpace;

        @Override
        public void head(Node node, int depth) {
            if (hiddenDepth >= 0) {
                return;
            }
            if (node instanceof TextNode) {
                append(((TextNode) node).getWholeText());
                return;
            }
            if (!(node instanceof Element)) {
                return;
            }
            Element element = (Element) node;
            String tag = element.normalName();
            if (skip(element, tag)) {
                hiddenDepth = depth;
                return;
            }
            addBreak(element, tag);
            String id = element.id();
            if (id.isEmpty() && "a".equals(tag)) {
                id = element.attr("name");
            }
            if (!id.isEmpty()) {
                anchors.putIfAbsent(id, text.length());
            }
            if (heading.isEmpty() && tag.length() == 2 && tag.charAt(0) == 'h'
                    && tag.charAt(1) >= '1' && tag.charAt(1) <= '6') {
                heading = cleanTitle(element.text());
            }
            if ("img".equals(tag)) {
                append(element.attr("alt"));
            }
        }

        @Override
        public void tail(Node node, int depth) {
            if (hiddenDepth >= 0) {
                if (hiddenDepth == depth) {
                    hiddenDepth = -1;
                }
                return;
            }
            if (node instanceof Element) {
                Element element = (Element) node;
                addBreak(element, element.normalName());
            }
        }

        private static boolean skip(Element element, String tag) {
            return element.hasAttr("hidden") || "true".equalsIgnoreCase(element.attr("aria-hidden"))
                    || "script".equals(tag) || "style".equals(tag) || "template".equals(tag)
                    || "rt".equals(tag) || "rp".equals(tag) || "nav".equals(tag)
                    || "iframe".equals(tag) || "svg".equals(tag);
        }

        private void addBreak(Element element, String tag) {
            if ("br".equals(tag) || "li".equals(tag) || "tr".equals(tag)) {
                pendingBreaks = Math.max(pendingBreaks, 1);
            } else if ("td".equals(tag) || "th".equals(tag)) {
                pendingSpace = true;
            } else if (element.tag().isBlock()) {
                pendingBreaks = Math.max(pendingBreaks, 2);
            }
        }

        private void append(String value) {
            for (int index = 0; index < value.length(); index++) {
                char character = value.charAt(index);
                if (Character.isWhitespace(character) || Character.isSpaceChar(character)) {
                    pendingSpace = true;
                    continue;
                }
                if (text.length() > 0) {
                    for (int line = 0; line < pendingBreaks; line++) {
                        text.append('\n');
                    }
                    if (pendingBreaks == 0 && pendingSpace) {
                        text.append(' ');
                    }
                }
                pendingBreaks = 0;
                pendingSpace = false;
                text.append(character);
            }
        }
    }
}
