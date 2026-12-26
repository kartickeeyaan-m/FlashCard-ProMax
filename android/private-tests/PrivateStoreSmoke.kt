package com.github.jvsena42.loopky.data.pubky

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import kotlinx.coroutines.runBlocking

fun main() = runBlocking {
    val directory = Files.createTempDirectory("loopky-private-smoke").toFile()
    try {
        val first = PrivateRecordStore(directory.resolve("library"))
        val owner = privateSession().identity.pubky
        val root = "pubky://$owner/pub/loopky/"
        val manifest = root + "decks/japanese/manifest.json"
        val cards = root + "decks/japanese/cards/0.json"
        val review = root + "srs/$owner/japanese/0.json"
        val settings = root + "settings.json"
        val other = root + "srs/$owner/other/0.json"
        val vocabulary = """[{"front":"ありがとう","back":"Thank you"}]"""
        first.putWithSession(manifest, """{"title":"Japanese"}""", "local-only").getOrThrow()
        first.putWithSession(cards, vocabulary, "local-only").getOrThrow()
        first.putWithSession(review, """{"dueAt":12345}""", "local-only").getOrThrow()
        first.putWithSession(settings, """{"listen":true}""", "local-only").getOrThrow()
        first.putWithSession(other, """{"dueAt":77777}""", "local-only").getOrThrow()
        val media = byteArrayOf(0,1,-1,42)
        first.putBytesWithSession(root+"decks/japanese/media/image.png", media, "local-only").getOrThrow()
        val reopened = PrivateRecordStore(directory.resolve("library"))
        check(reopened.get(cards).getOrThrow() == vocabulary)
        check(reopened.get(review).isSuccess)
        check(reopened.getBytes(root+"decks/japanese/media/image.png").getOrThrow() == java.util.Base64.getEncoder().encodeToString(media))
        check(reopened.list(root+"decks/", shallow=true).getOrThrow().contains("japanese/"))
        check(reopened.putWithSession("https://example.com/secret", vocabulary, "local-only").isFailure)
        check(reopened.putWithSession(root+"../escape", vocabulary, "local-only").isFailure)
        check(reopened.putWithSession("pubky://another/pub/loopky/cards/0.json", vocabulary,"local-only").isFailure)
        check(reopened.signIn("never-network").isFailure)
        reopened.deleteWithSession(review, "local-only").getOrThrow()
        val afterReset = PrivateRecordStore(directory.resolve("library"))
        check(afterReset.get(review).isFailure)
        check(afterReset.get(other).isSuccess)
        check(afterReset.get(cards).getOrThrow() == vocabulary)
        check(afterReset.get(settings).isSuccess)
        val output = ByteArrayOutputStream()
        afterReset.exportBackup(output)
        val restored = PrivateRecordStore(directory.resolve("restored"))
        restored.restoreBackup(ByteArrayInputStream(output.toByteArray()))
        check(restored.get(manifest).isSuccess)
        check(restored.get(cards).getOrThrow() == vocabulary)
        check(restored.get(settings).isSuccess)
        check(restored.get(review).isFailure)
        check(runCatching { restored.restoreBackup(ByteArrayInputStream(output.toByteArray())) }.isFailure)
        check(restored.get(cards).getOrThrow() == vocabulary)
        val invalid = java.io.ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(invalid).use { z ->
            z.putNextEntry(java.util.zip.ZipEntry("../escape")); z.write(byteArrayOf(1)); z.closeEntry()
        }
        val rejected = PrivateRecordStore(directory.resolve("rejected"))
        check(runCatching { rejected.restoreBackup(ByteArrayInputStream(invalid.toByteArray())) }.isFailure)
        check(!directory.resolve("escape").exists())
        println("PASS: persistence across store instances, UTF-8, binary media, listing, remote/path rejection, reset record isolation, backup/restore, nonempty restore rejection, malicious ZIP rejection")
    } finally { directory.deleteRecursively() }
}
