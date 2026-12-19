package com.alad1nks.you2.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.graphics.Brush
import com.alad1nks.you2.core.model.Language
import com.alad1nks.you2.core.model.PairedSpace
import com.alad1nks.you2.core.model.WishDraft
import com.alad1nks.you2.core.ui.AppLayout
import com.alad1nks.you2.core.ui.BottomNavigation
import com.alad1nks.you2.core.ui.LocalDesktopLayout
import com.alad1nks.you2.core.ui.MainTab
import com.alad1nks.you2.core.ui.NavigationWorkspace
import com.alad1nks.you2.feature.designsystem.components.CoupleHeader
import com.alad1nks.you2.feature.designsystem.components.PrimaryButton
import com.alad1nks.you2.feature.designsystem.theme.AppSpacing
import com.alad1nks.you2.feature.memories.MemoriesScreen
import com.alad1nks.you2.feature.settings.SettingsSection
import com.alad1nks.you2.feature.settings.UsDialog
import com.alad1nks.you2.feature.settings.UsSettingsDialog
import com.alad1nks.you2.feature.us.UsScreen
import com.alad1nks.you2.feature.wishes.WishesScreen
import com.alad1nks.you2.resources.generated.Res
import com.alad1nks.you2.resources.generated.add_wish
import com.alad1nks.you2.resources.generated.back
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun AppContent(
    space: PairedSpace,
    today: LocalDate,
    onDeleteWish: (String) -> Unit = {},
    onCompleteWish: (String) -> Unit = {},
    onSaveWish: (String?, WishDraft) -> Unit = { _, _ -> },
    onRestoreWish: (String) -> Unit = {},
    onEditMemory: (String, String) -> Unit = { _, _ -> },
    darkTheme: Boolean = false,
    language: Language = Language.SYSTEM,
    onRenameUser: (String) -> Unit = {},
    onSetDarkTheme: (Boolean) -> Unit = {},
    onSetLanguage: (Language) -> Unit = {},
    onSignOut: (() -> Unit)? = null,
    initialTab: MainTab = MainTab.WISHES,
    onTabChanged: (MainTab) -> Unit = {},
) {
    var usDialog by rememberSaveable { mutableStateOf<UsDialog?>(null) }
    val navigation = rememberPairedNavigation(initialTab)
    SideEffect { onTabChanged(navigation.tab) }
    val wishesScroll = rememberLazyListState()
    val memoriesScroll = rememberLazyListState()
    val usScroll = rememberLazyListState()
    BackHandler(enabled = navigation.screen != null) { navigation.back() }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        NavigationWorkspace(navigation.tab, navigation::select) {
            val desktop = LocalDesktopLayout.current
            BoxWithConstraints(contentAlignment = Alignment.TopCenter) {
                val layout = AppLayout(maxWidth)
                if (navigation.screen == null) {
                    Box(
                        Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                            .windowInsetsBottomHeight(WindowInsets.navigationBars)
                            .background(MaterialTheme.colorScheme.surfaceContainer),
                    )
                    Scaffold(
                        modifier = Modifier.fillMaxSize().safeDrawingPadding(),
                        topBar = {
                            CoupleHeader(
                                space.couple.you.name,
                                space.couple.partner.name,
                                showBrand = !desktop,
                            )
                        },
                        bottomBar = {
                            if (!desktop) {
                                Box {
                                    Column {
                                        if (navigation.tab == MainTab.WISHES) {
                                            PrimaryButton(
                                                stringResource(Res.string.add_wish),
                                                { navigation.open(PairedRoute.Form()) },
                                                Modifier.padding(
                                                    horizontal = layout.actionInset,
                                                    vertical = AppSpacing.small,
                                                ),
                                                leadingIcon = { Text("+") },
                                            )
                                        }
                                        BottomNavigation(navigation.tab, navigation::select)
                                    }
                                    if (navigation.tab == MainTab.WISHES && wishesScroll.canScrollForward) {
                                        val background = MaterialTheme.colorScheme.background
                                        Box(
                                            Modifier.fillMaxWidth().height(
                                                AppSpacing.section,
                                            ).offset(y = -AppSpacing.section)
                                                .background(
                                                    Brush.verticalGradient(
                                                        listOf(background.copy(alpha = 0f), background),
                                                    ),
                                                ),
                                        )
                                    }
                                }
                            }
                        },
                    ) { padding ->
                        val modifier = Modifier.fillMaxSize().padding(padding)
                        when (navigation.tab) {
                            MainTab.WISHES -> {
                                WishesScreen(
                                    space = space,
                                    today = today,
                                    layout = layout,
                                    state = wishesScroll,
                                    modifier = modifier,
                                    category = navigation.category,
                                    onCategory = { navigation.category = it },
                                    sort = navigation.sort,
                                    onSort = { navigation.sort = it },
                                    onAdd = { navigation.open(PairedRoute.Form()) },
                                    onOpen = { navigation.open(PairedRoute.Details(it)) },
                                )
                            }

                            MainTab.MEMORIES -> {
                                MemoriesScreen(space, layout, memoriesScroll, modifier) {
                                    navigation.open(PairedRoute.Details(it))
                                }
                            }

                            MainTab.US -> {
                                UsScreen(space, layout, usScroll, modifier, onSignOut) {
                                    SettingsSection(darkTheme, language) { usDialog = it }
                                }
                            }
                        }
                    }
                    usDialog?.let { dialog ->
                        UsSettingsDialog(
                            dialog,
                            space.couple.you.name,
                            darkTheme,
                            language,
                            onDismiss = { usDialog = null },
                            onRenameUser = onRenameUser,
                            onSetDarkTheme = onSetDarkTheme,
                            onSetLanguage = onSetLanguage,
                            syncedProfile = onSignOut != null,
                        )
                    }
                }
                navigation.screen?.let { route ->
                    Surface(
                        Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background,
                    ) {
                        Box(Modifier.safeDrawingPadding().imePadding()) {
                            when (route) {
                                is PairedRoute.Details -> {
                                    val wish = space.wishes.find { it.id == route.wishId }
                                    if (wish != null) {
                                        WishDetails(
                                            wish,
                                            space.couple,
                                            today,
                                            onBack = {
                                                if (wish.completion != null) {
                                                    navigation.select(
                                                        MainTab.MEMORIES,
                                                    )
                                                } else {
                                                    navigation.back()
                                                }
                                            },
                                            onEdit = { navigation.open(PairedRoute.Form(wish.id)) },
                                            onDelete = {
                                                onDeleteWish(wish.id)
                                                navigation.back()
                                            },
                                            onRestore = {
                                                onRestoreWish(wish.id)
                                                navigation.back()
                                            },
                                            onEditMemory = { onEditMemory(wish.id, it) },
                                            onComplete = {
                                                onCompleteWish(wish.id)
                                                navigation.back()
                                            },
                                        )
                                    } else {
                                        TextButton(navigation::back) { Text(stringResource(Res.string.back)) }
                                    }
                                }

                                is PairedRoute.Form -> {
                                    WishForm(
                                        wishId = route.wishId,
                                        initial = space.wishes.find { it.id == route.wishId }?.content,
                                        couple = space.couple,
                                        today = today,
                                        onCancel = navigation::back,
                                        onSave = { draft ->
                                            onSaveWish(route.wishId, draft)
                                            navigation.back()
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
