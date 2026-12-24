package io.github.ajichama.citrusbrowser.download.core.downloader

import java.io.IOException
import java.net.HttpURLConnection

internal data class HttpDownloadPlan(val append: Boolean, val offset: Long, val totalSize: Long)

/**
 * 再開操作だけが既存の部分ファイルを引き継ぐ。新規取得は同名でも別の内容として扱う。
 * ファイルの版を見分ける値（[validator]）がなければ、サーバーのファイルが変わっていないことを確かめられないので、
 * 途中からは取得しない（#101）。
 */
internal fun httpResumeOffset(isResume: Boolean, resumable: Boolean, partialFileSize: Long, validator: String?): Long =
    if (isResume && resumable && validator != null && partialFileSize > 0) partialFileSize else 0

/**
 * ファイルの版を見分ける値を、応答の見出しから選ぶ。強い ETag を使い、なければ更新日時を使う。
 * 弱い ETag（W/ で始まる）は、バイト単位で同じことを表さないので使わない。
 */
internal fun downloadValidator(etag: String?, lastModified: String?): String? =
    etag?.trim()?.takeIf { it.startsWith('"') } ?: lastModified?.trim()?.takeIf { it.isNotEmpty() }

/**
 * 途中からの要求に対する応答を捨てて、最初から取り直すべきかを決める。サーバーが条件（If-Range）を見ずに途中から
 * 返したときに、応答の [etag]・[lastModified] か全体のサイズが、途中まで保存したファイルと違うことを見つける（#101）。
 */
internal fun mustRestartDownload(
    code: Int,
    contentRange: String?,
    etag: String?,
    lastModified: String?,
    validator: String,
    knownSize: Long,
): Boolean {
    // 416: 途中まで保存した長さが、今のファイルの長さ以上になっている。
    if (code == HTTP_RANGE_NOT_SATISFIABLE) return true
    if (code != HttpURLConnection.HTTP_PARTIAL) return false
    val current = if (validator.startsWith('"')) etag else lastModified
    if (current != null && current.trim() != validator) return true
    val total = contentRange?.let { CONTENT_RANGE.matchEntire(it.trim()) }?.groupValues?.get(3)?.toLongOrNull()
    return total != null && knownSize > 0 && total != knownSize
}

/**
 * サーバーの応答を受けた後に、一時停止して再開できる（resumable）かを決める。
 * 既定の保存先（scoped storage）では、一時停止で途中のファイルを消すので再開できない。サーバーが途中からの取得に
 * 対応していても、再開できるにしない（一時停止のボタンを出さない。#101）。
 * ファイルの版を見分ける値（[validator]）がないときも、続きから取得できないので、再開できるにしない。
 */
internal fun resumableAfterResponse(current: Boolean, scopedStorage: Boolean, serverAcceptsRanges: Boolean, validator: String?): Boolean =
    !scopedStorage && validator != null && (current || serverAcceptsRanges)

/** HTTP 応答を検証し、既存ファイルへの追記可否と進捗の起点を決める。 */
internal fun httpDownloadPlan(
    code: Int,
    contentRange: String?,
    contentLength: Long,
    requestedOffset: Long,
): HttpDownloadPlan {
    if (code == HttpURLConnection.HTTP_OK) {
        // Range を無視された場合は全体を保存し直し、古い進捗を加算しない。
        return HttpDownloadPlan(false, 0, contentLength)
    }
    if (code != HttpURLConnection.HTTP_PARTIAL || requestedOffset <= 0) {
        throw IOException("ダウンロード応答が不正です: HTTP $code")
    }
    val range = contentRange?.let { CONTENT_RANGE.matchEntire(it.trim()) }
        ?: throw IOException("Content-Range が不正です")
    val start = range.groupValues[1].toLongOrNull()
    val end = range.groupValues[2].toLongOrNull()
    val total = range.groupValues[3].toLongOrNull()
    if (start == null || end == null || total == null || start != requestedOffset ||
        end < start || total <= end || end != total - 1 ||
        (contentLength >= 0 && contentLength != end - start + 1)) {
        // 単一の末尾 Range だけを保存する。範囲がずれた応答は書き込み前に拒否する。
        throw IOException("Content-Range が再開位置と一致しません")
    }
    return HttpDownloadPlan(true, start, total)
}

private const val HTTP_RANGE_NOT_SATISFIABLE = 416

private val CONTENT_RANGE = Regex("bytes ([0-9]+)-([0-9]+)/([0-9]+)", RegexOption.IGNORE_CASE)
