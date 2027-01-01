package com.localcodebox.app.domain

import org.junit.Assert.*
import org.junit.Test

class ContentParserTest {
    @Test fun parsesTypes() {
        assertEquals("wifi", ContentParser.parse("WIFI:T:WPA;S:Home;P:secret;;").type)
        assertEquals("contact", ContentParser.parse("BEGIN:VCARD\nFN:A\nEND:VCARD").type)
        assertEquals("contact", ContentParser.parse("MECARD:N:A;;").type)
        assertEquals("geo", ContentParser.parse("geo:40.4,49.8").type)
        assertEquals("mailto", ContentParser.parse("mailto:a@example.org").type)
        assertEquals("tel", ContentParser.parse("tel:+123").type)
        assertEquals("sms", ContentParser.parse("SMSTO:+123:hello").type)
        assertEquals("url", ContentParser.parse("https://example.org/a").type)
    }
    @Test fun formatsJsonAndDecodesBase64() {
        assertTrue(ContentParser.parse("{\"a\":1}").display.contains("\"a\""))
        assertEquals("decoded text!", ContentParser.parse("ZGVjb2RlZCB0ZXh0IQ==").display)
    }
    @Test fun payloadEscapesWifiAndBuildsVcard() {
        assertEquals("WIFI:T:WPA;S:A\\;B;P:x\\,y;;", Payloads.wifi("A;B", "x,y", "WPA"))
        assertTrue(Payloads.vcard("Alex", "+1", "a@b").contains("BEGIN:VCARD"))
    }
}
