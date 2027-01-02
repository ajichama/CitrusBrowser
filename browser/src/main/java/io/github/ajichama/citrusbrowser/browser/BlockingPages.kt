/*
 * Copyright (C) 2026 CitrusBrowser contributors
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
 */

package io.github.ajichama.citrusbrowser.browser

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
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
        @Volatile var isEnabled: Boolean? = null
        /** 文書が始まったか。始まった後に同じアドレスの文書がまた始まったら、次のページになる。 */
        @Volatile var isStarted = false
    }

    private val pages = Collections.synchronizedMap(WeakHashMap<K, Page>())

    /** 新しく読み込むページにする。同じアドレスでも、働くかどうかを決め直す。http と https 以外なら何もせず false。 */
    fun open(key: K, url: String): Boolean {
        if (!isWebPage(url)) return false
        pages[key] = Page(url)
        return true
    }

    /** 文書が始まった。要求が通知されないまま（Service Worker が返したページなど）新しいページになったときは true。 */
    fun start(key: K, url: String): Boolean {
        if (!isWebPage(url)) return false
        val current = pages[key]
        val isNew = current == null || current.url != url || current.isStarted
        (if (isNew) Page(url).also { pages[key] = it } else current!!).isStarted = true
        return isNew
    }

    /** 要求が通知されなかったページで、働くかどうかを決め直す。文書はもう始まっているものとして扱う。 */
    fun reopen(key: K, url: String) {
        if (isWebPage(url)) pages[key] = Page(url).apply { isStarted = true }
    }

    /** ページの表示が始まった。要求したときと同じアドレスなら、決めたことをそのまま使う。 */
    fun show(key: K, url: String) {
        if (isWebPage(url) && pages[key]?.url != url) pages[key] = Page(url)
    }

    fun url(key: K): String? = pages[key]?.url

    /**
     * 今のページで広告ブロックが働くか。ページが分からなければ false。[judge] には、ページのアドレスを渡す。
     * [judge] がまだ決められず null を返したら、覚えずに null を返す。待つことがあるので、排他の外で呼ぶ。
     */
    fun isEnabled(key: K, judge: (String) -> Boolean?): Boolean? {
        val page = pages[key] ?: return false
        return page.isEnabled ?: judge(page.url)?.also { page.isEnabled = it }
    }

    /**
     * どのページからか分からない通信（Service Worker）で、広告ブロックが働くか。[source] は通信の元のサイトのアドレス。
     * [isOpen] のページのうち、同じサイトを開いているものがすべて働くときだけ true。除外ページの通信を誤って止めないため。
     * 同じサイトのページがないとき（ほかのサイトのページに埋め込まれた枠など）は、開いているすべてのページで見る。
     */
    fun isEnabledFor(source: String, isOpen: (K) -> Boolean, judge: (String) -> Boolean?): Boolean {
        val open = synchronized(pages) { pages.entries.map { it.key to it.value.url } }.filter { isOpen(it.first) }
        val candidates = open.filter { isSameSite(it.second, source) }.ifEmpty { open }
        return candidates.isNotEmpty() && candidates.all { isEnabled(it.first, judge) == true }
    }

    /** [key] が、[source] のサイトのページを開いているか。 */
    fun isShowing(key: K, source: String): Boolean = url(key)?.let { isSameSite(it, source) } == true

    /** Service Worker が受け持つ範囲と同じく、スキーム・ホスト・ポートがそろうか。 */
    private fun isSameSite(a: String, b: String): Boolean {
        val first = a.toHttpUrlOrNull() ?: return false
        val second = b.toHttpUrlOrNull() ?: return false
        return first.scheme == second.scheme && first.host == second.host && first.port == second.port
    }

    /** 除外ページやフィルタが変わった。開いているページは、次に必要になったときに決め直す。 */
    fun invalidate() = synchronized(pages) {
        // 入れ物ごと替えて、前の設定で決めている途中の結果を残さない。
        pages.entries.forEach { entry -> entry.setValue(Page(entry.value.url).apply { isStarted = entry.value.isStarted }) }
    }

    private fun isWebPage(url: String) = url.startsWith("http://", true) || url.startsWith("https://", true)
}
