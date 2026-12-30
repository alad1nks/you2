package com.alad1nks.you2

import android.content.Intent
import android.graphics.Color
import android.nfc.NfcAdapter
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.alad1nks.you2.nfc.FirebaseNfcClient
import com.alad1nks.you2.nfc.NfcPairing
import com.alad1nks.you2.ui.App

class MainActivity : ComponentActivity() {
    private lateinit var nfcPairing: NfcPairing

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        nfcPairing = NfcPairing(FirebaseNfcClient(applicationContext))
        // A recreation restores persisted state instead of replaying the launch intent.
        if (savedInstanceState == null) receiveLink(intent)

        setContent {
            App(nfcPairing = nfcPairing, onDarkThemeChanged = { darkTheme ->
                val style = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { darkTheme }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    window.isNavigationBarContrastEnforced = false
                }
            })
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        receiveLink(intent)
    }

    private fun receiveLink(intent: Intent) {
        if (intent.action == Intent.ACTION_VIEW ||
            (Build.VERSION.SDK_INT < 36 && intent.action == NfcAdapter.ACTION_NDEF_DISCOVERED)
        ) {
            intent.dataString?.let(nfcPairing::receiveUrl)
        }
    }

    override fun onDestroy() {
        nfcPairing.close()
        super.onDestroy()
    }
}
