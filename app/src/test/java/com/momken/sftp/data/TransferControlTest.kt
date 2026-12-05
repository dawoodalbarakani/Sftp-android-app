package com.momken.sftp.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TransferControlTest {
    @Test fun transferStartsNotCancelled() {
        assertFalse(TransferControl().isCancelled())
    }

    @Test fun cancelIsVisibleToTransferWorker() {
        val control = TransferControl()
        control.cancel()
        assertTrue(control.isCancelled())
    }

    @Test fun cancellationIsIdempotent() {
        val control = TransferControl()
        control.cancel()
        control.cancel()
        assertTrue(control.isCancelled())
    }
}
