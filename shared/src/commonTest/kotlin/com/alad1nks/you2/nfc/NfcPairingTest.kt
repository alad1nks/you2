package com.alad1nks.you2.nfc

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NfcPairingTest {
    private val token = "a".repeat(43)
    private val url = "https://you2-ae09a.web.app/nfc/$token"

    @Test
    fun onlyExactNfcUrlsAreAccepted() {
        assertEquals(token, NfcLinks.token(url))
        listOf(
            url.replace("https:", "http:"),
            "$url?extra=1",
            "$url/",
            "$url#fragment",
            url.replace("web.app", "web.app.evil.test"),
            url.replace("/nfc/", "/other/"),
            url.dropLast(1),
            url.replace("https://", "https://attacker@"),
        ).forEach { assertNull(NfcLinks.token(it), it) }
    }

    @Test
    fun coldLinkWaitsForSessionAndProfileThenClaimsOnce() {
        val client = FakeClient()
        val pairing = NfcPairing(client)
        pairing.receiveUrl(url)
        pairing.session(null, false, restoring = true)
        assertTrue(client.calls.isEmpty())
        pairing.session(null, false, restoring = false)
        assertEquals(NfcPhase.SIGN_IN, pairing.state.value.phase)
        pairing.session("alice", false, restoring = false)
        assertEquals(NfcPhase.PREPARING, pairing.state.value.phase)
        pairing.session("alice", true, restoring = false)
        pairing.session("alice", true, restoring = false)
        assertEquals(listOf("alice" to token), client.calls)
        assertEquals("alice", client.saved?.userId)
        client.finish(NfcClaimStatus.WAITING, null)
        assertEquals(NfcPhase.WAITING, pairing.state.value.phase)
        client.observeCallback(NfcClaimStatus.PAIRED, null)
        assertEquals(NfcPhase.PAIRED, pairing.state.value.phase)
        assertNull(client.saved)
    }

    @Test
    fun pairingSnapshotBeforeCallableResponseStillCompletes() {
        val client = FakeClient()
        val pairing = NfcPairing(client)
        pairing.session("alice", true, false)
        pairing.receiveUrl(url)
        client.observeCallback(NfcClaimStatus.PAIRED, null)
        client.finish(NfcClaimStatus.WAITING, null)
        assertEquals(NfcPhase.PAIRED, pairing.state.value.phase)
    }

    @Test
    fun restartRetriesOnlyForBoundAccount() {
        val client = FakeClient(NfcPending(token, "alice"))
        NfcPairing(client).session("alice", true, false)
        assertEquals(listOf("alice" to token), client.calls)
        val other = FakeClient(NfcPending(token, "alice"))
        NfcPairing(other).session("bob", true, false)
        assertTrue(other.calls.isEmpty())
        assertNull(other.saved)
    }

    @Test
    fun staleCompletionCannotAffectNewSession() {
        val client = FakeClient()
        val pairing = NfcPairing(client)
        pairing.session("alice", true, false)
        pairing.receiveUrl(url)
        val finish = client.finish
        val observe = client.observeCallback
        pairing.session("bob", true, false)
        finish(NfcClaimStatus.PAIRED, null)
        observe(NfcClaimStatus.PAIRED, null)
        assertEquals(NfcPhase.IDLE, pairing.state.value.phase)
        assertNull(client.saved)
        assertEquals(1, client.unsubscribed)
    }

    @Test
    fun newScanCannotReplaceInFlightToken() {
        val client = FakeClient()
        val pairing = NfcPairing(client)
        pairing.session("alice", true, false)
        pairing.receiveUrl(url)
        pairing.receiveUrl(url.replace(token, "b".repeat(43)))
        assertEquals(token, client.saved?.token)
        assertEquals(1, client.calls.size)
    }

    @Test
    fun errorRequiresExplicitRetryAndRetainsToken() {
        val client = FakeClient()
        val pairing = NfcPairing(client)
        pairing.session("alice", true, false)
        pairing.receiveUrl(url)
        client.finish(null, NfcFailure.NETWORK)
        pairing.session("alice", true, false)
        assertEquals(1, client.calls.size)
        assertEquals(token, client.saved?.token)
        pairing.retry()
        assertEquals(2, client.calls.size)
    }

    @Test
    fun cancellationClearsPendingOnlyAfterServerSuccess() {
        val client = FakeClient()
        val pairing = NfcPairing(client)
        pairing.session("alice", true, false)
        pairing.receiveUrl(url)
        client.finish(NfcClaimStatus.WAITING, null)
        pairing.cancel()
        assertEquals(NfcPhase.CANCELLING, pairing.state.value.phase)
        assertEquals(token, client.saved?.token)
        client.cancelCallback(null)
        assertNull(client.saved)
        assertEquals(NfcPhase.IDLE, pairing.state.value.phase)
    }

    @Test
    fun failedCancellationCanBeRetriedWithoutALocalToken() {
        val client = FakeClient()
        val pairing = NfcPairing(client)
        pairing.session("alice", true, false)
        client.observeCallback(NfcClaimStatus.WAITING, null)
        pairing.cancel()
        client.cancelCallback(NfcFailure.NETWORK)
        pairing.retry()
        assertEquals(NfcPhase.CANCELLING, pairing.state.value.phase)
        client.cancelCallback(null)
        assertEquals(NfcPhase.IDLE, pairing.state.value.phase)
    }

    @Test
    fun cancelLoginAndCloseDoNotSendAClaim() {
        val client = FakeClient()
        val pairing = NfcPairing(client)
        pairing.receiveUrl(url)
        pairing.session(null, false, false)
        pairing.dismiss()
        pairing.session("alice", true, false)
        assertTrue(client.calls.isEmpty())
        pairing.close()
        assertFalse(pairing.receiveUrl(url))
    }

    private class FakeClient(var saved: NfcPending? = null) : NfcClient {
        val calls = mutableListOf<Pair<String, String>>()
        var unsubscribed = 0
        var finish: (NfcClaimStatus?, NfcFailure?) -> Unit = { _, _ -> }
        var observeCallback: (NfcClaimStatus?, NfcFailure?) -> Unit = { _, _ -> }
        var cancelCallback: (NfcFailure?) -> Unit = {}

        override fun loadPending() = saved

        override fun savePending(pending: NfcPending?) {
            saved = pending
        }

        override fun claim(userId: String, token: String, complete: (NfcClaimStatus?, NfcFailure?) -> Unit) {
            calls += userId to token
            finish = complete
        }

        override fun cancel(userId: String, complete: (NfcFailure?) -> Unit) {
            cancelCallback = complete
        }

        override fun observe(userId: String, onChange: (NfcClaimStatus?, NfcFailure?) -> Unit): () -> Unit {
            observeCallback = onChange
            return { unsubscribed++ }
        }
    }
}
