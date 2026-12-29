package com.ftr.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

fun fences(s: String): String {
    val t = s.trim()
    if (!t.contains("```")) return t
    val a = t.indexOf("```")
    val n = t.indexOf('\n', a)
    val z = t.lastIndexOf("```")
    if (n < 0) return t
    return if (z > n) t.substring(n + 1, z).trim() else t.substring(n + 1).trim()
}

fun langOf(c: String): String {
    val t = c.lowercase()
    return when {
        t.contains("def ") || t.contains("print(") -> "python"
        t.contains("fun ") && t.contains("val ") -> "kotlin"
        t.contains("function ") || t.contains("const ") -> "javascript"
        t.contains("#include") -> "cpp"
        t.contains("select ") -> "sql"
        else -> "code"
    }
}

class Pipe(val c: Cfg, val stop: () -> Boolean, val log: (String) -> Unit) {
    fun run(task: String): Pair<String, String> {
        var code = ""
        var prev = ""
        var notes = ""
        var status = "Ревью не пройдено"
        try {
            for (i in 1..c.tries) {
                if (stop()) return code to "Остановлено"
                log("Попытка $i/${c.tries} · писатель пишет…")
                val sys = "Return ONLY complete runnable source code. No fences, no commentary, no TODO."
                val u = if (prev.isBlank()) task
                else "$task\n\nPREVIOUS (REJECTED):\n$prev\n\nFIX THESE DEFECTS:\n$notes"
                code = fences(Net.ask(c.writer, c.key, sys, u))
                if (code.isBlank()) throw Exception("Модель вернула пустой ответ")
                if (!c.review) { status = "Готово без ревью"; break }
                if (stop()) return code to "Остановлено"
                log("Попытка $i/${c.tries} · критик проверяет…")
                val rs = "Reply line 1 exactly VERDICT: APPROVED or VERDICT: REJECTED, then concrete defects if rejected."
                val v = Net.ask(c.critic, c.key, rs, "TASK:\n$task\n\nCODE:\n$code")
                if (v.uppercase().contains("VERDICT: APPROVED")) {
                    status = "Одобрено критиком с попытки $i"
                    break
                }
                notes = v
                prev = code
                log("Критик отклонил (попытка $i)")
            }
            if (code.isNotBlank() && !stop()) {
                log("Третья модель проверяет…")
                try {
                    val vs = "You are a final safety reviewer. Reply line 1 exactly VERDICT: OK or VERDICT: FIX, then brief reasons."
                    val vv = Net.ask(c.verifier, c.key, vs, "TASK:\n$task\n\nCODE:\n$code")
                    status = if (vv.uppercase().contains("VERDICT: OK"))
                        status + "\nТретья модель: замечаний нет"
                    else status + "\nТретья модель: есть замечания\n" + vv.take(600)
                } catch (e: Exception) {
                    status = status + "\nТретья модель: недоступна"
                }
            }
        } catch (e: Exception) {
            status = e.message ?: "Ошибка запроса"
        }
        return code to status
    }
}

data class Msg(val role: String, val text: String, val lang: String = "")

class Chat(val id: String, var title: String, val time: Long, val msgs: MutableList<Msg>)

class Store(ctx: Context) {
    private val dir = File(ctx.filesDir, "chats").apply { mkdirs() }

    fun id() = System.currentTimeMillis().toString(36) + (10..99).random()

    fun save(ch: Chat) {
        val a = JSONArray()
        ch.msgs.forEach {
            a.put(JSONObject().put("r", it.role).put("t", it.text).put("l", it.lang))
        }
        File(dir, ch.id + ".json").writeText(
            JSONObject().put("id", ch.id).put("title", ch.title)
                .put("time", ch.time).put("m", a).toString()
        )
    }

    fun del(id: String) { File(dir, "$id.json").delete() }

    fun all(): List<Chat> {
        val out = mutableListOf<Chat>()
        dir.listFiles()?.forEach { f ->
            try {
                val j = JSONObject(f.readText())
                val a = j.getJSONArray("m")
                val ms = mutableListOf<Msg>()
                for (i in 0 until a.length()) {
                    val o = a.getJSONObject(i)
                    ms.add(Msg(o.getString("r"), o.getString("t"), o.optString("l", "")))
                }
                out.add(Chat(j.getString("id"), j.getString("title"), j.getLong("time"), ms))
            } catch (e: Exception) { }
        }
        return out.sortedByDescending { it.time }
    }
}
