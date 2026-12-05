package com.momken.sftp.navigation

sealed interface AppScreen {
    data object Home : AppScreen
    data object Connections : AppScreen
    data class Browser(val path: String) : AppScreen
    data class ImagePreview(val path: String) : AppScreen
}

object BackStack {
    fun pop(stack: List<AppScreen>): List<AppScreen> =
        if (stack.size > 1) stack.dropLast(1) else stack
}
