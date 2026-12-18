package com.opedread;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.TextView;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** One worker per open illustrated book. Only visible pictures are requested. */
final class IllustrationLoader {
    private final File archive;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ThreadPoolExecutor worker = new ThreadPoolExecutor(1, 1, 15, TimeUnit.SECONDS,
            new LinkedBlockingQueue<>(), task -> new Thread(task, "EPUB illustrations"));
    private final LruCache<String, Frame> cache;

    private static final class Frame {
        final Bitmap bitmap;
        final boolean lineArt;

        Frame(Bitmap bitmap) {
            this.bitmap = bitmap;
            this.lineArt = isLineArt(bitmap);
        }
    }
    private volatile int generation;
    private volatile boolean closed;

    IllustrationLoader(File archive) {
        this.archive = archive;
        worker.allowCoreThreadTimeOut(true);
        int limit = (int) Math.min(20 * 1024 * 1024, Runtime.getRuntime().maxMemory() / 10);
        cache = new LruCache<String, Frame>(limit) {
            @Override
            protected int sizeOf(String path, Frame frame) {
                return frame.bitmap.getAllocationByteCount();
            }
        };
    }

    static Illustration.Size measure(InputStream stream) {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeStream(stream, null, options);
        switch (options.outMimeType == null ? "" : options.outMimeType) {
            case "image/jpeg":
            case "image/png":
            case "image/gif":
            case "image/webp":
                return new Illustration.Size(options.outWidth, options.outHeight);
            default:
                return null;
        }
    }

    static int sampleSize(Illustration.Size size, int width, int height, int maxPixels) {
        int sample = 1;
        while (size.width / (sample * 2) >= Math.max(1, width)
                && size.height / (sample * 2) >= Math.max(1, height)) {
            sample *= 2;
        }
        while ((long) Math.ceil((double) size.width / sample) * Math.ceil((double) size.height / sample)
                > maxPixels || Math.max(size.width, size.height) / sample > 4096) {
            sample *= 2;
        }
        return sample;
    }

    // A sparse sample distinguishes monochrome printed ink from photographs.
    // This runs on the decoder thread and never alters the source pixels.
    static boolean isLineArt(Bitmap bitmap) {
        int[] row = new int[bitmap.getWidth()];
        int columns = Math.max(1, bitmap.getWidth() / 48);
        int rows = Math.max(1, bitmap.getHeight() / 48);
        int samples = 0;
        int paper = 0;
        int ink = 0;
        for (int y = 0; y < bitmap.getHeight(); y += rows) {
            bitmap.getPixels(row, 0, row.length, 0, y, row.length, 1);
            for (int x = 0; x < row.length; x += columns) {
                int pixel = row[x];
                samples++;
                if (Color.alpha(pixel) < 20) {
                    paper++;
                    continue;
                }
                int r = Color.red(pixel);
                int g = Color.green(pixel);
                int b = Color.blue(pixel);
                if (Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b)) > 10) {
                    return false;
                }
                if (r >= 235) {
                    paper++;
                } else if (r <= 90) {
                    ink++;
                }
            }
        }
        return ink > 0 && paper > samples * 0.40 && paper + ink > samples * 0.72;
    }

    void show(IllustrationSpan[] visible, TextView page, int paper, int ink) {
        generation++;
        // Stale page work exits before opening a ZIP. Keep pending zoom
        // requests alive if narration advances while the preview is open.
        for (IllustrationSpan span : visible) {
            int sample = sampleSize(span.picture.size, span.imageWidth, span.imageHeight, 2_500_000);
            load(span.picture, sample, false, frame -> {
                span.setBitmap(frame == null ? null : frame.bitmap, frame != null && frame.lineArt, paper, ink);
                page.invalidate();
            });
        }
    }

    void preview(Illustration picture, Consumer<Bitmap> ready) {
        int sample = sampleSize(picture.size, picture.size.width, picture.size.height, 4_000_000);
        load(picture, sample, true, frame -> ready.accept(frame == null ? null : frame.bitmap));
    }

    private void load(Illustration picture, int sample, boolean preview, Consumer<Frame> ready) {
        if (closed) {
            return;
        }
        String key = sample + "/" + picture.path;
        Frame cached = cache.get(key);
        if (cached != null) {
            ready.accept(cached);
            return;
        }
        int requested = generation;
        worker.execute(() -> {
            if (closed || (!preview && generation != requested)) {
                return;
            }
            Frame found = cache.get(key);
            Frame frame = found != null ? found : decode(picture, sample);
            if (closed) {
                return;
            }
            if (frame != null && !preview) {
                cache.put(key, frame);
            }
            main.post(() -> {
                if (!closed && (preview || requested == generation)) {
                    ready.accept(frame);
                }
            });
        });
    }

    private Frame decode(Illustration picture, int sample) {
        try (ZipFile zip = new ZipFile(archive)) {
            ZipEntry entry = zip.getEntry(picture.path);
            if (entry == null || entry.getSize() <= 0 || entry.getSize() > Illustration.MAX_ENTRY_BYTES) {
                return null;
            }
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = sample;
            options.inScaled = false;
            try (InputStream in = zip.getInputStream(entry)) {
                Bitmap bitmap = BitmapFactory.decodeStream(in, null, options);
                return bitmap == null ? null : new Frame(bitmap);
            }
        } catch (IOException | RuntimeException | OutOfMemoryError failed) {
            // Keep the rest of the page readable on low-memory devices.
            cache.evictAll();
            return null;
        }
    }

    void close() {
        closed = true;
        worker.shutdownNow();
        main.removeCallbacksAndMessages(null);
        cache.evictAll();
    }
}
