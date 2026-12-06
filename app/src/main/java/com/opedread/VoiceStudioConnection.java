package com.opedread;

import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;
import java.util.Locale;

import org.apache.hc.core5.http.ClassicHttpResponse;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.HttpEntity;
import org.apache.hc.core5.http.HttpException;
import org.apache.hc.core5.http.HttpVersion;
import org.apache.hc.core5.http.config.Http1Config;
import org.apache.hc.core5.http.impl.io.DefaultBHttpClientConnectionFactory;
import org.apache.hc.core5.http.impl.io.HttpRequestExecutor;
import org.apache.hc.core5.http.io.entity.ByteArrayEntity;
import org.apache.hc.core5.http.message.BasicClassicHttpRequest;
import org.apache.hc.core5.http.protocol.HttpCoreContext;

final class VoiceStudioConnection implements Closeable {
    private static final int CONNECT_TIMEOUT_MS = 10_000;
    private static final int READ_TIMEOUT_MS = 45_000;
    private static final String INVALID_ADDRESS = "请输入 HTTPS 地址，或使用局域网 IP 地址的 HTTP 连接";
    static final String CONFIRM_HTTP = "请先在 VoiceStudio 连接设置中确认使用局域网 HTTP";
    private static final DefaultBHttpClientConnectionFactory LAN_CONNECTIONS =
            DefaultBHttpClientConnectionFactory.builder()
                    .http1Config(Http1Config.custom().setMaxHeaderCount(100).setMaxLineLength(8192).build())
                    .build();
    private static final HttpRequestExecutor LAN_REQUESTS = HttpRequestExecutor.builder().build();

    private final URI endpoint;
    private final InetAddress localAddress;
    private final HttpURLConnection https;
    private final Socket localSocket;
    private ClassicHttpResponse localResponse;

    static String normalize(String address) throws IOException {
        try {
            String input = address.trim();
            // A bare host always opts into HTTPS. Cleartext requires an explicit scheme.
            URI inputUri = URI.create(input.contains("://") ? input : "https://" + input);
            String scheme = inputUri.getScheme().toLowerCase(Locale.ROOT);
            String host = inputUri.getHost();
            if (host == null || inputUri.getRawUserInfo() != null || inputUri.getRawQuery() != null
                    || inputUri.getRawFragment() != null || inputUri.getPort() == 0 || inputUri.getPort() > 65535
                    || (!scheme.equals("https") && !scheme.equals("http"))) {
                throw new IllegalArgumentException();
            }
            if (scheme.equals("http")) {
                privateAddress(host);
            }
            String path = inputUri.normalize().getRawPath().replaceFirst("/+$", "");
            if (path.endsWith("/v1")) {
                path = path.substring(0, path.length() - 3);
            }
            return scheme + "://" + host.toLowerCase(Locale.ROOT)
                    + (inputUri.getPort() < 0 ? "" : ":" + inputUri.getPort()) + path;
        } catch (IllegalArgumentException failure) {
            throw new IOException(INVALID_ADDRESS);
        }
    }

    private static InetAddress privateAddress(String host) throws IOException {
        if ("localhost".equalsIgnoreCase(host)) {
            return InetAddress.getByAddress(new byte[]{127, 0, 0, 1});
        }
        // Accept only numeric LAN addresses. No hostname lookup can change the
        // destination after the user grants consent for this exact endpoint.
        if (!(host.matches("(?:0|[1-9][0-9]{0,2})(?:\\.(?:0|[1-9][0-9]{0,2})){3}")
                || host.matches("\\[[a-fA-F0-9:.]+\\]"))) {
            throw new IOException(INVALID_ADDRESS);
        }
        InetAddress address;
        try {
            if (host.startsWith("[")) {
                address = InetAddress.getByName(host);
            } else {
                String[] fields = host.split("\\.");
                byte[] octets = new byte[4];
                for (int field = 0; field < octets.length; field++) {
                    int value = Integer.parseInt(fields[field]);
                    if (value > 255) {
                        throw new IOException(INVALID_ADDRESS);
                    }
                    octets[field] = (byte) value;
                }
                address = InetAddress.getByAddress(octets);
            }
        } catch (IOException failure) {
            throw new IOException(INVALID_ADDRESS);
        }
        byte[] bytes = address.getAddress();
        // Keep support for the shared-address range used by local overlay networks.
        boolean sharedIpv4 = bytes.length == 4 && (bytes[0] & 255) == 100 && (bytes[1] & 192) == 64;
        boolean uniqueLocalIpv6 = bytes.length == 16 && (bytes[0] & 254) == 252;
        if (address.isLoopbackAddress() || address.isLinkLocalAddress() || address.isSiteLocalAddress()
                || sharedIpv4 || uniqueLocalIpv6) {
            return address;
        }
        throw new IOException(INVALID_ADDRESS);
    }

    VoiceStudioConnection(String address, String path, boolean allowLanHttp) throws IOException {
        URI base = URI.create(normalize(address));
        endpoint = URI.create(base.toASCIIString() + path);
        if ("http".equals(endpoint.getScheme())) {
            if (!allowLanHttp) {
                throw new IOException(CONFIRM_HTTP);
            }
            localAddress = privateAddress(endpoint.getHost());
            localSocket = new Socket();
            https = null;
        } else {
            localAddress = null;
            localSocket = null;
            https = (HttpURLConnection) endpoint.toURL().openConnection();
            https.setInstanceFollowRedirects(false);
            https.setConnectTimeout(CONNECT_TIMEOUT_MS);
            https.setReadTimeout(READ_TIMEOUT_MS);
        }
    }

    int send(String token, byte[] requestBody) throws IOException {
        if (!token.isEmpty() && !token.matches("[!-~]+")) {
            throw new IOException("VoiceStudio 拒绝连接，请检查密钥");
        }
        if (https != null) {
            if (!token.isEmpty()) {
                https.setRequestProperty("Authorization", "Bearer " + token);
            }
            if (requestBody != null) {
                https.setRequestMethod("POST");
                https.setDoOutput(true);
                https.setRequestProperty("Content-Type", "application/json");
                https.setFixedLengthStreamingMode(requestBody.length);
                try (OutputStream output = https.getOutputStream()) {
                    output.write(requestBody);
                }
            }
            return https.getResponseCode();
        }
        return sendLocal(token, requestBody);
    }

    private int sendLocal(String token, byte[] requestBody) throws IOException {
        int port = endpoint.getPort() < 0 ? 80 : endpoint.getPort();
        localSocket.connect(new InetSocketAddress(localAddress, port), CONNECT_TIMEOUT_MS);
        localSocket.setSoTimeout(READ_TIMEOUT_MS);
        BasicClassicHttpRequest request = new BasicClassicHttpRequest(
                requestBody == null ? "GET" : "POST", endpoint.getRawPath());
        request.setVersion(HttpVersion.HTTP_1_1);
        request.setHeader("Host", endpoint.getRawAuthority());
        request.setHeader("Connection", "close");
        if (!token.isEmpty()) {
            request.setHeader("Authorization", "Bearer " + token);
        }
        if (requestBody != null) {
            request.setHeader("Content-Type", "application/json");
            request.setHeader("Content-Length", Integer.toString(requestBody.length));
            request.setEntity(new ByteArrayEntity(requestBody, ContentType.APPLICATION_JSON));
        }
        try {
            localResponse = LAN_REQUESTS.execute(request, LAN_CONNECTIONS.createConnection(localSocket),
                    HttpCoreContext.create());
            return localResponse.getCode();
        } catch (HttpException failure) {
            throw new IOException("无法连接，请检查地址和网络");
        }
    }

    InputStream response() throws IOException {
        if (https != null) {
            return https.getInputStream();
        }
        HttpEntity entity = localResponse.getEntity();
        if (entity == null) {
            throw new IOException("服务器返回了空响应");
        }
        return entity.getContent();
    }

    @Override
    public void close() {
        if (https != null) {
            https.disconnect();
        } else {
            try {
                localSocket.close();
            } catch (IOException ignored) {
            }
        }
    }
}
