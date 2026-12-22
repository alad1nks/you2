package com.alad1nks.you2.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.alad1nks.you2.auth.AuthForm
import com.alad1nks.you2.auth.AuthViewModel
import com.alad1nks.you2.core.data.repository.CloudPhase
import com.alad1nks.you2.core.model.Language
import com.alad1nks.you2.core.ui.LocalAppLocale
import com.alad1nks.you2.core.ui.MainTab
import com.alad1nks.you2.di.CommonModules
import com.alad1nks.you2.di.PlatformModules
import com.alad1nks.you2.feature.auth.AuthErrorDialog
import com.alad1nks.you2.feature.designsystem.theme.AppTheme
import com.alad1nks.you2.feature.settings.LocalNfcStatus
import com.alad1nks.you2.nfc.NfcDialog
import com.alad1nks.you2.nfc.NfcPairing
import com.alad1nks.you2.nfc.NfcPhase
import org.koin.compose.KoinApplication
import org.koin.compose.getKoin
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.module.Module
import org.koin.dsl.koinConfiguration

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
        val pairing = nfcPairing ?: getKoin().getOrNull<NfcPairing>()
        val nfc = pairing?.state?.collectAsState()?.value
        // Keep the destination across auth changes; private screen state stays keyed by account.
        val tabState = rememberSaveable { mutableStateOf(MainTab.WISHES) }
        val darkTheme by viewModel.darkTheme.collectAsState(isSystemInDarkTheme())
        SideEffect { onDarkThemeChanged(darkTheme) }
        val language by viewModel.language.collectAsState(Language.SYSTEM)
        val space by viewModel.space.collectAsState()
        viewModel.cloud?.let { repository ->
            val cloud by repository.cloudState.collectAsState()
            LaunchedEffect(auth.user?.id, auth.restoringSession, cloud) {
                pairing?.session(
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
            val current = pairing?.belongsTo(auth.user?.id) == true
            val reopen = if (current && nfc?.observing == true) pairing::reopen else null
            CompositionLocalProvider(LocalAppLocale provides language.code, LocalNfcStatus provides reopen) {
                Surface(Modifier.fillMaxSize()) {
                    if (auth.user != null) {
                        auth.error?.let { error ->
                            AuthErrorDialog(error, authViewModel::clearMessage)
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
                                    onBackToGuest = pairing::dismiss,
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
                                onOpenLink = pairing?.let { it::receiveUrl },
                                linkCompleted = current && nfc?.phase == NfcPhase.PAIRED,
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
                    if (current && nfc != null && !auth.restoringSession) {
                        NfcDialog(
                            nfc,
                            pairing::dismiss,
                            pairing::retry,
                            pairing::cancel,
                            auth.user?.let { it.email.ifBlank { it.id } }.orEmpty(),
                            pairing::confirm,
                            pairing.usesBrowser,
                        )
                    }
                }
            }
        }
    }
}
