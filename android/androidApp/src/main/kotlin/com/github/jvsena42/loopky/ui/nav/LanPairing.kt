package com.github.jvsena42.loopky.ui.nav

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Keep the pairing secret encrypted with a device-local, non-exportable Android Keystore key. */
internal class LanPairing(context: Context) {
    private val prefs = context.getSharedPreferences("private_lan_pair", Context.MODE_PRIVATE)
    private val alias = "flashcard-lan-pair-v1"
    private fun secret(): SecretKey {
        val keys = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        return keys.getKey(alias, null) as? SecretKey ?: KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore"
        ).apply {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
    }
    fun save(address: String, key: String) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secret())
        val encoded = Base64.getEncoder()
        check(prefs.edit().putString("address", address).putString("iv", encoded.encodeToString(cipher.iv))
            .putString("key", encoded.encodeToString(cipher.doFinal(key.encodeToByteArray()))).commit())
    }
    fun load(): Pair<String,String>? = runCatching {
        val address = prefs.getString("address", null) ?: return null
        val decoder = Base64.getDecoder()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secret(), GCMParameterSpec(128, decoder.decode(prefs.getString("iv", null))))
        address to cipher.doFinal(decoder.decode(prefs.getString("key", null))).decodeToString()
    }.getOrNull()
    fun clear() { prefs.edit().clear().apply() }
}
