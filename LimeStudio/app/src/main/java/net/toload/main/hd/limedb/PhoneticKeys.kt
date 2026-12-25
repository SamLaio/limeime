package net.toload.main.hd.limedb

import net.toload.main.hd.global.LIME

private const val TONES = "3467 "
private val syllableParts = arrayOf("1qaz2wsxedcrfv5tgbyhn", "ujm", "8ik,9ol.0p;/-")

// 雙鍵配置的聲調鍵也可能是字根，不能直接合併。
internal fun LimeDB.lastTones(code: String): String {
    if (LimeDB.isCodeDualMapped) return code
    return correctedTones(code) { syllable ->
        countRecords(LIME.DB_TABLE_PHONETIC, "code = ? AND length(word) = 1", arrayOf(syllable)) > 0
    }
}

internal inline fun correctedTones(code: String, hasReading: (String) -> Boolean): String {
    if (code.length < 3 || (2 until code.length).none { code[it] in "3467" && code[it - 1] in TONES }) return code
    val kept = StringBuilder(code.length)
    var start = 0
    while (start < code.length) {
        var end = start
        for (part in syllableParts) {
            if (end < code.length && code[end] in part) end++
        }
        if (end == start) {
            kept.append(code[start++])
            continue
        }
        kept.append(code, start, end)
        var last = end
        while (last < code.length && code[last] in TONES) last++
        while (last > end && code[last - 1] == ' ') last--
        if (last > end + 1 && hasReading(code.substring(start, end) + code[last - 1])) {
            kept.append(code[last - 1])
        } else {
            kept.append(code, end, last)
        }
        start = last
    }
    return kept.toString()
}

// 選到無調碼時也要消耗實際輸入的聲調，保留下一個音節。
internal fun consumedKeys(code: String?, input: String): Int {
    if (code.isNullOrEmpty() || input.isEmpty()) return input.length
    val last = correctedTones(input) { true }
    val end = matchedKeys(code, last)
    if (last.length == input.length) return end
    // 從尾端對齊未使用的鍵碼，將已更正的聲調一併消耗。
    var typed = input.length
    var kept = last.length
    while (kept > end) {
        if (input[--typed] == last[kept - 1]) kept--
    }
    return typed
}

private fun matchedKeys(code: String, input: String): Int {
    val plain = code.filterNot { it in TONES }
    if (plain != code) {
        if (input.startsWith(code)) return code.length
        if (plain.isEmpty() || !input.startsWith(plain)) return input.length
        var end = plain.length
        while (end < input.length && input[end] in "3467") end++
        return end
    }
    var matched = 0
    for (i in input.indices) {
        val key = input[i]
        if (key == ' ' && matched == code.length) return i
        if (key in TONES) continue
        if (matched == code.length) return i
        if (key != code[matched]) return minOf(input.length, code.length)
        matched++
    }
    return input.length
}
