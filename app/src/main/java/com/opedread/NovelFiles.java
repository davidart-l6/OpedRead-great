package com.opedread;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/* JADX INFO: loaded from: classes.dex */
final class NovelFiles {
    private static final String[] COLUMNS = {"document_id", "_display_name", "mime_type"};

    NovelFiles() {
    }

    static final class Item {
        final String name;
        final Uri uri;

        Item(Uri uri, String str) {
            this.uri = uri;
            this.name = str;
        }
    }

    static final class Folder {
        int count;
        final String name;
        final List<Item> direct = new ArrayList();
        final List<Folder> children = new ArrayList();

        Folder(String str) {
            this.name = str;
        }

        void files(List<Item> list) {
            list.addAll(this.direct);
            Iterator<Folder> it = this.children.iterator();
            while (it.hasNext()) {
                it.next().files(list);
            }
        }
    }

    static Folder scan(Context context, Uri uri) throws IOException {
        String treeDocumentId = DocumentsContract.getTreeDocumentId(uri);
        return scan(context.getContentResolver(), uri, treeDocumentId, name(context.getContentResolver(), DocumentsContract.buildDocumentUriUsingTree(uri, treeDocumentId)), new HashSet(), 0);
    }

    private static Folder scan(ContentResolver contentResolver, Uri uri, String str, String str2, Set<String> set, int i) throws IOException {
        Uri uri2;
        Set<String> set2;
        Folder folder = new Folder(str2);
        if (i >= 80 || !set.add(str)) {
            return folder;
        }
        Cursor cursorQuery = contentResolver.query(DocumentsContract.buildChildDocumentsUriUsingTree(uri, str), COLUMNS, null, null, null);
        try {
            if (cursorQuery == null) {
                throw new IOException("无法读取所选文件夹");
            }
            while (cursorQuery.moveToNext()) {
                String string = cursorQuery.getString(0);
                String string2 = cursorQuery.getString(1);
                String string3 = cursorQuery.getString(2);
                if (string != null && string2 != null) {
                    if ("vnd.android.document/directory".equals(string3)) {
                        uri2 = uri;
                        set2 = set;
                        Folder folderScan = scan(contentResolver, uri2, string, string2, set2, i + 1);
                        if (folderScan.count > 0) {
                            folder.children.add(folderScan);
                            folder.count += folderScan.count;
                        }
                    } else {
                        uri2 = uri;
                        set2 = set;
                        if (supported(string2, string3)) {
                            folder.direct.add(new Item(DocumentsContract.buildDocumentUriUsingTree(uri2, string), string2));
                            folder.count++;
                        }
                    }
                    uri = uri2;
                    set = set2;
                }
            }
            if (cursorQuery != null) {
                cursorQuery.close();
            }
            folder.children.sort(new NovelFiles$$ExternalSyntheticLambda0());
            folder.direct.sort(new NovelFiles$$ExternalSyntheticLambda1());
            return folder;
        } catch (Throwable th) {
            if (cursorQuery == null) {
                throw th;
            }
            try {
                cursorQuery.close();
                throw th;
            } catch (Throwable th2) {
                th.addSuppressed(th2);
                throw th;
            }
        }
    }

    static /* synthetic */ int lambda$scan$0(Folder folder, Folder folder2) {
        return folder.name.compareToIgnoreCase(folder2.name);
    }

    static /* synthetic */ int lambda$scan$1(Item item, Item item2) {
        return item.name.compareToIgnoreCase(item2.name);
    }

    static String name(ContentResolver contentResolver, Uri uri) {
        Uri uri2;
        try {
            uri2 = uri;
            try {
                Cursor cursorQuery = contentResolver.query(uri2, new String[]{"_display_name"}, null, null, null);
                if (cursorQuery != null) {
                    try {
                        if (cursorQuery.moveToFirst() && cursorQuery.getString(0) != null) {
                            String string = cursorQuery.getString(0);
                            if (cursorQuery != null) {
                                cursorQuery.close();
                            }
                            return string;
                        }
                    } catch (Throwable th) {
                        if (cursorQuery == null) {
                            throw th;
                        }
                        try {
                            cursorQuery.close();
                            throw th;
                        } catch (Throwable th2) {
                            th.addSuppressed(th2);
                            throw th;
                        }
                    }
                }
                if (cursorQuery != null) {
                    cursorQuery.close();
                }
            } catch (RuntimeException unused) {
            }
        } catch (RuntimeException unused2) {
            uri2 = uri;
        }
        String lastPathSegment = uri2.getLastPathSegment();
        if (lastPathSegment == null || lastPathSegment.trim().isEmpty()) {
            return AppLanguage.text("未命名");
        }
        return lastPathSegment.substring(lastPathSegment.lastIndexOf(47) + 1);
    }

    static boolean supported(String str, String str2) {
        if (EpubBook.supported(str, str2)) {
            return true;
        }
        String lowerCase = str.toLowerCase(Locale.ROOT);
        if (lowerCase.endsWith(".txt") || lowerCase.endsWith(".text")) {
            return true;
        }
        return lowerCase.lastIndexOf(46) < 0 && "text/plain".equals(str2);
    }
}
