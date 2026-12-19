package com.alad1nks.you2.ui

import androidx.compose.runtime.Composable
import com.alad1nks.you2.core.model.WishImage
import com.alad1nks.you2.core.ui.WishImageState

@Composable
internal expect fun PlatformImagePicker(maxImages: Int, onDismiss: () -> Unit, onSelect: (List<WishImage>) -> Unit)

@Composable
internal expect fun wishImageState(image: WishImage): WishImageState

internal expect val supportsPhotoSelection: Boolean
