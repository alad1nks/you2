package com.alad1nks.you2.feature.unpaired

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.alad1nks.you2.feature.designsystem.theme.AppShapes
import com.alad1nks.you2.resources.generated.Res
import com.alad1nks.you2.resources.generated.cancel
import com.alad1nks.you2.resources.generated.nfc_connect
import com.alad1nks.you2.resources.generated.nfc_invalid
import com.alad1nks.you2.resources.generated.nfc_paste
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun LinkDialog(open: (String) -> Boolean, dismiss: () -> Unit) {
    // A link is a bearer credential. Keep it out of saved UI state and keyboard suggestions.
    var link by remember { mutableStateOf("") }
    var invalid by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(stringResource(Res.string.nfc_paste)) },
        text = {
            OutlinedTextField(
                value = link,
                onValueChange = {
                    link = it.trim()
                    invalid = false
                },
                modifier = Modifier.fillMaxWidth().testTag("pair-link-input"),
                shape = AppShapes.field,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                visualTransformation = PasswordVisualTransformation(),
                isError = invalid,
                supportingText = { if (invalid) Text(stringResource(Res.string.nfc_invalid)) },
            )
        },
        confirmButton = {
            TextButton(
                onClick = { if (open(link)) dismiss() else invalid = true },
                enabled = link.isNotEmpty(),
                modifier = Modifier.testTag("pair-link-submit"),
            ) { Text(stringResource(Res.string.nfc_connect)) }
        },
        dismissButton = { TextButton(dismiss) { Text(stringResource(Res.string.cancel)) } },
    )
}
