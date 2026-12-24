package io.github.ajichama.citrusbrowser.legacy.webkit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI

class ProxySettingTest {
    private fun setting(http: String, https: String? = null) = ProxySetting.of(true, http, https != null, https.orEmpty())!!

    private fun ProxySetting.route(url: String) = select(URI(url)).let {
        if (it.type() == Proxy.Type.DIRECT) "直接" else (it.address() as InetSocketAddress).run { "${it.type()} $hostString:$port" }
    }

    @Test
    fun readsTheSameAddressesAsTheWebView() {
        assertEquals("HTTP 192.0.2.1:8000", setting("192.0.2.1:8000").route("http://example.com/"))
        assertEquals("HTTP proxy.example:80", setting(" http://Proxy.example ").route("https://example.com/"))
        assertEquals("HTTP 2001:db8::1:3128", setting("[2001:db8::1]:3128").route("http://example.com/"))
        assertEquals("SOCKS proxy.example:1080", setting("socks://proxy.example").route("http://example.com/"))
        assertEquals("SOCKS proxy.example:9050", setting("socks5://proxy.example:9050").route("https://example.com/"))
    }

    @Test
    fun usesTheHttpsAddressOnlyForHttps() {
        val both = setting("a.example:1", "b.example:2")
        assertEquals("HTTP a.example:1", both.route("http://example.com/"))
        assertEquals("HTTP b.example:2", both.route("https://example.com/"))
        // https のアドレスが空のときは、https にも同じプロキシを使う。
        assertEquals("HTTP a.example:1", setting("a.example:1", " ").route("https://example.com/"))
        assertEquals("直接", setting("a.example:1", "direct://").route("https://example.com/"))
    }

    @Test
    fun connectsDirectlyOnlyInsideTheDevice() {
        val setting = setting("a.example:1")
        for (host in listOf("localhost", "app.localhost", "127.0.0.1", "127.1.2.3", "[::1]", "169.254.1.1")) {
            assertEquals(host, "直接", setting.route("http://$host/"))
        }
        for (host in listOf("198.51.100.1", "printer.local", "localhost.example", "127.0.0.1.example")) {
            assertEquals(host, "HTTP a.example:1", setting.route("http://$host/"))
        }
    }

    /** アプリ自身の通信で使えない種類でも、直接つながずに失敗させる。 */
    @Test
    fun neverFallsBackToADirectConnection() {
        assertTrue(setting("https://proxy.example").isValid)
        assertEquals("HTTP proxy.invalid:1", setting("https://proxy.example").route("http://example.com/"))
    }

    @Test
    fun rejectsWrongAddresses() {
        for (address in listOf("", " ", "a b:1", "proxy.example:", "proxy.example:0", "proxy.example:70000", "ftp://proxy.example:1",
            "user:password@proxy.example:1", "http://proxy.example:1/path", "::1:80")) {
            assertFalse(address, setting(address).isValid)
        }
        assertFalse(setting("a.example:1", "b example").isValid)
        assertNull(ProxySetting.of(false, "a.example:1", false, ""))
    }

    /** 設定が無いときは端末の設定に従い、設定があるときは設定だけを見る。変えた設定は次の通信から効く。 */
    @Test
    fun selectorFollowsTheCurrentSetting() {
        val fromSystem = Proxy(Proxy.Type.HTTP, InetSocketAddress.createUnresolved("wifi.example", 8080))
        val system = object : ProxySelector() {
            override fun select(uri: URI) = listOf(fromSystem)
            override fun connectFailed(uri: URI, address: SocketAddress, error: java.io.IOException) = Unit
        }
        var current: ProxySetting? = null
        val selector = AppProxySelector({ system }) { current }
        val uri = URI("http://example.com/")
        assertEquals(listOf(fromSystem), selector.select(uri))
        current = setting("a.example:1")
        assertEquals(listOf(current!!.select(uri)), selector.select(uri))
        current = null
        assertEquals(listOf(fromSystem), selector.select(uri))
        assertEquals(listOf(Proxy.NO_PROXY), AppProxySelector({ null }) { null }.select(uri))
    }
}
