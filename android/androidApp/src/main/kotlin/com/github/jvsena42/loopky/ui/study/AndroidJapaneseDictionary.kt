package com.github.jvsena42.loopky.ui.study

import android.content.Context
import com.atilika.kuromoji.ipadic.Tokenizer
import java.text.Normalizer
import java.util.zip.GZIPInputStream
import com.github.jvsena42.loopky.domain.model.JapaneseAnswerSupport

object AndroidJapaneseDictionary {
    private val tokenizer by lazy { Tokenizer() }
    @Synchronized
    fun reading(text: String): String? {
        val normalized = Normalizer.normalize(text, Normalizer.Form.NFKC)
        val output = StringBuilder()
        for (token in tokenizer.tokenize(normalized)) {
            val surface = token.surface
            if (surface.none { it.isLetterOrDigit() || it == 'ー' }) continue
            val read = token.reading?.takeIf { it != "*" } ?: surface
            if (read.any { it in '\u3400'..'\u9FFF' }) return null
            output.append(read)
        }
        return JapaneseAnswerSupport.hiragana(output.toString())
    }

    private var reverse: Map<String,List<String>>? = null
    private var forward: Map<String,Set<String>>? = null
    @Synchronized
    private fun entries(context: Context): Map<String,List<String>> {
        val entries = reverse ?: runCatching { context.assets.open("kanji-candidates.tsv") }.getOrElse { GZIPInputStream(context.assets.open("kanji-candidates.tsv.gz")) }
            .bufferedReader().useLines { lines ->
                lines.mapNotNull { line -> line.split('\t').takeIf { it.size > 1 }?.let { it.first() to it.drop(1) } }.toMap()
            }.also { reverse = it }
        return entries
    }
    @Synchronized
    fun candidates(context: Context, kana: String): List<String> =
        entries(context)[JapaneseAnswerSupport.hiragana(kana)]?.take(12).orEmpty()

    @Synchronized
    fun alternatives(context: Context, text: String): Set<String> {
        val words = forward ?: buildMap<String,MutableSet<String>> {
            for ((reading, candidates) in entries(context)) for (word in candidates)
                getOrPut(word) { mutableSetOf() }.add(reading)
        }.also { forward = it }
        return words[Normalizer.normalize(text, Normalizer.Form.NFKC)].orEmpty()
    }
}
