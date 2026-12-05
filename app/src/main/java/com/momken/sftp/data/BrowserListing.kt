package com.momken.sftp.data

enum class BrowserSort { NAME_ASC, NAME_DESC, SIZE_DESC, MODIFIED_DESC }

object BrowserListing {
    fun visible(entries: List<RemoteEntry>, showHidden: Boolean, query: String = "", sort: BrowserSort = BrowserSort.NAME_ASC): List<RemoteEntry> {
        val filtered = entries.asSequence()
            .filter { showHidden || !it.name.startsWith(".") }
            .filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) }
        return when (sort) {
            BrowserSort.NAME_ASC -> filtered.sortedWith(compareByDescending<RemoteEntry> { it.directory }.thenBy { it.name.lowercase() })
            BrowserSort.NAME_DESC -> filtered.sortedWith(compareByDescending<RemoteEntry> { it.directory }.thenByDescending { it.name.lowercase() })
            BrowserSort.SIZE_DESC -> filtered.sortedWith(compareByDescending<RemoteEntry> { it.directory }.thenByDescending { it.size })
            BrowserSort.MODIFIED_DESC -> filtered.sortedWith(compareByDescending<RemoteEntry> { it.directory }.thenByDescending { it.modifiedSeconds })
        }.toList()
    }
}
