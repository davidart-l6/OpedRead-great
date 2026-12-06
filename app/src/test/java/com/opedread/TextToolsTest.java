package com.opedread;

import static org.junit.Assert.*;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import org.junit.Test;

public class TextToolsTest {
    @Test
    public void detectsUnicodeBomAndKeepsMultilingualText() throws IOException {
        String text = "第一章\n\n潮の港 — Привет — العربية.";
        TextTools.Decoded decoded = TextTools.decode(text.getBytes(StandardCharsets.UTF_16), null);
        assertEquals(text, decoded.text);
        assertTrue(decoded.charset.startsWith("UTF-16"));
    }

    @Test
    public void decodesLegacyChineseEncodingAfterManualSelection() throws IOException {
        String text = "第一章 海边的清晨\n\n远处的灯塔照亮了海面。";
        TextTools.Decoded decoded = TextTools.decode(text.getBytes(Charset.forName("GB18030")), "GB18030");
        assertEquals(text, decoded.text);
        assertEquals("GB18030", decoded.charset);
        assertEquals("zh", TextTools.language(text));
    }

    @Test
    public void closesInputWhenLengthLimitIsExceeded() throws IOException {
        boolean[] closed = {false};
        ByteArrayInputStream input = new ByteArrayInputStream(new byte[9]) {
            @Override public void close() {
                closed[0] = true;
            }
        };
        assertThrows(IOException.class, () -> BookStore.read(input, 8));
        assertTrue(closed[0]);
    }
}
