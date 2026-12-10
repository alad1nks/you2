package com.alad1nks.you2.nfc

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.alad1nks.you2.resources.generated.Res
import com.alad1nks.you2.resources.generated.nfc_access
import com.alad1nks.you2.resources.generated.nfc_cancel
import com.alad1nks.you2.resources.generated.nfc_cancelling
import com.alad1nks.you2.resources.generated.nfc_claimed
import com.alad1nks.you2.resources.generated.nfc_claiming
import com.alad1nks.you2.resources.generated.nfc_close
import com.alad1nks.you2.resources.generated.nfc_conflict
import com.alad1nks.you2.resources.generated.nfc_invalid
import com.alad1nks.you2.resources.generated.nfc_network
import com.alad1nks.you2.resources.generated.nfc_paired
import com.alad1nks.you2.resources.generated.nfc_preparing
import com.alad1nks.you2.resources.generated.nfc_retry
import com.alad1nks.you2.resources.generated.nfc_title
import com.alad1nks.you2.resources.generated.nfc_unknown
import com.alad1nks.you2.resources.generated.nfc_waiting
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun NfcDialog(state: NfcState, dismiss: () -> Unit, retry: () -> Unit, cancel: () -> Unit) {
    if (!state.visible || state.phase in listOf(NfcPhase.IDLE, NfcPhase.SIGN_IN)) return
    val busy = state.phase in listOf(NfcPhase.CLAIMING, NfcPhase.CANCELLING)
    val message =
        when (state.phase) {
            NfcPhase.PREPARING -> {
                Res.string.nfc_preparing
            }

            NfcPhase.CLAIMING -> {
                Res.string.nfc_claiming
            }

            NfcPhase.WAITING -> {
                Res.string.nfc_waiting
            }

            NfcPhase.PAIRED -> {
                Res.string.nfc_paired
            }

            NfcPhase.CANCELLING -> {
                Res.string.nfc_cancelling
            }

            else -> {
                when (state.failure) {
                    NfcFailure.INVALID_TAG -> Res.string.nfc_invalid
                    NfcFailure.CLAIMED -> Res.string.nfc_claimed
                    NfcFailure.CONFLICT -> Res.string.nfc_conflict
                    NfcFailure.NETWORK -> Res.string.nfc_network
                    NfcFailure.ACCESS -> Res.string.nfc_access
                    else -> Res.string.nfc_unknown
                }
            }
        }
    AlertDialog(
        modifier = Modifier.testTag("nfc-dialog"),
        onDismissRequest = { if (!busy) dismiss() },
        title = { Text(stringResource(Res.string.nfc_title)) },
        text = {
            Column {
                Text(stringResource(message))
                if (busy) CircularProgressIndicator()
            }
        },
        confirmButton = {
            if (!busy) {
                TextButton(onClick = if (state.phase == NfcPhase.ERROR) retry else dismiss) {
                    Text(
                        stringResource(
                            if (state.phase == NfcPhase.ERROR) Res.string.nfc_retry else Res.string.nfc_close,
                        ),
                    )
                }
            }
        },
        dismissButton = {
            if (state.phase in listOf(NfcPhase.WAITING, NfcPhase.ERROR)) {
                TextButton(onClick = cancel) { Text(stringResource(Res.string.nfc_cancel)) }
            }
        },
    )
}
