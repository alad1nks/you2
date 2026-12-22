package com.alad1nks.you2.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.alad1nks.you2.core.data.repository.CloudFailure
import com.alad1nks.you2.core.data.repository.CloudPhase
import com.alad1nks.you2.core.data.repository.CloudWishesRepository
import com.alad1nks.you2.core.model.Language
import com.alad1nks.you2.core.ui.MainTab
import com.alad1nks.you2.feature.cloud.CloudStatusDialog
import com.alad1nks.you2.feature.cloud.CloudStatusScreen
import com.alad1nks.you2.feature.designsystem.theme.AppSpacing
import com.alad1nks.you2.feature.settings.SettingsSection
import com.alad1nks.you2.feature.settings.UsDialog
import com.alad1nks.you2.feature.settings.UsSettingsDialog
import com.alad1nks.you2.feature.unpaired.UnpairedScreen
import com.alad1nks.you2.resources.generated.Res
import com.alad1nks.you2.resources.generated.cloud_access_error
import com.alad1nks.you2.resources.generated.cloud_cache
import com.alad1nks.you2.resources.generated.cloud_data_error
import com.alad1nks.you2.resources.generated.cloud_error
import com.alad1nks.you2.resources.generated.cloud_invite_error
import com.alad1nks.you2.resources.generated.cloud_network_error
import com.alad1nks.you2.resources.generated.cloud_storage_access_error
import com.alad1nks.you2.resources.generated.pair_you
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun CloudSpaceGate(
    repository: CloudWishesRepository?,
    userId: String?,
    onSignOut: () -> Unit,
    darkTheme: Boolean = false,
    language: Language = Language.SYSTEM,
    onSetDarkTheme: (Boolean) -> Unit = {},
    onSetLanguage: (Language) -> Unit = {},
    tabState: MutableState<MainTab> = rememberSaveable { mutableStateOf(MainTab.WISHES) },
    onOpenLink: ((String) -> Boolean)? = null,
    linkCompleted: Boolean = false,
    content: @Composable () -> Unit,
) {
    if (repository == null) {
        content()
        return
    }
    val state by repository.cloudState.collectAsState()
    var enteredUnpaired by rememberSaveable(userId) { mutableStateOf(false) }
    SideEffect {
        if (linkCompleted) {
            enteredUnpaired = false
        } else if (state.userId == userId && state.phase == CloudPhase.UNPAIRED) {
            enteredUnpaired = true
        }
    }
    val keepInvitation = enteredUnpaired && !linkCompleted && state.phase != CloudPhase.ERROR
    val showUnpaired = state.userId == userId && (state.phase == CloudPhase.UNPAIRED || keepInvitation)
    if (showUnpaired) {
        var settings by rememberSaveable(state.userId) { mutableStateOf<UsDialog?>(null) }
        val name = state.displayName.ifBlank { stringResource(Res.string.pair_you) }
        UnpairedScreen(
            state = state,
            name = name,
            failureMessage = state.failure.message(),
            onCreateInvitation = { repository.createInvitation(name) },
            onJoinInvitation = { repository.joinInvitation(name, it) },
            onRetry = repository::retry,
            onDismissFailure = repository::dismissFailure,
            onSignOut = onSignOut,
            onConnected = {
                tabState.value = MainTab.WISHES
                enteredUnpaired = false
            },
            tab = tabState.value,
            onSelectTab = { tabState.value = it },
            onOpenLink = onOpenLink,
        ) {
            SettingsSection(darkTheme, language) { settings = it }
        }
        settings?.let {
            UsSettingsDialog(
                it,
                name,
                darkTheme,
                language,
                { settings = null },
                repository::renameUser,
                onSetDarkTheme,
                onSetLanguage,
                syncedProfile = true,
            )
        }
    } else if (state.userId == userId && state.phase == CloudPhase.READY) {
        Column(Modifier.fillMaxSize()) {
            if (state.fromCache) {
                Text(stringResource(Res.string.cloud_cache), Modifier.safeDrawingPadding().padding(AppSpacing.small))
            }
            content()
        }
    } else {
        CloudStatusScreen(
            loading = state.userId != userId || state.phase == CloudPhase.LOADING,
            failureMessage = state.failure.message(),
            onRetry = repository::retry,
            onSignOut = onSignOut,
        )
    }
    if (!showUnpaired && state.userId == userId) {
        CloudStatusDialog(
            saving = state.busy,
            failure = state.failure?.takeIf { state.phase != CloudPhase.ERROR }?.message(),
            onRetry = repository::retry,
            onDismiss = repository::dismissFailure,
        )
    }
}

internal fun CloudFailure?.message() =
    when (this) {
        CloudFailure.ACCESS -> Res.string.cloud_access_error
        CloudFailure.STORAGE_ACCESS -> Res.string.cloud_storage_access_error
        CloudFailure.NETWORK -> Res.string.cloud_network_error
        CloudFailure.INVITE -> Res.string.cloud_invite_error
        CloudFailure.DATA -> Res.string.cloud_data_error
        else -> Res.string.cloud_error
    }
