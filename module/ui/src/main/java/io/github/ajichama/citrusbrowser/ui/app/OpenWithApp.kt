package io.github.ajichama.citrusbrowser.ui.app

import java.text.Collator

/** リンクを開けるアプリの画面1つ。[isBrowser] は、どのサイトのリンクでも開けるアプリか。 */
internal data class OpenWithApp<T>(
    val label: String,
    val packageName: String,
    val activityName: String,
    val isBrowser: Boolean,
    val icon: T,
)

/** 同じアプリの同じ名前の項目は1つにし、そのサイト専用のアプリを先に、名前の順に並べる。 */
internal fun <T> arrangeOpenWithApps(apps: List<OpenWithApp<T>>, collator: Collator = Collator.getInstance()): List<OpenWithApp<T>> =
    apps.distinctBy { it.packageName to it.label }
        .sortedWith(compareBy<OpenWithApp<T>> { it.isBrowser }.thenComparator { a, b -> collator.compare(a.label, b.label) })
