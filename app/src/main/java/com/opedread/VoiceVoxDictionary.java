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

final class VoiceVoxDictionary {
    private static final String DIRECTORY = "open_jtalk_dic_utf_8-1.11";
    private static final int TAR_BLOCK = 512;
    final long extractedBytes;
    private final Map<String, Long> files = new LinkedHashMap();

    VoiceVoxDictionary(JSONObject metadata) throws JSONException {
        Iterator<String> itKeys = metadata.keys();
        long j = 0;
        while (itKeys.hasNext()) {
            String next = itKeys.next();
            long j2 = metadata.getLong(next);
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
        for (String filename : this.files.keySet()) {
            new File(fileDirectory, filename).delete();
            new File(fileDirectory, filename + ".partial").delete();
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
                byte[] bytes = new byte[512];
                byte[] bArr2 = new byte[65536];
                while (!booleanSupplier.getAsBoolean()) {
                    dataInputStream.readFully(bytes);
                    String strField = field(bytes, 0, 100);
                    if (!strField.isEmpty()) {
                        if (!"open_jtalk_dic_utf_8-1.11/".equals(strField) || bytes[156] != 53) {
                            String strSubstring = strField.startsWith("open_jtalk_dic_utf_8-1.11/") ? strField.substring(26) : "";
                            Long l = this.files.get(strSubstring);
                            long j = Long.parseLong(field(bytes, 124, 12).trim(), 8);
                            if (l == null || j != l.longValue() || !hashSet.add(strSubstring) || ((b = bytes[156]) != 0 && b != 48)) {
                                throw new IOException("日语字典文件校验失败");
                            }
                            BooleanSupplier booleanSupplier2 = booleanSupplier;
                            write(dataInputStream, bArr2, j, new File(fileDirectory, strSubstring), booleanSupplier2);
                            dataInputStream.readFully(bytes, 0, (int) ((512 - (j % 512)) % 512));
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

    private static String field(byte[] bytes, int offset, int fieldLength) {
        int fieldEnd = offset;
        while (fieldEnd < offset + fieldLength && bytes[fieldEnd] != 0) {
            fieldEnd++;
        }
        return new String(bytes, offset, fieldEnd - offset, StandardCharsets.US_ASCII);
    }

    private static void write(DataInputStream dataInputStream, byte[] buffer, long j, File file, BooleanSupplier booleanSupplier) throws IOException {
        File file2 = new File(file.getParentFile(), file.getName() + ".partial");
        try {
            FileOutputStream output = new FileOutputStream(file2);
            while (j > 0) {
                try {
                    if (booleanSupplier.getAsBoolean()) {
                        throw new IOException("已暂停");
                    }
                    int iMin = (int) Math.min(buffer.length, j);
                    dataInputStream.readFully(buffer, 0, iMin);
                    output.write(buffer, 0, iMin);
                    j -= (long) iMin;
                } catch (Throwable th) {
                    try {
                        output.close();
                    } catch (Throwable th2) {
                        th.addSuppressed(th2);
                    }
                    throw th;
                }
            }
            output.getFD().sync();
            output.close();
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
