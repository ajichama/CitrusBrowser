/*
 * Copyright (C) 2026 CitrusBrowser contributors
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
 */

package io.github.ajichama.citrusbrowser.adblock.core

import io.github.ajichama.citrusbrowser.adblock.filter.ContentFilter
import io.github.ajichama.citrusbrowser.adblock.filter.unified.*
import java.util.Locale

/** 通常通信専用。URL 内でも完全な token になると証明できる部分だけ索引化する。 */
internal object NetworkFilterTag {
    private val ignored = setOf("http", "https", "html", "jpg", "png")
    private val startBoundTypes = setOf(FILTER_TYPE_HOST, FILTER_TYPE_START, FILTER_TYPE_START_END)
    private val endBoundTypes = setOf(FILTER_TYPE_HOST, FILTER_TYPE_END, FILTER_TYPE_START_END)

    private fun isWordChar(c: Char) = c in 'a'..'z' || c in '0'..'9' || c == '%'

    /**
     * 英数字と % が3文字以上続く語のうち、URL の中でも語の切れ目になると言えるものから、最も長い語を返す。
     * 同じ長さなら先に現れた語。起動のたびに全フィルタで呼ぶため、正規表現を使わずに1回の走査で求める。
     */
    fun best(filter: ContentFilter): String {
        if (filter.isRegex) return ""
        val pattern = filter.pattern.lowercase(Locale.ROOT)
        val startBound = filter.filterType in startBoundTypes
        val endBound = filter.filterType in endBoundTypes
        var bestStart = 0
        var bestLength = 0
        var i = 0
        val length = pattern.length
        while (i < length) {
            if (!isWordChar(pattern[i])) {
                i++
                continue
            }
            val start = i
            while (i < length && isWordChar(pattern[i])) i++
            val end = i
            val wordLength = end - start
            if (wordLength >= 3 && wordLength > bestLength &&
                (if (start == 0) startBound else pattern[start - 1] != '*') &&
                (if (end == length) endBound else pattern[end] != '*') &&
                pattern.substring(start, end) !in ignored
            ) {
                bestStart = start
                bestLength = wordLength
            }
        }
        return if (bestLength == 0) "" else pattern.substring(bestStart, bestStart + bestLength)
    }
}
