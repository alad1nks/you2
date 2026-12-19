package com.alad1nks.you2.feature.imageviewer

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ImageTransformTest {
    @Test
    fun zoomBoundsRespectLandscapeAndPortraitImages() {
        val transform = ImageTransform()
        transform.viewport = Size(400f, 800f)
        transform.imageSize = Size(1000f, 500f)
        transform.change(3f, Offset(10000f, 10000f))
        assertEquals(Offset(400f, 0f), transform.offset)
        transform.change(100f)
        assertEquals(5f, transform.scale)
        transform.change(.01f)
        assertEquals(1f, transform.scale)
        assertEquals(Offset.Zero, transform.offset)
        transform.imageSize = Size(400f, 800f)
        transform.change(3f, anchor = Offset(100f, 200f))
        assertEquals(Offset(-200f, -400f), transform.offset)
        assertTrue(transform.scale == 3f)
    }
}
