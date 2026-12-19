package com.alad1nks.you2.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.alad1nks.you2.auth.AuthForm
import com.alad1nks.you2.auth.AuthState
import com.alad1nks.you2.auth.AuthViewModel
import com.alad1nks.you2.core.model.AuthMode
import com.alad1nks.you2.core.model.Language
import com.alad1nks.you2.core.ui.MainTab
import com.alad1nks.you2.feature.guest.GuestScreen

@Composable
internal fun GuestExperience(
    auth: AuthState,
    authViewModel: AuthViewModel,
    language: Language,
    onSetLanguage: (Language) -> Unit,
    tabState: MutableState<MainTab> = rememberSaveable { mutableStateOf(MainTab.WISHES) },
) {
    var tab by tabState
    var authenticating by rememberSaveable { mutableStateOf(false) }
    if (authenticating) {
        AuthForm(auth, authViewModel, language, onSetLanguage, onBackToGuest = {
            authViewModel.changeMode(AuthMode.SIGN_IN)
            authenticating = false
        })
    } else {
        GuestScreen(
            tab,
            { tab = it },
            language,
            onSetLanguage,
            onAuthenticate = {
                authViewModel.changeMode(it)
                authenticating = true
            },
        )
    }
}
