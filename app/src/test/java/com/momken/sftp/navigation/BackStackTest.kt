package com.momken.sftp.navigation

import org.junit.Assert.assertEquals
import org.junit.Test

class BackStackTest {
    @Test fun backFromImageReturnsToContainingFolder() {
        val folder = AppScreen.Browser("/Documents/Images")
        val stack = listOf(AppScreen.Home, AppScreen.Connections, AppScreen.Browser("/Documents"), folder, AppScreen.ImagePreview("/Documents/Images/photo.jpg"))
        assertEquals(listOf(AppScreen.Home, AppScreen.Connections, AppScreen.Browser("/Documents"), folder), BackStack.pop(stack))
    }

    @Test fun backAtRootDoesNotRemoveRootOrEmptyStack() {
        assertEquals(listOf(AppScreen.Home), BackStack.pop(listOf(AppScreen.Home)))
        assertEquals(emptyList<AppScreen>(), BackStack.pop(emptyList()))
    }
}
