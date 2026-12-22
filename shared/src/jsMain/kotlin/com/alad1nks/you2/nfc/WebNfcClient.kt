package com.alad1nks.you2.nfc

import com.alad1nks.you2.auth.firebaseApp
import com.alad1nks.you2.auth.getAuth
import com.alad1nks.you2.cloud.doc
import com.alad1nks.you2.cloud.getFirestore
import com.alad1nks.you2.cloud.onSnapshot
import kotlin.js.Promise

/** Consume the fragment before Firebase or reCAPTCHA starts. No tokens in requests for app assets. */
fun webPairing(): NfcPairing {
    val location = js("window.location")
    val fragment = location.hash as String
    if (fragment.startsWith("#nfc/") || fragment.startsWith("#desktop/")) {
        js("window.history").replaceState(null, "", location.pathname + location.search)
    }
    val configured = enableWebAppCheck(firebaseApp)
    val pairing = NfcPairing(WebNfcClient(configured))
    pairing.receiveFragment(fragment)
    return pairing
}

private fun enableWebAppCheck(app: dynamic): Boolean {
    val key = js("document.querySelector('meta[name=you2-recaptcha]')")?.content as? String
    if (key.isNullOrBlank()) return false
    return runCatching {
        val options = js("({})")
        options.provider = ReCaptchaEnterpriseProvider(key)
        options.isTokenAutoRefreshEnabled = true
        initializeAppCheck(app, options)
        true
    }.getOrDefault(false)
}

internal class WebNfcClient(
    private val configured: Boolean,
    private val db: dynamic = getFirestore(firebaseApp),
    private val uid: () -> String? = { getAuth(firebaseApp).currentUser?.uid },
    private val call: (String, dynamic) -> Promise<dynamic> = { name, data ->
        httpsCallable(getFunctions(firebaseApp, "us-central1"), name)(data)
    },
) : NfcClient {
    // The in-memory coordinator survives login popups. Do not persist bearer links in browser storage.
    override fun loadPending(): NfcPending? = null

    override fun savePending(pending: NfcPending?) = Unit

    override fun claim(userId: String, token: String, complete: (NfcClaimStatus?, NfcFailure?) -> Unit) {
        invoke("claimNfcTag", userId, token) { status, failure ->
            when (status) {
                "waiting" -> complete(NfcClaimStatus.WAITING, null)
                "paired" -> complete(NfcClaimStatus.PAIRED, null)
                else -> complete(null, failure ?: NfcFailure.UNKNOWN)
            }
        }
    }

    override fun cancel(userId: String, complete: (NfcFailure?) -> Unit) {
        invoke("cancelNfcClaim", userId, null) { status, failure ->
            complete(if (status == "cancelled") null else failure ?: NfcFailure.UNKNOWN)
        }
    }

    private fun invoke(
        name: String,
        userId: String,
        token: String?,
        complete: (String?, NfcFailure?) -> Unit,
    ) {
        if (uid() != userId) return complete(null, NfcFailure.ACCESS)
        if (!configured) return complete(null, NfcFailure.CONFIGURATION)
        val data = js("({})")
        data.expectedUserId = userId
        if (token != null) data.token = token
        try {
            call(name, data).then<Unit>(
                onFulfilled = { result: dynamic ->
                    if (uid() == userId) complete(result?.data?.status as? String, null)
                },
                onRejected = { error ->
                    if (uid() == userId) complete(null, webNfcFailure(error.asDynamic().code as? String))
                },
            )
        } catch (_: Throwable) {
            complete(null, NfcFailure.UNKNOWN)
        }
    }

    override fun observe(userId: String, onChange: (NfcClaimStatus?, NfcFailure?) -> Unit): () -> Unit {
        var active = true
        val unsubscribe =
            onSnapshot(doc(db, "nfcClaims/$userId"), js("({includeMetadataChanges:true})"), { snapshot ->
                if (active && uid() == userId && snapshot.metadata.fromCache == false) {
                    when (snapshot.data()?.status as? String) {
                        "waiting" -> onChange(NfcClaimStatus.WAITING, null)
                        "paired" -> onChange(NfcClaimStatus.PAIRED, null)
                        else -> onChange(NfcClaimStatus.NONE, null)
                    }
                }
            }, { error ->
                if (active && uid() == userId) onChange(null, webNfcFailure(error.code as? String))
            })
        return {
            active = false
            unsubscribe()
        }
    }
}

internal fun webNfcFailure(code: String?) =
    when (code?.substringAfterLast('/')) {
        "invalid-argument", "not-found" -> NfcFailure.INVALID_TAG
        "already-exists" -> NfcFailure.CLAIMED
        "failed-precondition" -> NfcFailure.CONFLICT
        "unauthenticated", "permission-denied" -> NfcFailure.ACCESS
        "unavailable", "deadline-exceeded", "resource-exhausted" -> NfcFailure.NETWORK
        else -> NfcFailure.UNKNOWN
    }
