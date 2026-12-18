package com.opedread;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

/** A placement in the reading text. Pixel data stays in the original EPUB. */
final class Illustration {
    static final int MAX_PLACEMENTS = 4096;
    static final int MAX_ENTRY_BYTES = 24 * 1024 * 1024;
    static final int MAX_PATH = 1024;
    private static final int INDEX_VERSION = 1;

    interface Probe {
        Size measure(InputStream stream) throws IOException;
    }

    static final class Size {
        final int width;
        final int height;

        Size(int width, int height) {
            this.width = width;
            this.height = height;
        }

        boolean supported() {
            return width > 0 && height > 0 && width <= 32768 && height <= 32768
                    && (long) width * height <= 100_000_000;
        }
    }

    final String path;
    final String alt;
    final Size size;
    enum Placement { BLOCK, INLINE, INITIAL }

    final Placement placement;
    final int captionLength;

    Illustration(String path, String alt, Size size, Placement placement, int captionLength) {
        this.path = path;
        this.alt = alt;
        this.size = size;
        this.placement = placement;
        this.captionLength = captionLength;
    }

    int length() {
        return placement == Placement.INITIAL ? alt.length() : 1;
    }

    static File indexFile(File textFile) {
        return new File(textFile.getParentFile(), textFile.getName() + ".images");
    }

    // Even an empty index marks a text-only EPUB as already inspected.
    static void save(File textFile, NavigableMap<Integer, Illustration> placements) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeInt(INDEX_VERSION);
            out.writeInt(placements.size());
            for (Map.Entry<Integer, Illustration> entry : placements.entrySet()) {
                Illustration picture = entry.getValue();
                out.writeInt(entry.getKey());
                out.writeUTF(picture.path);
                out.writeUTF(picture.alt);
                out.writeInt(picture.size.width);
                out.writeInt(picture.size.height);
                out.writeByte(picture.placement.ordinal());
                out.writeInt(picture.captionLength);
            }
        }
        BookStore.write(indexFile(textFile), bytes.toByteArray());
    }

    static NavigableMap<Integer, Illustration> load(File textFile, String text) throws IOException {
        NavigableMap<Integer, Illustration> placements = new TreeMap<>();
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(
                new FileInputStream(indexFile(textFile))))) {
            int version = in.readInt();
            int count = in.readInt();
            if (version != INDEX_VERSION || count < 0 || count > MAX_PLACEMENTS) {
                throw new IOException("Invalid EPUB image index");
            }
            int previous = -1;
            for (int i = 0; i < count; i++) {
                int offset = in.readInt();
                String path = in.readUTF();
                String alt = in.readUTF();
                Size size = new Size(in.readInt(), in.readInt());
                int kind = in.readUnsignedByte();
                if (kind >= Placement.values().length) {
                    throw new IOException("Unknown illustration placement");
                }
                Placement placement = Placement.values()[kind];
                int caption = in.readInt();
                boolean validAnchor = placement == Placement.INITIAL
                        ? !alt.isEmpty() && text.startsWith(alt, offset) : text.startsWith(" ", offset);
                if (offset <= previous || !validAnchor
                        || path.isEmpty() || path.length() > MAX_PATH || alt.length() > 320
                        || !size.supported() || caption < 0 || caption > 320
                        || (caption > 0 && offset + 2 + caption > text.length())) {
                    throw new IOException("Invalid EPUB image placement");
                }
                placements.put(offset, new Illustration(path, alt, size, placement, caption));
                previous = offset;
            }
        }
        return placements;
    }
}
