package com.ftr.app

import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

fun MainActivity.gap(h: Int): View {
    val v = View(this)
    v.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(h))
    return v
}

fun MainActivity.ic(g: String, f: () -> Unit): TextView {
    val v = TextView(this).apply {
        text = g
        textSize = 19f
        setTextColor(P.fg)
        gravity = Gravity.CENTER
        background = box(P.hi, dp(12).toFloat(), P.line)
        setOnClickListener { f() }
    }
    v.layoutParams = LinearLayout.LayoutParams(dp(41), dp(41)).apply {
        leftMargin = dp(4)
        rightMargin = dp(4)
    }
    return v
}

fun MainActivity.buildUi() {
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
    bar.addView(mid, LinearLayout.LayoutParams(
        0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { leftMargin = dp(10) })
    bar.addView(ic("＋") { newChat() })
    bar.addView(ic("⚙") { openSet() })
    col.addView(bar)
    col.addView(View(this).apply { background = mix(P.mint, P.violet, 0f) },
        LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(2)))

    list = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(14), dp(10), dp(14), dp(10))
    }
    scroll = ScrollView(this).apply {
        isScrollbarFadingEnabled = false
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
    cr.addView(input, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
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

    setBody = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(16), dp(16), dp(40))
    }
    setScroll = ScrollView(this).apply {
        setBackgroundColor(P.bg)
        visibility = View.GONE
        addView(setBody)
    }
    root.addView(setScroll, FrameLayout.LayoutParams(
        FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
    setContentView(root)
}
