/*
 * Copyright (C) 2026 CitrusBrowser contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package io.github.ajichama.citrusbrowser.legacy.backup

import java.io.IOException

/** 書き出しの中の [file]（取り込む対象の決まった名前）を読んでいるときに失敗したことを示す（#62）。 */
internal class ImportStepException(val file: String, cause: Throwable) : IOException(cause)

/**
 * 書き出しの中の読めないファイルを、その分だけ外して残りを取り込むために集める（#62）。
 * 外したファイルは、確認の画面に理由と一緒に示す。
 */
internal class ImportProblems {
    private val failures = arrayListOf<ImportStepException>()

    /** 外したファイルと理由（[ImportFailure.describe] の形）。 */
    val broken: List<String> get() = failures.map(ImportFailure::describe)

    /** 最初に外したファイルの例外。取り込めるものが1つも無いときに、失敗の理由として使う。 */
    val first: ImportStepException? get() = failures.firstOrNull()

    /** [file] を読む。読めなければ記録して null を返す。 */
    fun <T> readOrSkip(file: String, block: () -> T): T? = try {
        block()
    } catch (error: Exception) {
        if (error is kotlinx.coroutines.CancellationException) throw error
        failures += error as? ImportStepException ?: ImportStepException(file, error)
        null
    }
}

internal object ImportFailure {
    /**
     * 失敗の画面に添える理由（#62）。取り込みの処理が出す例外の文は決まった文で、取り込むデータの中身を含まない。
     * ほかの種類の例外の文はデータの一部を含むことがある（数値に読めなかった値など）ので、種類の名前だけを出す。
     */
    fun describe(error: Throwable): String {
        val step = error as? ImportStepException
        val cause = step?.cause ?: error
        val message = cause.message
        val reason = if (cause.javaClass == IOException::class.java && !message.isNullOrBlank()) message else cause.javaClass.simpleName
        return if (step != null) "${step.file}: $reason" else reason
    }
}
