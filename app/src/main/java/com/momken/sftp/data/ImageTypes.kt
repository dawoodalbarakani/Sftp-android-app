package com.momken.sftp.data

object ImageTypes {
    private val extensions = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif", "avif", "tif", "tiff", "svg", "dng", "cr2", "nef", "arw")
    private val embeddedPreviewExtensions = setOf("jpg", "jpeg", "png", "webp", "bmp", "gif")

    fun isImage(name: String): Boolean = extension(name) in extensions
    fun supportsEmbeddedPreview(name: String): Boolean = extension(name) in embeddedPreviewExtensions

    private fun extension(name: String): String = name.substringAfterLast('.', "").lowercase()
}
