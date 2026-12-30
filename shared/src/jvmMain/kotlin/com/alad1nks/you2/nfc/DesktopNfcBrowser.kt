package com.alad1nks.you2.nfc

import com.alad1nks.you2.auth.AuthClient
import com.alad1nks.you2.cloud.DesktopFirestoreApi
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.awt.Desktop
import java.net.InetSocketAddress
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

internal class DesktopNfcBrowser(
    private val auth: AuthClient,
    private val tokenFor: suspend (String) -> String,
    private val api: DesktopFirestoreApi = DesktopFirestoreApi(),
) : NfcBrowser {
    private val scope = MainScope()
    private var launch: Job? = null

    override fun open(userId: String, token: String?, complete: (Boolean) -> Unit) {
        launch?.cancel()
        launch =
            scope.launch {
                if (auth.currentUser?.id != userId) return@launch
                val opened =
                    try {
                        // Never send a bearer fragment to a missing or unconfigured Web build.
                        val ready = withContext(Dispatchers.IO) { pairingWebAvailable() }
                        if (!ready || auth.currentUser?.id != userId) {
                            false
                        } else {
                            withContext(Dispatchers.IO) {
                                handOff(userId, token) { Desktop.getDesktop().browse(it) }
                            }
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        false
                    }
                if (auth.currentUser?.id == userId) complete(opened)
            }
    }

    override fun observe(userId: String, onChange: (NfcClaimStatus?, NfcFailure?) -> Unit): () -> Unit {
        val job =
            scope.launch {
                while (auth.currentUser?.id == userId) {
                    val status =
                        try {
                            val credential = tokenFor(userId)
                            withContext(Dispatchers.IO) {
                                when (api.get(credential, "nfcClaims/$userId").fields?.get("status")) {
                                    "waiting" -> NfcClaimStatus.WAITING
                                    "paired" -> NfcClaimStatus.PAIRED
                                    else -> NfcClaimStatus.NONE
                                }
                            }
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            null
                        }
                    if (auth.currentUser?.id != userId) break
                    onChange(status, if (status == null) NfcFailure.NETWORK else null)
                    if (status == NfcClaimStatus.PAIRED) break
                    delay(15_000)
                }
            }
        return {
            job.cancel()
            launch?.cancel()
        }
    }

    fun close() = scope.cancel()
}

private const val PAIRING_WEB = "https://you2-ae09a.web.app/app/"
private val webClient by lazy { HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build() }

internal fun pairingWebAvailable(url: URI = URI.create(PAIRING_WEB)): Boolean {
    val request = HttpRequest.newBuilder(url).timeout(Duration.ofSeconds(8)).header("Cache-Control", "no-cache").build()
    val response = webClient.send(request, HttpResponse.BodyHandlers.ofString())
    return response.statusCode() == 200 &&
        response.headers().firstValue("content-type").orElse("").substringBefore(';') == "text/html" &&
        response.body().contains("src=\"webApp.js\"") &&
        Regex("name=\"you2-recaptcha\" content=\"[A-Za-z0-9_-]+\"").containsMatchIn(response.body())
}

// The OS and browser command line receive only a short-lived loopback URL.
// Only the fixed HTTPS origin receives the fragment, never a Firebase credential.
internal suspend fun handOff(uid: String, token: String?, browse: (URI) -> Unit): Boolean {
    val fragment = "#desktop/$uid/${token ?: "status"}"
    require(NfcLinks.desktop.matches(fragment))
    val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    val host = "127.0.0.1:${server.address.port}"
    val path = "/${UUID.randomUUID()}"
    val sent = AtomicBoolean()
    val done = CompletableDeferred<Unit>()
    try {
        server.createContext("/") { exchange ->
            exchange.use {
                if (exchange.requestMethod == "GET" && exchange.requestURI.toString() == path &&
                    exchange.requestHeaders.getFirst("Host") == host && sent.compareAndSet(false, true)
                ) {
                    exchange.responseHeaders.add("Cache-Control", "no-store")
                    exchange.responseHeaders.add("Referrer-Policy", "no-referrer")
                    exchange.responseHeaders.add("Location", PAIRING_WEB + fragment)
                    exchange.sendResponseHeaders(303, -1)
                    done.complete(Unit)
                } else {
                    exchange.sendResponseHeaders(404, -1)
                }
            }
        }
        server.start()
        browse(URI("http://$host$path"))
        return withTimeoutOrNull(15_000) { done.await() } != null
    } finally {
        server.stop(0)
    }
}
