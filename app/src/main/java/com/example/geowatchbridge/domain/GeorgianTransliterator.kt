package com.example.geowatchbridge.domain

import java.text.Normalizer

data class TransliterationOptions(
    val stripNonAscii: Boolean = true,
    val uppercase: Boolean = false
)

object GeorgianTransliterator {

    private val map = mapOf(
        // Mkhedruli (U+10D0..U+10F0)
        'ა' to "a",  'ბ' to "b",  'გ' to "g",  'დ' to "d",  'ე' to "e",
        'ვ' to "v",  'ზ' to "z",  'თ' to "t",  'ი' to "i",  'კ' to "k",
        'ლ' to "l",  'მ' to "m",  'ნ' to "n",  'ო' to "o",  'პ' to "p",
        'ჟ' to "zh", 'რ' to "r",  'ს' to "s",  'ტ' to "t",  'უ' to "u",
        'ფ' to "p",  'ქ' to "k",  'ღ' to "gh", 'ყ' to "q",  'შ' to "sh",
        'ჩ' to "ch", 'ც' to "ts", 'ძ' to "dz", 'წ' to "ts", 'ჭ' to "ch",
        'ხ' to "kh", 'ჯ' to "j",  'ჰ' to "h",

        // Archaic Mkhedruli
        'ჱ' to "e",  'ჲ' to "i",  'ჳ' to "v",  'ჴ' to "kh", 'ჵ' to "o",
        'ჶ' to "f",

        // Mtavruli (Uppercase Georgian U+1C90..U+1CB0)
        'Ა' to "A",  'Ბ' to "B",  'Გ' to "G",  'Დ' to "D",  'Ე' to "E",
        'Ვ' to "V",  'Ზ' to "Z",  'Თ' to "T",  'Ი' to "I",  'Კ' to "K",
        'Ლ' to "L",  'Მ' to "M",  'Ნ' to "N",  'Ო' to "O",  'Პ' to "P",
        'Ჟ' to "Zh", 'Რ' to "R",  'Ს' to "S",  'Ტ' to "T",  'Უ' to "U",
        'Ფ' to "P",  'Ქ' to "K",  'Ღ' to "Gh", 'Ყ' to "Q",  'Შ' to "Sh",
        'Ჩ' to "Ch", 'Ც' to "Ts", 'Ძ' to "Dz", 'Წ' to "Ts", 'Ჭ' to "Ch",
        'Ხ' to "Kh", 'Ჯ' to "J",  'Ჰ' to "H",

        // Archaic Mtavruli
        'Ჱ' to "E",  'Ჲ' to "I",  'Ჳ' to "V",  'Ჴ' to "Kh", 'Ჵ' to "O",
        'Ჶ' to "F",

        // Common typographic punctuation -> ASCII equivalents
        '“' to "\"", '”' to "\"", '„' to "\"", '«' to "\"", '»' to "\"",
        '‘' to "'",  '’' to "'",  '‚' to "'",
        '—' to "-",  '–' to "-",  '−' to "-",
        '…' to "...",
        '\u00A0' to " ", // NBSP
        '\u200B' to "",  // ZWSP
        '\u200C' to "",  // ZWNJ
        '\u200D' to "",  // ZWJ
        '\uFEFF' to ""   // BOM
    )

    private val combiningMarksRegex = Regex("\\p{Mn}+")
    private val multiSpaceRegex = Regex("[ \\t]{2,}")

    fun toLatin(
        input: String,
        options: TransliterationOptions = TransliterationOptions()
    ): String {
        if (input.isEmpty()) return input

        // 1. Transliterate Georgian letters & normalize smart punctuation
        val mapped = StringBuilder(input.length * 2)
        var i = 0
        while (i < input.length) {
            val codePoint = input.codePointAt(i)
            val charCount = Character.charCount(codePoint)
            if (charCount == 1) {
                val ch = input[i]
                val replacement = map[ch]
                if (replacement != null) {
                    mapped.append(replacement)
                } else {
                    mapped.append(ch)
                }
            } else if (!options.stripNonAscii) {
                mapped.appendCodePoint(codePoint)
            }
            i += charCount
        }

        // 2. Decompose accented Latin characters (e.g. é -> e, ü -> u) and strip combining marks
        val normalized = Normalizer.normalize(mapped.toString(), Normalizer.Form.NFD)
            .replace(combiningMarksRegex, "")

        // 3. Optionally strip all remaining non-ASCII characters (emojis, unsupported symbols/tofu)
        val result = if (options.stripNonAscii) {
            val ascii = StringBuilder(normalized.length)
            for (ch in normalized) {
                if (ch in ' '..'~' || ch == '\n') {
                    ascii.append(ch)
                }
            }
            ascii.toString()
        } else {
            normalized
        }

        // 4. Clean up extra spaces left behind by removed emojis/characters
        val cleaned = result
            .lines()
            .joinToString("\n") { line -> line.replace(multiSpaceRegex, " ").trim() }
            .trim()

        return if (options.uppercase) cleaned.uppercase() else cleaned
    }
}
