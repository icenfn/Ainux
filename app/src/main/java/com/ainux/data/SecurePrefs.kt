package com.ainux.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Secret storage (model API keys) backed by EncryptedSharedPreferences, whose master key lives in
 * the Android Keystore. Keys are never written to the Room database or to the source tree.
 */
class SecurePrefs private constructor(context: Context) {

    private val prefs: SharedPreferences = run {
        val app = context.applicationContext
        val masterKey = MasterKey.Builder(app)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            app,
            "ainux_secure",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    fun putApiKey(modelConfigId: Long, apiKey: String) {
        prefs.edit().putString(keyFor(modelConfigId), apiKey).apply()
    }

    fun apiKey(modelConfigId: Long): String = prefs.getString(keyFor(modelConfigId), "") ?: ""

    fun hasApiKey(modelConfigId: Long): Boolean = apiKey(modelConfigId).isNotBlank()

    fun removeApiKey(modelConfigId: Long) {
        prefs.edit().remove(keyFor(modelConfigId)).apply()
    }

    private fun keyFor(id: Long) = "model_api_key_$id"

    companion object {
        @Volatile
        private var instance: SecurePrefs? = null

        fun get(context: Context): SecurePrefs =
            instance ?: synchronized(this) {
                instance ?: SecurePrefs(context).also { instance = it }
            }
    }
}
