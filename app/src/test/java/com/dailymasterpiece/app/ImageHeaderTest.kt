package com.dailymasterpiece.app

import com.dailymasterpiece.app.data.download.ImageHeader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ImageHeaderTest {
    @Test fun jpeg() {
        val head = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
        assertEquals("image/jpeg", ImageHeader.mime(head, head.size))
        assertEquals(".jpg", ImageHeader.extension("image/jpeg"))
    }

    @Test fun png() {
        val head = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        assertEquals("image/png", ImageHeader.mime(head, head.size))
        assertEquals(".png", ImageHeader.extension("image/png"))
    }

    @Test fun gif() {
        val head = "GIF89a".toByteArray()
        assertEquals("image/gif", ImageHeader.mime(head, head.size))
        assertEquals(".gif", ImageHeader.extension("image/gif"))
    }

    @Test fun webp() {
        val head = "RIFF\u0000\u0000\u0000\u0000WEBP".toByteArray(Charsets.US_ASCII)
        assertEquals("image/webp", ImageHeader.mime(head, head.size))
        assertEquals(".webp", ImageHeader.extension("image/webp"))
    }

    @Test fun htmlIsRejectedInsteadOfGuessedAsJpeg() {
        val head = "<!DOCTYPE html>".toByteArray()
        assertNull(ImageHeader.mime(head, head.size))
    }

    @Test fun aShortReadStillIdentifiesJpeg() {
        val head = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())
        assertEquals("image/jpeg", ImageHeader.mime(head, 3))
    }
}
