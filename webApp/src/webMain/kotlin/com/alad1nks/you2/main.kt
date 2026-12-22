package com.alad1nks.you2

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import com.alad1nks.you2.nfc.webPairing
import com.alad1nks.you2.ui.App

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    val pairing = webPairing()
    ComposeViewport {
        App(nfcPairing = pairing)
    }
}
