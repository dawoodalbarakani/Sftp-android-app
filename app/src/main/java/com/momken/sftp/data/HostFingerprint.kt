package com.momken.sftp.data

import java.security.MessageDigest
import java.util.Base64

object HostFingerprint {
    fun knownHostsName(host: String, port: Int): String = if (port == 22) host else "[$host]:$port"
    fun sha256(key: ByteArray): String = "SHA256:" + Base64.getEncoder().withoutPadding().encodeToString(MessageDigest.getInstance("SHA-256").digest(key))
}
