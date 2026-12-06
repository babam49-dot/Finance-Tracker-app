package com.example.ethfinance.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.Deflater

class CbeReceiptParserTest {

    @Test
    fun parsePdfBytes_extractsReasonFromFlateCompressedStream() {
        val streamContent = "BT\n/F1 12 Tf\n(Receiver: Abebe Kebede) Tj\n(Payment Reason: House Rent) Tj\nET"
        val compressed = deflate(streamContent.toByteArray(Charsets.UTF_8))

        val header = "%PDF-1.4\n1 0 obj\n<< /Length ${compressed.size} /Filter /FlateDecode >>\nstream\n".toByteArray(Charsets.ISO_8859_1)
        val footer = "\nendstream\nendobj\n%%EOF".toByteArray(Charsets.ISO_8859_1)

        val baos = ByteArrayOutputStream()
        baos.write(header)
        baos.write(compressed)
        baos.write(footer)

        val parsed = CbeReceiptParser.parsePdfBytes(baos.toByteArray())
        assertNotNull(parsed)
        assertEquals("House Rent", parsed!!.comment)
        assertEquals("Abebe Kebede", parsed.counterpartyName)
    }

    @Test
    fun parsePdfBytes_extractsTableRowWithTmSameYCoordinates() {
        val streamContent = "BT\n1 0 0 1 72 600 Tm (Receiver) Tj\n1 0 0 1 260 600 Tm (Dawit Tadesse) Tj\n1 0 0 1 72 580 Tm (Reason / Type of service) Tj\n1 0 0 1 260 580 Tm (Coffee and snacks) Tj\nET"
        val compressed = deflate(streamContent.toByteArray(Charsets.UTF_8))

        val header = "%PDF-1.4\n1 0 obj\n<< /Length ${compressed.size} /Filter /FlateDecode >>\nstream\n".toByteArray(Charsets.ISO_8859_1)
        val footer = "\nendstream\nendobj\n%%EOF".toByteArray(Charsets.ISO_8859_1)

        val baos = ByteArrayOutputStream()
        baos.write(header)
        baos.write(compressed)
        baos.write(footer)

        val parsed = CbeReceiptParser.parsePdfBytes(baos.toByteArray())
        assertNotNull(parsed)
        assertEquals("Coffee and snacks", parsed!!.comment)
        assertEquals("Dawit Tadesse", parsed.counterpartyName)
    }

    @Test
    fun parseModernJson_extractsReasonAndIgnoresBoilerplate() {
        val json = """
            {
              "status": "success",
              "data": {
                "receiverName": "Dawit Tadesse",
                "reason": "Dinner with friends",
                "amount": 650.00
              }
            }
        """.trimIndent()

        val parsed = CbeReceiptParser.parseModernJson(json)
        assertNotNull(parsed)
        assertEquals("Dinner with friends", parsed!!.comment)
        assertEquals("Dawit Tadesse", parsed.counterpartyName)
    }

    @Test
    fun parsePlainText_ignoresCbeMobilBoilerplate() {
        val noise = "Reason / Type of service: 0 done via Mobil"
        assertNull(CbeReceiptParser.parsePlainText(noise))
    }

    private fun deflate(input: ByteArray): ByteArray {
        val deflater = Deflater()
        deflater.setInput(input)
        deflater.finish()
        val out = ByteArrayOutputStream()
        val buf = ByteArray(1024)
        while (!deflater.finished()) {
            val n = deflater.deflate(buf)
            out.write(buf, 0, n)
        }
        deflater.end()
        return out.toByteArray()
    }
}
