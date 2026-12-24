package io.github.ajichama.citrusbrowser.legacy.webkit

import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URI
import java.util.Locale

/**
 * プロキシの設定。[http] はすべての通信に使う。[https] があれば、https の通信にはそちらを使う。
 * 書き方は WebView のプロキシの設定（androidx.webkit の ProxyConfig）と同じ「種類://ホスト:ポート」で、種類とポートは省ける。
 */
data class ProxySetting(val http: String, val https: String?) {

    val isValid: Boolean
        get() = parse(http) != null && (https == null || parse(https) != null)

    /** アプリ自身の通信（ダウンロードなど）で [uri] に使うプロキシ。WebView と同じく、端末の中へは直接つなぐ。 */
    fun select(uri: URI): Proxy {
        if (isLocal(uri.host.orEmpty())) return Proxy.NO_PROXY
        val address = if (https != null && uri.scheme.equals("https", ignoreCase = true)) https else http
        val endpoint = parse(address) ?: return UNREACHABLE
        val type = when (endpoint.scheme) {
            "direct" -> return Proxy.NO_PROXY
            "http" -> Proxy.Type.HTTP
            // プロキシまでの間を暗号化する種類は、アプリ自身の通信では使えない。直接つながずに失敗させる。
            "https" -> return UNREACHABLE
            else -> Proxy.Type.SOCKS
        }
        return Proxy(type, InetSocketAddress.createUnresolved(endpoint.host, endpoint.port))
    }

    private class Endpoint(val scheme: String, val host: String, val port: Int)

    companion object {
        /** つながらない行き先。名前を引けないので、直接つながずに通信の失敗（IOException）になる。 */
        private val UNREACHABLE = Proxy(Proxy.Type.HTTP, InetSocketAddress.createUnresolved("proxy.invalid", 1))

        private val DEFAULT_PORTS = mapOf("http" to 80, "https" to 443, "socks" to 1080, "socks4" to 1080, "socks5" to 1080)

        private val ADDRESS = Regex("""(?:([a-z0-9]+)://)?(\[[0-9a-f:.%]+]|[^\s:/\[\]@]+)(?::(\d{1,5}))?/?""")

        /** 設定の値から作る。無効のときは null。[httpsAddress] が空のときは、https にも [address] を使う。 */
        fun of(enabled: Boolean, address: String, httpsEnabled: Boolean, httpsAddress: String): ProxySetting? =
            if (enabled) ProxySetting(address.trim(), httpsAddress.trim().takeIf { httpsEnabled && it.isNotEmpty() }) else null

        private fun parse(address: String): Endpoint? {
            val value = address.lowercase(Locale.ROOT)
            if (value == "direct://") return Endpoint("direct", "", 0)
            val (scheme, host, port) = ADDRESS.matchEntire(value)?.destructured ?: return null
            val type = scheme.ifEmpty { "http" }
            val defaultPort = DEFAULT_PORTS[type] ?: return null
            val number = if (port.isEmpty()) defaultPort else port.toInt()
            return if (number in 1..65535) Endpoint(type, host.removeSurrounding("[", "]"), number) else null
        }

        /** WebView が、設定によらずプロキシを使わない行き先（端末の中と、同じ回線の中だけの番地）。 */
        private fun isLocal(host: String): Boolean {
            val name = host.lowercase(Locale.ROOT).removeSurrounding("[", "]").removeSuffix(".")
            return name == "localhost" || name.endsWith(".localhost") || name == "::1" || name.startsWith("fe80:") ||
                name.matches(Regex("""(127\.\d+|169\.254)\.\d+\.\d+"""))
        }
    }
}
