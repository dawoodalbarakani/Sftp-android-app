package com.momken.sftp.data

import java.nio.charset.StandardCharsets
import java.util.Base64

data class SavedSftpConnection(
    val id: String,
    val name: String,
    val host: String,
    val port: Int,
    val username: String,
    val password: String,
    val privateKeyBase64: String,
    val privateKeyPassphrase: String
) {
    fun toConfig(): SftpConfig = SftpConfig(
        host = host,
        port = port,
        username = username,
        password = password,
        privateKey = privateKeyBase64.takeIf { it.isNotEmpty() }?.let { Base64.getDecoder().decode(it) },
        privateKeyPassphrase = privateKeyPassphrase.takeIf { it.isNotEmpty() }
    )
}

object ConnectionRecordCodec {
    private fun enc(value: String): String = Base64.getUrlEncoder().withoutPadding().encodeToString(value.toByteArray(StandardCharsets.UTF_8))
    private fun dec(value: String): String = String(Base64.getUrlDecoder().decode(value), StandardCharsets.UTF_8)

    fun encode(records: List<SavedSftpConnection>): ByteArray = records.joinToString("\n") { r ->
        listOf(r.id, r.name, r.host, r.port.toString(), r.username, r.password, r.privateKeyBase64, r.privateKeyPassphrase).joinToString("\t", transform = ::enc)
    }.toByteArray(StandardCharsets.UTF_8)

    fun decode(bytes: ByteArray): List<SavedSftpConnection> {
        if (bytes.isEmpty()) return emptyList()
        return String(bytes, StandardCharsets.UTF_8).lineSequence().filter { it.isNotBlank() }.map { line ->
            val fields = line.split('\t').map(::dec)
            require(fields.size == 8) { "Saved connection record is malformed" }
            SavedSftpConnection(fields[0], fields[1], fields[2], fields[3].toInt(), fields[4], fields[5], fields[6], fields[7])
        }.toList()
    }
}
