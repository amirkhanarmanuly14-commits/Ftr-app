package com.ftr.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/* ============================== ПАЛИТРА ============================== */

object P {
    val ink = Color.parseColor("#070A0F")
    val surface = Color.parseColor("#101823")
    val elevated = Color.parseColor("#17212E")
    val line = Color.parseColor("#233040")
    val text = Color.parseColor("#E9F0F7")
    val muted = Color.parseColor("#8CA1B4")
    val mint = Color.parseColor("#00E5A0")
    val violet = Color.parseColor("#A98BFF")
    val amber = Color.parseColor("#FFB020")
    val danger = Color.parseColor("#FF5F6D")
    val info = Color.parseColor("#4DA3FF")
    val userBg = Color.parseColor("#0C3A33")
    val codeBg = Color.parseColor("#0A1017")
}

fun Context.dp(v: Int): Int = (resources.displayMetrics.density * v).toInt()

fun shape(fill: Int, radius: Float, stroke: Int? = null, strokeW: Int = 0): GradientDrawable =
    GradientDrawable().apply {
        cornerRadius = radius
        setColor(fill)
        if (stroke != null && strokeW > 0) setStroke(strokeW, stroke)
    }

fun Context.label(t: String, size: Float, color: Int, bold: Boolean = false): TextView =
    TextView(this).apply {
        text = t
        textSize = size
        setTextColor(color)
        includeFontPadding = false
        if (bold) setTypeface(Typeface.DEFAULT_BOLD)
    }

fun Context.btn(
    t: String,
    fill: Int,
    fg: Int,
    stroke: Int? = null,
    size: Float = 14f,
    action: () -> Unit
): Button = Button(this).apply {
    text = t
    textSize = size
    setTextColor(fg)
    isAllCaps = false
    typeface = Typeface.DEFAULT_BOLD
    background = shape(fill, dp(12).toFloat(), stroke, if (stroke != null) dp(1) else 0)
    stateListAnimator = null
    minWidth = 0
    minHeight = 0
    minimumWidth = 0
    minimumHeight = 0
    setPadding(dp(14), dp(11), dp(14), dp(11))
    setOnClickListener { action() }
}

fun Context.chip(t: String, fg: Int, action: () -> Unit): TextView =
    TextView(this).apply {
        text = t
        textSize = 12f
        setTextColor(fg)
        background = shape(P.elevated, dp(20).toFloat(), fg, dp(1))
        setPadding(dp(12), dp(7), dp(12), dp(7))
        setOnClickListener { action() }
    }

fun Context.field(hint: String, value: String, multi: Boolean = false): EditText =
    EditText(this).apply {
        setText(value)
        this.hint = hint
        setHintTextColor(P.muted)
        setTextColor(P.text)
        textSize = 14f
        background = shape(P.ink, dp(12).toFloat(), P.line, dp(1))
        setPadding(dp(12), dp(11), dp(12), dp(11))
        inputType = if (multi)
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        else InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        if (multi) minLines = 3
    }

fun scrollSkin(sv: ScrollView) {
    sv.isScrollbarFadingEnabled = false
    sv.scrollBarSize = 4
    if (Build.VERSION.SDK_INT >= 29) {
        sv.setVerticalScrollbarThumbDrawable(shape(P.mint, 4f))
        sv.setVerticalScrollbarTrackDrawable(shape(P.line, 4f))
    }
}

/* ============================== КОНФИГ ============================== */

data class Cfg(
    var writerKey: String = "",
    var writerModel: String = "openrouter/free",
    var writerUrl: String = "https://openrouter.ai/api/v1/chat/completions",
    var criticKey: String = "",
    var criticModel: String = "openrouter/free",
    var criticUrl: String = "https://openrouter.ai/api/v1/chat/completions",
    var reviewEnabled: Boolean = true,
    var geminiKey: String = "",
    var geminiModel: String = "gemini-2.5-flash",
    var geminiUrl: String = "https://generativelanguage.googleapis.com/v1beta/models",
    var verifyEnabled: Boolean = false,
    var attempts: Int = 3,
    var maxTokens: Int = 4096,
    var temperature: Double = 0.2,
    var timeoutSec: Long = 120,
    var retries: Int = 2
) {
    fun ready() = writerKey.isNotBlank() && (!reviewEnabled || criticKey.isNotBlank())
}

private const val OR_URL = "https://openrouter.ai/api/v1/chat/completions"

fun loadCfg(c: Context): Cfg {
    val p = c.getSharedPreferences("ftr", Context.MODE_PRIVATE)
    val d = Cfg()
    fun s(k: String, def: String) = p.getString(k, def) ?: def

    var wk = s("writerKey", s("ghToken", ""))
    var ck = s("criticKey", s("qKey", ""))
    var gk = s("geminiKey", s("gKey", ""))
    var wm = s("writerModel", s("ghModel", d.writerModel))
    var cm = s("criticModel", s("qModel", d.criticModel))
    var wu = s("writerUrl", s("ghUrl", d.writerUrl))
    var cu = s("criticUrl", s("qUrl", d.criticUrl))

    if (wm.startsWith("openai/") || wm.startsWith("qwen")) wm = d.writerModel
    if (cm.startsWith("qwen")) cm = d.criticModel
    if (wu.contains("github")) wu = OR_URL
    if (cu.contains("dashscope") || cu.contains("github")) cu = OR_URL
    if (wk.startsWith("sk-or") && wu.contains("generativelanguage")) wu = OR_URL
    if (ck.startsWith("sk-or") && cu.contains("generativelanguage")) cu = OR_URL

    val verify = p.getBoolean("verifyEnabled", false) && gk.startsWith("AIza")

    return Cfg(
        wk, wm, wu, ck, cm, cu,
        p.getBoolean("reviewEnabled", true),
        gk, s("geminiModel", s("gModel", d.geminiModel)),
        s("geminiUrl", s("gUrl", d.geminiUrl)),
        verify,
        p.getInt("attempts", d.attempts),
        p.getInt("maxTokens", d.maxTokens),
        p.getFloat("temperature", d.temperature.toFloat()).toDouble(),
        p.getLong("timeout", d.timeoutSec),
        p.getInt("retries", d.retries)
    )
}

fun saveCfg(c: Context, f: Cfg) {
    c.getSharedPreferences("ftr", Context.MODE_PRIVATE).edit()
        .putString("writerKey", f.writerKey).putString("writerModel", f.writerModel)
        .putString("writerUrl", f.writerUrl)
        .putString("criticKey", f.criticKey).putString("criticModel", f.criticModel)
        .putString("criticUrl", f.criticUrl)
        .putBoolean("reviewEnabled", f.reviewEnabled)
        .putString("geminiKey", f.geminiKey).putString("geminiModel", f.geminiModel)
        .putString("geminiUrl", f.geminiUrl)
        .putBoolean("verifyEnabled", f.verifyEnabled)
        .putInt("attempts", f.attempts).putInt("maxTokens", f.maxTokens)
        .putFloat("temperature", f.temperature.toFloat())
        .putLong("timeout", f.timeoutSec).putInt("retries", f.retries)
        .apply()
}

fun cfgToJson(f: Cfg): String = JSONObject()
    .put("writerKey", f.writerKey).put("writerModel", f.writerModel).put("writerUrl", f.writerUrl)
    .put("criticKey", f.criticKey).put("criticModel", f.criticModel).put("criticUrl", f.criticUrl)
    .put("reviewEnabled", f.reviewEnabled)
    .put("geminiKey", f.geminiKey).put("geminiModel", f.geminiModel).put("geminiUrl", f.geminiUrl)
    .put("verifyEnabled", f.verifyEnabled)
    .put("attempts", f.attempts).put("maxTokens", f.maxTokens)
    .put("temperature", f.temperature).put("timeoutSec", f.timeoutSec).put("retries", f.retries)
    .toString(2)

fun cfgFromJson(s: String, base: Cfg): Cfg {
    val j = JSONObject(s)
    fun s(k: String, def: String) = if (j.has(k)) j.optString(k, def) else def
    return base.copy(
        writerKey = s("writerKey", base.writerKey),
        writerModel = s("writerModel", base.writerModel),
        writerUrl = s("writerUrl", base.writerUrl),
        criticKey = s("criticKey", base.criticKey),
        criticModel = s("criticModel", base.criticModel),
        criticUrl = s("criticUrl", base.criticUrl),
        reviewEnabled = j.optBoolean("reviewEnabled", base.reviewEnabled),
        geminiKey = s("geminiKey", base.geminiKey),
        geminiModel = s("geminiModel", base.geminiModel),
        geminiUrl = s("geminiUrl", base.geminiUrl),
        verifyEnabled = j.optBoolean("verifyEnabled", base.verifyEnabled),
        attempts = j.optInt("attempts", base.attempts),
        maxTokens = j.optInt("maxTokens", base.maxTokens),
        temperature = j.optDouble("temperature", base.temperature),
        timeoutSec = j.optLong("timeoutSec", base.timeoutSec),
        retries = j.optInt("retries", base.retries)
    )
}

/* ============================== СЕТЬ ============================== */

object Net {
    data class R(val code: Int, val body: String, val err: String = "") {
        fun ok() = code in 200..299
    }

    private val base = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(240, TimeUnit.SECONDS)
        .build()

    private val MT = "application/json; charset=utf-8".toMediaType()

    fun post(
        url: String, h: Map<String, String>, body: String,
        tSec: Long, retries: Int, log: (String) -> Unit
    ): R {
        val client = base.newBuilder().callTimeout(tSec + 10, TimeUnit.SECONDS).build()
        var back = 1200L
        var last = R(0, "", "запрос не выполнен")
        for (i in 0..retries) {
            last = try {
                val rb = Request.Builder().url(url).post(body.toRequestBody(MT))
                h.forEach { (k, v) -> rb.header(k, v) }
                client.newCall(rb.build()).execute().use { r -> R(r.code, r.body?.string() ?: "") }
            } catch (e: IOException) {
                R(0, "", "сеть: ${e.message}")
            } catch (e: Exception) {
                R(0, "", "ошибка: ${e.message}")
            }
            if (last.ok()) return last
            if (last.code == 429) {
                log("Лимит запросов (429). Пауза ${back / 1000}с…")
            } else if (last.code != 0 && last.code < 500) return last
            if (i < retries) {
                Thread.sleep(back)
                back *= 2
            }
        }
        return last
    }
}

/* ============================== МОДЕЛИ ============================== */

object AI {
    class Fail(m: String) : Exception(m)

    private fun errOf(b: String): String = try {
        val j = JSONObject(b)
        val e = j.optJSONObject("error")
        val m = e?.optString("message") ?: j.optString("message", "")
        if (m.isNotBlank()) m.take(400) else b.take(400)
    } catch (ex: Exception) { b.take(400) }

    private fun friendly(code: Int, body: String): String {
        val raw = errOf(body)
        return when (code) {
            401, 403 -> "Ключ не принят (HTTP $code). Проверь ключ в настройках. $raw"
            402 -> "Недостаточно средств для этой модели (402). Выбери модель с пометкой :free. $raw"
            404 -> "Модель не найдена (404). Выбери другую в настройках. $raw"
            429 -> "Лимит запросов исчерпан (429). У бесплатных моделей OpenRouter ~50 запросов в сутки. Подожди или смени модель. $raw"
            else -> "HTTP $code · $raw"
        }
    }

    private fun call(
        url: String, h: Map<String, String>, payload: String, c: Cfg, log: (String) -> Unit
    ): String {
        val r = Net.post(url, h, payload, c.timeoutSec, c.retries, log)
        if (!r.ok()) throw Fail(friendly(r.code, r.body.ifBlank { r.err }))
        return r.body
    }

    private fun chat(model: String, sys: String, user: String, c: Cfg): String = JSONObject()
        .put("model", model)
        .put("messages", JSONArray()
            .put(JSONObject().put("role", "system").put("content", sys))
            .put(JSONObject().put("role", "user").put("content", user)))
        .put("temperature", c.temperature)
        .put("max_tokens", c.maxTokens)
        .toString()

    private fun content(b: String): String = try {
        JSONObject(b).optJSONArray("choices")?.optJSONObject(0)
            ?.optJSONObject("message")?.optString("content") ?: ""
    } catch (e: Exception) { "" }

    private fun gemText(b: String): String = try {
        val p = JSONObject(b).optJSONArray("candidates")?.optJSONObject(0)
            ?.optJSONObject("content")?.optJSONArray("parts")
        if (p == null) "" else buildString {
            for (i in 0 until p.length()) append(p.getJSONObject(i).optString("text"))
        }
    } catch (e: Exception) { "" }

    fun strip(s: String): String {
        val t = s.trim()
        if (!t.contains("```")) return t
        val a = t.indexOf("```")
        val nl = t.indexOf('\n', a)
        val z = t.lastIndexOf("```")
        if (nl < 0) return t
        return if (z > nl) t.substring(nl + 1, z).trim() else t.substring(nl + 1).trim()
    }

    private fun verdict(text: String, yes: String): Pair<Boolean, String> {
        val i = text.uppercase().indexOf("VERDICT:")
        if (i < 0) return false to "Модель не дала вердикт в нужном формате:\n$text"
        val tok = text.substring(i + 8).substringBefore('\n').trim()
            .takeWhile { ch -> ch.isLetterOrDigit() || ch == '_' || ch == '-' }.uppercase()
        return (tok == yes) to text
    }

    fun generate(c: Cfg, spec: String, prev: String, notes: String, log: (String) -> Unit): String {
        val sys = "You are a precise code generator. Return ONLY complete runnable source code. " +
            "No markdown fences, no commentary, no placeholders, no TODO."
        val user = buildString {
            append("TASK:\n").append(spec).append('\n')
            if (prev.isNotBlank()) {
                append("\nPREVIOUS VERSION (REJECTED):\n").append(prev).append('\n')
                append("\nDEFECTS TO FIX:\n").append(notes).append('\n')
                append("\nReturn the corrected full version. Same language and libraries.")
            }
        }
        val h = mapOf("Authorization" to "Bearer ${c.writerKey}")
        val body = try {
            call(c.writerUrl, h, chat(c.writerModel, sys, user, c), c, log)
        } catch (e: Fail) {
            val m = e.message ?: ""
            if (c.writerModel != "openrouter/free" && (m.contains("404") || m.contains("400"))) {
                log("Модель недоступна → пробую openrouter/free")
                call(c.writerUrl, h, chat("openrouter/free", sys, user, c), c, log)
            } else throw e
        }
        val a = content(body)
        if (a.isBlank()) throw Fail("Писатель вернул пустой ответ. ${errOf(body)}")
        return strip(a)
    }

    fun review(c: Cfg, spec: String, code: String, prev: String, log: (String) -> Unit): Pair<Boolean, String> {
        val sys = "You are a strict code reviewer. Reply exactly:\n" +
            "Line 1: VERDICT: APPROVED  or  VERDICT: REJECTED\n" +
            "If REJECTED, list concrete defects: location, why wrong, how to fix.\n" +
            "Reject on syntax errors, logic not matching the task, unhandled errors, security holes.\n" +
            "Do not propose rewrites or other libraries."
        val user = buildString {
            append("TASK:\n").append(spec).append('\n')
            append("\nCODE:\n").append(code).append('\n')
            if (prev.isNotBlank()) append("\nPREVIOUS VERSION:\n").append(prev).append('\n')
        }
        val b = call(c.criticUrl, mapOf("Authorization" to "Bearer ${c.criticKey}"),
            chat(c.criticModel, sys, user, c), c, log)
        val a = content(b)
        if (a.isBlank()) return false to "Критик вернул пустой ответ. ${errOf(b)}"
        return verdict(a, "APPROVED")
    }

    fun ground(c: Cfg, code: String, log: (String) -> Unit): Pair<Boolean, String> {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val prompt = "Today is $today. Use Google Search to check that every library, module and " +
            "API used below exists and is current. Reply exactly:\n" +
            "Line 1: VERDICT: OK  or  VERDICT: OUTDATED\nThen list problems with replacements and source URLs.\n\nCODE:\n$code"
        val payload = JSONObject()
            .put("contents", JSONArray().put(JSONObject()
                .put("parts", JSONArray().put(JSONObject().put("text", prompt)))))
            .put("tools", JSONArray().put(JSONObject().put("google_search", JSONObject())))
            .toString()
        val url = "${c.geminiUrl.trimEnd('/')}/${c.geminiModel}:generateContent"
        val b = call(url, mapOf("x-goog-api-key" to c.geminiKey), payload, c, log)
        val a = gemText(b)
        if (a.isBlank()) return false to "Gemini не вернул текст. ${errOf(b)}"
        return verdict(a, "OK")
    }
}

fun detectLang(code: String): String {
    val t = code.lowercase()
    return when {
        t.contains("def ") || t.contains("import random") || t.contains("print(") -> "python"
        t.contains("#include") -> "c/cpp"
        t.contains("fun ") && t.contains("val ") -> "kotlin"
        t.contains("function ") || t.contains("const ") || t.contains("=>") -> "javascript"
        t.contains("select ") && t.contains("from ") -> "sql"
        t.contains("<html") || t.contains("<!doctype") -> "html"
        t.contains("public static void main") -> "java"
        else -> "code"
    }
}

/* ============================== КОНВЕЙЕР ============================== */

class Pipe(
    private val c: Cfg,
    private val cancelled: () -> Boolean,
    private val log: (String) -> Unit
) {
    data class Res(
        val code: String,
        val lang: String,
        val approved: Boolean,
        val attempts: Int,
        val notes: String,
        val verifyState: String,
        val verifyNote: String,
        val error: String
    )

    fun run(spec: String): Res {
        var code = ""
        var prev = ""
        var notes = ""
        var approved = false
        var used = 0
        var err = ""
        var vState = "off"
        var vNote = "Проверка в интернете выключена — её можно включить в настройках."

        try {
            for (a in 1..c.attempts) {
                if (cancelled()) { err = "Остановлено пользователем."; break }
                used = a
                log("Попытка $a/${c.attempts} · писатель пишет код…")
                code = AI.generate(c, spec, prev, notes, log)

                if (!c.reviewEnabled) {
                    approved = true
                    notes = "Ревью выключено в настройках."
                    break
                }
                if (cancelled()) { err = "Остановлено пользователем."; break }

                log("Попытка $a/${c.attempts} · критик проверяет…")
                val (v, n) = AI.review(c, spec, code, prev, log)
                notes = n
                if (v) {
                    approved = true
                    log("Критик: одобрено")
                    break
                }
                log("Критик: отклонено (попытка $a)")
                prev = code
            }

            if (c.verifyEnabled
