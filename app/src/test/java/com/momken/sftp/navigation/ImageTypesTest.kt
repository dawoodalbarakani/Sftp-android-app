package com.momken.sftp.navigation

import com.momken.sftp.data.ImageTypes
import org.junit.Assert.*
import org.junit.Test

class ImageTypesTest {
 @Test fun recognizesCommonAndCameraImageFormats() { listOf("a.JPG", "b.jpeg", "c.png", "d.webp", "e.gif", "f.heic", "g.avif", "h.tiff", "i.dng").forEach { assertTrue(it, ImageTypes.isImage(it)) } }
 @Test fun rejectsNonImages() { listOf("report.pdf", "archive.zip", "movie.mp4", "README").forEach { assertFalse(it, ImageTypes.isImage(it)) } }
}
