package com.lazytyper.ime.voice

import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class HttpTextRefinerTest {
    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun refiner() =
        HttpTextRefiner(
            backendUrl = server.url("/").toString().trimEnd('/'),
            token = "secret-token",
        )

    @Test
    fun `posts text with bearer token and returns refined text`() =
        runBlocking {
            server.enqueue(
                MockResponse().setBody(JSONObject().put("text", "潤飾後文字").toString()),
            )

            val result = refiner().refine("原始 文字")

            assertEquals("潤飾後文字", result)

            val request = server.takeRequest()
            assertEquals("POST", request.method)
            assertTrue(request.path!!.endsWith("/api/refine"))
            assertEquals("Bearer secret-token", request.getHeader("Authorization"))
            assertEquals("原始 文字", JSONObject(request.body.readUtf8()).getString("text"))
        }

    @Test
    fun `non-200 throws BadResponse with the status code`() {
        server.enqueue(MockResponse().setResponseCode(500).setBody("boom"))

        val error =
            assertThrows(RefineError.BadResponse::class.java) {
                runBlocking { refiner().refine("hi") }
            }
        assertEquals(500, error.code)
    }

    @Test
    fun `blank config throws NotConfigured before any network call`() {
        val empty = HttpTextRefiner(backendUrl = "", token = "")
        assertThrows(RefineError.NotConfigured::class.java) {
            runBlocking { empty.refine("hi") }
        }
    }

    @Test
    fun `malformed body surfaces a Network error`() {
        server.enqueue(MockResponse().setBody("not json"))

        assertThrows(RefineError.Network::class.java) {
            runBlocking { refiner().refine("hi") }
        }
    }

    @Test
    fun `parseRefined extracts the text field`() {
        assertEquals("hello", HttpTextRefiner.parseRefined("""{"text":"hello"}"""))
    }
}
