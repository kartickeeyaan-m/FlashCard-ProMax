package com.github.jvsena42.loopky.data.pubky

import java.net.HttpURLConnection
import java.net.Proxy
import java.net.URL
import java.security.SecureRandom
import java.util.Base64
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.serialization.json.*

/** Only explicitly paired, numeric private IPv4 addresses. HTTP carries authenticated ciphertext,
 * never the key or vocabulary in plaintext. Not a cloud client. */
internal object LanSyncTransport {
    private val random = SecureRandom()
    private const val LIMIT = 48 * 1024 * 1024
    private fun endpoint(address: String): URL {
        val m = Regex("""([0-9]{1,3})\.([0-9]{1,3})\.([0-9]{1,3})\.([0-9]{1,3}):([0-9]{1,5})""").matchEntire(address.trim())
            ?: error("Use the laptop's private IPv4 address and port, e.g. 192.168.1.20:8766")
        val (a,b,c,d,port) = m.destructured.toList().map { it.toInt() }
        require(listOf(a,b,c,d).all { it in 0..255 } && port in 1024..65535)
        require(a == 10 || (a == 172 && b in 16..31) || (a == 192 && b == 168) || (a == 169 && b == 254)) {
            "Only private Wi-Fi addresses are supported"
        }
        return URL("http://$a.$b.$c.$d:$port/sync/v1")
    }
    private fun cipher(mode: Int, key: ByteArray, iv: ByteArray, direction: String): Cipher =
        Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
            updateAAD("FlashCard-ProMax-sync-v1:$direction".encodeToByteArray())
        }
    fun exchange(address: String, key: ByteArray, base: JsonObject, records: JsonArray): JsonObject {
        val requestId = UUID.randomUUID().toString()
        val iv = ByteArray(12).also(random::nextBytes)
        val payload = buildJsonObject { put("version", 1); put("maxBytes", LIMIT); put("requestId", requestId); put("base", base); put("records", records) }
        val data = cipher(Cipher.ENCRYPT_MODE, key, iv, "request").doFinal(payload.toString().encodeToByteArray())
        val envelope = buildJsonObject { put("iv", Base64.getEncoder().encodeToString(iv)); put("data", Base64.getEncoder().encodeToString(data)) }
        val request = envelope.toString().encodeToByteArray()
        require(request.size <= LIMIT) { "Sync snapshot too large" }
        val connection = endpoint(address).openConnection(Proxy.NO_PROXY) as HttpURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 3000
            connection.readTimeout = 15000
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setFixedLengthStreamingMode(request.size)
            connection.outputStream.use { it.write(request) }
            require(connection.responseCode == 200) { "Laptop connection or pairing key rejected" }
            val result = connection.inputStream.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    require(out.size() + n <= LIMIT) { "Laptop response too large" }
                    out.write(buffer, 0, n)
                }
                Json.parseToJsonElement(out.toString("UTF-8")).jsonObject
            }
            val responseIv = Base64.getDecoder().decode(result.getValue("iv").jsonPrimitive.content)
            require(responseIv.size == 12)
            val decoded = cipher(Cipher.DECRYPT_MODE, key, responseIv, "response")
                .doFinal(Base64.getDecoder().decode(result.getValue("data").jsonPrimitive.content))
            return Json.parseToJsonElement(decoded.decodeToString()).jsonObject.also {
                require(it["requestId"]?.jsonPrimitive?.content == requestId) { "Sync response does not match request" }
            }
        } finally { connection.disconnect() }
    }
}
