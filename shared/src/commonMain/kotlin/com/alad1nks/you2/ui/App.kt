package com.alad1nks.you2.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.alad1nks.you2.auth.AuthForm
import com.alad1nks.you2.auth.AuthViewModel
import com.alad1nks.you2.auth.messageId
import com.alad1nks.you2.core.data.repository.CloudPhase
import com.alad1nks.you2.core.model.Language
import com.alad1nks.you2.di.CommonModules
import com.alad1nks.you2.di.PlatformModules
import com.alad1nks.you2.feature.designsystem.theme.AppTheme
import com.alad1nks.you2.nfc.NfcDialog
import com.alad1nks.you2.nfc.NfcPairing
import com.alad1nks.you2.nfc.NfcPhase
import com.alad1nks.you2.resources.generated.Res
import com.alad1nks.you2.resources.generated.nfc_status
import com.alad1nks.you2.resources.generated.nfc_title
import com.alad1nks.you2.resources.generated.pair_close
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.KoinApplication
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.module.Module
import org.koin.dsl.koinConfiguration

private val LocalNfcStatus = staticCompositionLocalOf<(() -> Unit)?> { null }

@Composable
internal fun NfcSettingsRow() {
    LocalNfcStatus.current?.let { SettingsRow(Res.string.nfc_title, stringResource(Res.string.nfc_status), it) }
}

@Composable
fun App(
    platformModules: List<Module> = PlatformModules,
    nfcPairing: NfcPairing? = null,
    onDarkThemeChanged: (Boolean) -> Unit = {},
) {
    KoinApplication(configuration = koinConfiguration { modules(CommonModules + platformModules) }) {
        val viewModel = koinViewModel<MainViewModel>()
        val authViewModel = koinViewModel<AuthViewModel>()
        val auth by authViewModel.state.collectAsState()
        val nfc = nfcPairing?.state?.collectAsState()?.value
        // Keep the destination across auth changes; private screen state stays keyed by account.
        val tabState = rememberSaveable { mutableStateOf(MainTab.WISHES) }
        val darkTheme by viewModel.darkTheme.collectAsState(isSystemInDarkTheme())
        SideEffect { onDarkThemeChanged(darkTheme) }
        val language by viewModel.language.collectAsState(Language.SYSTEM)
        val space by viewModel.space.collectAsState()
        viewModel.cloud?.let { repository ->
            val cloud by repository.cloudState.collectAsState()
            LaunchedEffect(auth.user?.id, auth.restoringSession, cloud) {
                nfcPairing?.session(
                    auth.user?.id,
                    cloud.userId == auth.user?.id && !cloud.busy && !cloud.fromCache && !cloud.pendingWrites &&
                        cloud.phase in listOf(CloudPhase.UNPAIRED, CloudPhase.READY) && cloud.failure == null,
                    auth.restoringSession,
                )
            }
            LaunchedEffect(auth.user?.id, auth.registrationName, cloud) {
                val name = auth.registrationName
                if (name != null && cloud.userId == auth.user?.id && !cloud.busy &&
                    cloud.phase in listOf(CloudPhase.UNPAIRED, CloudPhase.READY) && cloud.failure == null
                ) {
                    repository.renameUser(name)
                    // The repository retains failed writes for its explicit retry action.
                    authViewModel.registrationNameSaved()
                }
            }
        }
        AppTheme(darkTheme = darkTheme) {
            val reopen = if (nfc?.observing == true) nfcPairing::reopen else null
            CompositionLocalProvider(LocalAppLocale provides language.code, LocalNfcStatus provides reopen) {
                Surface(Modifier.fillMaxSize()) {
                    if (auth.user != null) {
                        auth.error?.let { error ->
                            AlertDialog(
                                onDismissRequest = authViewModel::clearMessage,
                                text = { Text(stringResource(error.messageId())) },
                                confirmButton = {
                                    TextButton(onClick = authViewModel::clearMessage) {
                                        Text(stringResource(Res.string.pair_close))
                                    }
                                },
                            )
                        }
                    }
                    key(auth.user?.id) {
                        if (auth.restoringSession) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        } else if (authViewModel.isAvailable && auth.user == null) {
                            if (nfc?.phase == NfcPhase.SIGN_IN) {
                                AuthForm(
                                    auth,
                                    authViewModel,
                                    language,
                                    viewModel::changeLanguage,
                                    onBackToGuest = nfcPairing::dismiss,
                                )
                            } else {
                                GuestExperience(auth, authViewModel, language, viewModel::changeLanguage, tabState)
                            }
                        } else {
                            CloudSpaceGate(
                                viewModel.cloud,
                                auth.user?.id,
                                authViewModel::signOut,
                                darkTheme,
                                language,
                                viewModel::changeDarkTheme,
                                viewModel::changeLanguage,
                                tabState,
                            ) {
                                AppContent(
                                    space,
                                    viewModel.today,
                                    viewModel::deleteWish,
                                    viewModel::completeWish,
                                    viewModel::saveWish,
                                    viewModel::restoreWish,
                                    viewModel::editMemory,
                                    darkTheme,
                                    language,
                                    viewModel::renameUser,
                                    viewModel::changeDarkTheme,
                                    viewModel::changeLanguage,
                                    onSignOut = if (authViewModel.isAvailable) authViewModel::signOut else null,
                                    initialTab = tabState.value,
                                    onTabChanged = { tabState.value = it },
                                )
                            }
                        }
                    }
                    if (nfc != null && !auth.restoringSession) {
                        NfcDialog(
                            nfc,
                            nfcPairing::dismiss,
                            nfcPairing::retry,
                            nfcPairing::cancel,
                            auth.user?.let { it.email.ifBlank { it.id } }.orEmpty(),
                            nfcPairing::confirm,
                        )
                    }
                }
            }
        }
    }
}
