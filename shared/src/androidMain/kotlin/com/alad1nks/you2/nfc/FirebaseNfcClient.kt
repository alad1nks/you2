package com.alad1nks.you2.nfc

import android.content.Context
import android.util.AtomicFile
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import com.google.firebase.functions.FirebaseFunctionsException.Code
import org.json.JSONObject
import java.io.File

class FirebaseNfcClient(context: Context) : NfcClient {
    private val file = AtomicFile(File(context.noBackupFilesDir, "nfc-pending.json"))
    private val auth = FirebaseAuth.getInstance()
    private val functions = FirebaseFunctions.getInstance("us-central1")

    override fun loadPending(): NfcPending? =
        runCatching {
            val json = JSONObject(file.readFully().decodeToString())
            val token = json.getString("token")
            if (NfcLinks.token("https://you2-ae09a.web.app/nfc/$token") == null) return null
            NfcPending(token, json.optString("userId").takeIf { it.isNotEmpty() })
        }.getOrNull()

    override fun savePending(pending: NfcPending?) {
        if (pending == null) {
            file.delete()
        } else {
            val json = JSONObject().put("token", pending.token).put("userId", pending.userId.orEmpty())
            val stream = file.startWrite()
            try {
                stream.write(json.toString().encodeToByteArray())
                file.finishWrite(stream)
            } catch (error: Exception) {
                file.failWrite(stream)
                throw error
            }
        }
    }

    override fun claim(userId: String, token: String, complete: (NfcClaimStatus?, NfcFailure?) -> Unit) {
        if (auth.currentUser?.uid != userId) return complete(null, NfcFailure.ACCESS)
        functions.getHttpsCallable("claimNfcTag")
            .call(mapOf("token" to token, "expectedUserId" to userId)).addOnCompleteListener { task ->
                if (auth.currentUser?.uid != userId) return@addOnCompleteListener
                if (task.isSuccessful) {
                    val status = (task.result.data as? Map<*, *>)?.get("status")
                    val parsed =
                        when (status) {
                            "waiting" -> NfcClaimStatus.WAITING
                            "paired" -> NfcClaimStatus.PAIRED
                            else -> null
                        }
                    complete(parsed, if (parsed == null) NfcFailure.UNKNOWN else null)
                } else {
                    complete(null, failure(task.exception))
                }
            }
    }

    override fun cancel(userId: String, complete: (NfcFailure?) -> Unit) {
        if (auth.currentUser?.uid != userId) return complete(NfcFailure.ACCESS)
        functions.getHttpsCallable("cancelNfcClaim").call(mapOf("expectedUserId" to userId)).addOnCompleteListener {
            if (auth.currentUser?.uid != userId) return@addOnCompleteListener
            val status = if (it.isSuccessful) (it.result.data as? Map<*, *>)?.get("status") else null
            complete(if (status == "cancelled") null else failure(it.exception))
        }
    }

    override fun observe(userId: String, onChange: (NfcClaimStatus?, NfcFailure?) -> Unit): () -> Unit {
        var active = true
        val listener =
            FirebaseFirestore.getInstance().document("nfcClaims/$userId")
                .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                    if (active && auth.currentUser?.uid == userId) {
                        if (error != null) {
                            onChange(null, NfcFailure.NETWORK)
                        } else if (snapshot != null && !snapshot.metadata.isFromCache) {
                            val status =
                                when (snapshot.getString("status")) {
                                    "waiting" -> NfcClaimStatus.WAITING
                                    "paired" -> NfcClaimStatus.PAIRED
                                    else -> NfcClaimStatus.NONE
                                }
                            onChange(status, null)
                        }
                    }
                }
        return {
            active = false
            listener.remove()
        }
    }

    private fun failure(error: Exception?): NfcFailure =
        when ((error as? FirebaseFunctionsException)?.code) {
            Code.INVALID_ARGUMENT, Code.NOT_FOUND -> NfcFailure.INVALID_TAG
            Code.ALREADY_EXISTS -> NfcFailure.CLAIMED
            Code.FAILED_PRECONDITION -> NfcFailure.CONFLICT
            Code.UNAUTHENTICATED, Code.PERMISSION_DENIED -> NfcFailure.ACCESS
            Code.UNAVAILABLE, Code.DEADLINE_EXCEEDED, Code.RESOURCE_EXHAUSTED -> NfcFailure.NETWORK
            else -> NfcFailure.UNKNOWN
        }
}
