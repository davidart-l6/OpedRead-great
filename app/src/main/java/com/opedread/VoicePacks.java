package com.opedread;

import android.content.Context;
import android.content.res.AssetManager;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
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

    interface Count {
        void update(long bytesDownloaded);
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
            JSONArray entries = new JSONArray(new String(BookStore.read(assets.open("voice-packs.json"), 65536), StandardCharsets.UTF_8));
            for (int index = 0; index < entries.length(); index++) {
                arrayList.add(new Pack(entries.getJSONObject(index)));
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

        Entry(JSONObject metadata) throws JSONException {
            this.path = metadata.getString("path");
            this.size = metadata.getLong("size");
            this.sha256 = metadata.getString("sha256");
            this.url = metadata.optString("url");
            this.asset = metadata.optString("asset");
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

        Pack(JSONObject metadata) throws JSONException {
            this.id = metadata.getString("id");
            this.name = metadata.getString("name");
            this.repo = metadata.getString("repo");
            this.revision = metadata.getString("revision");
            this.terms = metadata.getString("license");
            this.source = metadata.getString("source");
            JSONArray entries = metadata.getJSONArray("files");
            long j = 0;
            for (int index = 0; index < entries.length(); index++) {
                Entry entry = new Entry(entries.getJSONObject(index));
                this.entries.add(entry);
                if (entry.asset.isEmpty()) {
                    j += entry.size;
                }
            }
            this.downloadBytes = j;
            JSONArray jSONArray2 = metadata.getJSONArray("languages");
            for (int languageIndex = 0; languageIndex < jSONArray2.length(); languageIndex++) {
                this.languages.add(jSONArray2.getString(languageIndex));
            }
        }
    }

    static final class Transfer {
        final boolean active;
        final String message;
        final String pack;
        final int percent;

        Transfer(String pack, int percent, String message, boolean active) {
            this.pack = pack;
            this.percent = percent;
            this.message = message;
            this.active = active;
        }
    }

    List<Pack> list() {
        return this.packs;
    }

    Pack find(String packId) {
        for (Pack pack : this.packs) {
            if (pack.id.equals(packId)) {
                return pack;
            }
        }
        return this.voiceVox.find(packId);
    }

    Send subscription(Runnable runnable) {
        this.listeners.add(runnable);
        return () -> this.removeTransferListener(runnable);
    }

    void removeTransferListener(Runnable runnable) {
        this.listeners.remove(runnable);
    }

    Transfer transfer() {
        return this.transfer;
    }

    File path(Pack pack) {
        return new File(this.folder, pack.id + "-" + pack.revision);
    }

    boolean ready(Pack pack) {
        if (pack == null) {
            return false;
        }
        File directory = path(pack);
        if (!new File(directory, ".verified").isFile()) {
            return false;
        }
        for (Entry entry : pack.entries) {
            if (new File(directory, entry.path).length() != entry.size) {
                return false;
            }
        }
        return !VoiceVoxCatalog.isDictionary(pack.id) || this.voiceVox.dictionaryData.ready(directory);
    }

    private void publish(Transfer transfer) {
        this.transfer = transfer;
        this.main.post(this::notifyListeners);
    }

    void notifyListeners() {
        Iterator<Runnable> listenerIterator = this.listeners.iterator();
        while (listenerIterator.hasNext()) {
            listenerIterator.next().run();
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
        boolean downloadDictionaryFirst = (pack == pack2 || ready(pack2)) ? false : true;
        if (download(pack, downloadDictionaryFirst) && downloadDictionaryFirst) {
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
            File directory = path(pack);
            new File(directory, ".verified").delete();
            for (Entry entry : pack.entries) {
                new File(directory, entry.path).delete();
                new File(directory, entry.path + ".partial").delete();
            }
            if (VoiceVoxCatalog.isDictionary(pack.id)) {
                this.voiceVox.dictionaryData.remove(directory);
            }
        }
        publish(new Transfer(pack.id, 0, "", false));
    }

    private boolean download(Pack pack, boolean hasMoreDownloads) {
        File directory = path(pack);
        try {
            if (!directory.isDirectory() && !directory.mkdirs()) {
                throw new IOException("无法建立语音包目录");
            }
            long receivedBytes = 0;
            long bytesRequired = 0;
            for (Entry entry : pack.entries) {
                File file = new File(directory, entry.path);
                File partialFile = new File(directory, entry.path + ".partial");
                if (file.length() != entry.size) {
                    bytesRequired += entry.size - Math.min(entry.size, partialFile.length());
                }
            }
            boolean extractDictionary = VoiceVoxCatalog.isDictionary(pack.id) && !this.voiceVox.dictionaryData.ready(directory);
            if (extractDictionary) {
                bytesRequired += this.voiceVox.dictionaryData.extractedBytes;
            }
            if (directory.getUsableSpace() < bytesRequired + 16777216) {
                throw new IOException("可用空间不足");
            }
            for (Entry entry2 : pack.entries) {
                if (this.cancel) {
                    throw new IOException("已暂停");
                }
                File destination = new File(directory, entry2.path);
                if (destination.length() != entry2.size || !matches(destination, entry2)) {
                    destination.delete();
                    if (entry2.asset.isEmpty()) {
                        long completedBytes = receivedBytes;
                        receive(pack, entry2, destination,
                                bytesDownloaded -> updatePackDownloadProgress(completedBytes, pack, bytesDownloaded));
                    } else {
                        copyAsset(entry2, destination);
                    }
                }
                if (entry2.asset.isEmpty()) {
                    receivedBytes += entry2.size;
                }
            }
            if (extractDictionary) {
                publish(new Transfer(pack.id, 100, "正在解压字典", true));
                this.voiceVox.dictionaryData.extract(directory, new File(directory, pack.entries.get(0).path), this::downloadCancelled);
            }
            if (this.cancel) {
                throw new IOException("已暂停");
            }
            BookStore.write(new File(directory, ".verified"), pack.revision.getBytes(StandardCharsets.UTF_8));
            publish(new Transfer(pack.id, 100, "已安装", hasMoreDownloads));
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

    void updatePackDownloadProgress(long previousBytes, Pack pack, long currentFileBytes) {
        int percent = (int) (((currentFileBytes + previousBytes) * 100) / pack.downloadBytes);
        if (this.cancel || percent == this.transfer.percent) {
            return;
        }
        publish(new Transfer(pack.id, percent, "正在下载", true));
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
        String downloadUrl;
        File parentFile = file.getParentFile();
        if (!parentFile.isDirectory() && !parentFile.mkdirs()) {
            throw new IOException("无法建立语音包目录");
        }
        File partialFile = new File(parentFile, file.getName() + ".partial");
        if (partialFile.length() == entry.size) {
            if (matches(partialFile, entry) && partialFile.renameTo(file)) {
                return;
            } else {
                partialFile.delete();
            }
        }
        long length = partialFile.length();
        if (length > entry.size) {
            partialFile.delete();
            length = 0;
        }
        if (entry.url.isEmpty()) {
            downloadUrl = "https://huggingface.co/" + pack.repo + "/resolve/" + pack.revision + "/" + entry.path + "?download=true";
        } else {
            downloadUrl = entry.url;
        }
        URL url = new URL(downloadUrl);
        if (!"https".equals(url.getProtocol())) {
            throw new IOException("语音包链接无效");
        }
        HttpURLConnection httpURLConnection = (HttpURLConnection) url.openConnection();
        this.currentConnection = httpURLConnection;
        httpURLConnection.setRequestProperty("Accept-Encoding", "identity");
        httpURLConnection.setConnectTimeout(15000);
        httpURLConnection.setReadTimeout(25_000);
        if (length > 0) {
            httpURLConnection.setRequestProperty("Range", "bytes=" + length + "-");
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
                    if (headerField.startsWith("bytes " + length + "-")) {
                    }
                }
                partialFile.delete();
                throw new IOException("语音包断点无效，请重试");
            }
            InputStream inputStream = httpURLConnection.getInputStream();
            try {
                FileOutputStream output = new FileOutputStream(partialFile, length > 0);
                try {
                    byte[] buffer = new byte[65536];
                    while (true) {
                        int bytesRead = inputStream.read(buffer);
                        if (bytesRead != -1) {
                            if (this.cancel) {
                                throw new IOException("已暂停");
                            }
                            length += (long) bytesRead;
                            if (length > entry.size) {
                                throw new IOException("语音包大小异常");
                            }
                            output.write(buffer, 0, bytesRead);
                            count.update(length);
                        } else {
                            output.getFD().sync();
                            output.close();
                            if (inputStream != null) {
                                inputStream.close();
                            }
                            this.currentConnection = null;
                            httpURLConnection.disconnect();
                            if (length != entry.size) {
                                throw new IOException("下载中断，点按重试");
                            }
                            if (!matches(partialFile, entry)) {
                                partialFile.delete();
                                throw new IOException("语音包校验失败，请重试");
                            }
                            if (!partialFile.renameTo(file)) {
                                throw new IOException("无法保存语音包");
                            }
                            return;
                        }
                    }
                } catch (Throwable th) {
                    try {
                        output.close();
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
