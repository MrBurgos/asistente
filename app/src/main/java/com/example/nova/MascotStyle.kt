package com.example.nova

import android.content.Context
import android.util.Base64
import org.json.JSONObject

enum class EarShape(val label: String) { ROUND("Redondas"), CAT("Gato"), NONE("Ninguna") }
enum class EyeStyle(val label: String) { DOTS("Puntos"), OVAL("Ovalados"), BIG("Grandes") }
enum class Accessory(val label: String) {
    NONE("Ninguno"), BEANIE("Gorro"), GLASSES("Lentes"), BOW("Moño"), CROWN("Corona")
}

/** Apariencia de la mascota. Todo se dibuja por código, sin imágenes. */
data class MascotStyle(
    val body: Int = 0xFF7C5CFF.toInt(),
    val ear: Int = 0xFF6A4DFF.toInt(),
    val screen: Int = 0xFFEDE8FF.toInt(),
    val accent: Int = 0xFFFF6B9A.toInt(),
    val ears: EarShape = EarShape.ROUND,
    val eyes: EyeStyle = EyeStyle.DOTS,
    val accessory: Accessory = Accessory.NONE,
    val size: Int = 88
) {
    fun toJson(): JSONObject = JSONObject()
        .put("body", body).put("ear", ear).put("screen", screen).put("accent", accent)
        .put("ears", ears.ordinal).put("eyes", eyes.ordinal).put("acc", accessory.ordinal)
        .put("size", size)

    /** Código de texto para compartir el look con otra persona. */
    fun toCode(): String =
        "PA1:" + Base64.encodeToString(toJson().toString().toByteArray(), Base64.URL_SAFE or Base64.NO_WRAP)

    companion object {
        const val MAX_LOOKS = 20

        /** Valida todo: un código ajeno nunca puede producir valores fuera de rango. */
        fun fromJson(j: JSONObject): MascotStyle {
            val d = MascotStyle()
            val opaque = 0xFF000000.toInt()
            return MascotStyle(
                body = j.optInt("body", d.body) or opaque,
                ear = j.optInt("ear", d.ear) or opaque,
                screen = j.optInt("screen", d.screen) or opaque,
                accent = j.optInt("accent", d.accent) or opaque,
                ears = EarShape.values().getOrElse(j.optInt("ears", -1)) { d.ears },
                eyes = EyeStyle.values().getOrElse(j.optInt("eyes", -1)) { d.eyes },
                accessory = Accessory.values().getOrElse(j.optInt("acc", -1)) { d.accessory },
                size = j.optInt("size", d.size).coerceIn(56, 128)
            )
        }

        fun fromCode(code: String): MascotStyle? = try {
            val c = code.trim()
            if (!c.startsWith("PA1:") || c.length > 2000) null
            else fromJson(JSONObject(String(Base64.decode(c.removePrefix("PA1:"), Base64.URL_SAFE))))
        } catch (e: Exception) { null }

        fun load(ctx: Context): MascotStyle = try {
            fromJson(JSONObject(Config.prefs(ctx).getString("look", "") ?: ""))
        } catch (e: Exception) { MascotStyle() }

        fun save(ctx: Context, s: MascotStyle) {
            Config.prefs(ctx).edit().putString("look", s.toJson().toString()).apply()
        }

        // ---- looks guardados con nombre ----
        fun looks(ctx: Context): JSONObject = try {
            JSONObject(Config.prefs(ctx).getString("looks", "{}") ?: "{}")
        } catch (e: Exception) { JSONObject() }

        /** Devuelve false si ya hay demasiados looks. */
        fun putLook(ctx: Context, name: String, s: MascotStyle): Boolean {
            val o = looks(ctx)
            val n = name.trim().take(24).ifEmpty { "Look" }
            if (!o.has(n) && o.length() >= MAX_LOOKS) return false
            o.put(n, s.toCode())
            Config.prefs(ctx).edit().putString("looks", o.toString()).apply()
            return true
        }

        fun deleteLook(ctx: Context, name: String) {
            val o = looks(ctx); o.remove(name)
            Config.prefs(ctx).edit().putString("looks", o.toString()).apply()
        }
    }
}
