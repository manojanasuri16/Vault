package com.vault.docs.data

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class CryptoTest {
    @Test fun roundTrip() {
        val k = Crypto.random(32)
        val plain = "PAN ABCDE1234F".toByteArray()
        val sealed = Crypto.seal(k, plain)
        assertNotEquals(String(plain), String(sealed))
        assertArrayEquals(plain, Crypto.open(k, sealed))
    }

    @Test(expected = Exception::class) fun wrongKeyFails() {
        Crypto.open(Crypto.random(32), Crypto.seal(Crypto.random(32), byteArrayOf(1, 2, 3)))
    }

    @Test(expected = Exception::class) fun tamperFails() {
        val k = Crypto.random(32)
        val s = Crypto.seal(k, byteArrayOf(1, 2, 3)); s[s.size - 1] = (s[s.size - 1] + 1).toByte()
        Crypto.open(k, s)
    }

    @Test fun passwordKeyIsStable() {
        val salt = Crypto.random(16)
        assertArrayEquals(Crypto.deriveKey("hunter22".toCharArray(), salt, 1000), Crypto.deriveKey("hunter22".toCharArray(), salt, 1000))
        assertEquals(32, Crypto.deriveKey("x".toCharArray(), salt, 1000).size)
    }

    @Test fun maskKeepsLastFour() = assertEquals("•••• 4821", mask("123456784821"))
}
