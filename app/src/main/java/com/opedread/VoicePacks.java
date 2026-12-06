package com.opedread;

import android.content.Context;
import android.content.res.AssetManager;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import com.ibm.icu.impl.locale.LanguageTag;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.function.BooleanSupplier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/* JADX INFO: loaded from: classes.dex */
final class VoicePacks {
    static final String KOKORO = "kokoro-multi-int8";
    static final String SUPERTONIC = "supertonic3-int8";
    private static VoicePacks instance;
    private final AssetManager assets;
    private volatile boolean cancel;
    private volatile HttpURLConnection currentConnection;
    private final File folder;
    private final List<Pack> packs;
    final boolean supportsVoiceVox;
    final VoiceVoxCatalog voiceVox;
    final Object modelFiles = new Object();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService network = Executors.newSingleThreadExecutor(VoicePacks::downloadThread);
    private final List<Runnable> listeners = new CopyOnWriteArrayList();
    private volatile Transfer transfer = new Transfer("", 0, "", false);

    /* JADX INFO: Access modifiers changed from: private */
    interface Count {
        void update(long j);
    }

    interface Send {
        void close();
    }

    static Thread downloadThread(Runnable runnable) {
        return new Thread(runnable, "Voice models");
    }

    static synchronized VoicePacks get(Context context) {
        if (instance == null) {
            instance = new VoicePacks(context.getApplicationContext());
        }
        return instance;
    }

    private VoicePacks(Context context) {
        this.folder = new File(context.getFilesDir(), "voice-packs");
        AssetManager assets = context.getAssets();
        this.assets = assets;
        File file = new File(context.getApplicationInfo().nativeLibraryDir);
        this.supportsVoiceVox = new File(file, "libvoicevox_core_java_api.so").isFile() && new File(file, "libvoicevox_onnxruntime.so").isFile();
        this.voiceVox = VoiceVoxCatalog.load(assets);
        ArrayList arrayList = new ArrayList();
        try {
            JSONArray jSONArray = new JSONArray(new String(BookStore.read(assets.open("voice-packs.json"), 65536), StandardCharsets.UTF_8));
            for (int i = 0; i < jSONArray.length(); i++) {
                arrayList.add(new Pack(jSONArray.getJSONObject(i)));
            }
        } catch (Exception e) {
            Log.e("OpedRead", "Voice catalogue", e);
        }
        this.packs = Collections.unmodifiableList(arrayList);
    }

    static final class Entry {
        final String asset;
        final String path;
        final String sha256;
        final long size;
        final String url;

        Entry(JSONObject jSONObject) throws JSONException {
            this.path = jSONObject.getString("path");
            this.size = jSONObject.getLong("size");
            this.sha256 = jSONObject.getString("sha256");
            this.url = jSONObject.optString("url");
            this.asset = jSONObject.optString("asset");
        }
    }

    static final class Pack {
        final long downloadBytes;
        final String id;
        final String name;
        final String repo;
        final String revision;
        final String source;
        final String terms;
        final List<Entry> entries = new ArrayList();
        final Set<String> languages = new HashSet();

        Pack(JSONObject jSONObject) throws JSONException {
            this.id = jSONObject.getString("id");
            this.name = jSONObject.getString("name");
            this.repo = jSONObject.getString("repo");
            this.revision = jSONObject.getString("revision");
            this.terms = jSONObject.getString("license");
            this.source = jSONObject.getString("source");
            JSONArray jSONArray = jSONObject.getJSONArray("files");
            long j = 0;
            for (int i = 0; i < jSONArray.length(); i++) {
                Entry entry = new Entry(jSONArray.getJSONObject(i));
                this.entries.add(entry);
                if (entry.asset.isEmpty()) {
                    j += entry.size;
                }
            }
            this.downloadBytes = j;
            JSONArray jSONArray2 = jSONObject.getJSONArray("languages");
            for (int i2 = 0; i2 < jSONArray2.length(); i2++) {
                this.languages.add(jSONArray2.getString(i2));
            }
        }
    }

    static final class Transfer {
        final boolean active;
        final String message;
        final String pack;
        final int percent;

        Transfer(String str, int i, String str2, boolean z) {
            this.pack = str;
            this.percent = i;
            this.message = str2;
            this.active = z;
        }
    }

    List<Pack> list() {
        return this.packs;
    }

    Pack find(String str) {
        for (Pack pack : this.packs) {
            if (pack.id.equals(str)) {
                return pack;
            }
        }
        return this.voiceVox.find(str);
    }

    Send subscription(Runnable runnable) {
        this.listeners.add(runnable);
        return new VoicePacks$$ExternalSyntheticLambda3(this, runnable);
    }

    /* JADX INFO: renamed from: lambda$subscription$1$com-opedread-VoicePacks, reason: not valid java name */
    /* synthetic */ void m167lambda$subscription$1$comopedreadVoicePacks(Runnable runnable) {
        this.listeners.remove(runnable);
    }

    Transfer transfer() {
        return this.transfer;
    }

    File path(Pack pack) {
        return new File(this.folder, pack.id + LanguageTag.SEP + pack.revision);
    }

    boolean ready(Pack pack) {
        if (pack == null) {
            return false;
        }
        File filePath = path(pack);
        if (!new File(filePath, ".verified").isFile()) {
            return false;
        }
        for (Entry entry : pack.entries) {
            if (new File(filePath, entry.path).length() != entry.size) {
                return false;
            }
        }
        return !VoiceVoxCatalog.isDictionary(pack.id) || this.voiceVox.dictionaryData.ready(filePath);
    }

    private void publish(Transfer transfer) {
        this.transfer = transfer;
        this.main.post(this::notifyListeners);
    }

    void notifyListeners() {
        Iterator<Runnable> it = this.listeners.iterator();
        while (it.hasNext()) {
            it.next().run();
        }
    }

    void start(Pack pack) {
        Pack pack2 = (!VoiceVoxCatalog.isModel(pack.id) || ready(this.voiceVox.dictionary)) ? pack : this.voiceVox.dictionary;
        if (pack2 == null || this.transfer.active) {
            return;
        }
        if (pack2 == pack && ready(pack)) {
            return;
        }
        this.cancel = false;
        publish(new Transfer(pack2.id, 0, "正在连接", true));
        this.network.execute(() -> downloadResources(pack2, pack));
    }

    void downloadResources(Pack pack, Pack pack2) {
        boolean z = (pack == pack2 || ready(pack2)) ? false : true;
        if (download(pack, z) && z) {
            if (this.cancel) {
                publish(new Transfer(pack2.id, 0, "已暂停，点按可继续", false));
            } else {
                publish(new Transfer(pack2.id, 0, "正在连接", true));
                download(pack2, false);
            }
        }
    }

    void pause() {
        this.cancel = true;
        HttpURLConnection httpURLConnection = this.currentConnection;
        if (httpURLConnection != null) {
            Objects.requireNonNull(httpURLConnection);
            new Thread(httpURLConnection::disconnect, "Pause download").start();
        }
    }

    void remove(Pack pack) {
        if (this.transfer.active) {
            return;
        }
        publish(new Transfer(pack.id, 0, "正在移除", true));
        this.network.execute(() -> removeResources(pack));
    }

    void removeResources(Pack pack) {
        synchronized (this.modelFiles) {
            File filePath = path(pack);
            new File(filePath, ".verified").delete();
            for (Entry entry : pack.entries) {
                new File(filePath, entry.path).delete();
                new File(filePath, entry.path + ".partial").delete();
            }
            if (VoiceVoxCatalog.isDictionary(pack.id)) {
                this.voiceVox.dictionaryData.remove(filePath);
            }
        }
        publish(new Transfer(pack.id, 0, "", false));
    }

    private boolean download(Pack pack, boolean z) {
        File filePath = path(pack);
        try {
            if (!filePath.isDirectory() && !filePath.mkdirs()) {
                throw new IOException("无法建立语音包目录");
            }
            long j = 0;
            long jMin = 0;
            for (Entry entry : pack.entries) {
                File file = new File(filePath, entry.path);
                File file2 = new File(filePath, entry.path + ".partial");
                if (file.length() != entry.size) {
                    jMin += entry.size - Math.min(entry.size, file2.length());
                }
            }
            boolean z2 = VoiceVoxCatalog.isDictionary(pack.id) && !this.voiceVox.dictionaryData.ready(filePath);
            if (z2) {
                jMin += this.voiceVox.dictionaryData.extractedBytes;
            }
            if (filePath.getUsableSpace() < jMin + 16777216) {
                throw new IOException("可用空间不足");
            }
            for (Entry entry2 : pack.entries) {
                if (this.cancel) {
                    throw new IOException("已暂停");
                }
                File file3 = new File(filePath, entry2.path);
                if (file3.length() != entry2.size || !matches(file3, entry2)) {
                    file3.delete();
                    if (entry2.asset.isEmpty()) {
                        receive(pack, entry2, file3, new VoicePacks$$ExternalSyntheticLambda4(this, j, pack));
                    } else {
                        copyAsset(entry2, file3);
                    }
                }
                if (entry2.asset.isEmpty()) {
                    j += entry2.size;
                }
            }
            if (z2) {
                publish(new Transfer(pack.id, 100, "正在解压字典", true));
                this.voiceVox.dictionaryData.extract(filePath, new File(filePath, pack.entries.get(0).path), this::downloadCancelled);
            }
            if (this.cancel) {
                throw new IOException("已暂停");
            }
            BookStore.write(new File(filePath, ".verified"), pack.revision.getBytes(StandardCharsets.UTF_8));
            publish(new Transfer(pack.id, 100, "已安装", z));
            return true;
        } catch (IOException | RuntimeException e) {
            String message = this.cancel ? "已暂停，点按可继续" : e.getMessage();
            if (!this.cancel && (message == null || !message.matches(".*[\\p{IsHan}].*"))) {
                message = "下载中断，点按重试";
            }
            publish(new Transfer(pack.id, this.transfer.percent, message, false));
            if (!this.cancel) {
                Log.w("OpedRead", "Voice download " + pack.id, e);
            }
            return false;
        }
    }

    /* JADX INFO: renamed from: lambda$download$5$com-opedread-VoicePacks, reason: not valid java name */
    /* synthetic */ void m162lambda$download$5$comopedreadVoicePacks(long j, Pack pack, long j2) {
        int i = (int) (((j2 + j) * 100) / pack.downloadBytes);
        if (this.cancel || i == this.transfer.percent) {
            return;
        }
        publish(new Transfer(pack.id, i, "正在下载", true));
    }

    boolean downloadCancelled() {
        return this.cancel;
    }

    private void copyAsset(Entry entry, File file) throws IOException {
        BookStore.write(file, BookStore.read(this.assets.open(entry.asset), Math.toIntExact(entry.size)));
        if (matches(file, entry)) {
            return;
        }
        file.delete();
        throw new IOException("语音包词典校验失败");
    }

    private void receive(Pack pack, Entry entry, File file, Count count) throws IOException {
        String str;
        File parentFile = file.getParentFile();
        if (!parentFile.isDirectory() && !parentFile.mkdirs()) {
            throw new IOException("无法建立语音包目录");
        }
        File file2 = new File(parentFile, file.getName() + ".partial");
        if (file2.length() == entry.size) {
            if (matches(file2, entry) && file2.renameTo(file)) {
                return;
            } else {
                file2.delete();
            }
        }
        long length = file2.length();
        if (length > entry.size) {
            file2.delete();
            length = 0;
        }
        if (entry.url.isEmpty()) {
            str = "https://huggingface.co/" + pack.repo + "/resolve/" + pack.revision + "/" + entry.path + "?download=true";
        } else {
            str = entry.url;
        }
        URL url = new URL(str);
        if (!"https".equals(url.getProtocol())) {
            throw new IOException("语音包链接无效");
        }
        HttpURLConnection httpURLConnection = (HttpURLConnection) url.openConnection();
        this.currentConnection = httpURLConnection;
        httpURLConnection.setRequestProperty("Accept-Encoding", "identity");
        httpURLConnection.setConnectTimeout(15000);
        httpURLConnection.setReadTimeout(25_000);
        if (length > 0) {
            httpURLConnection.setRequestProperty("Range", "bytes=" + length + LanguageTag.SEP);
        }
        try {
            int responseCode = httpURLConnection.getResponseCode();
            if (responseCode != 200 && responseCode != 206) {
                throw new IOException("语音包下载失败，请重试");
            }
            if (responseCode == 200) {
                length = 0;
            }
            if (responseCode == 206) {
                String headerField = httpURLConnection.getHeaderField("Content-Range");
                if (headerField != null) {
                    if (headerField.startsWith("bytes " + length + LanguageTag.SEP)) {
                    }
                }
                file2.delete();
                throw new IOException("语音包断点无效，请重试");
            }
            InputStream inputStream = httpURLConnection.getInputStream();
            try {
                FileOutputStream fileOutputStream = new FileOutputStream(file2, length > 0);
                try {
                    byte[] bArr = new byte[65536];
                    while (true) {
                        int i = inputStream.read(bArr);
                        if (i != -1) {
                            if (this.cancel) {
                                throw new IOException("已暂停");
                            }
                            length += (long) i;
                            if (length > entry.size) {
                                throw new IOException("语音包大小异常");
                            }
                            fileOutputStream.write(bArr, 0, i);
                            count.update(length);
                        } else {
                            fileOutputStream.getFD().sync();
                            fileOutputStream.close();
                            if (inputStream != null) {
                                inputStream.close();
                            }
                            this.currentConnection = null;
                            httpURLConnection.disconnect();
                            if (length != entry.size) {
                                throw new IOException("下载中断，点按重试");
                            }
                            if (!matches(file2, entry)) {
                                file2.delete();
                                throw new IOException("语音包校验失败，请重试");
                            }
                            if (!file2.renameTo(file)) {
                                throw new IOException("无法保存语音包");
                            }
                            return;
                        }
                    }
                } catch (Throwable th) {
                    try {
                        fileOutputStream.close();
                    } catch (Throwable th2) {
                        th.addSuppressed(th2);
                    }
                    throw th;
                }
            } catch (Throwable th3) {
                if (inputStream != null) {
                    try {
                        inputStream.close();
                    } catch (Throwable th4) {
                        th3.addSuppressed(th4);
                    }
                }
                throw th3;
            }
        } catch (Throwable th5) {
            this.currentConnection = null;
            httpURLConnection.disconnect();
            throw th5;
        }
    }

    private boolean matches(File file, Entry entry) throws IOException {
        return matches(file, entry, this::downloadCancelled);
    }

    static boolean matches(File file, Entry entry, BooleanSupplier cancelled) throws IOException {
        if (file.length() != entry.size) {
            return false;
        }
        MessageDigest digest = BookStore.sha256();
        try (FileInputStream input = new FileInputStream(file)) {
            byte[] buffer = new byte[65536];
            int count;
            while ((count = input.read(buffer)) != -1) {
                if (cancelled.getAsBoolean()) {
                    throw new IOException("已暂停");
                }
                digest.update(buffer, 0, count);
            }
        }
        return entry.sha256.equals(BookStore.hex(digest.digest()));
    }
}
