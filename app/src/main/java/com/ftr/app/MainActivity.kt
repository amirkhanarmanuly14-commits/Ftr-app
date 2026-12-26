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
                class MainActivity : AppCompatActivity() {

    private lateinit var list: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var input: EditText
    private lateinit var sendB: Button
    private lateinit var stopB: Button
    private lateinit var titleV: TextView
    private lateinit var statusV: TextView
    private lateinit var dot: View
    private lateinit var scrim: View
    private lateinit var drawer: LinearLayout
    private lateinit var hist: LinearLayout
    private lateinit var setScroll: ScrollView
    private lateinit var setBody: LinearLayout
    private lateinit var st: Store
    private var cfg = Cfg()
    private var chat: Chat? = null
    private var busy = false
    private var pulse: ObjectAnimator? = null
    @Volatile private var stop = false

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        window.setBackgroundDrawable(ColorDrawable(P.bg))
        window.statusBarColor = P.bg
        window.navigationBarColor = P.bg
        st = Store(this)
        cfg = load(this)
        ui()
        val a = st.all()
        if (a.isEmpty()) newChat() else open(a.first())
    }

    override fun onDestroy() {
        pulse?.cancel()
        super.onDestroy()
    }

    private fun ui() {
        val root = FrameLayout(this).apply { setBackgroundColor(P.bg) }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(P.card)
            setPadding(dp(10), dp(12), dp(10), dp(12))
        }
        bar.addView(ic("☰") { openHist() })
        val mid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        titleV = txt("F.T.R", 17f, P.fg, true).apply { maxLines = 1 }
        mid.addView(titleV)
        val sr = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        dot = View(this).apply { background = box(P.mint, 8f) }
        sr.addView(dot, LinearLayout.LayoutParams(dp(7), dp(7)).apply { rightMargin = dp(6) })
        statusV = txt("готов", 11f, P.mint)
        sr.addView(statusV)
        mid.addView(sr)
        bar.addView(mid, LinearLayout.LayoutParams(0,
            LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { leftMargin = dp(10) })
        bar.addView(ic("＋") { newChat() })
        bar.addView(ic("⚙") { openSet() })
        col.addView(bar)
        col.addView(View(this).apply { background = mix(P.mint, P.violet, 0f) },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(2)))

        scroll = ScrollView(this).apply {
            isScrollbarFadingEnabled = false
            list = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(14), dp(10), dp(14), dp(10))
            }
            addView(list)
        }
        col.addView(scroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        val cr = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.BOTTOM
            setBackgroundColor(P.card)
            setPadding(dp(12), dp(10), dp(12), dp(12))
        }
        input = edit("Опиши задачу… например: игра угадай число на Python", "", true).apply {
            minLines = 1
            maxLines = 4
        }
        cr.addView(input, LinearLayout.LayoutParams(0,
            LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val rb = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        sendB = btn("➤", mix(P.mint, P.blue, dp(14).toFloat()), P.bg, 18f) {
            go(input.text.toString().trim())
        }
        stopB = btn("■", box(P.red, dp(14).toFloat()), P.bg, 16f) {
            stop = true
            toast("Останавливаю…")
        }
        stopB.visibility = View.GONE
        rb.addView(sendB, LinearLayout.LayoutParams(dp(54), dp(48)))
        rb.addView(stopB, LinearLayout.LayoutParams(dp(54), dp(48)))
        cr.addView(rb, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT).apply { leftMargin = dp(8) })
        col.addView(cr)
        root.addView(col, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))

        scrim = View(this).apply {
            setBackgroundColor(Color.parseColor("#C0000000"))
            visibility = View.GONE
            setOnClickListener { closeHist() }
        }
        root.addView(scrim, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))

        drawer = histPanel()
        root.addView(drawer, FrameLayout.LayoutParams(
            dp(300), FrameLayout.LayoutParams.MATCH_PARENT, Gravity.START))

        setScroll = ScrollView(this).apply {
            setBackgroundColor(P.bg)
            visibility = View.GONE
            setBody = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16), dp(16), dp(16), dp(40))
            }
            addView(setBody)
        }
        root.addView(setScroll, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        setContentView(root)
    }

    private fun ic(g: String, f: () -> Unit): TextView {
        val v = TextView(this).apply {
            text = g
            textSize = 19f
            setTextColor(P.fg)
            gravity = Gravity.CENTER
            background = rip(box(P.hi, dp(12).toFloat(), P.line), P.mint)
            setOnClickListener { f() }
        }
        v.layoutParams = LinearLayout.LayoutParams(dp(41), dp(41)).apply {
            leftMargin = dp(4)
            rightMargin = dp(4)
        }
        return v
    }

    private fun gap(h: Int): View {
        val v = View(this)
        v.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(h))
        return v
    }

    private fun open(ch: Chat) {
        chat = ch
        titleV.text = ch.title
        draw()
        state()
    }

    private fun newChat() {
        val c = Chat(st.id(), "Новый чат", System.currentTimeMillis(), mutableListOf())
        st.save(c)
        open(c)
        closeHist()
    }

    private fun draw() {
        val c = chat ?: return
        list.removeAllViews()
        if (c.msgs.isEmpty()) {
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = box(P.card, dp(18).toFloat(), P.line)
                setPadding(dp(18), dp(18), dp(18), dp(18))
            }
            card.addView(txt("Что написать?", 20f, P.fg, true))
            card.addView(gap(8))
            card.addView(txt("Опиши задачу словами. Писатель напишет код через OpenRouter API, " +
                "критик проверит его другой моделью.", 13f, P.dim))
            card.addView(gap(14))
            listOf(
                "Игра угадай число от 1 до 10 на Python",
                "Калькулятор с операциями + − × ÷ на Python",
                "Чтение CSV и сумма по колонке price"
            ).forEachIndexed { i, ex ->
                val b = btn(ex, box(P.hi, dp(13).toFloat(), P.line), P.fg, 13f) {
                    input.setText(ex)
                    go(ex)
                }
                b.gravity = Gravity.START
                card.addView(b, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
                enter(b, i * 70L)
            }
            card.addView(gap(4))
            card.addView(btn("Как получить ключ OpenRouter API →",
                mix(P.mint, P.blue, dp(13).toFloat()), P.bg, 14f) { openSet() })
            list.addView(card)
            enter(card)
        } else {
            c.msgs.forEachIndexed { i, m ->
                val v = bubble(m)
                list.addView(v)
                if (i >= c.msgs.size - 3) enter(v, (i % 3) * 60L)
            }
        }
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun bubble(m: Msg): View {
        if (m.role == "user") {
            val o = LinearLayout(this).apply {
                gravity = Gravity.END
                setPadding(0, dp(6), 0, dp(6))
            }
            o.addView(txt(m.text, 15f, P.fg).apply {
                background = mix(Color.parseColor("#00301F"),
                    Color.parseColor("#001B2E"), dp(17).toFloat())
                setPadding(dp(14), dp(11), dp(14), dp(11))
                maxWidth = (resources.displayMetrics.widthPixels * 0.8f).toInt()
                setTextIsSelectable(true)
            })
            return o
        }
        if (m.role == "code") {
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = box(P.card, dp(17).toFloat(), P.line)
                setPadding(dp(12), dp(10), dp(12), dp(12))
            }
            val head = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            head.addView(txt(m.lang, 12f, P.mint, true), LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            head.addView(chip("Копировать", P.mint) {
                copy(m.text)
                toast("Код скопирован")
            })
            card.addView(head)
            card.addView(gap(8))
            card.addView(TextView(this).apply {
                text = m.text
                textSize = 12.5f
                typeface = Typeface.MONOSPACE
                setTextColor(P.fg)
                background = box(P.bg, dp(13).toFloat(), P.line)
                setPadding(dp(12), dp(12), dp(12), dp(12))
                setTextIsSelectable(true)
            })
            return LinearLayout(this).apply {
                setPadding(0, dp(6), 0, dp(6))
                addView(card)
            }
        }
        val o = LinearLayout(this).apply {
            gravity = Gravity.START
            setPadding(0, dp(4), 0, dp(4))
        }
        o.addView(txt(m.text, 12.5f, P.dim).apply {
            background = box(P.hi, dp(15).toFloat(), P.line)
            setPadding(dp(12), dp(9), dp(12), dp(9))
            setTextIsSelectable(true)
        })
        return o
    }
    private fun state() {
        statusV.text = when {
            busy -> "работает…"
            cfg.key.isBlank() -> "нужен ключ · ⚙"
            else -> "готов · " + cfg.writer.substringAfterLast('/')
        }
        val c = when {
            busy -> P.amber
            cfg.key.isBlank() -> P.red
            else -> P.mint
        }
        statusV.setTextColor(c)
        dot.background = box(c, 8f)
    }

    private fun go(task: String) {
        if (busy) { toast("Уже идёт генерация"); return }
        if (task.isBlank()) { toast("Напиши задачу"); return }
        if (cfg.key.isBlank()) { toast("Вставь ключ OpenRouter API"); openSet(); return }
        val c = chat ?: return
        c.msgs.add(Msg("user", task))
        if (c.title == "Новый чат") {
            c.title = task.take(30)
            titleV.text = c.title
        }
        st.save(c)
        input.setText("")
        draw()
        busy = true
        stop = false
        sendB.visibility = View.GONE
        stopB.visibility = View.VISIBLE
        state()
        pulse?.cancel()
        pulse = ObjectAnimator.ofFloat(dot, "alpha", 1f, 0.2f).apply {
            duration = 600L
            repeatCount = ObjectAnimator.INFINITE
            repeatMode = ObjectAnimator.REVERSE
            start()
        }
        val live = txt("Запускаю…", 12.5f, P.amber).apply {
            background = box(P.card, dp(14).toFloat(), P.amber)
            setPadding(dp(13), dp(10), dp(13), dp(10))
        }
        val holder = LinearLayout(this).apply {
            setPadding(0, dp(6), 0, dp(6))
            addView(live)
        }
        list.addView(holder)
        enter(holder)
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
        val cf = cfg
        lifecycleScope.launch {
            val res = withContext(Dispatchers.IO) {
                Pipe(cf, { stop }) { m -> runOnUiThread { live.text = m } }.run(task)
            }
            pulse?.cancel()
            dot.alpha = 1f
            list.removeView(holder)
            if (res.first.isNotBlank()) c.msgs.add(Msg("code", res.first, langOf(res.first)))
            c.msgs.add(Msg("note", res.second))
            st.save(c)
            busy = false
            stopB.visibility = View.GONE
            sendB.visibility = View.VISIBLE
            state()
            draw()
        }
    }

    private fun histPanel(): LinearLayout {
        val p = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(P.card)
            visibility = View.GONE
            setPadding(dp(14), dp(16), dp(14), dp(14))
        }
        val head = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        head.addView(txt("История", 19f, P.fg, true),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        head.addView(ic("✕") { closeHist() })
        p.addView(head)
        p.addView(gap(10))
        p.addView(btn("＋  Новый чат", mix(P.mint, P.blue, dp(13).toFloat()), P.bg, 14f) { newChat() })
        p.addView(gap(12))
        val sv = ScrollView(this)
        hist = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        sv.addView(hist)
        p.addView(sv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        return p
    }

    private fun fillHist() {
        hist.removeAllViews()
        val all = st.all()
        if (all.isEmpty()) {
            hist.addView(txt("Пока пусто", 13f, P.dim))
            return
        }
        all.forEachIndexed { i, c ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = box(if (c.id == chat?.id) P.hi else P.bg, dp(14).toFloat(),
                    if (c.id == chat?.id) P.mint else P.line)
                setPadding(dp(12), dp(10), dp(8), dp(10))
            }
            val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            col.addView(txt(c.title, 14f, P.fg, true).apply { maxLines = 1 })
            col.addView(txt("сообщений: " + c.msgs.size, 11f, P.dim))
            row.addView(col, LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            row.setOnClickListener { open(c); closeHist() }
            row.addView(chip("✕", P.red) {
                AlertDialog.Builder(this).setTitle("Удалить чат?")
                    .setMessage(c.title)
                    .setPositiveButton("Удалить") { _, _ ->
                        st.del(c.id)
                        if (chat?.id == c.id) {
                            val r = st.all()
                            if (r.isEmpty()) newChat() else open(r.first())
                        }
                        fillHist()
                    }
                    .setNegativeButton("Отмена", null).show()
            })
            hist.addView(row, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
            if (i < 6) enter(row, i * 40L)
        }
    }

    private fun openHist() {
        fillHist()
        scrim.visibility = View.VISIBLE
        scrim.alpha = 0f
        scrim.animate().alpha(1f).setDuration(200L).start()
        drawer.visibility = View.VISIBLE
        drawer.post {
            drawer.translationX = -drawer.width.toFloat()
            drawer.animate().translationX(0f).setDuration(260L).start()
        }
    }

    private fun closeHist() {
        if (drawer.visibility != View.VISIBLE) return
        scrim.animate().alpha(0f).setDuration(180L)
            .withEndAction { scrim.visibility = View.GONE }.start()
        drawer.animate().translationX(-drawer.width.toFloat()).setDuration(200L)
            .withEndAction { drawer.visibility = View.GONE }.start()
    }

    private fun presets(pick: (String) -> Unit): View {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        MODELS.forEach { m ->
            row.addView(chip(m.substringAfterLast('/').take(24), P.violet) { pick(m) },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT).apply { rightMargin = dp(6) })
        }
        return HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(row)
        }
    }

    private fun openSet() {
        setBody.removeAllViews()
        cfg = load(this)

        val head = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        head.addView(txt("Настройки", 22f, P.fg, true),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        head.addView(ic("✕") { closeSet() })
        setBody.addView(head)
        setBody.addView(gap(14))

        val g = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = box(P.card, dp(18).toFloat(), P.mint)
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }
        g.addView(txt("Как подключить OpenRouter API", 17f, P.mint, true))
        g.addView(gap(10))
        g.addView(txt("1. Получи ключ", 14f, P.fg, true))
        g.addView(gap(4))
        g.addView(txt("Открой openrouter.ai/keys → войди через Google или GitHub → " +
            "Create Key → имя любое → Create → скопируй ключ sk-or-v1-… → вставь в поле ниже. " +
            "Один ключ работает и для писателя, и для критика. Карта не нужна.", 12.5f, P.dim))
        g.addView(gap(8))
        g.addView(btn("openrouter.ai/keys →", box(P.hi, dp(12).toFloat(), P.blue), P.blue, 13.5f) {
            openUrl("https://openrouter.ai/keys")
        })
        g.addView(gap(14))
        g.addView(txt("2. Выбери модели", 14f, P.fg, true))
        g.addView(gap(4))
        g.addView(txt("openrouter/free выбирает бесплатную модель сам и работает сразу. " +
            "Для настоящей перекрёстной проверки поставь писателю и критику РАЗНЫЕ модели. " +
            "Бесплатные помечены :free и стоят 0, около 50 запросов в сутки. " +
            "Ошибка 429 — лимит на сегодня, а не долг.", 12.5f, P.dim))
        g.addView(gap(8))
        g.addView(btn("Список бесплатных моделей →",
            box(P.hi, dp(12).toFloat(), P.blue), P.blue, 13.5f) {
            openUrl("https://openrouter.ai/models?max_price=0")
        })
        g.addView(gap(14))
        g.addView(txt("3. Где запускать готовый код", 14f, P.fg, true))
        g.addView(gap(4))
        g.addView(txt("Python-код запускается в Pydroid 3: вставь код, нажми ▶. " +
            "Одобрение моделей — не доказательство, обязательно проверь запуском.", 12.5f, P.dim))
        g.addView(gap(8))
        g.addView(btn("Установить Pydroid 3 →",
            box(P.hi, dp(12).toFloat(), P.blue), P.blue, 13.5f) {
            openUrl("https://play.google.com/store/apps/details?id=ru.iiec.pydroid3")
        })
        setBody.addView(g)
        setBody.addView(gap(18))

        setBody.addView(txt("Ключ OpenRouter API", 16f, P.mint, true))
        setBody.addView(gap(8))
        val kf = edit("sk-or-v1-…", cfg.key)
        val kr = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        kr.addView(chip("Вставить из буфера", P.blue) {
            val t = clip()
            if (t.isBlank()) toast("Буфер пуст") else { kf.setText(t.trim()); toast("Вставлено") }
        })
        kr.addView(chip("Очистить", P.red) { kf.setText("") })
        setBody.addView(kr)
        setBody.addView(gap(8))
        setBody.addView(kf)
        setBody.addView(gap(16))

        setBody.addView(txt("Модель писателя", 16f, P.mint, true))
        setBody.addView(gap(8))
        val wm = edit("Модель", cfg.writer)
        setBody.addView(wm)
        setBody.addView(gap(8))
        setBody.addView(presets { wm.setText(it) })
        setBody.addView(gap(16))

        val rev = Switch(this).apply {
            text = "Проверять код второй моделью"
            setTextColor(P.fg)
            textSize = 14f
            isChecked = cfg.review
        }
        setBody.addView(rev)
        setBody.addView(gap(10))
        setBody.addView(txt("Модель критика", 16f, P.mint, true))
        setBody.addView(gap(8))
        val cm = edit("Модель", cfg.critic)
        setBody.addView(cm)
        setBody.addView(gap(8))
        setBody.addView(presets { cm.setText(it) })
        setBody.addView(gap(16))

        val tv = txt(cfg.tries.toString(), 16f, P.mint, true).apply { gravity = Gravity.CENTER }
        val tr = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = box(P.card, dp(14).toFloat(), P.line)
            setPadding(dp(12), dp(8), dp(8), dp(8))
        }
        tr.addView(txt("Попыток исправления", 14f, P.fg),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        tr.addView(btn("−", box(P.hi, dp(10).toFloat(), P.line), P.fg, 16f) {
            if (cfg.tries > 1) cfg.tries--
            tv.text = cfg.tries.toString()
        }, LinearLayout.LayoutParams(dp(44), dp(39)))
        tr.addView(tv, LinearLayout.LayoutParams(dp(50), LinearLayout.LayoutParams.WRAP_CONTENT))
        tr.addView(btn("+", box(P.hi, dp(10).toFloat(), P.line), P.fg, 16f) {
            if (cfg.tries < 3) cfg.tries++
            tv.text = cfg.tries.toString()
        }, LinearLayout.LayoutParams(dp(44), dp(39)))
        setBody.addView(tr)
        setBody.addView(gap(20))

        setBody.addView(btn("Сохранить", mix(P.mint, P.blue, dp(14).toFloat()), P.bg, 16f) {
            cfg.key = kf.text.toString().trim()
            cfg.writer = wm.text.toString().trim().ifBlank { "openrouter/free" }
            cfg.critic = cm.text.toString().trim().ifBlank { "openrouter/free" }
            cfg.review = rev.isChecked
            save(this, cfg)
            state()
            toast("Сохранено")
            closeSet()
        })
        setBody.addView(gap(20))
        setBody.addView(txt("Ключ хранится только на этом телефоне. " +
            "Не публикуй его в чатах и не коммить в репозиторий.", 12f, P.amber))

        setScroll.visibility = View.VISIBLE
        setScroll.alpha = 0f
        setScroll.translationY = 24f
        setScroll.animate().alpha(1f).translationY(0f).setDuration(220L).start()
        setScroll.post { setScroll.scrollTo(0, 0) }
    }

    private fun closeSet() {
        setScroll.animate().alpha(0f).translationY(24f).setDuration(170L)
            .withEndAction { setScroll.visibility = View.GONE }.start()
    }

        private fun copy(t: String) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("F.T.R", t))
    }

    private fun clip(): String {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val c = cm.primaryClip ?: return ""
        return if (c.itemCount > 0) c.getItemAt(0).coerceToText(this).toString() else ""
    }

    private fun openUrl(u: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u)))
        } catch (e: Exception) {
            copy(u)
            toast("Ссылка скопирована")
        }
    }

    private fun toast(t: String) {
        Toast.makeText(this, t, Toast.LENGTH_SHORT).show()
    }
                }
