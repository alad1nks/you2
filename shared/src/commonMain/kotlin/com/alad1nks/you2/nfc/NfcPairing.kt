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

enum class NfcPhase { IDLE, SIGN_IN, PREPARING, CLAIMING, WAITING, PAIRED, ERROR, CANCELLING }

data class NfcState(val phase: NfcPhase = NfcPhase.IDLE, val failure: NfcFailure? = null, val visible: Boolean = false)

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
    private var attempted = false
    private var closed = false
    private var remoteStatus: NfcClaimStatus? = null
    private var retryCancellation = false

    fun receiveUrl(url: String): Boolean {
        val token = NfcLinks.token(url) ?: return false
        if (closed) return false
        // A second tag must not replace a request whose outcome is still unknown.
        if (state.value.phase in listOf(NfcPhase.CLAIMING, NfcPhase.CANCELLING)) return true
        if (state.value.phase == NfcPhase.WAITING) {
            mutableState.value = state.value.copy(visible = true)
            return true
        }
        pending = NfcPending(token, if (sessionKnown) userId else null)
        client.savePending(pending)
        attempted = false
        retryCancellation = false
        mutableState.value = NfcState(NfcPhase.PREPARING, visible = true)
        advance()
        return true
    }

    fun session(userId: String?, profileReady: Boolean, restoring: Boolean) {
        if (closed || restoring) return
        val changed = !sessionKnown || this.userId != userId
        if (changed) {
            generation++
            unsubscribe?.invoke()
            unsubscribe = null
            val boundUser = pending?.userId
            // A bound claim restored before Firebase Auth resolves must not become a
            // claim for the next person who signs in on this device.
            if (boundUser != null && boundUser != userId) clearPending()
            this.userId = userId
            sessionKnown = true
            attempted = false
            retryCancellation = false
            remoteStatus = null
            mutableState.value = NfcState()
            if (userId != null) {
                val ticket = generation
                unsubscribe =
                    client.observe(userId) { status, failure ->
                        if (!closed && ticket == generation && failure == null) {
                            remoteStatus = status
                            when (status) {
                                NfcClaimStatus.PAIRED -> {
                                    if (state.value.phase == NfcPhase.WAITING) paired()
                                }

                                NfcClaimStatus.WAITING -> {
                                    if (pending == null && state.value.phase == NfcPhase.IDLE) {
                                        mutableState.value = NfcState(NfcPhase.WAITING, visible = true)
                                    }
                                }

                                else -> {
                                    Unit
                                }
                            }
                        }
                    }
            }
        }
        ready = profileReady
        advance()
    }

    private fun advance() {
        val value = pending ?: return
        if (!sessionKnown || attempted || closed) return
        val uid = userId
        if (uid == null) {
            mutableState.value = NfcState(NfcPhase.SIGN_IN, visible = true)
            return
        }
        if (!ready) {
            mutableState.value = NfcState(NfcPhase.PREPARING, visible = true)
            return
        }
        pending = value.copy(userId = uid)
        client.savePending(pending)
        attempted = true
        val ticket = generation
        mutableState.value = NfcState(NfcPhase.CLAIMING, visible = true)
        client.claim(uid, value.token) { result, failure ->
            if (!closed && ticket == generation) {
                when {
                    failure != null -> {
                        mutableState.value = NfcState(NfcPhase.ERROR, failure, true)
                    }

                    result == NfcClaimStatus.PAIRED -> {
                        paired()
                    }

                    result == NfcClaimStatus.WAITING -> {
                        if (remoteStatus == NfcClaimStatus.PAIRED) {
                            paired()
                        } else {
                            mutableState.value = NfcState(NfcPhase.WAITING, visible = true)
                        }
                    }

                    else -> {
                        mutableState.value = NfcState(NfcPhase.ERROR, NfcFailure.UNKNOWN, true)
                    }
                }
            }
        }
    }

    fun retry() {
        if (state.value.phase != NfcPhase.ERROR) return
        if (retryCancellation) {
            cancel()
            return
        }
        attempted = false
        advance()
    }

    fun dismiss() {
        if (state.value.phase in listOf(NfcPhase.CLAIMING, NfcPhase.CANCELLING)) return
        if (state.value.phase == NfcPhase.SIGN_IN) {
            clearPending()
            mutableState.value = NfcState()
        } else {
            mutableState.value = state.value.copy(visible = false)
        }
    }

    fun cancel() {
        val uid = userId ?: return
        if (state.value.phase !in listOf(NfcPhase.WAITING, NfcPhase.ERROR)) return
        val ticket = generation
        retryCancellation = true
        mutableState.value = NfcState(NfcPhase.CANCELLING, visible = true)
        client.cancel(uid) { failure ->
            if (!closed && ticket == generation) {
                if (failure != null) {
                    mutableState.value = NfcState(NfcPhase.ERROR, failure, true)
                } else {
                    retryCancellation = false
                    clearPending()
                    mutableState.value = NfcState()
                }
            }
        }
    }

    private fun paired() {
        clearPending()
        mutableState.value = NfcState(NfcPhase.PAIRED, visible = true)
    }

    private fun clearPending() {
        pending = null
        client.savePending(null)
    }

    fun close() {
        closed = true
        generation++
        unsubscribe?.invoke()
        unsubscribe = null
    }
}
