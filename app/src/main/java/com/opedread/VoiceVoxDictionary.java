package com.opedread;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.zip.GZIPInputStream;
import org.json.JSONException;
import org.json.JSONObject;

/* JADX INFO: loaded from: classes.dex */
final class VoiceVoxDictionary {
    private static final String DIRECTORY = "open_jtalk_dic_utf_8-1.11";
    private static final int TAR_BLOCK = 512;
    final long extractedBytes;
    private final Map<String, Long> files = new LinkedHashMap();

    VoiceVoxDictionary(JSONObject jSONObject) throws JSONException {
        Iterator<String> itKeys = jSONObject.keys();
        long j = 0;
        while (itKeys.hasNext()) {
            String next = itKeys.next();
            long j2 = jSONObject.getLong(next);
            if (!next.matches("[A-Za-z0-9.-]+") || next.equals(".") || next.equals("..") || j2 <= 0) {
                throw new JSONException("Invalid Open JTalk dictionary manifest");
            }
            this.files.put(next, Long.valueOf(j2));
            j += j2;
        }
        this.extractedBytes = j;
    }

    File directory(File file) {
        return new File(file, DIRECTORY);
    }

    boolean ready(File file) {
        File fileDirectory = directory(file);
        for (Map.Entry<String, Long> entry : this.files.entrySet()) {
            if (new File(fileDirectory, entry.getKey()).length() != entry.getValue().longValue()) {
                return false;
            }
        }
        return fileDirectory.isDirectory();
    }

    void remove(File file) {
        File fileDirectory = directory(file);
        for (String str : this.files.keySet()) {
            new File(fileDirectory, str).delete();
            new File(fileDirectory, str + ".partial").delete();
        }
        fileDirectory.delete();
    }

    void extract(File file, File file2, BooleanSupplier booleanSupplier) throws IOException {
        byte b;
        File fileDirectory = directory(file);
        if (!fileDirectory.isDirectory() && !fileDirectory.mkdirs()) {
            throw new IOException("无法建立日语字典目录");
        }
        HashSet hashSet = new HashSet();
        try {
            DataInputStream dataInputStream = new DataInputStream(new BufferedInputStream(new GZIPInputStream(new FileInputStream(file2)), 65536));
            try {
                byte[] bArr = new byte[512];
                byte[] bArr2 = new byte[65536];
                while (!booleanSupplier.getAsBoolean()) {
                    dataInputStream.readFully(bArr);
                    String strField = field(bArr, 0, 100);
                    if (!strField.isEmpty()) {
                        if (!"open_jtalk_dic_utf_8-1.11/".equals(strField) || bArr[156] != 53) {
                            String strSubstring = strField.startsWith("open_jtalk_dic_utf_8-1.11/") ? strField.substring(26) : "";
                            Long l = this.files.get(strSubstring);
                            long j = Long.parseLong(field(bArr, 124, 12).trim(), 8);
                            if (l == null || j != l.longValue() || !hashSet.add(strSubstring) || ((b = bArr[156]) != 0 && b != 48)) {
                                throw new IOException("日语字典文件校验失败");
                            }
                            BooleanSupplier booleanSupplier2 = booleanSupplier;
                            write(dataInputStream, bArr2, j, new File(fileDirectory, strSubstring), booleanSupplier2);
                            dataInputStream.readFully(bArr, 0, (int) ((512 - (j % 512)) % 512));
                            booleanSupplier = booleanSupplier2;
                        }
                    } else {
                        dataInputStream.close();
                        if (hashSet.size() != this.files.size()) {
                            throw new IOException("日语字典文件缺失");
                        }
                        return;
                    }
                }
                throw new IOException("已暂停");
            } catch (Throwable th) {
                try {
                    dataInputStream.close();
                    throw th;
                } catch (Throwable th2) {
                    th.addSuppressed(th2);
                    throw th;
                }
            }
        } catch (NumberFormatException e) {
            throw new IOException("日语字典打包格式异常", e);
        }
    }

    private static String field(byte[] bArr, int i, int i2) {
        int i3 = i;
        while (i3 < i + i2 && bArr[i3] != 0) {
            i3++;
        }
        return new String(bArr, i, i3 - i, StandardCharsets.US_ASCII);
    }

    private static void write(DataInputStream dataInputStream, byte[] bArr, long j, File file, BooleanSupplier booleanSupplier) throws IOException {
        File file2 = new File(file.getParentFile(), file.getName() + ".partial");
        try {
            FileOutputStream fileOutputStream = new FileOutputStream(file2);
            while (j > 0) {
                try {
                    if (booleanSupplier.getAsBoolean()) {
                        throw new IOException("已暂停");
                    }
                    int iMin = (int) Math.min(bArr.length, j);
                    dataInputStream.readFully(bArr, 0, iMin);
                    fileOutputStream.write(bArr, 0, iMin);
                    j -= (long) iMin;
                } catch (Throwable th) {
                    try {
                        fileOutputStream.close();
                    } catch (Throwable th2) {
                        th.addSuppressed(th2);
                    }
                    throw th;
                }
            }
            fileOutputStream.getFD().sync();
            fileOutputStream.close();
            if (!file2.renameTo(file)) {
                throw new IOException("无法保存日语字典");
            }
            file2.delete();
        } catch (Throwable th3) {
            file2.delete();
            throw th3;
        }
    }
}
