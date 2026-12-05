package com.momken.sftp.data

import org.junit.Assert.assertEquals
import org.junit.Test

class RemotePathTest {
    @Test fun rootHasNoBreadcrumbSegments() {
        assertEquals(emptyList<String>(), RemotePath.segments("/"))
    }

    @Test fun nestedPathSegmentsAreNormalized() {
        assertEquals(listOf("home", "barakanid", "Documents"), RemotePath.segments("//home//barakanid/Documents/"))
    }

    @Test fun breadcrumbPathBuildsAbsolutePaths() {
        assertEquals("/home", RemotePath.pathAt(listOf("home", "barakanid", "Documents"), 0))
        assertEquals("/home/barakanid/Documents", RemotePath.pathAt(listOf("home", "barakanid", "Documents"), 2))
    }

    @Test fun invalidBreadcrumbIndexFallsBackToRoot() {
        assertEquals("/", RemotePath.pathAt(listOf("home"), 4))
    }
}
