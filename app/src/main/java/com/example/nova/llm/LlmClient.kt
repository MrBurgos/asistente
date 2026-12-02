package com.example.nova.llm

import com.example.nova.LlmConfig
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

class LlmException(val kind: Kind, message: String) : Exception(message) {
    enum class Kind { AUTH, RATE, MODEL, NET, OTHER }
}

/**
 * Cliente de cualquier API compatible con OpenAI (/chat/completions).
 * Una petición a la vez (respeta los límites del plan gratuito) y reintenta si hay límite de ritmo.
 */
object LlmClient {
    private class Resp(val code: Int, val body: String, val retryAfter: Int)

    @Synchronized
    fun chat(cfg: LlmConfig, messages: JSONArray, json: Boolean = true): String {
        var useJson = json
        for (attempt in 1..3) {
            val r = post(cfg, messages, useJson)
            if (r.code in 200..299) return extract(r.body)
            if (r.code == 400 && useJson && formatError(r.body)) { useJson = false; continue }
            if (r.code == 429 && attempt < 3) {
                val secs = (if (r.retryAfter > 0) r.retryAfter else 5).coerceAtMost(20)
                try { Thread.sleep(secs * 1000L) } catch (e: InterruptedException) {}
                continue
            }
            throw failure(cfg, r)
        }
        throw LlmException(LlmException.Kind.OTHER, "El proveedor no respondió. Inténtalo de nuevo.")
    }

    private fun post(cfg: LlmConfig, messages: JSONArray, json: Boolean): Resp {
        try {
            val conn = URL(cfg.base.trimEnd('/') + "/chat/completions").openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.connectTimeout = 20000
            conn.readTimeout = 90000
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("Authorization", "Bearer " + cfg.key)
            val body = JSONObject().put("model", cfg.model).put("messages", messages)
            if (json) body.put("response_format", JSONObject().put("type", "json_object"))
            conn.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
            val ra = conn.getHeaderField("Retry-After")?.toIntOrNull() ?: 0
            conn.disconnect()
            return Resp(code, text, ra)
        } catch (e: IOException) {
            throw LlmException(LlmException.Kind.NET, "No pude conectar con el servidor de IA. ¿Hay internet?")
        }
    }

    private fun extract(body: String): String {
        try {
            val m = JSONObject(body).getJSONArray("choices").getJSONObject(0).getJSONObject("message")
            val c = if (m.isNull("content")) "" else m.getString("content")
            if (c.isNotBlank()) return c
        } catch (e: Exception) {}
        throw LlmException(LlmException.Kind.OTHER, "El modelo no devolvió texto. Prueba con otro modelo.")
    }

    private fun formatError(body: String) =
        body.contains("response_format", true) || body.contains("json_object", true) || body.contains("json mode", true)

    private fun failure(cfg: LlmConfig, r: Resp): LlmException {
        val detail = try { JSONObject(r.body).optJSONObject("error")?.optString("message") ?: "" } catch (e: Exception) { "" }
        return when {
            r.code == 401 || r.code == 403 ->
                LlmException(LlmException.Kind.AUTH, "La clave de API no es válida o no tiene permiso.")
            r.code == 404 || (r.code == 400 && detail.contains("model", true)) ->
                LlmException(LlmException.Kind.MODEL, "El modelo «${cfg.model}» no existe o no está disponible. Revisa su nombre en Cerebro.")
            r.code == 429 ->
                LlmException(LlmException.Kind.RATE, "Llegaste al límite del proveedor. Espera un momento y reintenta.")
            r.code >= 500 ->
                LlmException(LlmException.Kind.OTHER, "El proveedor tuvo un fallo (${r.code}). Reintenta en un rato.")
            else ->
                LlmException(LlmException.Kind.OTHER, "Error ${r.code}: " + detail.take(160))
        }
    }
}
