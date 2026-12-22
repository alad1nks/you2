package com.alad1nks.you2.feature.nfc

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.alad1nks.you2.resources.generated.Res
import com.alad1nks.you2.resources.generated.nfc_browser_action
import com.alad1nks.you2.resources.generated.nfc_cancel
import com.alad1nks.you2.resources.generated.nfc_close
import com.alad1nks.you2.resources.generated.nfc_connect
import com.alad1nks.you2.resources.generated.nfc_forget
import com.alad1nks.you2.resources.generated.nfc_retry
import com.alad1nks.you2.resources.generated.nfc_title
import org.jetbrains.compose.resources.stringResource

@Composable
fun NfcStatusDialog(
    message: String,
    busy: Boolean,
    dismiss: () -> Unit,
    confirm: (() -> Unit)?,
    retry: (() -> Unit)?,
    cancel: (() -> Unit)?,
    usesBrowser: Boolean = false,
) {
    AlertDialog(
        modifier = Modifier.testTag("nfc-dialog"),
        onDismissRequest = { if (!busy) dismiss() },
        title = { Text(stringResource(Res.string.nfc_title)) },
        text = {
            Column {
                Text(message)
                if (busy) CircularProgressIndicator()
            }
        },
        confirmButton = {
            when {
                busy -> {}

                confirm != null -> {
                    TextButton(confirm) {
                        Text(stringResource(if (usesBrowser) Res.string.nfc_browser_action else Res.string.nfc_connect))
                    }
                }

                retry != null -> {
                    TextButton(retry) { Text(stringResource(Res.string.nfc_retry)) }
                }

                else -> {
                    TextButton(dismiss) { Text(stringResource(Res.string.nfc_close)) }
                }
            }
        },
        dismissButton = {
            if (cancel != null) {
                TextButton(cancel) {
                    Text(stringResource(if (usesBrowser) Res.string.nfc_browser_action else Res.string.nfc_cancel))
                }
            } else if (confirm != null || retry != null) {
                TextButton(dismiss) { Text(stringResource(Res.string.nfc_forget)) }
            }
        },
    )
}
