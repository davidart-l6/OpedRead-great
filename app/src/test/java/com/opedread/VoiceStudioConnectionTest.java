package com.opedread;

import static org.junit.Assert.*;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.impl.bootstrap.HttpServer;
import org.apache.hc.core5.http.impl.bootstrap.ServerBootstrap;
import org.apache.hc.core5.http.io.entity.BasicHttpEntity;
import org.junit.Test;

public class VoiceStudioConnectionTest {
    @Test
    public void defaultsToHttpsAndPreservesPrivateOrigins() throws Exception {
        assertEquals("https://reader.example", VoiceStudioConnection.normalize("reader.example/v1/"));
        assertEquals("https://reader.example/voice", VoiceStudioConnection.normalize("HTTPS://Reader.Example/voice/v1"));
        assertEquals("http://192.168.0.2:3900", VoiceStudioConnection.normalize("http://192.168.0.2:3900"));
        assertEquals("http://[::1]:3900", VoiceStudioConnection.normalize("http://[::1]:3900"));
        assertEquals("http://100.64.0.3", VoiceStudioConnection.normalize("http://100.64.0.3"));
        assertThrows(IOException.class, () -> VoiceStudioConnection.normalize("http://example.invalid"));
        assertThrows(IOException.class, () -> VoiceStudioConnection.normalize("http://192.0.2.2"));
        assertThrows(IOException.class, () -> VoiceStudioConnection.normalize("https://reader.example/?q=x"));
    }

    @Test
    public void requiresExplicitConsentAndHandlesChunkedLanResponse() throws Exception {
        AtomicReference<String> method = new AtomicReference<>();
        AtomicReference<String> authorization = new AtomicReference<>();
        try (HttpServer server = ServerBootstrap.bootstrap().setLocalAddress(InetAddress.getByName("127.0.0.1"))
                .setCanonicalHostName("127.0.0.1")
                .register("/v1/audio/speech", (request, response, context) -> {
                    method.set(request.getMethod());
                    authorization.set(request.getFirstHeader("Authorization").getValue());
                    byte[] body = BookStore.read(request.getEntity().getContent(), 512);
                    response.setCode(200);
                    response.setEntity(new BasicHttpEntity(new ByteArrayInputStream(body),
                            ContentType.APPLICATION_JSON, true));
                })
                .register("/v1/models", (request, response, context) -> {
                    response.addHeader("Location", "/v1/audio/speech");
                    response.setCode(302);
                }).create()) {
            server.start();
            String base = "http://127.0.0.1:" + server.getLocalPort();
            assertThrows(IOException.class, () -> new VoiceStudioConnection(base, "/v1/audio/speech", false));
            try (VoiceStudioConnection request = new VoiceStudioConnection(base, "/v1/audio/speech", true)) {
                byte[] body = "{\"input\":\"A synthetic fixture.\"}".getBytes(StandardCharsets.UTF_8);
                assertEquals(200, request.send("test-key", body));
                assertArrayEquals(body, BookStore.read(request.response(), 512));
                assertEquals("POST", method.get());
                assertEquals("Bearer test-key", authorization.get());
            }
            try (VoiceStudioConnection request = new VoiceStudioConnection(base, "/v1/models", true)) {
                assertEquals(302, request.send("", null));
            }
        }
    }
}
