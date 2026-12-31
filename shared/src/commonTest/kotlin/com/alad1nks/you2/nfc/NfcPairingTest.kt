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
    fun webHandoffRequiresTheOriginalAccountAndExplicitConfirmation() {
        for (uid in listOf("alice", "bob")) {
            val client = FakeClient()
            val pairing = NfcPairing(client)
            assertTrue(pairing.receiveFragment("#desktop/alice/$token"))
            pairing.session(null, false, false)
            assertEquals(NfcPhase.SIGN_IN, pairing.state.value.phase)
            pairing.session(uid, true, false)
            assertTrue(client.calls.isEmpty())
            pairing.confirm()
            if (uid == "alice") {
                assertEquals(listOf(uid to token), client.calls)
            } else {
                assertEquals(NfcFailure.ACCOUNT, pairing.state.value.failure)
                assertTrue(pairing.state.value.permanentFailure)
                pairing.retry()
                pairing.session("alice", true, false)
                pairing.confirm()
                assertTrue(client.calls.isEmpty())
            }
        }
    }

    @Test
    fun webRejectsMalformedFragmentsAndStatusNeverClaims() {
        val client = FakeClient()
        val pairing = NfcPairing(client)
        assertFalse(pairing.receiveFragment("#desktop//token"))
        assertFalse(pairing.receiveFragment("#desktop/alice/$token?x"))
        assertFalse(pairing.receiveFragment("#nfc/$token/"))
        assertTrue(pairing.receiveFragment("#desktop/alice/status"))
        pairing.session("alice", true, false)
        client.observeCallback(NfcClaimStatus.WAITING, null)
        assertEquals(NfcPhase.WAITING, pairing.state.value.phase)
        assertTrue(client.calls.isEmpty())
        val web = NfcPairing(FakeClient())
        assertTrue(web.receiveFragment("#nfc/$token"))
        web.session("bob", true, false)
        assertEquals(NfcPhase.CONFIRM, web.state.value.phase)
    }

    @Test
    fun desktopOpensBrowserButOnlyFirestoreCanConfirmOrCancel() {
        val client = FakeClient()
        val opens = mutableListOf<Pair<String, String?>>()
        val browser =
            object : NfcBrowser {
                override fun open(userId: String, token: String?, complete: (Boolean) -> Unit) {
                    opens += userId to token
                    complete(true)
                }

                override fun observe(userId: String, onChange: (NfcClaimStatus?, NfcFailure?) -> Unit) =
                    client.observe(userId, onChange)
            }
        val desktop = NfcPairing(browser)
        desktop.session("alice", true, false)
        desktop.receiveUrl(url)
        assertTrue(opens.isEmpty())
        desktop.confirm()
        assertEquals(NfcPhase.BROWSER, desktop.state.value.phase)
        assertEquals("alice" to token, opens.single())
        client.observeCallback(NfcClaimStatus.NONE, null)
        assertEquals(NfcPhase.BROWSER, desktop.state.value.phase)
        client.observeCallback(NfcClaimStatus.WAITING, null)
        desktop.cancel()
        assertEquals("alice" to null, opens.last())
        assertEquals(NfcPhase.WAITING, desktop.state.value.phase)
        client.observeCallback(NfcClaimStatus.NONE, null)
        assertEquals(NfcPhase.IDLE, desktop.state.value.phase)
    }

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
        assertTrue(client.calls.isEmpty())
        pairing.confirm()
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
        pairing.confirm()
        client.observeCallback(NfcClaimStatus.PAIRED, null)
        client.finish(NfcClaimStatus.WAITING, null)
        assertEquals(NfcPhase.PAIRED, pairing.state.value.phase)
    }

    @Test
    fun serverConfirmationSurvivesLostCallableResponseInEitherOrder() {
        for (status in listOf(NfcClaimStatus.WAITING, NfcClaimStatus.PAIRED)) {
            for (snapshotFirst in listOf(true, false)) {
                val client = FakeClient()
                val pairing = NfcPairing(client)
                pairing.session("alice", true, false)
                pairing.receiveUrl(url)
                pairing.confirm()
                if (snapshotFirst) client.observeCallback(status, null)
                client.finish(null, NfcFailure.NETWORK)
                if (!snapshotFirst) client.observeCallback(status, null)
                assertNull(client.saved)
                pairing.retry()
                assertEquals(1, client.calls.size)
                val expected = if (status == NfcClaimStatus.WAITING) NfcPhase.WAITING else NfcPhase.PAIRED
                assertEquals(expected, pairing.state.value.phase)
            }
        }
    }

    @Test
    fun restartRecoversConfirmedReservationWithoutReplayingPersistedLink() {
        val client = FakeClient(NfcPending(token, "alice"))
        val pairing = NfcPairing(client)
        pairing.session("alice", false, false)
        client.observeCallback(NfcClaimStatus.WAITING, null)
        pairing.session("alice", true, false)
        assertNull(client.saved)
        assertEquals(NfcPhase.WAITING, pairing.state.value.phase)
        client.observeCallback(NfcClaimStatus.NONE, null)
        pairing.confirm()
        assertTrue(client.calls.isEmpty())
        assertEquals(NfcPhase.IDLE, pairing.state.value.phase)
    }

    @Test
    fun restartRetriesOnlyForBoundAccount() {
        val client = FakeClient(NfcPending(token, "alice"))
        val restored = NfcPairing(client)
        restored.session("alice", true, false)
        assertTrue(client.calls.isEmpty())
        restored.confirm()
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
        pairing.confirm()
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
        pairing.confirm()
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
        pairing.confirm()
        client.finish(null, NfcFailure.NETWORK)
        pairing.session("alice", true, false)
        assertEquals(1, client.calls.size)
        assertEquals(token, client.saved?.token)
        pairing.retry()
        assertEquals(2, client.calls.size)
    }

    @Test
    fun waitingDiscardsTokenBeforeCancellation() {
        val client = FakeClient()
        val pairing = NfcPairing(client)
        pairing.session("alice", true, false)
        pairing.receiveUrl(url)
        pairing.confirm()
        client.finish(NfcClaimStatus.WAITING, null)
        pairing.cancel()
        assertEquals(NfcPhase.CANCELLING, pairing.state.value.phase)
        assertNull(client.saved)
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

    @Test
    fun signInBindsBeforeProfileIsReady() {
        val client = FakeClient()
        val pairing = NfcPairing(client)
        pairing.receiveUrl(url)
        pairing.session("alice", false, false)
        assertEquals("alice", client.saved?.userId)
        pairing.session(null, false, false)
        pairing.session("bob", true, false)
        assertNull(client.saved)
        assertEquals(NfcPhase.IDLE, pairing.state.value.phase)
    }

    private fun waiting(client: FakeClient): NfcPairing =
        NfcPairing(client).apply {
            session("alice", true, false)
            receiveUrl(url)
            confirm()
            client.finish(NfcClaimStatus.WAITING, null)
        }

    @Test
    fun interruptedCancellationNeverReclaimsTheSlot() {
        val client = FakeClient()
        val pairing = waiting(client)
        pairing.cancel()
        pairing.close()
        val restored = NfcPairing(client)
        restored.session("alice", true, false)
        client.observeCallback(NfcClaimStatus.NONE, null)
        assertEquals(1, client.calls.size)
        assertEquals(NfcPhase.IDLE, restored.state.value.phase)
    }

    @Test
    fun cancellationElsewhereClearsWaiting() {
        val client = FakeClient()
        val pairing = waiting(client)
        client.observeCallback(NfcClaimStatus.NONE, null)
        assertEquals(NfcPhase.IDLE, pairing.state.value.phase)
        assertNull(client.saved)
    }

    @Test
    fun completedPairWinsCancellationInEitherOrder() {
        for (snapshotFirst in listOf(true, false)) {
            val client = FakeClient()
            val pairing = waiting(client)
            pairing.cancel()
            if (snapshotFirst) client.observeCallback(NfcClaimStatus.PAIRED, null)
            client.cancelCallback(NfcFailure.CONFLICT)
            if (!snapshotFirst) client.observeCallback(NfcClaimStatus.PAIRED, null)
            pairing.retry()
            assertEquals(NfcPhase.PAIRED, pairing.state.value.phase)
            assertNull(client.saved)
        }
    }

    @Test
    fun permanentFailureDoesNotRepeatOnRestart() {
        for (failure in listOf(NfcFailure.INVALID_TAG, NfcFailure.CLAIMED, NfcFailure.CONFLICT)) {
            val client = FakeClient()
            val pairing = NfcPairing(client)
            pairing.session("alice", true, false)
            pairing.receiveUrl(url)
            pairing.confirm()
            client.finish(null, failure)
            assertNull(client.saved)
            pairing.dismiss()
            NfcPairing(client).session("alice", true, false)
            assertEquals(1, client.calls.size)
        }
    }

    @Test
    fun subscriptionRetryDoesNotClaimAgain() {
        val client = FakeClient()
        val pairing = waiting(client)
        val old = client.observeCallback
        old(null, NfcFailure.NETWORK)
        assertEquals(NfcPhase.ERROR, pairing.state.value.phase)
        pairing.retry()
        assertEquals(1, client.unsubscribed)
        client.observeCallback(NfcClaimStatus.WAITING, null)
        old(NfcClaimStatus.NONE, null)
        assertEquals(NfcPhase.WAITING, pairing.state.value.phase)
        assertEquals(1, client.calls.size)
    }

    @Test
    fun dismissingLocalScanDoesNotCancelRemoteClaim() {
        val client = FakeClient()
        val pairing = NfcPairing(client)
        pairing.session("alice", true, false)
        pairing.receiveUrl(url)
        assertEquals(NfcPhase.CONFIRM, pairing.state.value.phase)
        client.observeCallback(NfcClaimStatus.WAITING, null)
        pairing.dismiss()
        assertTrue(client.calls.isEmpty())
        assertNull(client.saved)
        assertEquals(NfcPhase.WAITING, pairing.state.value.phase)
        pairing.dismiss()
        assertFalse(pairing.state.value.visible)
        pairing.reopen()
        assertTrue(pairing.state.value.visible)
    }

    @Test
    fun remoteCancellationBeatsDelayedClaimReply() {
        val client = FakeClient()
        val pairing = NfcPairing(client)
        pairing.session("alice", true, false)
        pairing.receiveUrl(url)
        pairing.confirm()
        client.observeCallback(NfcClaimStatus.WAITING, null)
        client.observeCallback(NfcClaimStatus.NONE, null)
        client.finish(NfcClaimStatus.WAITING, null)
        assertEquals(NfcPhase.IDLE, pairing.state.value.phase)
        assertNull(client.saved)
    }

    @Test
    fun listenerFailureDuringClaimAllowsResubscription() {
        val client = FakeClient()
        val pairing = NfcPairing(client)
        pairing.session("alice", true, false)
        pairing.receiveUrl(url)
        pairing.confirm()
        client.observeCallback(null, NfcFailure.NETWORK)
        client.finish(NfcClaimStatus.WAITING, null)
        assertEquals(NfcPhase.ERROR, pairing.state.value.phase)
        pairing.retry()
        client.observeCallback(NfcClaimStatus.PAIRED, null)
        assertEquals(NfcPhase.PAIRED, pairing.state.value.phase)
        assertEquals(1, client.calls.size)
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
