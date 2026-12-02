package com.example.nova

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

data class LlmConfig(val base: String, val model: String, val key: String)

/** Ajustes del usuario, guardados cifrados en el teléfono. */
object Config {
    const val DEFAULT_PERSONA = "Cálida, curiosa y directa. Respondes corto y natural, con un toque de humor."

    fun prefs(ctx: Context): SharedPreferences = EncryptedSharedPreferences.create(
        ctx, "cfg", MasterKey.Builder(ctx).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    fun llm(ctx: Context): LlmConfig {
        val p = prefs(ctx)
        return LlmConfig(
            (p.getString("base", "https://api.groq.com/openai/v1") ?: "").trim(),
            (p.getString("model", "openai/gpt-oss-120b") ?: "").trim(),
            (p.getString("key", "") ?: "").trim()
        )
    }

    fun name(ctx: Context): String = (prefs(ctx).getString("name", "Nova") ?: "").trim().ifEmpty { "Nova" }
    fun user(ctx: Context): String = (prefs(ctx).getString("user", "") ?: "").trim()
    fun persona(ctx: Context): String = (prefs(ctx).getString("persona", "") ?: "").trim().ifEmpty { DEFAULT_PERSONA }
}
