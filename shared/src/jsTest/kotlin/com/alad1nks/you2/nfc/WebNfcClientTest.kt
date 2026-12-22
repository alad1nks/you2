package com.alad1nks.you2.nfc

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.promise
import kotlinx.coroutines.withTimeout
import kotlin.js.Promise
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WebNfcClientTest {
    @Test
    fun onlyTheExpectedUidCanClaimAndCancel() =
        MainScope().promise {
            val token = "a".repeat(43)
            var uid = "alice"
            val operations = mutableListOf<String>()
            val client =
                WebNfcClient(true, null, { uid }) { name, data ->
                    operations += name
                    assertEquals("alice", data.expectedUserId as String)
                    val result = js("({data:{}})")
                    if (name == "claimNfcTag") {
                        assertEquals(token, data.token as String)
                        result.data.status = "waiting"
                    } else {
                        assertEquals("undefined", jsTypeOf(data.token))
                        result.data.status = "cancelled"
                    }
                    Promise.resolve(result)
                }
            val claimed = CompletableDeferred<NfcClaimStatus?>()
            client.claim("alice", token) { status, _ -> claimed.complete(status) }
            assertEquals(NfcClaimStatus.WAITING, withTimeout(1000) { claimed.await() })
            val cancelled = CompletableDeferred<NfcFailure?>()
            client.cancel("alice") { cancelled.complete(it) }
            assertNull(withTimeout(1000) { cancelled.await() })
            uid = "bob"
            client.claim("alice", token) { _, failure -> assertEquals(NfcFailure.ACCESS, failure) }
            client.cancel("alice") { assertEquals(NfcFailure.ACCESS, it) }
            assertEquals(listOf("claimNfcTag", "cancelNfcClaim"), operations)
        }

    @Test
    fun missingAppCheckBlocksMutation() {
        val client = WebNfcClient(false, null, { "alice" }) { _, _ -> error("Unexpected callable") }
        var error: NfcFailure? = null
        client.claim("alice", "a".repeat(43)) { _, failure -> error = failure }
        assertEquals(NfcFailure.CONFIGURATION, error)
    }

    @Test
    fun firebaseFailuresAreMappedWithoutExposingMessages() {
        assertEquals(NfcFailure.CLAIMED, webNfcFailure("functions/already-exists"))
        assertEquals(NfcFailure.ACCESS, webNfcFailure("functions/unauthenticated"))
        assertEquals(NfcFailure.CONFLICT, webNfcFailure("functions/failed-precondition"))
        assertEquals(NfcFailure.INVALID_TAG, webNfcFailure("functions/not-found"))
        assertEquals(NfcFailure.NETWORK, webNfcFailure("unavailable"))
    }
}
