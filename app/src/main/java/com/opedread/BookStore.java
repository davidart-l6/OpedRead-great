package com.opedread;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.NavigableMap;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import org.json.JSONException;

final class BookStore extends SQLiteOpenHelper {
    private static BookStore instance;
    private TextTools.ChapterModel chapterModel;
    private final Context context;
    private final File folder;
    private static final int MAX_IMPORT_BYTES = 48 * 1024 * 1024;
    private static final int MAX_EPUB_BYTES = 192 * 1024 * 1024;
    static final ExecutorService IO = Executors.newSingleThreadExecutor(task -> new Thread(task, "Library"));
    private static final String[] COLUMNS = {"id", "title", "hash", "text_file", "charset", "lang", "chapters", "length", "position", "opened", "sample"};

    @Override
    public void onUpgrade(SQLiteDatabase sQLiteDatabase, int oldVersion, int newVersion) {
    }

    static synchronized BookStore get(Context context) {
        if (instance == null) {
            instance = new BookStore(context.getApplicationContext());
        }
        return instance;
    }

    private BookStore(Context context) {
        super(context, "library.db", (SQLiteDatabase.CursorFactory) null, 1);
        this.context = context;
        this.folder = new File(context.getFilesDir(), "novels");
        setWriteAheadLoggingEnabled(true);
    }

    @Override
    public void onCreate(SQLiteDatabase sQLiteDatabase) {
        sQLiteDatabase.execSQL("CREATE TABLE novels (id INTEGER PRIMARY KEY, title TEXT NOT NULL, hash TEXT UNIQUE NOT NULL, text_file TEXT NOT NULL, charset TEXT NOT NULL, lang TEXT NOT NULL, chapters TEXT NOT NULL, length INTEGER NOT NULL, position INTEGER NOT NULL DEFAULT 0, updated INTEGER NOT NULL, opened INTEGER NOT NULL DEFAULT 0, sample INTEGER NOT NULL DEFAULT 0)");
    }

    static final class Book {
        final List<TextTools.Chapter> chapters;
        final String charset;
        final String hash;
        final long id;
        final String language;
        final int length;
        final long opened;
        final int position;
        final boolean sample;
        final String textFile;
        final String title;

        Book(Cursor cursor) {
            this.id = cursor.getLong(0);
            this.title = cursor.getString(1);
            this.hash = cursor.getString(2);
            this.textFile = cursor.getString(3);
            this.charset = cursor.getString(4);
            this.language = cursor.getString(5);
            this.chapters = chapters(cursor.getString(6));
            this.length = cursor.getInt(7);
            this.position = cursor.getInt(8);
            this.opened = cursor.getLong(9);
            this.sample = cursor.getInt(10) != 0;
        }

        int progress() {
            return BookStore.percent(this.position, this.length);
        }

        int chapterAt(int i) {
            int size = this.chapters.size();
            int lowerIndex = 0;
            while (lowerIndex + 1 < size) {
                int midpoint = (lowerIndex + size) >>> 1;
                if (this.chapters.get(midpoint).start <= i) {
                    lowerIndex = midpoint;
                } else {
                    size = midpoint;
                }
            }
            return lowerIndex;
        }
    }

    List<Book> books() {
        List<Book> books = new ArrayList<>();
        try (Cursor cursor = getReadableDatabase().query("novels", COLUMNS, null, null,
                null, null, "opened DESC, updated DESC, id DESC")) {
            while (cursor.moveToNext()) {
                books.add(new Book(cursor));
            }
        }
        return books;
    }

    Book book(long id) {
        return find("id", Long.toString(id));
    }

    private Book find(String column, String value) {
        try (Cursor cursor = getReadableDatabase().query("novels", COLUMNS,
                column + " = ?", new String[]{value}, null, null, null, "1")) {
            return cursor.moveToFirst() ? new Book(cursor) : null;
        }
    }

    static final class Import {
        final boolean added;
        final Book book;

        Import(Book book, boolean added) {
            this.book = book;
            this.added = added;
        }
    }

    Import add(InputStream input, String filename, boolean sample) throws IOException {
        return add(input, filename, sample, null);
    }

    synchronized Import add(InputStream input, String filename, boolean sample, String encoding) throws IOException {
        if (input == null) {
            throw new IOException("无法打开文件");
        }
        try (BufferedInputStream source = new BufferedInputStream(input)) {
            if (EpubBook.supported(filename, null) || EpubBook.hasArchiveHeader(source)) {
                return addEpub(source, filename, sample);
            }
            return addText(read(source, MAX_IMPORT_BYTES), filename, sample, encoding);
        }
    }

    private Import addText(byte[] bytes, String filename, boolean sample, String encoding) throws IOException {
        String hash = hash(bytes);
        Book existing = find("hash", hash);
        if (existing != null) {
            return new Import(existing, false);
        }
        TextTools.Decoded decoded = TextTools.decode(bytes, encoding);
        ensureFolder();
        return saveImport(decoded, filename, hash, sample, original -> write(original, bytes));
    }

    private Import addEpub(InputStream source, String filename, boolean sample) throws IOException {
        ensureFolder();
        File staged = File.createTempFile("import-", ".epub.tmp", folder);
        try {
            MessageDigest digest = sha256();
            try (FileOutputStream file = new FileOutputStream(staged);
                 DigestOutputStream output = new DigestOutputStream(file, digest)) {
                copyWithinLimit(source, output, MAX_EPUB_BYTES);
                file.getFD().sync();
            }
            String hash = hex(digest.digest());
            Book existing = find("hash", hash);
            if (existing != null) {
                return new Import(existing, false);
            }
            TextTools.Decoded decoded = EpubBook.read(staged, filename);
            return saveImport(decoded, filename, hash, sample, original -> {
                if (!staged.renameTo(original)) {
                    throw new IOException("无法保存到设备");
                }
            });
        } finally {
            staged.delete();
        }
    }

    private void ensureFolder() throws IOException {
        if (!folder.isDirectory() && !folder.mkdirs()) {
            throw new IOException("无法创建书架");
        }
    }

    private interface FileWriter {
        void write(File file) throws IOException;
    }

    private Import saveImport(TextTools.Decoded decoded, String filename, String hash,
                              boolean sample, FileWriter saveOriginal) throws IOException {
        File original = new File(folder, hash + ".original");
        File text = new File(folder, hash + "-" + UUID.randomUUID() + ".utf8");
        boolean inserted = false;
        try {
            saveOriginal.write(original);
            write(text, decoded.text.getBytes(StandardCharsets.UTF_8));
            if (EpubBook.isFormat(decoded.charset)) {
                Illustration.save(text, decoded.illustrations);
            }
            ContentValues values = values(decoded, text.getName());
            values.put("hash", hash);
            values.put("title", decoded.title == null ? title(filename) : decoded.title);
            values.put("sample", sample ? 1 : 0);
            values.put("updated", System.currentTimeMillis());
            long id = getWritableDatabase().insertOrThrow("novels", null, values);
            inserted = true;
            return new Import(book(id), true);
        } finally {
            if (!inserted) {
                original.delete();
                Illustration.indexFile(text).delete();
                text.delete();
            }
        }
    }

    Book recode(Book book, String encoding) throws IOException {
        if (EpubBook.isFormat(book.charset)) {
            return book;
        }
        File original = new File(folder, book.hash + ".original");
        TextTools.Decoded decoded = TextTools.decode(read(new FileInputStream(original), MAX_IMPORT_BYTES), encoding);
        File text = new File(folder, book.hash + "-" + UUID.randomUUID() + ".utf8");
        boolean updated = false;
        try {
            write(text, decoded.text.getBytes(StandardCharsets.UTF_8));
            ContentValues values = values(decoded, text.getName());
            values.put("position", (int) ((long) book.position * decoded.text.length() / Math.max(1, book.length)));
            if (getWritableDatabase().update("novels", values, "id = ? AND text_file = ?",
                    new String[] {Long.toString(book.id), book.textFile}) == 0) {
                throw new IOException("书籍已经更新");
            }
            updated = true;
            new File(folder, book.textFile).delete();
            return book(book.id);
        } finally {
            if (!updated) {
                text.delete();
            }
        }
    }

    private ContentValues values(TextTools.Decoded decoded, String textFileName) throws IOException {
        JSONArray entries = new JSONArray();
        List<TextTools.Chapter> listClassify = decoded.chapters;
        if (listClassify == null) {
            TextTools.ChapterModel chapterModel = this.chapterModel;
            if (chapterModel == null) {
                chapterModel = new TextTools.ChapterModel(this.context);
                this.chapterModel = chapterModel;
            }
            listClassify = chapterModel.classify(decoded.text);
        }
        for (TextTools.Chapter chapter : listClassify) {
            entries.put(new JSONArray().put(chapter.start).put(chapter.title));
        }
        ContentValues contentValues = new ContentValues();
        contentValues.put("text_file", textFileName);
        contentValues.put("charset", decoded.charset);
        contentValues.put("lang", TextTools.language(decoded.text));
        contentValues.put("chapters", entries.toString());
        contentValues.put("length", Integer.valueOf(decoded.text.length()));
        return contentValues;
    }

    private static List<TextTools.Chapter> chapters(String serializedChapters) {
        List<TextTools.Chapter> arrayList = new ArrayList<>();
        try {
            JSONArray entries = new JSONArray(serializedChapters);
            for (int index = 0; index < entries.length(); index++) {
                JSONArray jSONArray2 = entries.getJSONArray(index);
                arrayList.add(new TextTools.Chapter(jSONArray2.getInt(0), jSONArray2.getString(1)));
            }
        } catch (JSONException unused) {
        }
        if (arrayList.isEmpty()) {
            arrayList.add(new TextTools.Chapter(0, "正文"));
        }
        return arrayList;
    }

    String text(Book book) throws IOException {
        return new String(read(new FileInputStream(new File(this.folder, book.textFile)), 150994944), StandardCharsets.UTF_8);
    }

    static final class Reading {
        final Book book;
        final String text;
        final File original;
        final NavigableMap<Integer, Illustration> pictures;

        Reading(Book book, String text, File original, NavigableMap<Integer, Illustration> pictures) {
            this.book = book;
            this.text = text;
            this.original = original;
            this.pictures = pictures;
        }
    }

    /** Library thread only. The shelf never opens archives or reads image indexes. */
    synchronized Reading open(long id) throws IOException {
        Book book = book(id);
        if (book == null) {
            return null;
        }
        String text = text(book);
        File original = new File(folder, book.hash + ".original");
        if (EpubBook.isFormat(book.charset) && original.isFile()) {
            File stored = new File(folder, book.textFile);
            try {
                return new Reading(book, text, original, Illustration.load(stored, text));
            } catch (IOException missingOrStaleIndex) {
                // Old imports still have their original EPUB. Upgrade only when
                // opened and keep the previous text usable if anything fails.
                try {
                    return rebuildEpub(book, stored, original, text);
                } catch (IOException | RuntimeException cannotRefresh) {
                    android.util.Log.w("OpedRead", "Using saved EPUB text: "
                            + cannotRefresh.getClass().getSimpleName());
                }
            }
        }
        return new Reading(book, text, original, Collections.emptyNavigableMap());
    }

    private Reading rebuildEpub(Book book, File stored, File original, String oldText) throws IOException {
        TextTools.Decoded decoded = EpubBook.read(original, book.title);
        if (decoded.text.equals(oldText)) {
            Illustration.save(stored, decoded.illustrations);
            return new Reading(book, oldText, original, decoded.illustrations);
        }

        File fresh = new File(folder, book.hash + "-" + UUID.randomUUID() + ".utf8");
        boolean committed = false;
        try {
            write(fresh, decoded.text.getBytes(StandardCharsets.UTF_8));
            Illustration.save(fresh, decoded.illustrations);
            ContentValues values = values(decoded, fresh.getName());
            values.put("position", remapPosition(oldText, decoded.text, book.position));
            values.remove("lang");
            if (getWritableDatabase().update("novels", values, "id = ? AND text_file = ?",
                    new String[]{Long.toString(book.id), book.textFile}) != 1) {
                throw new IOException("The book was changed");
            }
            committed = true;
            Illustration.indexFile(stored).delete();
            stored.delete();
            return new Reading(book(book.id), decoded.text, original, decoded.illustrations);
        } finally {
            if (!committed) {
                Illustration.indexFile(fresh).delete();
                fresh.delete();
            }
        }
    }

    // Match the actual sentence around the bookmark. A repeated sentence
    // resolves to the occurrence closest to the old proportional position.
    static int remapPosition(String before, String after, int position) {
        if (position <= 0 || before.isEmpty()) {
            return 0;
        }
        if (position >= before.length()) {
            return after.length();
        }
        int expected = (int) ((long) position * after.length() / before.length());
        for (int radius : new int[]{48, 18, 7}) {
            for (boolean forward : new boolean[]{true, false}) {
                int start = forward ? position : Math.max(0, position - radius);
                int end = forward ? Math.min(before.length(), position + radius) : position;
                String sample = before.substring(start, end);
                if (sample.trim().length() < 4) {
                    continue;
                }
                int closest = -1;
                for (int match = after.indexOf(sample); match >= 0; match = after.indexOf(sample, match + 1)) {
                    int candidate = match + position - start;
                    if (closest < 0 || Math.abs(candidate - expected) < Math.abs(closest - expected)) {
                        closest = candidate;
                    }
                    if (candidate >= expected) {
                        break;
                    }
                }
                if (closest >= 0) {
                    return closest;
                }
            }
        }
        return expected;
    }

    void savePosition(Book book, int i) {
        ContentValues contentValues = new ContentValues();
        contentValues.put("position", Integer.valueOf(Math.max(0, Math.min(i, book.length))));
        contentValues.put("opened", Long.valueOf(System.currentTimeMillis()));
        getWritableDatabase().update("novels", contentValues, "id = ? AND text_file = ?", new String[]{Long.toString(book.id), book.textFile});
    }

    synchronized void remove(Book book) {
        Book current = book(book.id);
        if (current == null || !current.hash.equals(book.hash)) {
            return;
        }
        getWritableDatabase().delete("novels", "id = ?", new String[]{Long.toString(book.id)});
        new File(folder, current.hash + ".original").delete();
        File stored = new File(folder, current.textFile);
        Illustration.indexFile(stored).delete();
        stored.delete();
    }

    private static String title(String filename) {
        String lowerCase = filename.toLowerCase(Locale.ROOT);
        int iLastIndexOf = filename.lastIndexOf(46);
        if (lowerCase.endsWith(".txt") || lowerCase.endsWith(".text")) {
            filename = filename.substring(0, iLastIndexOf);
        }
        String strTrim = filename.replaceAll("[\\p{Cc}]", "").trim();
        if (strTrim.codePointCount(0, strTrim.length()) > 160) {
            strTrim = strTrim.substring(0, strTrim.offsetByCodePoints(0, 160));
        }
        return strTrim.isEmpty() ? AppLanguage.text("未命名小说") : strTrim;
    }

    static int percent(int offset, int totalCharacters) {
        return (int) Math.min(100L, (((long) offset) * 100) / ((long) Math.max(1, totalCharacters)));
    }

    static byte[] read(InputStream input, int limit) throws IOException {
        if (input == null) {
            throw new IOException("无法打开文件");
        }
        try (InputStream source = input) {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            copyWithinLimit(source, output, limit);
            return output.toByteArray();
        }
    }

    private static void copyWithinLimit(InputStream source, OutputStream output, int limit) throws IOException {
        byte[] buffer = new byte[32768];
        int remaining = limit;
        int count;
        while ((count = source.read(buffer)) != -1) {
            if (count > remaining) {
                throw new IOException("文件超过支持的大小");
            }
            output.write(buffer, 0, count);
            remaining -= count;
        }
    }

    static void write(File file, byte[] bytes) throws IOException {
        File staged = new File(file.getParentFile(), file.getName() + ".tmp");
        try {
            try (FileOutputStream output = new FileOutputStream(staged)) {
                output.write(bytes);
                output.getFD().sync();
            }
            if (!staged.renameTo(file)) {
                throw new IOException("无法保存到设备");
            }
        } finally {
            staged.delete();
        }
    }

    static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError(e);
        }
    }

    static String hex(byte[] bytes) {
        StringBuilder textBuilder = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            textBuilder.append(Character.forDigit((b >>> 4) & 15, 16));
            textBuilder.append(Character.forDigit(b & 15, 16));
        }
        return textBuilder.toString();
    }

    static String hash(byte[] bytes) {
        return hex(sha256().digest(bytes));
    }
}
