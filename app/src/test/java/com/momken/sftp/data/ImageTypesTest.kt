package com.momken.sftp.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageTypesTest {
    @Test fun recognizesCommonAndCameraImageFormats() {
        listOf("photo.jpg", "photo.jpeg", "image.png", "image.webp", "motion.gif", "camera.heic", "camera.heif", "camera.avif", "scan.tiff", "vector.svg", "raw.dng", "raw.cr2", "raw.nef", "raw.arw").forEach { assertTrue("$it should be recognized", ImageTypes.isImage(it)) }
    }

    @Test fun rejectsNonImages() {
        listOf("notes.txt", "archive.zip", "", "photo.jpg.exe").forEach { assertFalse("$it should not be recognized", ImageTypes.isImage(it)) }
    }

    @Test fun embeddedPreviewSupportIsLimitedToDecodersActuallyProvided() {
        listOf("a.jpg", "b.jpeg", "c.png", "d.webp", "e.bmp", "f.gif").forEach { assertTrue(ImageTypes.supportsEmbeddedPreview(it)) }
        listOf("camera.heic", "camera.avif", "scan.tiff", "vector.svg", "raw.dng").forEach { assertFalse(ImageTypes.supportsEmbeddedPreview(it)) }
    }
}
