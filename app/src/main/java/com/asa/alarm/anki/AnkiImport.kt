package com.asa.alarm.anki

import android.net.Uri
import com.asa.alarm.data.AnkiCard

/** Parses an Anki plain-text/CSV export. Returns cards + detected field count. */
fun parseAnkiText(text: String): Pair<List<AnkiCard>, Int> {
    val lines = text.lines().filter { it.isNotBlank() }
    if (lines.isEmpty()) return emptyList<AnkiCard>() to 0
    val delimiter = when {
        lines.first().contains("\t") -> "\t"
        lines.first().contains(";") -> ";"
        else -> ","
    }
    var fieldCount = 0
    val cards = mutableListOf<AnkiCard>()
    for (line in lines) {
        val parts = splitCsv(line, delimiter)
        if (parts.size < 2) continue
        fieldCount = maxOf(fieldCount, parts.size)
        val front = clean(parts.getOrElse(0) { "" })
        val back = clean(parts.getOrElse(1) { "" })
        if (front.isBlank() || back.isBlank()) continue
        cards += AnkiCard(front, back)
    }
    return cards to fieldCount
}

fun buildCardsFromFields(text: String, frontIdx: Int, backIdx: Int): List<AnkiCard> {
    val lines = text.lines().filter { it.isNotBlank() }
    if (lines.isEmpty()) return emptyList()
    val delimiter = when {
        lines.first().contains("\t") -> "\t"
        lines.first().contains(";") -> ";"
        else -> ","
    }
    return lines.mapNotNull { line ->
        val parts = splitCsv(line, delimiter)
        val front = clean(parts.getOrElse(frontIdx) { "" })
        val back = clean(parts.getOrElse(backIdx) { "" })
        if (front.isBlank() || back.isBlank()) null else AnkiCard(front, back)
    }
}

private fun splitCsv(line: String, delimiter: String): List<String> {
    if (delimiter == "\t") return line.split("\t")
    val result = mutableListOf<String>()
    var current = StringBuilder()
    var inQuotes = false
    var i = 0
    while (i < line.length) {
        val ch = line[i]
        when {
            ch == '"' -> {
                if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                    current.append('"')
                    i++
                } else {
                    inQuotes = !inQuotes
                }
            }
            ch == delimiter.first() && !inQuotes -> {
                result += current.toString()
                current = StringBuilder()
            }
            else -> current.append(ch)
        }
        i++
    }
    result += current.toString()
    return result
}

private fun clean(s: String): String =
    s.replace(Regex("<[^>]*>"), " ")
        .replace("&nbsp;", " ")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&amp;", "&")
        .trim()
        .replace(Regex("\\s+"), " ")
