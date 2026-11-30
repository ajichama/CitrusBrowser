/*
 * Copyright (C) 2026 CitrusBrowser contributors
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
 */

package io.github.ajichama.citrusbrowser.adblock.core

import io.github.ajichama.citrusbrowser.adblock.filter.ContentFilter
import io.github.ajichama.citrusbrowser.adblock.filter.abp.AbpFilterDecoder
import io.github.ajichama.citrusbrowser.adblock.filter.unified.*
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

/** 正規表現を使わない走査が、以前の正規表現による選び方と同じ語を返すことを確かめる（#55）。 */
class NetworkFilterTagTest {
    @Test fun scannerMatchesPreviousRegexSelection() {
        val rules = listOf(
            "advert", "/advert", "advert/", "example.com", "||example.com", "||example.com^", "example^",
            "||example.com^/pixel", "|https://example.com/", "/pixel|", "foo_bar", "http", "banner*image",
            "||ads.example.net^\$third-party", "/banner/*/img^", "*/ad/*", "abc*defg", "%3Fad%3D", "ab/cd/efg",
            "||cdn.example.org/js/tracker.min.js", "aaa_bbb_ccc", "||sub.domain.example.co.jp^\$image",
            "|https://www.example.com/path?x=", "x", "||xy.example^", "*.jpg", "/ad-banner-", "&utm_source=",
            "||EXAMPLE.COM/ADVERT^", "||html.example^", "/https/", "||png.example/png^",
        )
        for (rule in rules) {
            for (filter in decode(rule).blackList) {
                assertEquals(rule, previousBest(filter), NetworkFilterTag.best(filter))
            }
        }
    }

    /** 置き換える前の実装（正規表現で語を切り出し、最も長いものを選ぶ）。 */
    private fun previousBest(filter: ContentFilter): String {
        if (filter.isRegex) return ""
        val ignored = setOf("http", "https", "html", "jpg", "png")
        val pattern = filter.pattern.lowercase(Locale.ROOT)
        val startBound = filter.filterType in setOf(FILTER_TYPE_HOST, FILTER_TYPE_START, FILTER_TYPE_START_END)
        val endBound = filter.filterType in setOf(FILTER_TYPE_HOST, FILTER_TYPE_END, FILTER_TYPE_START_END)
        return Regex("[a-z0-9%]{3,}").findAll(pattern).filter { word ->
            val start = word.range.first
            val end = word.range.last + 1
            word.value !in ignored &&
                (if (start == 0) startBound else pattern[start - 1] != '*') &&
                (if (end == pattern.length) endBound else pattern[end] != '*')
        }.maxByOrNull { it.value.length }?.value.orEmpty()
    }

    private fun decode(text: String) = AbpFilterDecoder().decode(text.reader().buffered(), null)
}
