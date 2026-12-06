package com.opedread;

import android.content.Context;
import android.content.res.AssetManager;
import android.os.Build;
import android.system.ErrnoException;
import android.system.Os;
import android.system.OsConstants;
import android.util.AtomicFile;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.Locale;

/* JADX INFO: loaded from: classes.dex */
final class VoiceVoxRuntime {
    private static final String COMPAT_ASSET = "voicevox-runtime/arm64-1.17.3.bin";
    private static final long COMPAT_BYTES = 15280744;
    private static final String COMPAT_SHA256 = "c0445dff1c5f136405d1e7aba8e0714b81029d594f32470003f9e189bdc41d59";
    private static final int ELF_AARCH64 = 183;

    private VoiceVoxRuntime() {
    }

    static File bundled(Context context) {
        return new File(context.getApplicationInfo().nativeLibraryDir, "libvoicevox_onnxruntime.so");
    }

    static boolean preferCompatibility() {
        if (Build.VERSION.SDK_INT < 31 || Build.SOC_MODEL == null) {
            return false;
        }
        String upperCase = Build.SOC_MODEL.toUpperCase(Locale.ROOT);
        return upperCase.contains("SM8850") || upperCase.contains("SM8845");
    }

    static boolean supportsCompatibility(Context context) {
        long pageSize = Os.sysconf(OsConstants._SC_PAGESIZE);
        if (pageSize != 4096 && (pageSize != 16384 || Build.VERSION.SDK_INT < 36)) {
            return false;
        }
        try (DataInputStream input = new DataInputStream(new FileInputStream(bundled(context)))) {
            byte[] header = new byte[20];
            input.readFully(header);
            return header[0] == 127 && header[1] == 'E' && header[2] == 'L' && header[3] == 'F'
                    && header[4] == 2 && header[5] == 1
                    && (header[18] & 255) == ELF_AARCH64 && header[19] == 0;
        } catch (IOException unused) {
            return false;
        }
    }

    static File library(Context context, boolean compatibility) throws IOException {
        if (!compatibility) {
            return bundled(context);
        }
        if (!supportsCompatibility(context)) {
            throw new IOException("此设备需要新版 VOICEVOX 运行库");
        }
        File file = new File(context.getCodeCacheDir(), "voicevox-arm64-1.17.3.so");
        if (file.length() == COMPAT_BYTES) {
            try (InputStream input = new FileInputStream(file)) {
                if (COMPAT_SHA256.equals(copyAndHash(input, null))) {
                    return file;
                }
            }
        }
        AtomicFile atomic = new AtomicFile(file);
        FileOutputStream output = null;
        try (InputStream input = context.getAssets().open(COMPAT_ASSET)) {
            output = atomic.startWrite();
            Os.fchmod(output.getFD(), OsConstants.S_IRUSR);
            if (!COMPAT_SHA256.equals(copyAndHash(input, output))) {
                throw new IOException("VOICEVOX 兼容运行库校验失败");
            }
            atomic.finishWrite(output);
            output = null;
            return file;
        } catch (ErrnoException failure) {
            throw failure.rethrowAsIOException();
        } finally {
            if (output != null) {
                atomic.failWrite(output);
            }
        }
    }

    private static String copyAndHash(InputStream inputStream, FileOutputStream fileOutputStream) throws IOException {
        MessageDigest messageDigestSha256 = BookStore.sha256();
        byte[] bArr = new byte[65536];
        while (true) {
            int i = inputStream.read(bArr);
            if (i != -1) {
                messageDigestSha256.update(bArr, 0, i);
                if (fileOutputStream != null) {
                    fileOutputStream.write(bArr, 0, i);
                }
            } else {
                return BookStore.hex(messageDigestSha256.digest());
            }
        }
    }
}
