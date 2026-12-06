package com.example.ethfinance.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class TelebirrReceiptParserTest {

    @Test
    fun parseHtml_extractsCustomerNotePaymentReasonAndCounterparty() {
        val sampleHtml = """
            <html>
              <body>
                <table>
                  <tr><td>Payer Name / የከፋይ ስም</td><td>Tewanay Zewudu</td></tr>
                  <tr><td>Credited Party name / የገንዘብ ተቀባይ ስም</td><td>Abebe Kebede</td></tr>
                  <tr><td>Transaction status / የክፍያው ሁኔታ</td><td>Completed</td></tr>
                  <tr><td>Settled Amount / የተከፈለው መጠን</td><td>250.00 Birr</td></tr>
                  <tr><td>Payment Reason / የክፍያ ምክንያት</td><td>Customer Transfer</td></tr>
                  <tr><td>Customer Note / የደንበኛ መልዕክት</td><td>Lunch at Bole</td></tr>
                </table>
              </body>
            </html>
        """.trimIndent()

        val parsed = TelebirrReceiptParser.parseHtml(sampleHtml)
        assertNotNull(parsed)
        assertEquals("Abebe Kebede", parsed!!.creditedPartyName)
        assertEquals("Lunch at Bole", parsed.customerNote)
        assertEquals("Lunch at Bole", parsed.effectiveComment)
    }

    @Test
    fun parseHtml_usesNonGenericPaymentReasonWhenNoCustomerNote() {
        val sampleHtml = """
            <html>
              <body>
                <table>
                  <tr><td>Credited Party name</td><td>Ethiopian Electric Utility</td></tr>
                  <tr><td>Payment Reason / የክፍያ ምክንያት</td><td>Electricity Bill March</td></tr>
                  <tr><td>Customer Note / የደንበኛ መልዕክት</td><td>-</td></tr>
                </table>
              </body>
            </html>
        """.trimIndent()

        val parsed = TelebirrReceiptParser.parseHtml(sampleHtml)
        assertNotNull(parsed)
        assertEquals("Electricity Bill March", parsed!!.effectiveComment)
    }

    @Test
    fun parseHtml_emptyOrInvalidPageReturnsNull() {
        assertNull(TelebirrReceiptParser.parseHtml("<html><body>404 Not Found</body></html>"))
    }
}
