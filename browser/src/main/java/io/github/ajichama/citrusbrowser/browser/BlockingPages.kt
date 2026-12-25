/*
 * Copyright (C) 2026 CitrusBrowser contributors
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
 */

package io.github.ajichama.citrusbrowser.browser

import java.util.Collections
import java.util.WeakHashMap

/**
 * 広告ブロックの判定に使う、WebView ごとの今のページと、そのページで広告ブロックが働くか。
 *
 * 通信の横取りは画面と別のスレッドで動く。画面の表示に使うタブのアドレスは、新しいタブの最初の空のページ（about:blank）の
 * 通知が遅れて届くと空になり、その間の通信を判定できない。そのため、移動を始めた時点のアドレスを別に覚え、
 * http と https 以外では書き換えない。
 *
 * 働くかどうかは、最初に必要になったときに1度だけ決める。フィルタの読み込みを待つことがあるので、移動の始まりでは決めない。
 */
internal class BlockingPages<K : Any> {
    private class Page(val url: String) {
        var isEnabled: Boolean? = null
    }

    private val pages = Collections.synchronizedMap(WeakHashMap<K, Page>())

    /** 新しく読み込むページにする。同じアドレスでも、働くかどうかを決め直す。http と https 以外なら何もせず false。 */
    fun open(key: K, url: String): Boolean {
        if (!isWebPage(url)) return false
        pages[key] = Page(url)
        return true
    }

    /** ページの表示が始まった。要求したときと同じアドレスなら、決めたことをそのまま使う。 */
    fun show(key: K, url: String) {
        if (isWebPage(url) && pages[key]?.url != url) pages[key] = Page(url)
    }

    fun url(key: K): String? = pages[key]?.url

    /** 今のページで広告ブロックが働くか。ページが分からなければ false。[judge] には、ページのアドレスを渡す。 */
    fun isEnabled(key: K, judge: (String) -> Boolean): Boolean {
        val page = pages[key] ?: return false
        return synchronized(page) { page.isEnabled ?: judge(page.url).also { page.isEnabled = it } }
    }

    private fun isWebPage(url: String) = url.startsWith("http://", true) || url.startsWith("https://", true)
}
