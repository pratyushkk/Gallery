package com.gallery.app.core.security

import org.junit.Assert.*
import org.junit.Test

class PinHasherTest {

    @Test
    fun testHashAndVerifyValidPin() {
        val hash = PinHasher.hashPin("123456")
        assertTrue(PinHasher.verifyPin("123456", hash))
        assertFalse(PinHasher.verifyPin("654321", hash))
        assertFalse(PinHasher.verifyPin("", hash))
    }

    @Test
    fun testUniqueSaltPerHash() {
        val hash1 = PinHasher.hashPin("123456")
        val hash2 = PinHasher.hashPin("123456")
        assertNotEquals(hash1, hash2)
        assertTrue(PinHasher.verifyPin("123456", hash1))
        assertTrue(PinHasher.verifyPin("123456", hash2))
    }

    @Test
    fun testMalformedStoredHashFailsClosed() {
        assertFalse(PinHasher.verifyPin("123456", ""))
        assertFalse(PinHasher.verifyPin("123456", "not-a-valid-hash"))
        assertFalse(PinHasher.verifyPin("123456", "0:abc:def"))
    }
}
