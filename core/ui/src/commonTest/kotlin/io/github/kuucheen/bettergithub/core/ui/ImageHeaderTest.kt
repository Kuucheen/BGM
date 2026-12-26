package io.github.kuucheen.bettergithub.core.ui

import androidx.compose.ui.geometry.Size
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ImageHeaderTest {
    private fun bytes(hex: String) = hex.replace(" ", "").hexToByteArray()

    private val jpegFrame = "FFC0 0011 08 0258 0320 03 012200 021101 031101"

    /** Has a table in front of the frame, whose marker looks similar. */
    private val jpeg = "FFD8 FFE0 0010 4A46494600 0101 00 0001 0001 0000 FFC4 0004 0000 $jpegFrame"

    private fun turnedJpeg(orientation: Int) =
        "FFD8 FFE1 0022 457869660000 49492A00 08000000 0100 1201 0300 01000000 0${orientation}000000 00000000 $jpegFrame"

    @Test
    fun formatsOfPhotosAndPictures() {
        assertEquals(Size(800f, 600f), imageSizeOf(bytes("89504E470D0A1A0A 0000000D 49484452 00000320 00000258 08060000")))
        assertEquals(Size(800f, 600f), imageSizeOf(bytes("474946383961 2003 5802 F70000")))
        assertEquals(Size(800f, 600f), imageSizeOf(bytes("52494646 00000000 57454250 56503858 0A000000 10000000 1F0300 570200")))
        assertEquals(Size(800f, 600f), imageSizeOf(bytes("52494646 00000000 57454250 5650384C 00000000 2F 1FC39500")))
        assertEquals(Size(800f, 600f), imageSizeOf(bytes("52494646 00000000 57454250 56503820 00000000 000000 9D012A 2003 5802")))
        assertEquals(Size(800f, 600f), imageSizeOf(bytes(jpeg)))
    }

    @Test
    fun photosThatWereTakenUpright() {
        assertEquals(Size(800f, 600f), imageSizeOf(bytes(turnedJpeg(1))))
        assertEquals(Size(600f, 800f), imageSizeOf(bytes(turnedJpeg(6))))
    }

    @Test
    fun everyIncompleteHeaderIsUnknown() {
        val photo = bytes(turnedJpeg(6))
        (0..photo.size - 11).forEach { assertNull(imageSizeOf(photo.copyOf(it)), "$it bytes") }
        assertNull(imageSizeOf("<!DOCTYPE html><html></html>".encodeToByteArray()))
    }

    @Test
    fun drawingsOnlyHaveTheSizeTheyGiveThemselves() {
        fun svg(attributes: String) =
            imageSizeOf("""<?xml version="1.0"?><svg xmlns="http://www.w3.org/2000/svg" $attributes><path/></svg>""".encodeToByteArray())
        assertEquals(Size(90.5f, 20f), svg("""width="90.5" height="20""""))
        assertEquals(Size(90f, 20f), svg("""width='90px' height='20px' stroke-width="2""""))
        assertEquals(Size(200f, 100f), svg("""viewBox="0 0 40 20" width="200""""))
        assertNull(svg("""viewBox="0 0 40 20""""))
        assertNull(svg("""viewBox="0 0 40 20" width="100%" height="100%""""))
    }
}
