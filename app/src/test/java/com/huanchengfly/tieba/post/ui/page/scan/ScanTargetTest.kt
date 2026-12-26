package com.huanchengfly.tieba.post.ui.page.scan

import org.junit.Assert.assertEquals
import org.junit.Test

class ScanTargetTest {
    // Written like a real one, with a made-up sign
    private val login = "https://wappass.baidu.com/wp/?qrlogin&t=1700000000&error=0" +
            "&sign=00112233445566778899aabbccddeeff&cmd=login&lp=pc&tpl=tb&adapter=3&qrloginfrom=pc"

    @Test
    fun `codes that sign in to Baidu are known`() {
        assertEquals(ScanTarget.Login(login), ScanTarget.of(" $login\n"))
        assertEquals(ScanTarget.Login(login), ScanTarget.of(login.replace("https:", "http:")))
    }

    @Test
    fun `other sites do not pass for Baidu`() {
        listOf(
            "https://wappass.baidu.com.example.com/wp/?qrlogin&sign=1" to "wappass.baidu.com.example.com",
            "https://wappass.baidu.com@example.com/wp/?qrlogin&sign=1" to "example.com",
            "https://examplebaidu.com/p/1" to "examplebaidu.com"
        ).forEach { (url, host) ->
            assertEquals(ScanTarget.Link(url, host, isBaidu = false), ScanTarget.of(url))
        }
    }

    @Test
    fun `pages of Baidu are links`() {
        listOf("tieba.baidu.com" to "/p/123", "pan.baidu.com" to "/s/1abc?pwd=0000").forEach { (host, path) ->
            val url = "https://$host$path"
            assertEquals(ScanTarget.Link(url, host, isBaidu = true), ScanTarget.of(url))
        }
    }

    @Test
    fun `links to apps are not mixed up with text`() {
        val app = "tiebaclient://swangame/abc?x=1"
        assertEquals(ScanTarget.App(app), ScanTarget.of(app))
        listOf("你好", "note: a://b c", "WIFI:S:home;T:WPA;P:secret;;", "").forEach {
            assertEquals(ScanTarget.Text(it), ScanTarget.of(it))
        }
    }

    @Test
    fun `links into the phone are not opened`() {
        listOf("file:///sdcard/a", "content://a/b", "intent://a#Intent;end", "JavaScript://a").forEach {
            assertEquals(ScanTarget.Text(it), ScanTarget.of(it))
        }
    }
}
