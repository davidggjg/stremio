package com.stremio.lite

import com.stremio.lite.data.addon.AddonClient
import com.stremio.lite.data.addon.Stream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareLinkTest {

    @Test
    fun `a direct stream shares its own address`() {
        val stream = Stream(url = "https://cdn.example.com/a.mp4")
        assertEquals("https://cdn.example.com/a.mp4", stream.shareLink("Title"))
        assertFalse(stream.isLocalOnly)
    }

    @Test
    fun `a torrent shares a magnet with the addon's trackers`() {
        val link = Stream(infoHash = "abc123", sources = listOf("tracker:udp://t.example:80", "dht:abc123"))
            .shareLink("My Title")!!
        assertTrue(link.startsWith("magnet:?xt=urn:btih:abc123"))
        assertTrue(link.contains("&tr=udp%3A%2F%2Ft.example%3A80"))
    }

    @Test
    fun `addresses that only work at home are recognised`() {
        assertTrue(Stream(url = "http://127.0.0.1:11470/x").isLocalOnly)
        assertTrue(Stream(url = "http://192.168.1.5/x").isLocalOnly)
        assertFalse(Stream(url = "http://172.15.0.1/x").isLocalOnly)
        assertNull(Stream().shareLink())
    }

    @Test
    fun `an addon address keeps its query string`() {
        assertEquals(
            "https://a.example/cfg/stream/movie/tt1.json?key=1",
            AddonClient.resourceUrl("https://a.example/cfg/manifest.json?key=1", "stream/movie/tt1.json")
        )
    }
}
