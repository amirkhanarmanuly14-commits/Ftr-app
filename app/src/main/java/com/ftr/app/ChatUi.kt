package com.ftr.app

import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

fun MainActivity.state() {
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

fun MainActivity.bubble(m: Msg): View {
    if (m.role == "user") {
        val o = LinearLayout(this).apply {
            gravity = Gravity.END
            setPadding(0, dp(6), 0, dp(6))
        }
        o.addView(txt(m.text, 15f, P.fg).apply {
            background = mix(Color.parseColor("#00301F"), Color.parseColor("#001B2E"), dp(17).toFloat())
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
        head.addView(txt(m.lang, 12f, P.mint, true),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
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

fun MainActivity.draw() {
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

fun MainActivity.go(task: String) {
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
    val act = this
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
            Pipe(cf, { act.stop }) { m -> act.runOnUiThread { live.text = m } }.run(task)
        }
        act.list.removeView(holder)
        if (res.first.isNotBlank()) c.msgs.add(Msg("code", res.first, langOf(res.first)))
        c.msgs.add(Msg("note", res.second))
        act.st.save(c)
        act.busy = false
        act.stopB.visibility = View.GONE
        act.sendB.visibility = View.VISIBLE
        act.state()
        act.draw()
    }
}
