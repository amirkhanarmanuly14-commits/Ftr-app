package com.ftr.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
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
import java.util.TimeZone
import java.util.concurrent.TimeUnit

// ---------------- CONFIG ----------------

data class Cfg(
    var ghToken: String = "",
    var ghModel: String = "openai/gpt-4.1-mini",
    var ghUrl: String = "https://models.github.ai/inference/chat/completions",
    var qKey: String = "",
    var qModel: String = "qwen-max",
    var qUrl: String = "https://dashscope-intl.aliyuncs.com/compatible-mode/v1/chat/completions",
    var gKey: String = "",
    var gModel: String = "gemini-2.5-flash",
    var gUrl: String = "https://generativelanguage.googleapis.com/v1beta/models",
    var maxTokens: Int = 4096,
    var timeoutSec: Long = 120,
    var retries: Int = 2
) {
    fun ready() = ghToken.isNotBlank() && qKey.isNotBlank() && gKey.isNotBlank()
}

fun loadCfg(c: Context): Cfg {
    val p = c.getSharedPreferences("ftr", Context.MODE_PRIVATE)
    val d = Cfg()
    fun s(k: String, def: String) = p.getString(k, def) ?: def
    return Cfg(
        s("ghToken", d.ghToken), s("ghModel", d.ghModel), s("ghUrl", d.ghUrl),
        s("qKey", d.qKey), s("qModel", d.qModel), s("qUrl", d.qUrl),
        s("gKey", d.gKey), s("gModel", d.gModel), s("gUrl", d.gUrl),
        p.getInt("maxTokens", d.maxTokens),
        p.getLong("timeout", d.timeoutSec),
        p.getInt("retries", d.retries)
    )
}

fun saveCfg(c: Context, f: Cfg) {
    c.getSharedPreferences("ftr", Context.MODE_PRIVATE).edit()
        .putString("ghToken", f.ghToken).putString("ghModel", f.ghModel)
        .putString("ghUrl", f.ghUrl)
        .putString("qKey", f.qKey).putString("qModel", f.qModel).putString("qUrl", f.qUrl)
        .putString("gKey", f.gKey).putString("gModel", f.gModel).putString("gUrl", f.gUrl)
        .putInt("maxTokens", f.maxTokens).putLong("timeout", f.timeoutSec)
        .putInt("retries", f.retries).apply()
}

// ---------------- NETWORK ----------------

object Net {
    data class R(val code: Int, val body: String, val err: String = "") {
        fun ok() = code in 200..299
    }

    private val base = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .build()

    private val MT = "application/json; charset=utf-8".toMediaType()

    fun post(
        url: String, h: Map<String, String>, body: String,
        tSec: Long, retries: Int, log: (String) -> Unit
    ): R {
        val client = base.newBuilder().callTimeout(tSec + 5, TimeUnit.SECONDS).build()
        var back = 1000L
        var last = R(0, "", "запрос не выполнен")
        for (i in 0..retries) {
            last = try {
                val rb = Request.Builder().url(url).post(body.toRequestBody(MT))
                h.forEach { (k, v) -> rb.header(k, v) }
                client.newCall(rb.build()).execute().use { r ->
                    R(r.code, r.body?.string() ?: "")
                }
            } catch (e: IOException) {
                R(0, "", "сеть: ${e.message}")
            } catch (e: Exception) {
                R(0, "", "ошибка: ${e.message}")
            }
            if (last.ok()) return last
            if (last.code != 0 && last.code < 500 && last.code != 429) return last
            if (i < retries) {
                log("HTTP ${last.code} ${last.err} → повтор через ${back / 1000}с")
                Thread.sleep(back)
                back *= 2
            }
        }
        return last
    }
}

// ---------------- MODELS ----------------

object AI {
    class Fail(m: String) : Exception(m)

    private fun errOf(b: String) = try {
        JSONObject(b).optJSONObject("error")?.optString("message")
            ?.ifBlank { b.take(300) } ?: b.take(300)
    } catch (e: Exception) { b.take(300) }

    private fun call(
        url: String, h: Map<String, String>, payload: String, c: Cfg, log: (String) -> Unit
    ): String {
        val r = Net.post(url, h, payload, c.timeoutSec, c.retries, log)
        if (!r.ok()) throw Fail("HTTP ${r.code}: ${r.err} ${errOf(r.body)}")
        return r.body
    }

    private fun chat(model: String, sys: String, user: String, maxTok: Int) = JSONObject()
        .put("model", model)
        .put("messages", JSONArray()
            .put(JSONObject().put("role", "system").put("content", sys))
            .put(JSONObject().put("role", "user").put("content", user)))
        .put("temperature", 0.2)
        .put("max_tokens", maxTok)
        .toString()

    private fun content(b: String) = try {
        JSONObject(b).optJSONArray("choices")?.optJSONObject(0)
            ?.optJSONObject("message")?.optString("content") ?: ""
    } catch (e: Exception) { "" }

    private fun gemText(b: String) = try {
        val p = JSONObject(b).optJSONArray("candidates")?.optJSONObject(0)
            ?.optJSONObject("content")?.optJSONArray("parts")
        if (p == null) "" else buildString {
            for (i in 0 until p.length()) append(p.getJSONObject(i).optString("text"))
        }
    } catch (e: Exception) { "" }

    private fun fences(s: String): String {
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
        if (i < 0) return false to "нет строки VERDICT — считаем отказом.\n$text"
        val tok = text.substring(i + 8).substringBefore('\n').trim()
            .takeWhile { it.isLetterOrDigit() || it == '_' || it == '-' }.uppercase()
        return (tok == yes) to text
    }

    fun generate(c: Cfg, spec: String, prev: String, notes: String, log: (String) -> Unit): String {
        val sys = "You are a precise code generator. Return ONLY the complete source code. " +
            "No markdown fences, no commentary, no placeholders."
        val user = buildString {
            append("TASK:\n").append(spec).append('\n')
            if (prev.isNotBlank()) {
                append("\nPREVIOUS VERSION (REJECTED):\n").append(prev).append('\n')
                append("\nDEFECTS TO FIX:\n").append(notes).append('\n')
                append("\nReturn the corrected full version. Keep the same approach and " +
                    "libraries; fix only the defects.")
            }
        }
        val b = call(c.ghUrl, mapOf("Authorization" to "Bearer ${c.ghToken}"),
            chat(c.ghModel, sys, user, c.maxTokens), c, log)
        val a = content(b)
        if (a.isBlank()) throw Fail("писатель вернул пустой ответ: ${errOf(b)}")
        return fences(a)
    }

    fun review(c: Cfg, spec: String, code: String, prev: String, log: (String) -> Unit): Pair<Boolean, String> {
        val sys = "You are a strict code reviewer. Reply in this exact format:\n" +
            "Line 1: VERDICT: APPROVED   or   VERDICT: REJECTED\n" +
            "If REJECTED, follow with a numbered list of concrete defects: location, why " +
            "it is wrong, how to fix it.\nReject on: syntax errors, logic that does not " +
            "satisfy the task, unhandled error paths, security problems, regressions " +
            "versus the previous version.\nDo NOT propose alternative libraries, " +
            "architectures or rewrites."
        val user = buildString {
            append("TASK:\n").append(spec).append('\n')
            append("\nCODE UNDER REVIEW:\n").append(code).append('\n')
            if (prev.isNotBlank()) {
                append("\nPREVIOUS VERSION (regression check):\n").append(prev).append('\n')
            }
        }
        val b = call(c.qUrl, mapOf("Authorization" to "Bearer ${c.qKey}"),
            chat(c.qModel, sys, user, c.maxTokens), c, log)
        val a = content(b)
        if (a.isBlank()) return false to "критик вернул пустой ответ: ${errOf(b)}"
        return verdict(a, "APPROVED")
    }

    fun ground(c: Cfg, code: String, log: (String) -> Unit): Pair<Boolean, String> {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            .apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date())
        val prompt = "Today is $today. Use Google Search to verify that every library, " +
            "module, function and API used in the code below actually exists and is still " +
            "current (not deprecated, renamed or removed). Reply in this exact format:\n" +
            "Line 1: VERDICT: OK   or   VERDICT: OUTDATED\nThen list each problematic " +
            "symbol, its status, the recommended replacement and a source URL.\n\nCODE:\n$code"
        val payload = JSONObject()
            .put("contents", JSONArray().put(JSONObject()
                .put("parts", JSONArray().put(JSONObject().put("text", prompt)))))
            .put("tools", JSONArray().put(JSONObject().put("google_search", JSONObject())))
            .toString()
        val url = "${c.gUrl.trimEnd('/')}/${c.gModel}:generateContent"
        val b = call(url, mapOf("x-goog-api-key" to c.gKey), payload, c, log)
        val a = gemText(b)
        if (a.isBlank()) return false to "grounding не вернул текст: ${errOf(b)}"
        return verdict(a, "OK")
    }
}

// ---------------- STORAGE ----------------

class Store(ctx: Context) {
    private val dir = File(ctx.getExternalFilesDir(null), "output").apply { mkdirs() }

    fun stamp(): String = SimpleDateFormat("yyyyMMdd'T'HHmmss'Z'", Locale.US)
        .apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date())

    fun save(name: String, text: String, ext: String): String {
        val f = File(dir, name + ext)
        val t = File(dir, name + ext + ".part")
        t.writeText(text)
        if (f.exists()) f.delete()
        if (!t.renameTo(f)) { f.writeText(text); t.delete() }
        return f.absolutePath
    }
}

// ---------------- PIPELINE ----------------

class Pipe(private val c: Cfg, private val st: Store, private val log: (String) -> Unit) {

    data class Out(
        val ok: Boolean = false,
        val tag: String = "[FTR-OK]",
        val msg: String = "",
        val path: String = "",
        val code: String = "",
        val attempts: Int = 0
    )

    fun run(spec: String): Out {
        val history = arrayOfNulls<String>(3)
        var code = ""; var prev = ""; var notes = ""
        var used = 0; var approved = false
        try {
            for (a in 1..3) {
                used = a
                log("попытка $a/3: писатель генерирует…")
                code = AI.generate(c, spec, prev, notes, log)
                log("попытка $a/3: критик проверяет…")
                val (v, n) = AI.review(c, spec, code, prev, log)
                notes = n
                if (v) { approved = true; log("критик: APPROVED"); break }
                history[a - 1] = n
                prev = code
                log("критик: REJECTED (попытка $a)")
            }

            if (!approved) {
                val rep = buildString {
                    append("# FTR-ERR-03 отчёт ").append(st.stamp()).append("\n\n")
                    append("## Задача\n").append(spec).append('\n')
                    for (i in 0..2) {
                        append("\n## Попытка ").append(i + 1).append(" — причины отказа\n")
                        append(history[i] ?: "(нет данных)").append('\n')
                    }
                    append("\n## Последний код\n").append(code).append('\n')
                }
                val p = st.save("ftr-err-03-" + st.stamp(), rep, ".md")
                return Out(false, "[FTR-ERR-03]",
                    "3 отказа подряд. Конвейер остановлен, лимиты дальше не тратятся.",
                    p, code, used)
            }

            log("финальный гейт: Gemini + Google Search…")
            val (gv, gn) = AI.ground(c, code, log)
            if (!gv) {
                val p = st.save("ftr-err-04-" + st.stamp(), gn, ".md")
                return Out(false, "[FTR-ERR-04]", gn, p, code, used)
            }

            val meta = JSONObject()
                .put("utc", st.stamp()).put("attempts", used)
                .put("writer", c.ghModel).put("critic", c.qModel)
                .put("grounding", c.gModel).put("task", spec).put("notes", gn)
            val p1 = st.save("ftr-" + st.stamp(), code, ".txt")
            val p2 = st.save("ftr-" + st.stamp() + ".meta", meta.toString(2), ".json")
            return Out(true, "[FTR-OK]", "готово", "$p1\n$p2", code, used)

        } catch (e: AI.Fail) {
            return Out(false, "[FTR-ERR-02]", e.message ?: "", code = code, attempts = used)
        } catch (e: Exception) {
            return Out(false, "[FTR-ERR-02]",
                "${e.javaClass.simpleName}: ${e.message}", code = code, attempts = used)
        }
    }
}

// ---------------- UI ----------------

class MainActivity : AppCompatActivity() {

    private lateinit var task: EditText
    private lateinit var logView: TextView
    private lateinit var runBtn: Button
    private lateinit var copyBtn: Button
    private lateinit var bar: ProgressBar
    private var lastCode = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (resources.displayMetrics.density * 16).toInt()

        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }

        box.addView(TextView(this).apply {
            text = "F.T.R — Fault Tolerance & Reliability"
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
        })

        box.addView(Button(this).apply {
            text = "Ключи и модели"
            setOnClickListener { keysDialog() }
        })

        task = EditText(this).apply {
            hint = "ТЗ: например «парсер CSV на Python + тесты»"
            minLines = 4
            gravity = android.view.Gravity.TOP
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        }
        box.addView(task)

        runBtn = Button(this).apply {
            text = "Запустить конвейер"
            setOnClickListener { start() }
        }
        box.addView(runBtn)

        bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            isIndeterminate = true
            visibility = View.GONE
        }
        box.addView(bar)

        copyBtn = Button(this).apply {
            text = "Скопировать код"
            visibility = View.GONE
            setOnClickListener { copyCode() }
        }
        box.addView(copyBtn)

        logView = TextView(this).apply {
            textSize = 12f
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
        }
        box.addView(logView)

        setContentView(ScrollView(this).apply { addView(box) })

        log("F.T.R 1.0 (Android)")
        val c = loadCfg(this)
        if (!c.ready()) log("Ключи не заданы → нажмите «Ключи и модели».")
        else log("writer=${c.ghModel}  critic=${c.qModel}  grounding=${c.gModel}")
        log("Одобрение LLM — не доказательство. Компилируйте и тестируйте код.")
    }

    private fun log(s: String) { logView.append(s + "\n") }

    private fun copyCode() {
        if (lastCode.isBlank()) return
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("FTR", lastCode))
        Toast.makeText(this, "Код скопирован", Toast.LENGTH_SHORT).show()
    }

    private fun pad() = (resources.displayMetrics.density * 24).toInt()

    private fun keysDialog() {
        val c = loadCfg(this)
        val labels = listOf(
            "GitHub PAT (models:read)", "Модель писателя", "URL писателя",
            "DashScope API key", "Модель критика", "URL критика",
            "Gemini API key", "Модель grounding", "URL Gemini"
        )
        val vals = listOf(
            c.ghToken, c.ghModel, c.ghUrl,
            c.qKey, c.qModel, c.qUrl,
            c.gKey, c.gModel, c.gUrl
        )
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad(), pad() / 2, pad(), pad() / 2)
        }
        val edits = labels.zip(vals).map { (l, v) ->
            EditText(this).apply {
                hint = l
                setText(v)
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            }
        }
        edits.forEach { box.addView(it) }

        AlertDialog.Builder(this)
            .setTitle("Ключи и модели")
            .setView(ScrollView(this).apply { addView(box) })
            .setPositiveButton("Сохранить") { _, _ ->
                fun v(i: Int) = edits[i].text.toString().trim()
                c.ghToken = v(0); c.ghModel = v(1); c.ghUrl = v(2)
                c.qKey = v(3); c.qModel = v(4); c.qUrl = v(5)
                c.gKey = v(6); c.gModel = v(7); c.gUrl = v(8)
                saveCfg(this, c)
                log("ключи сохранены")
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    private fun start() {
        val c = loadCfg(this)
        if (!c.ready()) {
            Toast.makeText(this, "Сначала введите ключи", Toast.LENGTH_SHORT).show()
            keysDialog(); return
        }
        val spec = task.text.toString().trim()
        if (spec.isEmpty()) {
            Toast.makeText(this, "Пустое ТЗ", Toast.LENGTH_SHORT).show(); return
        }

        logView.text = ""
        lastCode = ""
        copyBtn.visibility = View.GONE
        runBtn.isEnabled = false
        bar.visibility = View.VISIBLE

        lifecycleScope.launch {
            val out = withContext(Dispatchers.IO) {
                Pipe(c, Store(this@MainActivity)) { m -> runOnUiThread { log(m) } }.run(spec)
            }
            bar.visibility = View.GONE
            runBtn.isEnabled = true
            lastCode = out.code
            log("${out.tag} ${out.msg}")
            if (out.path.isNotBlank()) log("файлы:\n${out.path}")
            if (out.code.isNotBlank()) copyBtn.visibility = View.VISIBLE
        }
    }
}
