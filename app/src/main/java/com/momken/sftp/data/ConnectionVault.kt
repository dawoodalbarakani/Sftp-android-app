package com.momken.sftp.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import java.security.SecureRandom
import java.util.Base64
import java.util.UUID

class ConnectionVault(private val directory: File) {
    private val file = File(directory, "saved_connections.enc")
    private val alias = "com.momken.sftp.connections.v1"

    @Synchronized fun list(): List<SavedSftpConnection> = if (!file.exists()) emptyList() else decrypt(file.readBytes())

    @Synchronized fun save(config: SftpConfig, name: String) {
        require(name.isNotBlank()) { "Connection name is required" }
        val keyText = config.privateKey?.let { Base64.getEncoder().encodeToString(it) }.orEmpty()
        val record = SavedSftpConnection(UUID.randomUUID().toString(), name.trim(), config.host, config.port, config.username, config.password, keyText, config.privateKeyPassphrase.orEmpty())
        write(list().filterNot { it.host == record.host && it.port == record.port && it.username == record.username } + record)
    }

    @Synchronized fun delete(id: String) { write(list().filterNot { it.id == id }) }

    private fun write(records: List<SavedSftpConnection>) {
        directory.mkdirs()
        val plain = ConnectionRecordCodec.encode(records)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(plain)
        val bytes = cipher.iv + encrypted
        val temp = File(directory, "saved_connections.enc.tmp")
        temp.writeBytes(bytes)
        if (file.exists() && !file.delete()) throw IllegalStateException("Unable to replace saved connections")
        if (!temp.renameTo(file)) throw IllegalStateException("Unable to persist saved connections")
    }

    private fun decrypt(bytes: ByteArray): List<SavedSftpConnection> {
        require(bytes.size > 12) { "Encrypted connection store is damaged" }
        val iv = bytes.copyOfRange(0, 12)
        val ciphertext = bytes.copyOfRange(12, bytes.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
        return ConnectionRecordCodec.decode(cipher.doFinal(ciphertext))
    }

    private fun getOrCreateKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true)
            .build())
        return generator.generateKey()
    }
}
