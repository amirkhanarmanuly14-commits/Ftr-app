package com.ftr.app

import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Switch

fun MainActivity.modelList(target: EditText) {
    val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    MODELS.forEach { m ->
        col.addView(chip(m, P.violet) {
            target.setText(m)
            toast("Модель подставлена")
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })
    }
    setBody.addView(col)
}

fun MainActivity.openSet() {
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
    g.addView(txt("Открой openrouter.ai/keys → войди через Google или GitHub → Create Key → " +
        "имя любое → Create → скопируй ключ sk-or-v1-… → вставь в поле ниже. " +
        "ОДИН ключ работает для всех трёх моделей. Карта не нужна.", 12.5f, P.dim))
    g.addView(gap(8))
    g.addView(btn("openrouter.ai/keys →", box(P.hi, dp(12).toFloat(), P.blue), P.blue, 13.5f) {
        openUrl("https://openrouter.ai/keys")
    })
    g.addView(gap(14))
    g.addView(txt("2. Три модели", 14f, P.fg, true))
    g.addView(gap(4))
    g.addView(txt("Писатель пишет код, критик проверяет, третья модель смотрит финально. " +
        "Ставь им РАЗНЫЕ модели — тогда проверка настоящая. Бесплатные помечены :free, " +
        "стоят 0, около 50 запросов в сутки. Ошибка 429 — лимит на сегодня.", 12.5f, P.dim))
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
    setBody.addView(kf)
    setBody.addView(gap(8))
    val kr = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
    kr.addView(chip("Вставить из буфера", P.blue) {
        val t = clip()
        if (t.isBlank()) toast("Буфер пуст") else { kf.setText(t.trim()); toast("Вставлено") }
    })
    kr.addView(chip("Очистить", P.red) { kf.setText("") })
    setBody.addView(kr)
    setBody.addView(gap(16))

    setBody.addView(txt("Модель 1 · писатель", 16f, P.mint, true))
    setBody.addView(gap(8))
    val wm = edit("Модель", cfg.writer)
    setBody.addView(wm)
    setBody.addView(gap(8))
    modelList(wm)
    setBody.addView(gap(16))

    val rev = Switch(this).apply {
        text = "Проверять код второй моделью"
        setTextColor(P.fg)
        textSize = 14f
        isChecked = cfg.review
    }
    setBody.addView(rev)
    setBody.addView(gap(10))
    setBody.addView(txt("Модель 2 · критик", 16f, P.mint, true))
    setBody.addView(gap(8))
    val cm = edit("Модель", cfg.critic)
    setBody.addView(cm)
    setBody.addView(gap(8))
    modelList(cm)
    setBody.addView(gap(16))

    setBody.addView(txt("Модель 3 · финальный проверяющий", 16f, P.mint, true))
    setBody.addView(gap(8))
    val vm = edit("Модель", cfg.verifier)
    setBody.addView(vm)
    setBody.addView(gap(8))
    modelList(vm)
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
        cfg.verifier = vm.text.toString().trim().ifBlank { "openrouter/free" }
        cfg.review = rev.isChecked
        save(this, cfg)
        state()
        toast("Сохранено")
        closeSet()
    })
    setBody.addView(gap(20))
    setBody.addView(txt("Ключ хранится только на этом телефоне. " +
        "Не публикуй его в чатах и не коммить в репозиторий.", 12f, P.amber))

    setScroll.visibility = android.view.View.VISIBLE
    setScroll.alpha = 0f
    setScroll.translationY = 24f
    setScroll.animate().alpha(1f).translationY(0f).setDuration(220L).start()
    setScroll.post { setScroll.scrollTo(0, 0) }
}

fun MainActivity.closeSet() {
    setScroll.animate().alpha(0f).translationY(24f).setDuration(170L)
        .withEndAction { setScroll.visibility = android.view.View.GONE }.start()
}
