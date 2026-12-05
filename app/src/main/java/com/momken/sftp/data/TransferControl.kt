package com.momken.sftp.data

import java.util.concurrent.atomic.AtomicBoolean

/** Thread-safe cancellation signal shared by the UI and JSch's I/O worker. */
class TransferControl {
    private val cancelled = AtomicBoolean(false)
    fun cancel() { cancelled.set(true) }
    fun isCancelled(): Boolean = cancelled.get()
}
