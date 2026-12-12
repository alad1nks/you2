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

enum class NfcFailure { INVALID_TAG, CLAIMED, CONFLICT, NETWORK, ACCESS, UNKNOWN }

enum class NfcPhase { IDLE, SIGN_IN, PREPARING, CONFIRM, CLAIMING, WAITING, PAIRED, ERROR, CANCELLING }

data class NfcState(
    val phase: NfcPhase = NfcPhase.IDLE,
    val failure: NfcFailure? = null,
    val visible: Boolean = false,
    val observing: Boolean = false,
) {
    val permanentFailure: Boolean
        get() = !observing && failure in listOf(NfcFailure.INVALID_TAG, NfcFailure.CLAIMED, NfcFailure.CONFLICT)
}

object NfcLinks {
    private val link = Regex("https://you2-ae09a\\.web\\.app/nfc/([A-Za-z0-9_-]{43})")

    fun token(url: String): String? = link.matchEntire(url)?.groupValues?.get(1)
}

/** Keeps a claim across login/relaunch, but never silently transfers it to another account. */
class NfcPairing(private val client: NfcClient) {
    private var pending = client.loadPending()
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
    private var waitingSeenDuringClaim = false

    fun receiveUrl(url: String): Boolean {
        val token = NfcLinks.token(url) ?: return false
        if (closed) return false
        if (state.value.phase in listOf(NfcPhase.CLAIMING, NfcPhase.CANCELLING)) return true
        if (state.value.observing) {
            reopen()
            return true
        }
        pending = NfcPending(token, userId)
        client.savePending(pending)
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
            val boundUser = pending?.userId
            if (boundUser != null && boundUser != userId) clearPending()
            this.userId = userId
            sessionKnown = true
            retryCancellation = false
            remoteStatus = null
            mutableState.value = NfcState()
            if (userId != null) {
                // Bind immediately, even if the cloud profile is offline or still loading.
                pending?.let {
                    pending = it.copy(userId = userId)
                    client.savePending(pending)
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
        unsubscribe =
            client.observe(uid) { status, failure ->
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
                        if (current.observing) paired()
                    }

                    NfcClaimStatus.WAITING -> {
                        if (current.phase == NfcPhase.CLAIMING) waitingSeenDuringClaim = true
                        if (current.phase == NfcPhase.IDLE || (current.observing && !retryCancellation)) {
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
        val ticket = generation
        waitingSeenDuringClaim = false
        mutableState.value = NfcState(NfcPhase.CLAIMING, visible = true)
        if (listenerFailure != null) listen(uid)
        client.claim(uid, value.token) { result, failure ->
            if (closed || ticket != generation) return@claim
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
                    when {
                        remoteStatus == NfcClaimStatus.PAIRED -> paired()
                        waitingSeenDuringClaim && remoteStatus == NfcClaimStatus.NONE -> reset()
                        else -> waiting()
                    }
                }

                else -> {
                    mutableState.value = NfcState(NfcPhase.ERROR, NfcFailure.UNKNOWN, true)
                }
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
        retryCancellation = false
        clearPending()
        mutableState.value = NfcState()
    }

    private fun clearPending() {
        if (pending == null) return
        pending = null
        client.savePending(null)
    }

    fun close() {
        closed = true
        generation++
        stopListening()
    }
}
