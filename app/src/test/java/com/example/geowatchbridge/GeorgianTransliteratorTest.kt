package com.example.geowatchbridge

import com.example.geowatchbridge.domain.GeorgianTransliterator
import com.example.geowatchbridge.domain.TransliterationOptions
import org.junit.Assert.assertEquals
import org.junit.Test

class GeorgianTransliteratorTest {

    @Test
    fun transliteratesAllMkhedruliLetters() {
        val input = "აბგდევზთიკლმნოპჟრსტუფქღყშჩცძწჭხჯჰ"
        val expected = "abgdevztiklmnopzhrstupkghqshchtsdztschkhjh"
        assertEquals(expected, GeorgianTransliterator.toLatin(input))
    }

    @Test
    fun transliteratesMtavruliIncludingLas() {
        val input = "ᲚᲐᲛᲐᲖᲘ"
        assertEquals("LAMAZI", GeorgianTransliterator.toLatin(input))
    }

    @Test
    fun stripsEmojisAndNonAsciiByDefault() {
        val input = "გამარჯობა! როგორ ხარ? 😊🔥"
        val expected = "gamarjoba! rogor khar?"
        assertEquals(expected, GeorgianTransliterator.toLatin(input))
    }

    @Test
    fun keepsEmojisWhenStripNonAsciiDisabled() {
        val input = "გამარჯობა 😊"
        val result = GeorgianTransliterator.toLatin(
            input,
            TransliterationOptions(stripNonAscii = false)
        )
        assertEquals("gamarjoba 😊", result)
    }

    @Test
    fun supportsUppercaseOption() {
        val input = "გიორგი: გამარჯობა!"
        val result = GeorgianTransliterator.toLatin(
            input,
            TransliterationOptions(stripNonAscii = true, uppercase = true)
        )
        assertEquals("GIORGI: GAMARJOBA!", result)
    }

    @Test
    fun normalizesDiacriticsAndSmartPunctuation() {
        val input = "“Café” — résumé…"
        val result = GeorgianTransliterator.toLatin(input)
        assertEquals("\"Cafe\" - resume...", result)
    }
}
