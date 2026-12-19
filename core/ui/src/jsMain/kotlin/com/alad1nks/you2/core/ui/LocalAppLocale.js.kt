package com.alad1nks.you2.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidedValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.intl.Locale

@Suppress("ktlint:standard:class-naming")
external object window {
    fun setYou2Locale(value: String?)
}

actual object LocalAppLocale {
    private val LocalAppLocale = staticCompositionLocalOf { Locale.current }
    actual val current: String
        @Composable get() = LocalAppLocale.current.toString()

    @Composable
    actual infix fun provides(value: String?): ProvidedValue<*> {
        window.setYou2Locale(value?.replace('_', '-'))
        return LocalAppLocale.provides(Locale.current)
    }
}
