package com.stremio.lite

import com.stremio.lite.data.api.StremioApi
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** One addon with an unexpected manifest must not cost the user the rest of the collection. */
class AccountAddonsTest {

    private val server = MockWebServer()

    @Before
    fun setUp() = server.start()

    @After
    fun tearDown() = server.shutdown()

    @Test
    fun `an unusual manifest does not discard the other addons`(): Unit = runBlocking {
        server.enqueue(MockResponse().setBody(COLLECTION))
        val api = StremioApi(OkHttpClient(), server.url("/").toString().trimEnd('/'))

        val addons = api.addonCollectionGet("key").addons

        assertEquals(listOf("Good", "Odd", "Streams"), addons.map { it.manifest.name })
        assertTrue(addons.last().manifest.supports("stream", "series", "tt1:1:1"))
    }

    private companion object {
        const val COLLECTION = """{"result":{"addons":[
          {"transportUrl":"https://good.example/manifest.json","transportName":"","flags":{"official":true},
           "manifest":{"id":"good","name":"Good","version":"1.0.0","resources":["catalog"],"types":["movie"],
                       "catalogs":[{"type":"movie","id":"top"}]}},
          {"transportUrl":"https://odd.example/manifest.json","transportName":"",
           "manifest":{"id":"odd","name":"Odd","version":"1.0.0","resources":["catalog"],"types":["movie"],
                       "behaviorHints":[],
                       "catalogs":[{"type":"movie","id":"x","extra":[{"name":"genre","options":[null,"Drama"]}]}]}},
          {"transportUrl":"https://broken.example/manifest.json","manifest":null},
          {"transportUrl":"https://streams.example/manifest.json","transportName":"",
           "manifest":{"id":"streams","name":"Streams","version":"1.0.0","types":["movie","series"],"catalogs":[],
                       "resources":[{"name":"stream","types":["movie","series"],"idPrefixes":["tt"]}]}}
        ],"lastModified":"2026-01-01T00:00:00.000Z"}}"""
    }
}
