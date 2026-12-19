package com.alad1nks.you2.nfc

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import com.alad1nks.you2.core.ui.LocalAppLocale
import com.alad1nks.you2.feature.designsystem.theme.AppTheme
import io.github.takahirom.roborazzi.captureRoboImage
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class NfcDialogTest {
    @Test
    fun englishReferences() = capture("en")

    @Test
    fun russianReferences() = capture("ru")

    @Test
    fun kazakhReferences() = capture("kk")

    private fun capture(locale: String) =
        runDesktopComposeUiTest(width = 320, height = 640) {
            val state = mutableStateOf(NfcState(NfcPhase.WAITING, visible = true))
            setContent {
                CompositionLocalProvider(LocalAppLocale provides locale) {
                    AppTheme(darkTheme = false) { NfcDialog(state.value, {}, {}, {}, "alice@example.org", {}) }
                }
            }
            for (phase in listOf(NfcPhase.CONFIRM, NfcPhase.WAITING, NfcPhase.ERROR, NfcPhase.PAIRED)) {
                runOnIdle { state.value = NfcState(phase, NfcFailure.CONFLICT, true) }
                onNodeWithTag("nfc-dialog").captureRoboImage("src/jvmTest/screenshots/nfc_${locale}_${phase.name}.png")
            }
        }

    @Test
    fun waitingAndErrorActionsAreAvailableOnASmallPhone() =
        runDesktopComposeUiTest(width = 320, height = 640) {
            val state = mutableStateOf(NfcState(NfcPhase.WAITING, visible = true))
            var dismisses = 0
            var retries = 0
            var cancellations = 0
            var confirmations = 0
            setContent {
                CompositionLocalProvider(LocalAppLocale provides "ru") {
                    AppTheme(darkTheme = false) {
                        NfcDialog(
                            state.value,
                            { dismisses++ },
                            { retries++ },
                            { cancellations++ },
                            "alice@example.org",
                            { confirmations++ },
                        )
                    }
                }
            }
            onNodeWithText("Закрыть").assertIsDisplayed().performClick()
            onNodeWithText("Отменить привязку").assertIsDisplayed().performClick()
            runOnIdle { state.value = NfcState(NfcPhase.ERROR, NfcFailure.CONFLICT, true) }
            onNodeWithText("Повторить").assertDoesNotExist()
            onNodeWithText("Отменить привязку").assertDoesNotExist()
            runOnIdle { state.value = NfcState(NfcPhase.CONFIRM, visible = true) }
            onNodeWithText("alice@example.org", substring = true).assertIsDisplayed()
            onNodeWithText("Подключить").assertIsDisplayed().performClick()
            runOnIdle {
                assertEquals(1, confirmations)
                state.value = NfcState(NfcPhase.ERROR, NfcFailure.NETWORK, true)
            }
            onNodeWithText("Забыть сканирование").assertIsDisplayed()
            onNodeWithText("Повторить").assertIsDisplayed().performClick()
            runOnIdle {
                assertEquals(1, dismisses)
                assertEquals(1, retries)
                assertEquals(1, cancellations)
                state.value = NfcState(NfcPhase.CLAIMING, visible = true)
            }
            onNodeWithText("Повторить").assertDoesNotExist()
            onNodeWithText("Отменить привязку").assertDoesNotExist()
        }
}
