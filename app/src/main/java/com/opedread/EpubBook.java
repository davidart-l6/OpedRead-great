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
import java.io.InputStream;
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
import java.util.NavigableMap;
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
    private final Illustration.Probe probe;
    private final Map<String, Illustration.Size> sizes = new HashMap<>();
    private final NavigableMap<Integer, Illustration> illustrations = new TreeMap<>();
    private int remainingImageBytes = 384 * 1024 * 1024;
    private final Map<String, Link> wrappers = new HashMap<>();
    private int remainingWrapperBytes = 8 * 1024 * 1024;
    private int placements;
    private int remainingBytes = 64 * 1024 * 1024;

    private EpubBook(ZipFile zip, Illustration.Probe probe) {
        this.zip = zip;
        this.probe = probe;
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
        return read(archive, filename, IllustrationLoader::measure);
    }

    static TextTools.Decoded read(File archive, String filename, Illustration.Probe probe) throws IOException {
        try (ZipFile zip = new ZipFile(archive)) {
            if (zip.size() > MAX_ARCHIVE_ENTRIES) {
                throw new IOException("EPUB contents exceed the supported size");
            }
            return new EpubBook(zip, probe).read(filename);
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
        List<SpineItem> primary = new ArrayList<>();
        List<SpineItem> supplementary = new ArrayList<>();
        for (Element itemRef : spine.children()) {
            if (!"itemref".equals(localName(itemRef))) {
                continue;
            }
            SpineItem section = readableItem(packagePath, manifest, itemRef.attr("idref"));
            if (section != null) {
                List<SpineItem> readingOrder = "no".equalsIgnoreCase(itemRef.attr("linear"))
                        ? supplementary : primary;
                readingOrder.add(section);
            }
        }

        Map<String, List<TocLink>> toc = tableOfContents(packagePath, manifest, spine, protectedFiles);
        StringBuilder bookText = new StringBuilder();
        List<TextTools.Chapter> chapters = new ArrayList<>();
        for (SpineItem section : primary.isEmpty() ? supplementary : primary) {
            String path = section.target.path;
            List<TocLink> links = toc.getOrDefault(path, Collections.emptyList());
            Passage passage = new Passage(path, protectedFiles);
            String documentTitle = "";
            if (section.raster) {
                // Some picture books put individual plates directly in the spine.
                Illustration plate = picture(section.target, "", protectedFiles);
                if (plate == null) {
                    continue;
                }
                passage.pictures.put(0, plate);
                passage.text.append('\uFFFC');
            } else {
                if (protectedFiles.contains(path)) {
                    throw new IOException("The EPUB contains encrypted reading sections");
                }
                Document document = parse(path, false);
                NodeTraversor.traverse(passage, document.body());
                documentTitle = document.title();
            }
            appendSection(bookText, chapters, passage, links, documentTitle, title);
        }
        if (chapters.isEmpty()) {
            throw new IOException("The EPUB has no readable text");
        }
        // Narration uses the same UTF-16 offsets as the page. An illustration is
        // silent whitespace until the paginator attaches its replacement span.
        for (Map.Entry<Integer, Illustration> entry : illustrations.entrySet()) {
            if (entry.getValue().placement != Illustration.Placement.INITIAL) {
                bookText.setCharAt(entry.getKey(), ' ');
            }
        }
        return new TextTools.Decoded(bookText.toString(), FORMAT, title.isEmpty() ? null : title,
                chapters, illustrations);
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

    private static final class SpineItem {
        final Link target;
        final boolean raster;

        SpineItem(Link target, boolean raster) {
            this.target = target;
            this.raster = raster;
        }
    }

    private static SpineItem readableItem(String packagePath, Map<String, Element> manifest, String id) {
        Set<String> seen = new HashSet<>();
        while (seen.add(id)) {
            Element item = manifest.get(id);
            if (item == null) {
                break;
            }
            String type = item.attr("media-type");
            boolean raster = "image/jpeg".equals(type) || "image/png".equals(type)
                    || "image/webp".equals(type) || "image/gif".equals(type);
            if (("application/xhtml+xml".equals(type) || "text/html".equals(type)
                    || "image/svg+xml".equals(type) || raster)
                    && !hasToken(item.attr("properties"), "nav")) {
                Link source = link(packagePath, item.attr("href"));
                if (source != null) {
                    return new SpineItem(source, raster);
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

    private void appendSection(StringBuilder bookText, List<TextTools.Chapter> chapters, Passage passage,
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
        for (Map.Entry<Integer, Illustration> entry : passage.pictures.entrySet()) {
            illustrations.put(start + entry.getKey(), entry.getValue());
        }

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

    // Only archive-relative references are accepted. Probe each distinct asset
    // once, including failures, so a damaged picture cannot block its chapter.
    private Illustration picture(Link target, String alt, Set<String> encrypted) {
        if (placements >= Illustration.MAX_PLACEMENTS || target == null
                || target.path.length() > Illustration.MAX_PATH || !available(target, encrypted)) {
            return null;
        }
        if (target.path.toLowerCase(Locale.ROOT).endsWith(".svg")) {
            target = wrappedImage(target.path);
        }
        if (target == null || target.path.length() > Illustration.MAX_PATH || !available(target, encrypted)) {
            return null;
        }
        String path = target.path;
        if (!sizes.containsKey(path)) {
            ZipEntry entry = zip.getEntry(path);
            long bytes = entry.getSize();
            if (bytes <= 0 || bytes > Illustration.MAX_ENTRY_BYTES || bytes > remainingImageBytes
                    || sizes.size() >= Illustration.MAX_PLACEMENTS) {
                return null;
            }
            remainingImageBytes -= (int) bytes;
            Illustration.Size size = null;
            try (InputStream source = zip.getInputStream(entry)) {
                size = probe.measure(source);
            } catch (IOException | RuntimeException ignored) {
                // Render alternative text if a platform codec rejects this image.
            }
            sizes.put(path, size);
        }
        Illustration.Size size = sizes.get(path);
        if (size == null || !size.supported()) {
            return null;
        }
        placements++;
        return new Illustration(path, cleanTitle(alt), size, Illustration.Placement.BLOCK, 0);
    }

    private static String imageHref(Element element) {
        return element.hasAttr("href") ? element.attr("href") : element.attr("xlink:href");
    }

    // Resolve a single local bitmap in an SVG cover, without running an SVG
    // engine, following nested wrappers or consuming the chapter byte budget.
    private Link wrappedImage(String path) {
        if (wrappers.containsKey(path)) {
            return wrappers.get(path);
        }
        ZipEntry entry = zip.getEntry(path);
        long size = entry.getSize();
        if (size <= 0 || size > 512 * 1024 || size > remainingWrapperBytes
                || wrappers.size() >= Illustration.MAX_PLACEMENTS) {
            return null;
        }
        remainingWrapperBytes -= (int) size;
        wrappers.put(path, null);
        try {
            byte[] bytes = BookStore.read(zip.getInputStream(entry), (int) size);
            Document wrapper = Jsoup.parse(new ByteArrayInputStream(bytes), null, "", Parser.xmlParser());
            Element svg = required(wrapper, "svg");
            for (Element element : svg.getAllElements()) {
                if ("image".equals(localName(element)) && !element.hasAttr("hidden")
                        && !"true".equalsIgnoreCase(element.attr("aria-hidden"))) {
                    Link image = link(path, imageHref(element));
                    wrappers.put(path, image);
                    return image;
                }
            }
        } catch (IOException | RuntimeException ignored) {
            // A malformed cover is optional.
        }
        return null;
    }

    private final class Passage implements NodeVisitor {
        private final String path;
        private final Set<String> encrypted;
        private final NavigableMap<Integer, Illustration> pictures = new TreeMap<>();
        private int captionOffset = -1;
        private boolean afterPicture;
        private Element continuation;

        Passage(String path, Set<String> encrypted) {
            this.path = path;
            this.encrypted = encrypted;
        }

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
            String tag = localName(element);
            if (skip(element, tag)) {
                hiddenDepth = depth;
                return;
            }
            addBreak(element, tag);
            if (element == continuation) {
                // A floating initial and the rest of the word sometimes live
                // in adjacent blocks. Preserve only spaces inside the second.
                pendingBreaks = 0;
                pendingSpace = false;
                continuation = null;
            }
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
                addPicture(element, element.attr("src"), element.attr("alt"));
            } else if ("object".equals(tag) && element.attr("type").startsWith("image/")) {
                Illustration object = resolve(element.attr("data"), element.attr("aria-label"));
                if (object != null) {
                    place(element, object);
                    hiddenDepth = depth;
                }
            } else if ("svg".equals(tag)) {
                // Many EPUB covers put the bitmap inside an SVG viewport.
                // Ignore scripts, styles and external documents in the wrapper.
                String label = element.attr("aria-label");
                Element title = child(element, "title");
                if (label.isEmpty() && title != null) {
                    label = title.text();
                }
                for (Element image : element.getAllElements()) {
                    if ("image".equals(localName(image)) && !skip(image, "image")) {
                        addPicture(image, imageHref(image), label);
                    }
                }
                hiddenDepth = depth;
            } else if (isCaption(element, tag) && afterPicture) {
                captionOffset = text.length() - 1;
            }
        }

        private Illustration resolve(String reference, String alternative) {
            return reference.length() > 4096 ? null : picture(link(path, reference), alternative, encrypted);
        }

        private void addPicture(Element element, String reference, String alternative) {
            Illustration picture = resolve(reference, alternative);
            if (picture == null) {
                append(alternative);
            } else {
                place(element, picture);
            }
        }

        private void place(Element element, Illustration picture) {
            Element wrapper = element.parent();
            Element next = wrapper == null ? null : wrapper.nextElementSibling();
            boolean floating = wrapper != null && wrapper.hasClass("figleft") && next != null
                    && next.hasClass("unindent");
            if ((floating || element.hasClass("dropcap") || element.hasClass("drop-cap"))
                    && picture.alt.matches("[\"'‘“]?\\p{L}")) {
                append(picture.alt);
                pictures.put(text.length() - picture.alt.length(), new Illustration(picture.path,
                        picture.alt, picture.size, Illustration.Placement.INITIAL, 0));
                if (floating) {
                    continuation = next;
                }
                return;
            }
            boolean inline = picture.size.height <= 80 && picture.size.width <= 128
                    && (hasText(element.previousSibling()) || hasText(element.nextSibling()));
            if (!inline) {
                pendingBreaks = 1;
            }
            append("\uFFFC");
            pictures.put(text.length() - 1, inline
                    ? new Illustration(picture.path, picture.alt, picture.size, Illustration.Placement.INLINE, 0) : picture);
            if (!inline) {
                afterPicture = true;
                pendingBreaks = 1;
            }
        }

        private boolean isCaption(Element element, String tag) {
            return "figcaption".equals(tag) || element.hasClass("caption");
        }

        private boolean hasText(Node sibling) {
            return sibling instanceof TextNode && !((TextNode) sibling).isBlank();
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
                String tag = localName(element);
                if (isCaption(element, tag) && captionOffset >= 0) {
                    Illustration previous = pictures.get(captionOffset);
                    int length = text.length() - captionOffset - 2;
                    if (previous != null && length > 0 && length <= 320 && pictures.lastKey() == captionOffset) {
                        pictures.put(captionOffset, new Illustration(previous.path, previous.alt,
                                previous.size, Illustration.Placement.BLOCK, length));
                    }
                    captionOffset = -1;
                }
                addBreak(element, tag);
            }
        }

        private boolean skip(Element element, String tag) {
            return element.hasAttr("hidden") || "true".equalsIgnoreCase(element.attr("aria-hidden"))
                    || "script".equals(tag) || "style".equals(tag) || "template".equals(tag)
                    || "rt".equals(tag) || "rp".equals(tag) || "nav".equals(tag)
                    || "iframe".equals(tag) || "foreignobject".equals(tag);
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
                if (afterPicture) {
                    pendingBreaks = 1;
                    afterPicture = false;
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
