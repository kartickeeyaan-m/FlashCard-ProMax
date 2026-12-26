package com.github.jvsena42.loopky.domain.model

/** Japanese pronunciation equivalence without confusing it with strict script recall. */
object JapaneseAnswerSupport {
    // Installed by the Android app with its offline Kuromoji dictionary. Other targets retain
    // kana-only normalization; unknown kanji never become a guessed reading.
    var dictionaryReader: ((String) -> String?)? = null
    var dictionaryAlternatives: ((String) -> Set<String>)? = null
    fun scriptMode(text: String): String = when {
        text.any { it in '\u3400'..'\u9FFF' } -> "Kanji"
        text.any { it in '\u30A1'..'\u30FF' } && text.none { it in '\u3041'..'\u309F' } -> "Katakana"
        else -> "Hiragana"
    }

    fun isJapanese(language: String?) = language?.substringBefore('-')?.lowercase() == "ja"
    fun hiragana(text: String): String = text.map { c ->
        if (c in '\u30A1'..'\u30F6') (c.code - 0x60).toChar() else c
    }.joinToString("")
    private fun clean(text: String) = hiragana(text).filter { it.isLetterOrDigit() || it == 'ー' }
    fun reading(text: String): String? {
        val bare = AnswerMatcher.stripParentheticals(text)
        val normalized = clean(bare)
        if (normalized.isEmpty()) return null
        if (normalized.all { it in '\u3041'..'\u309F' || it == 'ー' }) return normalized
        return runCatching { dictionaryReader?.invoke(bare)?.let(::clean)?.takeIf { it.isNotEmpty() } }.getOrNull()
    }
    fun matches(given: String, expected: String): Boolean {
        fun readings(value: String): Set<String> {
            val bare = AnswerMatcher.stripParentheticals(value).trim()
            val alts = if (bare.any { it in '\u3400'..'\u9FFF' })
                runCatching { dictionaryAlternatives?.invoke(bare).orEmpty() }.getOrDefault(emptySet())
                else emptySet()
            return (alts.map(::clean) + listOfNotNull(reading(value))).filter { it.isNotBlank() }.toSet()
        }
        val a = readings(given)
        val b = readings(expected)
        return a.any { it in b }
    }

    private val romaji = buildMap {
        val vowels = listOf("a","i","u","e","o")
        fun row(prefix: String, chars: String) { vowels.forEachIndexed { i,v -> put(prefix+v, chars[i].toString()) } }
        row("", "あいうえお"); row("k","かきくけこ"); row("g","がぎぐげご"); row("s","さしすせそ"); row("z","ざじずぜぞ")
        row("t","たちつてと"); row("d","だぢづでど"); row("n","なにぬねの"); row("h","はひふへほ"); row("b","ばびぶべぼ")
        row("p","ぱぴぷぺぽ"); row("m","まみむめも"); row("r","らりるれろ")
        put("ya","や");put("yu","ゆ");put("yo","よ");put("wa","わ");put("wo","を");put("wi","うぃ");put("we","うぇ")
        put("shi","し");put("chi","ち");put("tsu","つ");put("fu","ふ");put("ji","じ")
        for ((prefix,head) in mapOf("ky" to "き","gy" to "ぎ","sh" to "し","sy" to "し","j" to "じ","jy" to "じ","zy" to "じ","ch" to "ち","cy" to "ち","ty" to "ち","dy" to "ぢ","ny" to "に","hy" to "ひ","by" to "び","py" to "ぴ","my" to "み","ry" to "り")) {
            put(prefix+"a",head+"ゃ");put(prefix+"u",head+"ゅ");put(prefix+"o",head+"ょ");put(prefix+"e",head+"ぇ")
        }
        for ((prefix,head) in mapOf("f" to "ふ","v" to "ゔ","ts" to "つ","kw" to "く","gw" to "ぐ")) {
            put(prefix+"a",head+"ぁ");put(prefix+"i",head+"ぃ");put(prefix+"e",head+"ぇ");put(prefix+"o",head+"ぉ")
        }
        put("thi","てぃ");put("dhi","でぃ");put("ti","ち");put("tu","つ");put("du","づ");put("she","しぇ");put("che","ちぇ");put("je","じぇ")
        put("fa","ふぁ");put("fi","ふぃ");put("fe","ふぇ");put("fo","ふぉ");put("vu","ゔ")
        for (p in listOf("x","l")) { row(p,"ぁぃぅぇぉ");put(p+"ya","ゃ");put(p+"yu","ゅ");put(p+"yo","ょ");put(p+"tsu","っ");put(p+"tu","っ") }
    }
    /** Convert typed Latin sequences, retaining unrecognized input so it cannot silently pass. */
    fun fromRomaji(input: String, katakana: Boolean = false): String {
        val s = input.lowercase()
        val out = buildString {
            var i = 0
            while (i < s.length) {
                val c = s[i]; val next = s.getOrNull(i+1)
                if (c == 'n' && (next == null || next == '\'' || next == 'n' || next !in "aiueoy")) {
                    append('ん'); i += if (next == '\'' || (next == 'n' && (s.getOrNull(i+2)?.let { it !in "aiueoy" } ?: true))) 2 else 1; continue
                }
                if (c in "bcdfghjklmpqrstvwxyz" && (c == next || (c == 't' && next == 'c'))) { append('っ'); i++; continue }
                if (c == '-') { append('ー'); i++; continue }
                val key = (minOf(4,s.length-i) downTo 1).map { s.substring(i,i+it) }.firstOrNull { romaji.containsKey(it) }
                if (key != null) { append(romaji.getValue(key)); i += key.length } else { append(c); i++ }
            }
        }
        return if (katakana) out.map { if (it in '\u3041'..'\u3096') (it.code+0x60).toChar() else it }.joinToString("") else out
    }
}
