package com.momken.sftp.data

/** Pure path helpers used by the file-browser breadcrumb navigation. */
object RemotePath {
    fun segments(path: String): List<String> = path.split('/').filter { it.isNotBlank() && it != "." && it != ".." }

    fun pathAt(segments: List<String>, index: Int): String {
        if (index !in segments.indices) return "/"
        return "/" + segments.take(index + 1).joinToString("/")
    }
}
