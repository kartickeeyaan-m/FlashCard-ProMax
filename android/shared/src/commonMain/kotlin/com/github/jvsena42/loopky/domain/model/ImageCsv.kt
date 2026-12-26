package com.github.jvsena42.loopky.domain.model

/** Explicit CSV/TSV headers distinguish media columns from legacy text imports. */
data class ImageCsvRow(val front: String, val back: String, val frontImage: String?, val backImage: String?)

object ImageCsv {
    fun parseOrNull(raw: String): List<ImageCsvRow>? {
        val text = raw.removePrefix("\uFEFF")
        val first = text.lineSequence().firstOrNull { it.isNotBlank() } ?: return null
        val separator = if ('\t' in first) '\t' else ','
        val head = first.split(separator).map { it.trim().trim('"').lowercase() }
        if (head.take(2) != listOf("front", "back")) return null
        require(head in listOf(listOf("front", "back"), listOf("front", "back", "image"),
            listOf("front", "back", "front_image", "back_image"))) {
            "CSV header must be front,back[,image] or front,back,front_image,back_image."
        }
        val rows = mutableListOf<List<String>>()
        val row = mutableListOf<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        fun field() { row.add(cell.toString().trim()); cell.clear() }
        fun line() { field(); if (row.any { it.isNotBlank() }) rows.add(row.toList()); row.clear() }
        while (i < text.length) {
            val c = text[i]
            when {
                c == '"' && quoted && text.getOrNull(i + 1) == '"' -> { cell.append('"'); i++ }
                c == '"' && (quoted || cell.isEmpty()) -> quoted = !quoted
                !quoted && c == separator -> field()
                !quoted && (c == '\n' || c == '\r') -> {
                    if (c == '\r' && text.getOrNull(i + 1) == '\n') i++
                    line()
                }
                else -> cell.append(c)
            }
            i++
        }
        require(!quoted) { "Unclosed CSV quote." }
        line()
        fun url(value: String, number: Int): String? {
            if (value.isBlank()) return null
            require(value.isRenderableImageUrl() &&
                Regex("^https://[^/@?#\\s]+(?:[/?#].*)?$", RegexOption.IGNORE_CASE).matches(value) &&
                !value.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore('#').substringBefore(':').lowercase().let { it == "loopky.app" || it.endsWith(".loopky.app") }) {
                "Row $number: use a direct HTTPS image URL."
            }
            return value
        }
        return rows.drop(1).mapIndexed { index, values ->
            val n = index + 2
            require(values.size == head.size) { "Row $n: wrong column count." }
            val f = if (head.size == 4) url(values[2], n) else null
            val b = if (head.size >= 3) url(values.last(), n) else null
            require((values[0].isNotBlank() || f != null) && (values[1].isNotBlank() || b != null)) {
                "Row $n: both sides need text or an image."
            }
            ImageCsvRow(values[0], values[1], f, b)
        }.also { require(it.isNotEmpty()) { "No cards found." } }
    }
}
