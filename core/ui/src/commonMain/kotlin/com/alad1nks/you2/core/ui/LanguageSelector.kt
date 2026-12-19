package com.alad1nks.you2.core.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.alad1nks.you2.core.model.Language
import com.alad1nks.you2.feature.designsystem.AppIcons
import com.alad1nks.you2.resources.generated.Res
import com.alad1nks.you2.resources.generated.english_language
import com.alad1nks.you2.resources.generated.kazakh_language
import com.alad1nks.you2.resources.generated.russian_language
import com.alad1nks.you2.resources.generated.system_language
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun LanguageSelector(language: Language, onSetLanguage: (Language) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val effectiveLanguage =
        if (language == Language.SYSTEM) {
            when (LocalAppLocale.current.substringBefore('-').substringBefore('_')) {
                "ru" -> Language.RUSSIAN
                "kk" -> Language.KAZAKH
                else -> Language.ENGLISH
            }
        } else {
            language
        }
    Box {
        TextButton({ expanded = true }, Modifier.testTag("guest-language")) {
            Text(stringResource(effectiveLanguage.label), color = MaterialTheme.colorScheme.secondary)
            Icon(
                AppIcons.KeyboardArrowDown,
                null,
                Modifier.padding(start = 6.dp).size(16.dp),
                tint = MaterialTheme.colorScheme.secondary,
            )
        }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            Language.entries.forEach { option ->
                DropdownMenuItem(
                    text = { Text(stringResource(option.label)) },
                    onClick = {
                        expanded = false
                        onSetLanguage(option)
                    },
                )
            }
        }
    }
}

val Language.label: StringResource
    get() =
        when (this) {
            Language.SYSTEM -> Res.string.system_language
            Language.ENGLISH -> Res.string.english_language
            Language.RUSSIAN -> Res.string.russian_language
            Language.KAZAKH -> Res.string.kazakh_language
        }
