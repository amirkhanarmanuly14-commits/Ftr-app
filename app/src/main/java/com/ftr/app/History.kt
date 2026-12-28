package com.ftr.app

import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.appcompat.app.AlertDialog

fun MainActivity.histPanel(): LinearLayout {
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
    hist = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    val sv = ScrollView(this).apply { addView(hist) }
    p.addView(sv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
    return p
}

fun MainActivity.fillHist() {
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
        row.addView(col, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.setOnClickListener { open(c); closeHist() }
        row.addView(chip("✕", P.red) {
            AlertDialog.Builder(this).setTitle("Удалить чат?").setMessage(c.title)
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

fun MainActivity.openHist() {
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

fun MainActivity.closeHist() {
    if (drawer.visibility != View.VISIBLE) return
    scrim.animate().alpha(0f).setDuration(180L)
        .withEndAction { scrim.visibility = View.GONE }.start()
    drawer.animate().translationX(-drawer.width.toFloat()).setDuration(200L)
        .withEndAction { drawer.visibility = View.GONE }.start()
}
