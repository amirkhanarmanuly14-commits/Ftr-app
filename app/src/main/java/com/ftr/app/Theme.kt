package com.ftr.app

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.TextView

object P {
    val bg = Color.parseColor("#000000")
    val card = Color.parseColor("#0D0D12")
    val hi = Color.parseColor("#16161D")
    val line = Color.parseColor("#242430")
    val fg = Color.parseColor("#F2F3F7")
    val dim = Color.parseColor("#7A7A8C")
    val mint = Color.parseColor("#00FFA3")
    val blue = Color.parseColor("#2E9BFF")
    val violet = Color.parseColor("#B47CFF")
    val amber = Color.parseColor("#FFC24B")
    val red = Color.parseColor("#FF4D5E")
}

fun Context.dp(v: Int) = (resources.displayMetrics.density * v).toInt()

fun box(c: Int, r: Float, s: Int? = null) = GradientDrawable().apply {
    cornerRadius = r
    setColor(c)
    if (s != null) setStroke(2, s)
}

fun mix(a: Int, b: Int, r: Float) = GradientDrawable(
    GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(a, b)
).apply { cornerRadius = r }

fun enter(v: View, d: Long = 0L) {
    v.alpha = 0f
    v.translationY = 18f
    v.animate().alpha(1f).translationY(0f).setStartDelay(d).setDuration(260).start()
}

fun Context.txt(s: String, sp: Float, c: Int, b: Boolean = false) = TextView(this).apply {
    text = s
    textSize = sp
    setTextColor(c)
    includeFontPadding = false
    if (b) typeface = Typeface.DEFAULT_BOLD
}

fun Context.btn(s: String, d: GradientDrawable, c: Int, sp: Float, f: () -> Unit) = Button(this).apply {
    text = s
    textSize = sp
    setTextColor(c)
    isAllCaps = false
    background = d
    stateListAnimator = null
    minWidth = 0
    minHeight = 0
    minimumWidth = 0
    minimumHeight = 0
    setPadding(dp(14), dp(11), dp(14), dp(11))
    setOnClickListener { v ->
        v.animate().scaleX(0.95f).scaleY(0.95f).setDuration(70)
            .withEndAction { v.animate().scaleX(1f).scaleY(1f).setDuration(120).start() }
            .start()
        f()
    }
}

fun Context.chip(s: String, c: Int, f: () -> Unit) = TextView(this).apply {
    text = s
    textSize = 12f
    setTextColor(c)
    background = box(P.hi, dp(20).toFloat(), c)
    setPadding(dp(12), dp(7), dp(12), dp(7))
    setOnClickListener { f() }
}

fun Context.edit(h: String, v: String, multi: Boolean = false) = EditText(this).apply {
    setText(v)
    hint = h
    setHintTextColor(P.dim)
    setTextColor(P.fg)
    textSize = 14f
    background = box(P.bg, dp(12).toFloat(), P.line)
    setPadding(dp(12), dp(11), dp(12), dp(11))
    inputType = if (multi) InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
    else InputType.TYPE_CLASS_TEXT
    if (multi) minLines = 2
}
