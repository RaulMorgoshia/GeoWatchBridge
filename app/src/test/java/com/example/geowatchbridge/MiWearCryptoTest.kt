package com.example.geowatchbridge

import com.example.geowatchbridge.watch.MiWearCrypto
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class MiWearCryptoTest {

    @Test
    fun hexRoundTrip() {
        val hex = "0a1b2c3d4e5f"
        val bytes = MiWearCrypto.hexToBytes(hex)
        assertEquals(6, bytes.size)
        assertEquals(hex, MiWearCrypto.bytesToHex(bytes))
    }

    @Test
    fun hkdfProducesDeterministicOutput() {
        val ikm = MiWearCrypto.hexToBytes("0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b")
        val salt = MiWearCrypto.hexToBytes("000102030405060708090a0b0c")
        val info = "miwear-auth".toByteArray()
        val k1 = MiWearCrypto.hkdfSha256(ikm, salt, info, 64)
        val k2 = MiWearCrypto.hkdfSha256(ikm, salt, info, 64)
        assertEquals(64, k1.size)
        assertArrayEquals(k1, k2)
    }
}
