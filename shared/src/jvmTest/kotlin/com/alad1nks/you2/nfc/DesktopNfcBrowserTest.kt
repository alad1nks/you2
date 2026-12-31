package com.alad1nks.you2.nfc

import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import java.net.InetSocketAddress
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
    fun onlyConfiguredWebBuildAcceptsBrowserHandoff() {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val base = "http://127.0.0.1:${server.address.port}"
        val page = """<meta name="you2-recaptcha" content="test-key"><script src="webApp.js"></script>"""
        server.createContext("/") { exchange ->
            exchange.use {
                val path = it.requestURI.toString()
                val body = (if (path == "/empty") page.replace("test-key", "") else page).toByteArray()
                val type = if (path == "/text") "text/plain" else "text/html; charset=utf-8"
                it.responseHeaders.add("Content-Type", type)
                if (path == "/redirect") it.responseHeaders.add("Location", "/app/")
                val code =
                    when (path) {
                        "/missing" -> 404
                        "/redirect" -> 302
                        else -> 200
                    }
                it.sendResponseHeaders(code, body.size.toLong())
                it.responseBody.write(body)
            }
        }
        try {
            server.start()
            for (path in listOf("/missing", "/empty", "/redirect", "/text")) {
                assertFalse(pairingWebAvailable(URI.create(base + path)))
            }
            assertTrue(pairingWebAvailable(URI.create("$base/app/")))
        } finally {
            server.stop(0)
        }
    }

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
