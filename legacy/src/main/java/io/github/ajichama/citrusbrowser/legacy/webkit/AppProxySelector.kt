package io.github.ajichama.citrusbrowser.legacy.webkit

import java.io.IOException
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI

/**
 * アプリ自身の通信（ダウンロード・検索の候補・フィルタの更新など）も、アプリのプロキシの設定に従わせる（#81）。
 * 設定が無いときは、これまでと同じく端末の設定（Wi-Fi のプロキシなど）に従う。
 */
class AppProxySelector(
    private val system: () -> ProxySelector? = { getDefault() },
    private val setting: () -> ProxySetting?,
) : ProxySelector() {
    override fun select(uri: URI): List<Proxy> =
        setting()?.let { listOf(it.select(uri)) } ?: system()?.select(uri) ?: listOf(Proxy.NO_PROXY)

    override fun connectFailed(uri: URI, address: SocketAddress, error: IOException) {
        if (setting() == null) system()?.connectFailed(uri, address, error)
    }
}
