package com.alad1nks.you2.nfc

import androidx.compose.runtime.Composable
import com.alad1nks.you2.feature.nfc.NfcStatusDialog
import com.alad1nks.you2.resources.generated.Res
import com.alad1nks.you2.resources.generated.nfc_access
import com.alad1nks.you2.resources.generated.nfc_account
import com.alad1nks.you2.resources.generated.nfc_browser
import com.alad1nks.you2.resources.generated.nfc_cancelling
import com.alad1nks.you2.resources.generated.nfc_claimed
import com.alad1nks.you2.resources.generated.nfc_claiming
import com.alad1nks.you2.resources.generated.nfc_configuration
import com.alad1nks.you2.resources.generated.nfc_confirm
import com.alad1nks.you2.resources.generated.nfc_conflict
import com.alad1nks.you2.resources.generated.nfc_desktop_confirm
import com.alad1nks.you2.resources.generated.nfc_invalid
import com.alad1nks.you2.resources.generated.nfc_network
import com.alad1nks.you2.resources.generated.nfc_paired
import com.alad1nks.you2.resources.generated.nfc_preparing
import com.alad1nks.you2.resources.generated.nfc_unknown
import com.alad1nks.you2.resources.generated.nfc_waiting
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun NfcDialog(
    state: NfcState,
    dismiss: () -> Unit,
    retry: () -> Unit,
    cancel: () -> Unit,
    account: String,
    confirm: () -> Unit,
    usesBrowser: Boolean = false,
) {
    if (!state.visible) return
    val busy = state.phase in listOf(NfcPhase.CLAIMING, NfcPhase.CANCELLING)
    val confirmation = if (usesBrowser) Res.string.nfc_desktop_confirm else Res.string.nfc_confirm
    val message =
        when (state.phase) {
            NfcPhase.CONFIRM -> stringResource(confirmation, account)
            NfcPhase.BROWSER -> stringResource(Res.string.nfc_browser, account)
            NfcPhase.PREPARING -> stringResource(Res.string.nfc_preparing)
            NfcPhase.CLAIMING -> stringResource(Res.string.nfc_claiming)
            NfcPhase.WAITING -> stringResource(Res.string.nfc_waiting)
            NfcPhase.PAIRED -> stringResource(Res.string.nfc_paired)
            NfcPhase.CANCELLING -> stringResource(Res.string.nfc_cancelling)
            NfcPhase.ERROR -> stringResource(state.failure.messageId())
            NfcPhase.IDLE, NfcPhase.SIGN_IN -> return
        }
    val canRetry = state.phase == NfcPhase.ERROR && !state.permanentFailure
    val canCancel = state.phase == NfcPhase.WAITING || (state.phase == NfcPhase.ERROR && state.observing)
    NfcStatusDialog(
        message = message,
        busy = busy,
        dismiss = dismiss,
        confirm = confirm.takeIf { state.phase == NfcPhase.CONFIRM },
        retry = retry.takeIf { canRetry },
        cancel = cancel.takeIf { canCancel },
        usesBrowser = usesBrowser,
    )
}

private fun NfcFailure?.messageId() =
    when (this) {
        NfcFailure.INVALID_TAG -> Res.string.nfc_invalid
        NfcFailure.CLAIMED -> Res.string.nfc_claimed
        NfcFailure.CONFLICT -> Res.string.nfc_conflict
        NfcFailure.NETWORK -> Res.string.nfc_network
        NfcFailure.ACCESS -> Res.string.nfc_access
        NfcFailure.ACCOUNT -> Res.string.nfc_account
        NfcFailure.CONFIGURATION -> Res.string.nfc_configuration
        NfcFailure.UNKNOWN, null -> Res.string.nfc_unknown
    }
