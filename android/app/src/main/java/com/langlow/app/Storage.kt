package com.langlow.app

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.preferences by preferencesDataStore(name = "glow")

object Storage {
    private const val ALIAS = "glow.setup.v1"
    private val config = stringPreferencesKey("setup")
    private val appearance = stringPreferencesKey("theme")

    @Synchronized
    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build())
            generateKey()
        }
    }

    suspend fun load(context: Context): Setup? = withContext(Dispatchers.IO) {
        val value = context.preferences.data.first()[config] ?: return@withContext null
        val bytes = Base64.decode(value, Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes.copyOf(12)))
        val plain = cipher.doFinal(bytes, 12, bytes.size - 12).decodeToString()
        // Retain both sets of settings locally for switching without retyping keys.
        val fields = com.google.gson.JsonParser.parseString(plain).asJsonObject
        Setup(
            fields["name"].asString, Mode.valueOf(fields["mode"].asString),
            fields["ip"].asString, fields["id"].asString, fields["key"].asString, fields["bridge"].asString
        ).also { require(it.problem() == null) }
    }

    suspend fun save(context: Context, setup: Setup) = withContext(Dispatchers.IO) {
        require(setup.problem() == null)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val plain = com.google.gson.JsonObject().apply {
            addProperty("name", setup.name)
            addProperty("mode", setup.mode.name)
            addProperty("ip", setup.ip)
            addProperty("id", setup.id)
            addProperty("key", setup.key)
            addProperty("bridge", setup.bridge)
        }
        val bytes = cipher.iv + cipher.doFinal(plain.toString().toByteArray())
        context.preferences.edit { it[config] = Base64.encodeToString(bytes, Base64.NO_WRAP) }
        Unit
    }

    suspend fun theme(context: Context): Theme {
        val saved = context.preferences.data.first()[appearance]
        return Theme.entries.firstOrNull { it.name == saved } ?: Theme.MIDNIGHT
    }

    suspend fun setTheme(context: Context, theme: Theme) {
        context.preferences.edit { it[appearance] = theme.name }
    }
}
