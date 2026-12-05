package com.momken.sftp.data

import org.junit.Assert.assertEquals
import org.junit.Test

class BrowserListingTest {
    private val rows = listOf(
        RemoteEntry(".env", "/.env", false, 10, 1),
        RemoteEntry("zeta.txt", "/zeta.txt", false, 30, 3),
        RemoteEntry("Alpha", "/Alpha", true, 0, 2),
        RemoteEntry(".cache", "/.cache", true, 0, 4)
    )

    @Test fun hiddenEntriesAreExcludedByDefaultAndIncludedOnRequest() {
        assertEquals(listOf("Alpha", "zeta.txt"), BrowserListing.visible(rows, false).map { it.name })
        assertEquals(4, BrowserListing.visible(rows, true).size)
    }

    @Test fun searchIsCaseInsensitiveAndMatchesNames() {
        assertEquals(listOf("zeta.txt"), BrowserListing.visible(rows, true, "ZETA").map { it.name })
    }

    @Test fun sortingKeepsDirectoriesFirstAndSupportsSizeAndName() {
        assertEquals(listOf(".cache", "Alpha", ".env", "zeta.txt"), BrowserListing.visible(rows, true).map { it.name })
        assertEquals("zeta.txt", BrowserListing.visible(rows, true, sort = BrowserSort.SIZE_DESC)[2].name)
    }
}
