package com.momken.sftp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PreviewPolicyTest {
    @Test fun previewReadIsStrictlyBounded() {
        assertEquals(4 * 1024 * 1024, PreviewPolicy.maxPreviewBytes)
        assertTrue(PreviewPolicy.maxPreviewBytes < 5 * 1024 * 1024)
    }

    @Test fun sampleSizeKeepsLargeImagesNearTargetBounds() {
        assertEquals(4, PreviewPolicy.sampleSize(4000, 3000, 1000, 750))
        assertEquals(1, PreviewPolicy.sampleSize(800, 600, 1000, 750))
    }

    @Test fun invalidDimensionsUseSafeDefault() {
        assertEquals(1, PreviewPolicy.sampleSize(0, 0, 1000, 750))
    }
}
