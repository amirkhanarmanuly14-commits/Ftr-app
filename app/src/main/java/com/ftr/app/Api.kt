package com.ftr.app

import android.content.Context
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

const val OR_URL = "https://openrouter.ai/api/v1/chat/completions"

val MODELS = listOf(
    "openrouter/free",
    "meta-llama/llama-3.3-70b-instruct:free",
    "mistralai/mistral-7b-instruct:free",
    "google/gemma-3-27b-it:free",
    "deepseek/deepseek-chat-v3-0324:free"
)

data class Cfg(
    var key: String = "",
    var writer: String = "openrouter/free",
    var critic: String = "openrouter/free",
    var verifier: String = "openrouter/free",
    var review: Boolean = true,
    var tries: Int = 3
)

fun load(c: Context): Cfg {
    val p = c.getSharedPreferences("ftr", Context.MODE_PRIVATE)
    var k = p.getString("orKey", "") ?: ""
    if (k.isBlank()) k = p.getString("writerKey", p.getString("ghToken", "")) ?: ""
    return Cfg(
        k,
        p.getString("writer", "openrouter/free") ?: "openrouter/free",
        p.getString("critic", "openrouter/free") ?: "openrouter/free",
        p.getString("verifier", "openrouter/free") ?: "openrouter/free",
        p.getBoolean("review", true),
        p.getInt("tries", 3)
    )
}

fun save(c: Context, f: Cfg) {
    c.getSharedPreferences("ftr", Context.MODE_PRIVATE).edit()
        .putString("orKey", f.key)
        .putString("writer", f.writer)
        .putString("critic", f.critic)
        .putString("verifier", f.verifier)
        .putBoolean("review", f.review)
        .putInt("tries", f.tries)
        .apply()
}

object Net {
    private val cl = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .callTimeout(190, TimeUnit.SECONDS)
        .build()
    private val mt = "application/json; charset=utf-8".toMediaType()

    fun ask(model: String, key: String, sys: String, user: String): String {
        val body = JSONObject().put("model", model)
            .put("messages", JSONArray()
                .put(JSONObject().put("role", "system").put("content", sys))
                .put(JSONObject().put("role", "user").put("content", user)))
            .put("temperature", 0.2)
            .put("max_tokens", 4096)
            .toString()
        val rq = Request.Builder().url(OR_URL)
            .header("Authorization", "Bearer $key")
            .post(body.toRequestBody(mt))
            .build()
        cl.newCall(rq).execute().use { r ->
            val t = r.body?.string() ?: ""
            if (!r.isSuccessful) throw Exception(err(r.code, t))
            return JSONObject(t).optJSONArray("choices")?.optJSONObject(0)
                ?.optJSONObject("message")?.optString("content") ?: ""
        }
    }

    private fun err(code: Int, b: String): String {
        val d = try {
            JSONObject(b).optJSONObject("error")?.optString("message") ?: b.take(200)
        } catch (e: Exception) { b.take(200) }
        return when (code) {
            401, 403 -> "Ключ OpenRouter API не принят ($code). Проверь ключ. $d"
            402 -> "Модель платная (402). Выбери модель с :free. $d"
            404 -> "Модель не найдена (404). Выбери другую. $d"
            429 -> "Лимит на сегодня исчерпан (429). Бесплатно около 50 запросов в сутки. $d"
            else -> "HTTP $code · $d"
        }
    }
}
