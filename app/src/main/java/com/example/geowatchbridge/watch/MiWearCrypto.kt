package com.example.geowatchbridge.watch

import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Core cryptographic helpers for Xiaomi Mi Wear BLE v2/v3 encrypted transport.
 * Uses only standard JCE APIs so it runs identically on Android and JVM unit tests.
 */
object MiWearCrypto {

    fun hexToBytes(hex: String): ByteArray {
        val clean = hex.trim().replace(":", "").replace("-", "").replace(" ", "")
        require(clean.length % 2 == 0) { "Hex string length must be even" }
        return ByteArray(clean.length / 2) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }

    fun bytesToHex(bytes: ByteArray): String {
        val chars = "0123456789abcdef"
        val sb = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            val v = b.toInt() and 0xFF
            sb.append(chars[v ushr 4])
            sb.append(chars[v and 0x0F])
        }
        return sb.toString()
    }

    fun hmacSha256(key: ByteArray, data: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        return mac.doFinal(data)
    }

    /**
     * RFC 5869 HKDF-SHA256 key derivation.
     */
    fun hkdfSha256(
        ikm: ByteArray,
        salt: ByteArray = ByteArray(32),
        info: ByteArray = ByteArray(0),
        outputLength: Int = 64
    ): ByteArray {
        require(outputLength > 0) { "outputLength must be positive" }
        val prk = hmacSha256(if (salt.isEmpty()) ByteArray(32) else salt, ikm)
        val result = ByteArray(outputLength)
        var t = ByteArray(0)
        var offset = 0
        var counter: Byte = 1
        while (offset < outputLength) {
            val input = ByteArray(t.size + info.size + 1)
            System.arraycopy(t, 0, input, 0, t.size)
            System.arraycopy(info, 0, input, t.size, info.size)
            input[input.size - 1] = counter
            t = hmacSha256(prk, input)
            val copyLen = minOf(t.size, outputLength - offset)
            System.arraycopy(t, 0, result, offset, copyLen)
            offset += copyLen
            counter++
        }
        return result
    }
}
