package com.example.ethfinance.core.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PinHasherTest {

    @Test
    fun isValidPin_acceptsOnlyFourDigits() {
        assertTrue(PinHasher.isValidPin("0000"))
        assertTrue(PinHasher.isValidPin("1234"))
        assertFalse(PinHasher.isValidPin("123"))
        assertFalse(PinHasher.isValidPin("12345"))
        assertFalse(PinHasher.isValidPin("12a4"))
        assertFalse(PinHasher.isValidPin(""))
    }

    @Test
    fun hashAndVerify_matchesCorrectPinAndRejectsWrongPin() {
        val (salt, hash) = PinHasher.hashPin("4829")
        assertTrue(PinHasher.verifyPin("4829", salt, hash))
        assertFalse(PinHasher.verifyPin("4820", salt, hash))
        assertFalse(PinHasher.verifyPin("0000", salt, hash))
    }

    @Test
    fun hashPin_usesUniqueRandomSaltPerCall() {
        val (salt1, hash1) = PinHasher.hashPin("1234")
        val (salt2, hash2) = PinHasher.hashPin("1234")
        assertNotEquals(salt1, salt2)
        assertNotEquals(hash1, hash2)
        assertEquals(32, salt1.length)
    }

    @Test
    fun verifyPin_handlesCorruptedOrMissingValues() {
        assertFalse(PinHasher.verifyPin("1234", null, "abcd"))
        assertFalse(PinHasher.verifyPin("1234", "abcd", null))
        assertFalse(PinHasher.verifyPin("1234", "zzzz", "abcd"))
        assertFalse(PinHasher.verifyPin("1234", "abc", "abcd"))
    }
}
