package com.momken.sftp.data

import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session
import com.jcraft.jsch.SftpProgressMonitor
import com.jcraft.jsch.HostKey
import com.jcraft.jsch.UserInfo
import java.io.File
import java.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import java.util.UUID
import java.io.InputStream
import java.io.ByteArrayOutputStream
import java.util.Properties

data class SftpConfig(val host: String, val port: Int = 22, val username: String, val password: String, val privateKey: ByteArray? = null, val privateKeyPassphrase: String? = null)
data class HostKeyChallenge(val host: String, val port: Int, val keyType: String, val encodedKey: String, val fingerprint: String)
class HostKeyConfirmationRequired(val challenge: HostKeyChallenge) : Exception("Confirm the SSH server fingerprint before connecting")
data class RemoteEntry(val name: String, val path: String, val directory: Boolean, val size: Long, val modifiedSeconds: Long)

class SftpRepository(private val storageDirectory: File) {
    private val knownHostsFile = File(storageDirectory, "ssh_known_hosts")

    init { storageDirectory.mkdirs() }

    suspend fun trustHost(config: SftpConfig, challenge: HostKeyChallenge) = withContext(Dispatchers.IO) {
        require(challenge.host == config.host && challenge.port == config.port) { "Host-key confirmation does not match this connection" }
        val jsch = JSch()
        knownHostsFile.parentFile?.mkdirs()
        if (!knownHostsFile.exists()) knownHostsFile.createNewFile()
        jsch.setKnownHosts(knownHostsFile.absolutePath)
        val host = HostFingerprint.knownHostsName(config.host, config.port)
        val keyBytes = Base64.getDecoder().decode(challenge.encodedKey)
        val key = HostKey(host, keyBytes)
        require(key.type == challenge.keyType) { "Host-key type changed during confirmation" }
        require(key.getFingerPrint(jsch) == challenge.fingerprint) { "Host-key fingerprint changed during confirmation" }
        jsch.hostKeyRepository.add(key, null)
    }
    private var session: Session? = null
    private var channel: ChannelSftp? = null

    suspend fun connect(config: SftpConfig) = withContext(Dispatchers.IO) {
        disconnectInternal()
        require(config.host.isNotBlank() && config.username.isNotBlank()) { "Host and username are required" }
        require(config.port in 1..65535) { "Port must be between 1 and 65535" }
        require(config.password.isNotEmpty() || config.privateKey != null) { "Provide a password or an SSH private key" }
        val jsch = JSch()
        config.privateKey?.let { key ->
            jsch.addIdentity("momken-sftp-identity", key, null, config.privateKeyPassphrase?.toByteArray(Charsets.UTF_8))
        }
        if (knownHostsFile.exists()) jsch.setKnownHosts(knownHostsFile.absolutePath)
        val s = jsch.getSession(config.username, config.host, config.port)
        if (config.password.isNotEmpty()) s.setPassword(config.password)
        s.setUserInfo(object : UserInfo {
            override fun getPassphrase(): String? = config.privateKeyPassphrase
            override fun getPassword(): String? = config.password
            override fun promptPassword(message: String): Boolean = false
            override fun promptPassphrase(message: String): Boolean = false
            override fun promptYesNo(message: String): Boolean = false
            override fun showMessage(message: String) = Unit
        })
        val props = Properties().apply {
            put("StrictHostKeyChecking", "ask")
            put("ServerAliveInterval", "15000")
            put("ServerAliveCountMax", "3")
            put("TCPKeepAlive", "yes")
        }
        s.setConfig(props)
        try {
            s.connect(15_000)
        } catch (e: Exception) {
            val hostKey = s.hostKey
            s.disconnect()
            if (e.message?.contains("changed", ignoreCase = true) == true) throw SecurityException("SSH host key has changed. Connection blocked to protect against server impersonation.", e)
            if (hostKey != null) {
                val challenge = HostKeyChallenge(config.host, config.port, hostKey.type, hostKey.key, hostKey.getFingerPrint(jsch))
                throw HostKeyConfirmationRequired(challenge)
            }
            throw e
        }
        val ch = (s.openChannel("sftp") as ChannelSftp)
        ch.connect(15_000)
        session = s
        channel = ch
        true
    }

    suspend fun list(path: String): List<RemoteEntry> = withContext(Dispatchers.IO) {
        val ch = requireChannel()
        ch.ls(path).filterIsInstance<ChannelSftp.LsEntry>()
            .filter { it.filename != "." && it.filename != ".." }
            .map { e ->
                val child = if (path == "/") "/${e.filename}" else "${path.trimEnd('/')}/${e.filename}"
                RemoteEntry(e.filename, child, e.attrs.isDir, e.attrs.size, e.attrs.mTime.toLong())
            }.sortedWith(compareByDescending<RemoteEntry> { it.directory }.thenBy { it.name.lowercase() })
    }

    suspend fun download(
        remotePath: String,
        output: java.io.OutputStream,
        onProgress: (transferred: Long, total: Long) -> Unit = { _, _ -> },
        control: TransferControl = TransferControl()
    ) = withContext(Dispatchers.IO) {
        require(remotePath.isNotBlank()) { "Remote file path is required" }
        try {
            requireChannel().get(remotePath, output, progressMonitor(onProgress, control))
            if (control.isCancelled()) throw CancellationException("Download cancelled")
        } catch (e: Exception) {
            if (control.isCancelled()) throw CancellationException("Download cancelled")
            throw e
        }
    }

    suspend fun rename(from: String, to: String) = withContext(Dispatchers.IO) {
        require(from.isNotBlank() && to.isNotBlank() && from != to) { "Choose a different destination name" }
        requireChannel().rename(from, to)
    }

    suspend fun delete(path: String, directory: Boolean) = withContext(Dispatchers.IO) {
        deleteRecursively(requireChannel(), path, directory)
    }

    private fun deleteRecursively(ch: ChannelSftp, path: String, directory: Boolean) {
        if (directory) {
            ch.ls(path).filterIsInstance<ChannelSftp.LsEntry>()
                .filter { it.filename != "." && it.filename != ".." }
                .forEach { entry ->
                    val child = if (path == "/") "/${entry.filename}" else "${path.trimEnd('/')}/${entry.filename}"
                    deleteRecursively(ch, child, entry.attrs.isDir)
                }
            ch.rmdir(path)
        } else ch.rm(path)
    }

    suspend fun createDirectory(path: String) = withContext(Dispatchers.IO) {
        require(path.isNotBlank()) { "Folder name is required" }
        requireChannel().mkdir(path)
    }

    suspend fun copy(source: String, destination: String) = withContext(Dispatchers.IO) {
        require(source.isNotBlank() && destination.isNotBlank() && source != destination) { "Invalid copy destination" }
        require(!destination.startsWith(source.trimEnd('/') + "/")) { "Cannot copy a folder into itself" }
        val ch = requireChannel()
        copyRecursively(ch, source, destination)
    }

    private fun copyRecursively(ch: ChannelSftp, source: String, destination: String) {
        val attrs = ch.lstat(source)
        try { ch.lstat(destination); throw IllegalStateException("Destination already exists: $destination") }
        catch (missing: com.jcraft.jsch.SftpException) { if (missing.id != ChannelSftp.SSH_FX_NO_SUCH_FILE) throw missing }
        if (attrs.isDir) {
            ch.mkdir(destination)
            ch.ls(source).filterIsInstance<ChannelSftp.LsEntry>()
                .filter { it.filename != "." && it.filename != ".." }
                .forEach { entry ->
                    val from = if (source == "/") "/${entry.filename}" else "${source.trimEnd('/')}/${entry.filename}"
                    val to = "${destination.trimEnd('/')}/${entry.filename}"
                    copyRecursively(ch, from, to)
                }
        } else ch.get(source).use { input -> ch.put(input, destination) }
    }

    fun isConnected(): Boolean = session?.isConnected == true && channel?.isConnected == true

    suspend fun reconnectIfNeeded(config: SftpConfig) {
        if (!isConnected()) connect(config)
    }

    suspend fun readPreviewBytes(remotePath: String, maxBytes: Int = PreviewPolicy.maxPreviewBytes): ByteArray = withContext(Dispatchers.IO) {
        require(maxBytes in 1..PreviewPolicy.maxPreviewBytes) { "Preview byte limit is invalid" }
        val input = requireChannel().get(remotePath)
        input.use { stream ->
            val output = ByteArrayOutputStream(minOf(maxBytes, 64 * 1024))
            val buffer = ByteArray(32 * 1024)
            var remaining = maxBytes
            while (remaining > 0) {
                val count = stream.read(buffer, 0, minOf(buffer.size, remaining))
                if (count < 0) break
                output.write(buffer, 0, count)
                remaining -= count
            }
            output.toByteArray()
        }
    }

    suspend fun upload(
        input: InputStream,
        remotePath: String,
        onProgress: (transferred: Long, total: Long) -> Unit = { _, _ -> },
        control: TransferControl = TransferControl()
    ) = withContext(Dispatchers.IO) {
        require(remotePath.isNotBlank()) { "Remote destination path is required" }
        val ch = requireChannel()
        val temporaryPath = "${remotePath}.momken-${UUID.randomUUID()}.part"
        try {
            ch.put(input, temporaryPath, progressMonitor(onProgress, control))
            if (control.isCancelled()) throw CancellationException("Upload cancelled")
            ch.rename(temporaryPath, remotePath)
        } catch (e: Exception) {
            try { ch.rm(temporaryPath) } catch (_: Exception) { }
            if (control.isCancelled()) throw CancellationException("Upload cancelled")
            throw e
        }
    }

    private fun progressMonitor(onProgress: (Long, Long) -> Unit, control: TransferControl) = object : SftpProgressMonitor {
        private var transferred = 0L
        private var total = 0L
        override fun init(op: Int, source: String?, destination: String?, max: Long) {
            transferred = 0L
            total = max.coerceAtLeast(0L)
            onProgress(transferred, total)
        }
        override fun count(count: Long): Boolean {
            transferred += count
            onProgress(transferred, total)
            return !control.isCancelled()
        }
        override fun end() { onProgress(transferred, total) }
    }

    suspend fun disconnect() = withContext(Dispatchers.IO) { disconnectInternal() }
    private fun requireChannel(): ChannelSftp = channel?.takeIf { it.isConnected } ?: error("Not connected to an SFTP server")
    private fun disconnectInternal() {
        try { channel?.disconnect() } catch (_: Exception) {}
        try { session?.disconnect() } catch (_: Exception) {}
        channel = null; session = null
    }
}
