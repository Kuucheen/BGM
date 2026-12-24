package io.github.kuucheen.bettergithub.core.markup.render

import androidx.compose.ui.geometry.Size
import io.github.kuucheen.bettergithub.core.markup.html.ImageLength
import io.github.kuucheen.bettergithub.core.markup.html.InlineImage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ImageSizesTest {
    private fun image(width: ImageLength? = null, height: ImageLength? = null) = InlineImage("light", "dark", "", width, height)

    @Test
    fun unknownUntilLoadedWithoutBothLengths() {
        assertNull(image().displaySize(null, 400f))
        assertNull(image(width = ImageLength.Pixels(100f)).displaySize(null, 400f))
        assertEquals(Size(100f, 50f), image(ImageLength.Pixels(100f), ImageLength.Pixels(50f)).displaySize(null, 400f))
    }

    @Test
    fun oneLengthKeepsTheProportions() {
        assertEquals(Size(100f, 50f), image(width = ImageLength.Pixels(100f)).displaySize(Size(800f, 400f), 400f))
        assertEquals(Size(40f, 20f), image(height = ImageLength.Pixels(20f)).displaySize(Size(800f, 400f), 400f))
        assertEquals(Size(200f, 100f), image(width = ImageLength.Fraction(0.5f)).displaySize(Size(800f, 400f), 400f))
    }

    @Test
    fun imagesNeverGetWiderThanTheText() {
        assertEquals(Size(400f, 200f), image().displaySize(Size(800f, 400f), 400f))
        assertEquals(Size(400f, 300f), image(ImageLength.Pixels(800f), ImageLength.Pixels(600f)).displaySize(null, 400f))
        assertEquals(Size(90f, 20f), image().displaySize(Size(90f, 20f), 400f))
    }
}
