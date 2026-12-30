package com.alad1nks.you2.nfc

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Platform callbacks and all coordinator methods run on the main thread. */
interface NfcClient {
    fun loadPending(): NfcPending?

    fun savePending(pending: NfcPending?)

    fun claim(userId: String, token: String, complete: (NfcClaimStatus?, NfcFailure?) -> Unit)

    fun cancel(userId: String, complete: (NfcFailure?) -> Unit)

    fun observe(userId: String, onChange: (NfcClaimStatus?, NfcFailure?) -> Unit): () -> Unit
}

data class NfcPending(val token: String, val userId: String?)

enum class NfcClaimStatus { NONE, WAITING, PAIRED }

enum class NfcFailure { INVALID_TAG, CLAIMED, CONFLICT, NETWORK, ACCESS, ACCOUNT, CONFIGURATION, UNKNOWN }

enum class NfcPhase { IDLE, SIGN_IN, PREPARING, CONFIRM, CLAIMING, WAITING, PAIRED, ERROR, CANCELLING, BROWSER }

data class NfcState(
    val phase: NfcPhase = NfcPhase.IDLE,
    val failure: NfcFailure? = null,
    val visible: Boolean = false,
    val observing: Boolean = false,
) {
    val permanentFailure: Boolean
        get() =
            !observing && failure in
                listOf(
                    NfcFailure.INVALID_TAG,
                    NfcFailure.CLAIMED,
                    NfcFailure.CONFLICT,
                    NfcFailure.ACCOUNT,
                    NfcFailure.CONFIGURATION,
                )
}

object NfcLinks {
    private val link = Regex("https://you2-ae09a\\.web\\.app/nfc/([A-Za-z0-9_-]{43})")

    fun token(url: String): String? = link.matchEntire(url)?.groupValues?.get(1)

    internal val desktop = Regex("#desktop/([A-Za-z0-9_-]{1,128})/([A-Za-z0-9_-]{43}|status)")
}

/** Desktop observes its own claim locally. Mutations require an attested browser session. */
internal interface NfcBrowser {
    fun open(userId: String, token: String?, complete: (Boolean) -> Unit)

    fun observe(userId: String, onChange: (NfcClaimStatus?, NfcFailure?) -> Unit): () -> Unit
}

/** Keeps a claim across login/relaunch, but never silently transfers it to another account. */
class NfcPairing private constructor(private val client: NfcClient?, private val browser: NfcBrowser?) {
    constructor(client: NfcClient) : this(client, null)
    internal constructor(browser: NfcBrowser) : this(null, browser)

    private var pending = client?.loadPending()
    private var desktopAccount: String? = null
    internal val usesBrowser get() = browser != null
    private val mutableState = MutableStateFlow(NfcState())
    val state = mutableState.asStateFlow()
    private var userId: String? = null
    private var sessionKnown = false
    private var ready = false
    private var generation = 0
    private var unsubscribe: (() -> Unit)? = null
    private var closed = false
    private var listenerId = 0
    private var listenerFailure: NfcFailure? = null
    private var remoteStatus: NfcClaimStatus? = null
    private var retryCancellation = false
    private var recoveringClaim = pending?.userId != null

    internal fun belongsTo(uid: String?) = sessionKnown && userId == uid

    internal fun receiveFragment(fragment: String): Boolean {
        if (fragment.startsWith("#nfc/")) {
            return receiveUrl("https://you2-ae09a.web.app/${fragment.drop(1)}")
        }
        val (uid, value) = NfcLinks.desktop.matchEntire(fragment)?.destructured ?: return false
        if (closed || sessionKnown) return false
        clearPending()
        desktopAccount = uid
        if (value != "status") pending = NfcPending(value, uid)
        return true
    }

    fun receiveUrl(url: String): Boolean {
        val token = NfcLinks.token(url) ?: return false
        if (closed) return false
        if (state.value.phase in listOf(NfcPhase.CLAIMING, NfcPhase.CANCELLING)) return true
        if (state.value.observing) {
            reopen()
            return true
        }
        recoveringClaim = false
        pending = NfcPending(token, userId)
        desktopAccount = null
        client?.savePending(pending)
        mutableState.value = NfcState()
        prepare()
        return true
    }

    fun session(userId: String?, profileReady: Boolean, restoring: Boolean) {
        if (closed || restoring) return
        ready = profileReady
        if (!sessionKnown || this.userId != userId) {
            generation++
            stopListening()
            val expected = desktopAccount
            if (userId == null && expected != null) {
                this.userId = null
                sessionKnown = true
                mutableState.value = NfcState(NfcPhase.SIGN_IN, visible = true)
                return
            }
            desktopAccount = null
            val boundUser = pending?.userId
            if (boundUser != null && boundUser != userId) clearPending()
            this.userId = userId
            sessionKnown = true
            retryCancellation = false
            remoteStatus = null
            mutableState.value =
                if (expected != null && expected != userId) {
                    NfcState(NfcPhase.ERROR, NfcFailure.ACCOUNT, visible = true)
                } else {
                    NfcState()
                }
            if (userId != null) {
                // Bind immediately, even if the cloud profile is offline or still loading.
                pending?.let {
                    pending = it.copy(userId = userId)
                    client?.savePending(pending)
                }
                listen(userId)
            }
        }
        prepare()
    }

    private fun prepare() {
        if (pending == null || !sessionKnown) return
        val current = state.value
        if (current.phase !in listOf(NfcPhase.IDLE, NfcPhase.PREPARING, NfcPhase.CONFIRM)) return
        val phase =
            when {
                userId == null -> NfcPhase.SIGN_IN
                !ready -> NfcPhase.PREPARING
                else -> NfcPhase.CONFIRM
            }
        mutableState.value = NfcState(phase, visible = true)
    }

    private fun stopListening() {
        listenerId++
        unsubscribe?.invoke()
        unsubscribe = null
    }

    private fun listen(uid: String) {
        stopListening()
        listenerFailure = null
        val ticket = listenerId
        val observe = client?.let { it::observe } ?: requireNotNull(browser)::observe
        unsubscribe =
            observe(uid) { status, failure ->
                if (ticket != listenerId || closed) return@observe
                val current = state.value
                if (failure != null) {
                    listenerFailure = failure
                    if (current.observing && !retryCancellation) observationError(failure)
                    return@observe
                }
                listenerFailure = null
                remoteStatus = status
                when (status) {
                    NfcClaimStatus.PAIRED -> {
                        if (recoveringClaim || current.observing || current.phase == NfcPhase.BROWSER) paired()
                    }

                    NfcClaimStatus.WAITING -> {
                        if (recoveringClaim || current.phase in listOf(NfcPhase.IDLE, NfcPhase.BROWSER) ||
                            (current.observing && !retryCancellation)
                        ) {
                            waiting(current.phase == NfcPhase.IDLE || current.visible)
                        }
                    }

                    NfcClaimStatus.NONE -> {
                        if (current.observing) reset()
                    }

                    null -> {
                        Unit
                    }
                }
            }
    }

    private fun observationError(failure: NfcFailure) {
        mutableState.value = NfcState(NfcPhase.ERROR, failure, visible = true, observing = true)
    }

    private fun waiting(visible: Boolean = true) {
        // Firestore now owns the reservation. Replaying a token after a remote
        // cancellation would silently take the slot again.
        clearPending()
        val failure = listenerFailure
        if (failure != null) {
            observationError(failure)
        } else {
            mutableState.value = NfcState(NfcPhase.WAITING, visible = visible, observing = true)
        }
    }

    fun confirm() {
        if (state.value.phase != NfcPhase.CONFIRM || !ready || closed) return
        val uid = userId ?: return
        val value = pending?.takeIf { it.userId == uid } ?: return
        if (client == null) {
            openBrowser(uid, value.token)
            return
        }
        val ticket = generation
        // The user's server snapshot can confirm a transaction even if its HTTP response is lost.
        recoveringClaim = true
        mutableState.value = NfcState(NfcPhase.CLAIMING, visible = true)
        if (listenerFailure != null) listen(uid)
        if (state.value.phase != NfcPhase.CLAIMING) return
        client.claim(uid, value.token) { result, failure ->
            if (closed || ticket != generation || state.value.phase != NfcPhase.CLAIMING) return@claim
            when {
                failure != null -> {
                    val error = NfcState(NfcPhase.ERROR, failure, true)
                    if (error.permanentFailure) clearPending()
                    mutableState.value = error
                }

                result == NfcClaimStatus.PAIRED -> {
                    paired()
                }

                result == NfcClaimStatus.WAITING -> {
                    if (remoteStatus == NfcClaimStatus.PAIRED) paired() else waiting()
                }

                else -> {
                    mutableState.value = NfcState(NfcPhase.ERROR, NfcFailure.UNKNOWN, true)
                }
            }
        }
    }

    private fun openBrowser(uid: String, token: String?) {
        val ticket = generation
        val previous = state.value
        mutableState.value = NfcState(NfcPhase.BROWSER, visible = true, observing = previous.observing)
        if (listenerFailure != null) listen(uid)
        requireNotNull(browser).open(uid, token) { launched ->
            if (closed || ticket != generation || state.value.phase != NfcPhase.BROWSER) return@open
            if (!launched) {
                mutableState.value = NfcState(NfcPhase.ERROR, NfcFailure.UNKNOWN, true, previous.observing)
            } else {
                clearPending()
                if (previous.observing) mutableState.value = previous.copy(visible = false)
            }
        }
    }

    fun retry() {
        val uid = userId ?: return
        if (state.value.phase != NfcPhase.ERROR || closed) return
        when {
            retryCancellation -> {
                cancel()
            }

            state.value.observing -> {
                mutableState.value = NfcState(NfcPhase.PREPARING, visible = true, observing = true)
                listen(uid)
            }

            pending != null -> {
                mutableState.value = NfcState()
                prepare()
                confirm()
            }

            else -> {
                dismiss()
            }
        }
    }

    fun reopen() {
        if (!closed && state.value.observing) mutableState.value = state.value.copy(visible = true)
    }

    fun dismiss() {
        val current = state.value
        if (current.phase in listOf(NfcPhase.CLAIMING, NfcPhase.CANCELLING)) return
        if (current.observing) {
            mutableState.value = current.copy(visible = false)
        } else {
            reset()
            if (remoteStatus == NfcClaimStatus.WAITING) waiting()
        }
    }

    fun cancel() {
        val uid = userId ?: return
        if (!state.value.observing || state.value.phase !in listOf(NfcPhase.WAITING, NfcPhase.ERROR) || closed) return
        if (client == null) {
            openBrowser(uid, null)
            return
        }
        val ticket = generation
        retryCancellation = true
        mutableState.value = NfcState(NfcPhase.CANCELLING, visible = true, observing = true)
        if (listenerFailure != null) listen(uid)
        if (ticket != generation) return
        client.cancel(uid) completion@{ failure ->
            if (closed || ticket != generation || state.value.phase != NfcPhase.CANCELLING) return@completion
            if (failure != null) {
                observationError(failure)
            } else {
                remoteStatus = NfcClaimStatus.NONE
                reset()
            }
        }
    }

    private fun paired() {
        reset()
        remoteStatus = NfcClaimStatus.PAIRED
        mutableState.value = NfcState(NfcPhase.PAIRED, visible = true)
    }

    private fun reset() {
        generation++
        desktopAccount = null
        retryCancellation = false
        clearPending()
        mutableState.value = NfcState()
    }

    private fun clearPending() {
        recoveringClaim = false
        if (pending == null) return
        pending = null
        client?.savePending(null)
    }

    fun close() {
        closed = true
        generation++
        stopListening()
    }
}
