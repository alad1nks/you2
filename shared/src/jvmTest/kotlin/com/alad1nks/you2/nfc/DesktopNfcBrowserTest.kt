package com.alad1nks.you2.nfc

import kotlinx.coroutines.runBlocking
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesktopNfcBrowserTest {
    @Test
    fun singleUseRedirectKeepsLinkOutOfBrowserArguments() =
        runBlocking {
            val client = HttpClient.newHttpClient()
            val token = "a".repeat(43)

            fun get(uri: URI) = client.send(HttpRequest.newBuilder(uri).build(), HttpResponse.BodyHandlers.discarding())
            val sent =
                handOff("alice", token) { uri ->
                    assertEquals("127.0.0.1", uri.host)
                    assertFalse(uri.toString().contains(token))
                    assertEquals(404, get(uri.resolve("/")).statusCode())
                    val response = get(uri)
                    assertEquals(303, response.statusCode())
                    assertEquals("no-store", response.headers().firstValue("Cache-Control").get())
                    val location = URI(response.headers().firstValue("Location").get())
                    assertEquals("https://you2-ae09a.web.app/app/", location.resolve("/app/").toString())
                    assertEquals("desktop/alice/$token", location.fragment)
                    assertEquals(404, get(uri).statusCode())
                }
            assertTrue(sent)
        }
}
