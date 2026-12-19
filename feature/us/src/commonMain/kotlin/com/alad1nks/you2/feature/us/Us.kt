package com.alad1nks.you2.feature.us

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.alad1nks.you2.core.model.PairedSpace
import com.alad1nks.you2.core.ui.AdaptiveSections
import com.alad1nks.you2.core.ui.AppLayout
import com.alad1nks.you2.core.ui.SignOutDialog
import com.alad1nks.you2.core.ui.adaptiveSections
import com.alad1nks.you2.feature.designsystem.AppIcons
import com.alad1nks.you2.feature.designsystem.components.Avatar
import com.alad1nks.you2.feature.designsystem.theme.AppShapes
import com.alad1nks.you2.feature.designsystem.theme.AppSpacing
import com.alad1nks.you2.resources.generated.Res
import com.alad1nks.you2.resources.generated.cloud_connected_note
import com.alad1nks.you2.resources.generated.connected
import com.alad1nks.you2.resources.generated.couple_label
import com.alad1nks.you2.resources.generated.demo_signout
import com.alad1nks.you2.resources.generated.memories_made
import com.alad1nks.you2.resources.generated.shared_space_note
import com.alad1nks.you2.resources.generated.sign_out
import com.alad1nks.you2.resources.generated.us
import com.alad1nks.you2.resources.generated.us_couple_hint
import com.alad1nks.you2.resources.generated.us_subtitle
import com.alad1nks.you2.resources.generated.wishes_to_try
import org.jetbrains.compose.resources.stringResource

@Composable
fun UsScreen(
    space: PairedSpace,
    layout: AppLayout,
    state: LazyListState,
    modifier: Modifier,
    onSignOut: (() -> Unit)?,
    settings: @Composable () -> Unit,
) {
    LazyColumn(
        modifier = modifier.padding(horizontal = layout.detailInset).testTag("paired-list"),
        state = state,
        verticalArrangement = Arrangement.spacedBy(AppSpacing.detailsGap),
        contentPadding = PaddingValues(vertical = if (layout.tablet) 32.dp else AppSpacing.large),
    ) {
        adaptiveSections(layout.expanded, splitAt = 3, rightTop = 80.dp) {
            usContent(space, onSignOut, settings)
        }
    }
}

private fun AdaptiveSections.usContent(
    space: PairedSpace,
    onSignOut: (() -> Unit)? = null,
    settings: @Composable () -> Unit,
) {
    item {
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
            Text(stringResource(Res.string.us), style = MaterialTheme.typography.headlineLarge)
            Text(stringResource(Res.string.us_subtitle), color = MaterialTheme.colorScheme.secondary)
        }
    }
    item {
        Surface(shape = AppShapes.card, color = MaterialTheme.colorScheme.primaryContainer) {
            Column(
                Modifier.fillMaxWidth().heightIn(min = 184.dp).padding(AppSpacing.large),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.medium),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Avatar(
                        space.couple.you.name,
                        Modifier.size(56.dp),
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.typography.headlineMedium,
                    )
                    Icon(
                        AppIcons.FavoriteBorder,
                        null,
                        Modifier.size(24.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Avatar(
                        space.couple.partner.name,
                        Modifier.size(56.dp),
                        MaterialTheme.colorScheme.surfaceContainerLowest,
                        MaterialTheme.typography.headlineMedium,
                    )
                }
                Text(
                    stringResource(Res.string.couple_label, space.couple.partner.name),
                    style = MaterialTheme.typography.headlineMedium,
                    textAlign = TextAlign.Center,
                )
                Text(
                    stringResource(Res.string.us_couple_hint),
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.secondary,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(AppIcons.Link, null, Modifier.size(16.dp))
                    Text(stringResource(Res.string.connected), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
    item {
        Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.cardInset)) {
            Statistic(
                space.active.size,
                stringResource(Res.string.wishes_to_try),
                Modifier.weight(1f).testTag("us-wishes"),
            )
            Statistic(
                space.memories.size,
                stringResource(Res.string.memories_made),
                Modifier.weight(1f).testTag("us-memories"),
            )
        }
    }
    item { settings() }
    item {
        var confirmSignOut by rememberSaveable { mutableStateOf(false) }
        if (confirmSignOut && onSignOut != null) {
            SignOutDialog(onDismiss = { confirmSignOut = false }, onConfirm = {
                confirmSignOut = false
                onSignOut()
            })
        }
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.small)) {
            OutlinedButton(
                { confirmSignOut = true },
                Modifier.fillMaxWidth().heightIn(min = 52.dp),
                enabled = onSignOut != null,
            ) {
                Icon(AppIcons.Logout, null, Modifier.size(20.dp))
                Text(
                    stringResource(Res.string.sign_out),
                    Modifier.padding(start = AppSpacing.small),
                )
            }
            Text(
                stringResource(if (onSignOut == null) Res.string.demo_signout else Res.string.cloud_connected_note),
                Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.secondary,
            )
        }
    }
    item {
        Text(
            stringResource(Res.string.shared_space_note),
            Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.secondary,
        )
    }
}

@Composable
private fun Statistic(count: Int, label: String, modifier: Modifier) {
    Surface(
        modifier,
        shape = AppShapes.field,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        Column(
            Modifier.heightIn(min = 72.dp).padding(AppSpacing.medium),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
        ) {
            Text(
                count.toString(),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                label,
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.secondary,
            )
        }
    }
}
