package com.alad1nks.you2.feature.cloud

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.alad1nks.you2.feature.designsystem.theme.AppSpacing
import com.alad1nks.you2.resources.generated.Res
import com.alad1nks.you2.resources.generated.cancel
import com.alad1nks.you2.resources.generated.cloud_error
import com.alad1nks.you2.resources.generated.cloud_loading
import com.alad1nks.you2.resources.generated.cloud_retry
import com.alad1nks.you2.resources.generated.cloud_saving
import com.alad1nks.you2.resources.generated.cloud_saving_hint
import com.alad1nks.you2.resources.generated.sign_out
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun CloudStatusScreen(
    loading: Boolean,
    failureMessage: StringResource,
    onRetry: () -> Unit,
    onSignOut: () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(AppSpacing.page),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.medium, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (loading) {
            CircularProgressIndicator()
            Text(stringResource(Res.string.cloud_loading))
        } else {
            Text(stringResource(failureMessage))
            Button(onRetry) { Text(stringResource(Res.string.cloud_retry)) }
        }
        TextButton(onSignOut) { Text(stringResource(Res.string.sign_out)) }
    }
}

@Composable
fun CloudStatusDialog(
    saving: Boolean,
    failure: StringResource?,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
) {
    if (saving) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text(stringResource(Res.string.cloud_saving)) },
            text = { Text(stringResource(Res.string.cloud_saving_hint)) },
            confirmButton = {},
        )
    } else if (failure != null) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(Res.string.cloud_error)) },
            text = { Text(stringResource(failure)) },
            confirmButton = { TextButton(onRetry) { Text(stringResource(Res.string.cloud_retry)) } },
            dismissButton = { TextButton(onDismiss) { Text(stringResource(Res.string.cancel)) } },
        )
    }
}
