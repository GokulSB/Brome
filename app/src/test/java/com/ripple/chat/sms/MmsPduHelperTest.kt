package com.ripple.chat.sms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MmsPduHelperTest {

    @Test
    fun extractContentLocationFindsHttpUrlTerminatedByNull() {
        val header = byteArrayOf(0x8C.toByte(), 0x82.toByte(), 0x98.toByte(), 0x41, 0x00, 0x83.toByte())
        val urlBytes = "http://mmsc.carrier.net/mms/12345".toByteArray(Charsets.ISO_8859_1)
        val pdu = header + urlBytes + byteArrayOf(0x00, 0x8A.toByte())

        assertEquals("http://mmsc.carrier.net/mms/12345", MmsPduHelper.extractContentLocation(pdu))
    }

    @Test
    fun extractContentLocationFindsHttpsUrl() {
        val pdu = byteArrayOf(0x01, 0x02) + "https://mms.example.org/get?id=9".toByteArray() + byteArrayOf(0x00)
        assertEquals("https://mms.example.org/get?id=9", MmsPduHelper.extractContentLocation(pdu))
    }

    @Test
    fun extractContentLocationReturnsNullWhenAbsent() {
        val pdu = "no url here".toByteArray(Charsets.ISO_8859_1)
        assertNull(MmsPduHelper.extractContentLocation(pdu))
    }

    @Test
    fun parseRetrieveConfDecodesSenderAndMultipartTextPart() {
        val fromAddr = "+15551234567/TYPE=PLMN".toByteArray(Charsets.UTF_8)
        val fromVal = byteArrayOf(0x80.toByte(), (fromAddr.size + 2).toByte(), 0xEA.toByte()) + fromAddr + byteArrayOf(0x00)
        val partText = "Hello MMS Photo!".toByteArray(Charsets.UTF_8)

        val pdu = byteArrayOf(
            0x8C.toByte(), 0x84.toByte(), // M-Retrieve.conf
            0x8D.toByte(), 0x92.toByte(), // Version 1.2
            0x89.toByte(), fromVal.size.toByte()
        ) + fromVal + byteArrayOf(
            0x84.toByte(), 0xA3.toByte(), // multipart.mixed
            0x01,                         // 1 entry
            0x01,                         // headersLen = 1
            partText.size.toByte(),       // dataLen
            0x83.toByte()                 // text/plain (0x03 | 0x80)
        ) + partText

        val decoded = MmsPduHelper.parseRetrieveConf(pdu)
        assertEquals("+15551234567", decoded?.from)
        assertEquals(1, decoded?.parts?.size)
        assertEquals("text/plain", decoded?.parts?.first()?.mimeType)
        assertEquals("Hello MMS Photo!", String(decoded!!.parts.first().data, Charsets.UTF_8))
    }

    @Test
    fun parseRetrieveConfExtractsGroupMmsToAndCcRecipients() {
        val fromAddr = "+15551112222/TYPE=PLMN".toByteArray(Charsets.UTF_8)
        val fromVal = byteArrayOf(0x80.toByte(), (fromAddr.size + 2).toByte(), 0xEA.toByte()) + fromAddr + byteArrayOf(0x00)
        val toAddr = "+15553334444/TYPE=PLMN".toByteArray(Charsets.UTF_8)
        val ccAddr = "+15556667777/TYPE=PLMN".toByteArray(Charsets.UTF_8)
        val pdu = byteArrayOf(
            0x8C.toByte(), 0x84.toByte(),
            0x89.toByte(), fromVal.size.toByte()
        ) + fromVal +
            byteArrayOf(0x97.toByte()) + toAddr + byteArrayOf(0x00) +
            byteArrayOf(0x82.toByte()) + ccAddr + byteArrayOf(0x00) +
            byteArrayOf(0x84.toByte(), 0x83.toByte())

        val decoded = MmsPduHelper.parseRetrieveConf(pdu)
        assertEquals("+15551112222", decoded?.from)
        assertEquals(listOf("+15553334444", "+15556667777"), decoded?.recipients)
    }
}
