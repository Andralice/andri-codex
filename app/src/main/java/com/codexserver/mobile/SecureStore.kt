package com.codexserver.mobile

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

class SecureStore(context: Context, namespace: String = "legacy") {
    private val prefs = EncryptedSharedPreferences.create(
        context,
        "codex-server-secrets-${namespace.filter { it.isLetterOrDigit() || it in "._-" }.take(80).ifBlank { "legacy" }}",
        MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    fun get(name: String): String = prefs.getString(name, "").orEmpty()

    fun put(name: String, value: String) {
        prefs.edit().putString(name, value).apply()
    }

    fun remove(name: String) {
        prefs.edit().remove(name).apply()
    }

    fun clear() {
        prefs.edit().clear().apply()
    }
}
