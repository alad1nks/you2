package com.alad1nks.you2.ui

import androidx.compose.runtime.Composable
import com.alad1nks.you2.core.model.Couple
import com.alad1nks.you2.core.model.Wish
import com.alad1nks.you2.core.model.WishDraft
import com.alad1nks.you2.core.ui.WishImageState
import com.alad1nks.you2.feature.imageviewer.ImageViewerScreen
import com.alad1nks.you2.feature.memoryeditor.MemoryEditor
import com.alad1nks.you2.feature.wishdetails.WishDetailsScreen
import com.alad1nks.you2.feature.wishform.WishFormScreen
import kotlinx.datetime.LocalDate

@Composable
internal fun WishForm(
    wishId: String?,
    initial: WishDraft?,
    couple: Couple,
    today: LocalDate,
    onCancel: () -> Unit,
    onSave: (WishDraft) -> Unit,
) {
    WishFormScreen(
        wishId,
        initial,
        couple,
        today,
        onCancel,
        onSave,
        wishImageState = { wishImageState(it) },
        imagePicker = { max, dismiss, select -> PlatformImagePicker(max, dismiss, select) },
        supportsPhotoSelection = supportsPhotoSelection,
    )
}

@Composable
internal fun WishDetails(
    wish: Wish,
    couple: Couple,
    today: LocalDate,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onComplete: () -> Unit,
    onRestore: () -> Unit = {},
    onEditMemory: (String) -> Unit = {},
) {
    WishDetailsScreen(
        wish,
        couple,
        today,
        onBack,
        onEdit,
        onDelete,
        onComplete,
        onRestore,
        wishImageState = { wishImageState(it) },
        imageViewer = { images, index, dismiss -> ImageViewer(images, index, wish.content.title, dismiss) },
        memoryEditor = { memory, dismiss ->
            MemoryEditor(wish.id, memory, onDismiss = dismiss) {
                onEditMemory(it)
                dismiss()
            }
        },
    )
}

@Composable
internal fun ImageViewer(images: List<WishImageState>, initialIndex: Int, title: String, onDismiss: () -> Unit) {
    ImageViewerScreen(images, initialIndex, title, onDismiss) { hideBars, content ->
        OverlayDialog(darkTheme = true, onDismiss = onDismiss, hideSystemBars = hideBars, content = content)
    }
}
