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

internal object ImportFailure {
    /** [file] を読む処理で起きた例外に、そのファイルの名前を添える。 */
    inline fun <T> reading(file: String, block: () -> T): T = try {
        block()
    } catch (error: ImportStepException) {
        throw error
    } catch (error: Exception) {
        throw ImportStepException(file, error)
    }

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
