package com.github.jvsena42.loopky.data.pubky

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import kotlinx.serialization.encodeToString
import com.github.jvsena42.loopky.domain.model.Session
import com.github.jvsena42.loopky.domain.model.PubkyIdentity
import com.github.jvsena42.loopky.domain.model.Capability

// Internal record namespace only. Not an online account, key, or credential.
const val PRIVATE_OWNER = "yyyyyyyyyyyyyyyyyyyyyyyyyyyyyyyyyyyyyyyyyyyyyyyyyyyy"
fun privateSession() = Session(PubkyIdentity(PRIVATE_OWNER, "Private library", null, null),
    "local-only", listOf(Capability("/pub/loopky/:rw")), "local-only")

/** Reuses the upstream record schema without ever opening a network connection. */
class PrivateRecordStore(private val directory: File) : PubkyClient {
    private val root = directory.canonicalFile
    private val prefix = "pubky://$PRIVATE_OWNER/"
    private val lock = Any()
    private val rollback = File(root.parentFile, root.name + ".sync-rollback")
    init {
        // Recover the old library if power was lost between the two directory renames.
        if (!root.exists() && rollback.isDirectory) {
            Files.move(rollback.toPath(), root.toPath(), StandardCopyOption.ATOMIC_MOVE)
        }
    }

    /** Synchronize while the library is idle; caller flushes reviews and invalidates caches. */
    suspend fun syncWithLaptop(address: String, pairingKey: String) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val key = Base64.getUrlDecoder().decode(pairingKey)
            require(key.size == 32) { "Pairing key must be the 32-byte key shown on the laptop" }
            val baselineFile = File(root.parentFile, "flashcard-sync-" +
                MessageDigest.getInstance("SHA-256").digest(key).joinToString("") { "%02x".format(it) } + ".json")
            val baseline = if (baselineFile.isFile) Json.parseToJsonElement(baselineFile.readText()).jsonObject
                else buildJsonObject {}
            val snapshot = buildJsonArray {
                var size = 0L
                if (root.isDirectory) root.walkTopDown().filter {
                    it.isFile && !it.name.startsWith(".private-")
                }.forEach { f ->
                    size += f.length()
                    require(size <= 24L * 1024 * 1024) { "Library too large for this experimental sync; use ZIP backup" }
                    val relative = f.relativeTo(root).invariantSeparatorsPath
                    path(prefix + relative)
                    add(buildJsonArray { add(relative); add(Base64.getEncoder().encodeToString(f.readBytes())) })
                }
            }
            val response = LanSyncTransport.exchange(address, key, baseline, snapshot)
            response["conflicts"]?.let { conflict ->
                error("Sync conflict. Neither copy was replaced. Back up both devices. " +
                    conflict.jsonArray.take(3).joinToString { it.jsonPrimitive.content })
            }
            response["error"]?.let { error(it.jsonPrimitive.content) }
            val records = response.getValue("records").jsonArray
            val newBase = response.getValue("base").jsonObject
            val localBase = snapshot.associate { element ->
                val pair = element.jsonArray
                pair[0].jsonPrimitive.content to MessageDigest.getInstance("SHA-256")
                    .digest(Base64.getDecoder().decode(pair[1].jsonPrimitive.content))
                    .joinToString("") { "%02x".format(it) }
            }
            val changed = localBase != newBase.mapValues { it.value.jsonPrimitive.content }
            val stage = Files.createTempDirectory(root.parentFile!!.toPath(), "private-sync-").toFile()
            try {
                var total = 0L
                val received = mutableSetOf<String>()
                records.forEach { element ->
                    val pair = element.jsonArray
                    require(pair.size == 2)
                    val relative = pair[0].jsonPrimitive.content
                    path(prefix + relative)
                    require(relative.startsWith("pub/loopky/") && !relative.split('/').any { it.startsWith(".private-") })
                    require(received.add(relative)) { "Duplicate sync record" }
                    val data = Base64.getDecoder().decode(pair[1].jsonPrimitive.content)
                    total += data.size
                    require(total <= 24L * 1024 * 1024)
                    val digest = MessageDigest.getInstance("SHA-256").digest(data).joinToString("") { "%02x".format(it) }
                    require(newBase[relative]?.jsonPrimitive?.content == digest) { "Sync integrity check failed" }
                    val f = File(stage, relative).canonicalFile
                    require(f.toPath().startsWith(stage.toPath()))
                    f.parentFile!!.mkdirs()
                    f.outputStream().use { it.write(data); it.fd.sync() }
                }
                require(received == newBase.keys)
                if (changed) {
                if (rollback.exists()) check(rollback.deleteRecursively())
                if (root.exists()) Files.move(root.toPath(), rollback.toPath(), StandardCopyOption.ATOMIC_MOVE)
                try {
                    Files.move(stage.toPath(), root.toPath(), StandardCopyOption.ATOMIC_MOVE)
                } catch (e: Exception) {
                    if (!root.exists() && rollback.exists()) Files.move(rollback.toPath(), root.toPath(), StandardCopyOption.ATOMIC_MOVE)
                    throw e
                }
                }
                // Store the baseline only after the new tree is installed. An interrupted sync can
                // safely report a conflict on retry; it cannot claim a newer baseline than the data.
                val temp = File.createTempFile("sync-base-", ".tmp", root.parentFile)
                try {
                    temp.outputStream().use { it.write(newBase.toString().encodeToByteArray()); it.fd.sync() }
                    Files.move(temp.toPath(), baselineFile.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
                } catch (_: Exception) {
                    // Data is already installed; require restart. Old baseline remains conservative.
                } finally { temp.delete() }
            } finally { stage.deleteRecursively() }
            changed
        }
    }
    private fun blocked() = Result.failure<String>(UnsupportedOperationException("Online functionality disabled"))
    private fun path(url: String): File {
        require(url.startsWith(prefix)) { "Only local records are supported" }
        val relative = url.removePrefix(prefix).trimEnd('/')
        require(relative == "pub/loopky" || relative.startsWith("pub/loopky/")) { "Outside local library" }
        require(relative.split('/').all { it.matches(Regex("[A-Za-z0-9_.-]+")) && it != "." && it != ".." })
        val file = File(root, relative).canonicalFile
        require(file.toPath().startsWith(root.toPath()))
        return file
    }
    private suspend fun action(body: () -> String): Result<String> = withContext(Dispatchers.IO) {
        runCatching { synchronized(lock) { body() } }
    }
    private fun read(url: String): ByteArray {
        val file = path(url)
        if (!file.isFile) throw PubkyError("404 Not Found")
        return file.readBytes()
    }
    private fun write(url: String, bytes: ByteArray): String {
        val file = path(url)
        check(file.parentFile!!.mkdirs() || file.parentFile!!.isDirectory)
        val temp = File.createTempFile(".private-", ".tmp", file.parentFile)
        try {
            temp.outputStream().use { it.write(bytes); it.fd.sync() }
            Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } finally { temp.delete() }
        return ""
    }
    override suspend fun get(url: String) = action {
        if (!url.startsWith(prefix + "pub/loopky/")) throw PubkyError("404 Not Found")
        read(url).decodeToString()
    }
    override suspend fun getBytes(url: String) = action { Base64.getEncoder().encodeToString(read(url)) }
    override suspend fun put(url: String, content: String, secretKey: String) = action { write(url, content.encodeToByteArray()) }
    override suspend fun putBytes(url: String, content: ByteArray, secretKey: String) = action { write(url, content) }
    override suspend fun putWithSession(url: String, content: String, sessionSecret: String) = put(url, content, sessionSecret)
    override suspend fun putBytesWithSession(url: String, content: ByteArray, sessionSecret: String) = putBytes(url, content, sessionSecret)
    override suspend fun getWithSession(url: String, sessionSecret: String) = get(url)
    override suspend fun deleteFile(url: String, secretKey: String) = action {
        val file = path(url)
        if (file.isFile) check(file.delete()) else if (file.exists()) error("Not a record")
        var parent = file.parentFile
        while (parent != null && parent != root && parent.list()?.isEmpty() == true) {
            if (!parent.delete()) break
            parent = parent.parentFile
        }
        ""
    }
    override suspend fun deleteWithSession(url: String, sessionSecret: String) = deleteFile(url, sessionSecret)
    override suspend fun list(url: String, cursor: String?, reverse: Boolean?, limit: UShort?, shallow: Boolean?) = action {
        if (!url.startsWith(prefix + "pub/loopky/")) return@action "[]"
        val dir = path(url)
        val entries = if (!dir.isDirectory) emptyList() else if (shallow == true) {
            dir.listFiles().orEmpty().filterNot { it.name.startsWith(".private-") }.map {
                prefix + it.relativeTo(root).invariantSeparatorsPath + if (it.isDirectory) "/" else ""
            }
        } else {
            dir.walkTopDown().filter { it.isFile && !it.name.startsWith(".private-") }.map {
                prefix + it.relativeTo(root).invariantSeparatorsPath
            }.toList()
        }
        val sorted = if (reverse == true) entries.sortedDescending() else entries.sorted()
        Json.encodeToString(sorted.filter { cursor == null || if (reverse == true) it < cursor else it > cursor }
            .take(limit?.toInt() ?: 100))
    }
    override suspend fun listWithSession(url: String, sessionSecret: String, cursor: String?, limit: UShort?) =
        list(url, cursor, null, limit, null)
    override fun createTagId(uri: String, label: String) = Result.success(MessageDigest.getInstance("SHA-256")
        .digest("$uri:$label".encodeToByteArray()).take(16).joinToString("") { "%02x".format(it) })
    suspend fun exportBackup(output: java.io.OutputStream) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            java.util.zip.ZipOutputStream(output).use { zip ->
                zip.putNextEntry(java.util.zip.ZipEntry("loopky-private-v1"))
                zip.write("private-library".encodeToByteArray())
                zip.closeEntry()
                if (root.isDirectory) root.walkTopDown()
                    .filter { it.isFile && !it.name.startsWith(".private-") }
                    .forEach { file ->
                        zip.putNextEntry(java.util.zip.ZipEntry(file.relativeTo(root).invariantSeparatorsPath))
                        file.inputStream().use { it.copyTo(zip) }
                        zip.closeEntry()
                    }
            }
        }
    }

    suspend fun restoreBackup(input: java.io.InputStream) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            check(!File(root, "pub/loopky/decks").exists() || File(root, "pub/loopky/decks").walkTopDown().none { it.isFile }) {
                "Restore requires an empty private library; your existing decks were not changed."
            }
            val parent = root.parentFile!!
            parent.mkdirs()
            val stage = Files.createTempDirectory(parent.toPath(), "private-restore-").toFile()
            try {
                var marker = false
                var total = 0L
                var count = 0
                java.util.zip.ZipInputStream(input).use { zip ->
                    while (true) {
                        val entry = zip.nextEntry ?: break
                        check(++count <= 100_000 && !entry.isDirectory)
                        if (entry.name == "loopky-private-v1") {
                            val expected = "private-library".encodeToByteArray()
                            check(!marker && expected.all { zip.read() == (it.toInt() and 255) } && zip.read() == -1)
                            marker = true
                        } else {
                            val name = entry.name
                            check(name.startsWith("pub/loopky/") && name.split('/').all {
                                it.matches(Regex("[A-Za-z0-9_.-]+")) && it != "." && it != ".." && !it.startsWith(".private-")
                            }) { "Invalid backup entry" }
                            val target = File(stage, name).canonicalFile
                            check(target.toPath().startsWith(stage.toPath()) && !target.exists())
                            target.parentFile!!.mkdirs()
                            target.outputStream().use { out ->
                                val buffer = ByteArray(64 * 1024)
                                while (true) {
                                    val n = zip.read(buffer)
                                    if (n < 0) break
                                    total += n
                                    check(total <= 2L * 1024 * 1024 * 1024) { "Backup exceeds 2 GB" }
                                    out.write(buffer, 0, n)
                                }
                                out.fd.sync()
                            }
                        }
                        zip.closeEntry()
                    }
                }
                check(marker) { "Not a Loopky Private backup" }
                if (root.exists()) check(root.deleteRecursively())
                Files.move(stage.toPath(), root.toPath(), StandardCopyOption.ATOMIC_MOVE)
            } finally { stage.deleteRecursively() }
        }
    }

    override fun generateSecretKey(): Result<String> = blocked()
    override fun getPublicKeyFromSecretKey(secretKey: String): Result<String> = blocked()
    override fun generateMnemonicPhrase(): Result<String> = blocked()
    override fun generateMnemonicPhraseAndKeypair(): Result<String> = blocked()
    override fun mnemonicPhraseToKeypair(mnemonicPhrase: String): Result<String> = blocked()
    override fun validateMnemonicPhrase(mnemonicPhrase: String): Result<String> = blocked()
    override fun createRecoveryFile(secretKey: String, passphrase: String): Result<String> = blocked()
    override fun decryptRecoveryFile(recoveryFile: String, passphrase: String): Result<String> = blocked()
    override suspend fun signUp(
        secretKey: String,
        homeserver: String,
        signupToken: String?,
    ): Result<String> = blocked()
    override suspend fun getSignupToken(homeserverPubky: String, adminPassword: String): Result<String> = blocked()
    override suspend fun signIn(secretKey: String): Result<String> = blocked()
    override suspend fun signOut(sessionSecret: String): Result<String> = blocked()
    override suspend fun revalidateSession(sessionSecret: String): Result<String> = blocked()
    override suspend fun startAuthFlow(capabilities: String): Result<String> = blocked()
    override suspend fun awaitAuthApproval(): Result<String> = blocked()
    override fun parseAuthUrl(url: String): Result<String> = blocked()
    override suspend fun auth(url: String, secretKey: String): Result<String> = blocked()
    override suspend fun listGrants(sessionSecret: String): Result<String> = blocked()
    override suspend fun revokeGrant(sessionSecret: String, grantId: String): Result<String> = blocked()
    override suspend fun publish(
        recordName: String,
        recordContent: String,
        secretKey: String,
    ): Result<String> = blocked()
    override suspend fun publishHttps(
        recordName: String,
        target: String,
        secretKey: String,
    ): Result<String> = blocked()
    override suspend fun republishHomeserver(secretKey: String, homeserver: String): Result<String> = blocked()
    override suspend fun resolve(publicKey: String): Result<String> = blocked()
    override suspend fun resolveHttps(publicKey: String): Result<String> = blocked()
    override suspend fun getHomeserver(pubky: String): Result<String> = blocked()
    override fun switchNetwork(useTestnet: Boolean): Result<String> = blocked()
}
