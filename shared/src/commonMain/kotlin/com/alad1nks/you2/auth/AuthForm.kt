package com.alad1nks.you2.auth

import androidx.compose.runtime.Composable
import com.alad1nks.you2.core.model.Language
import com.alad1nks.you2.feature.auth.AuthScreen

@Composable
internal fun AuthForm(
    state: AuthState,
    viewModel: AuthViewModel,
    language: Language = Language.SYSTEM,
    onSetLanguage: (Language) -> Unit = {},
    onBackToGuest: (() -> Unit)? = null,
    googleSignIn: GoogleSignInLauncher? = rememberGoogleSignInLauncher(),
) {
    AuthScreen(
        mode = state.mode,
        busy = state.busy,
        error = state.error,
        resetSent = state.resetSent,
        onSubmit = viewModel::submit,
        onChangeMode = viewModel::changeMode,
        onClearMessage = viewModel::clearMessage,
        onGoogleSignIn = googleSignIn?.let { launch -> { viewModel.signInWithGoogle(launch) } },
        language = language,
        onSetLanguage = onSetLanguage,
        onBackToGuest = onBackToGuest,
    )
}
