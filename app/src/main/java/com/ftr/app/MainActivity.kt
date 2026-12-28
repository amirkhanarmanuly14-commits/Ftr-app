package com.ftr.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import kotlin.jvm.Volatile

class MainActivity : AppCompatActivity() {

    lateinit var list: LinearLayout
    lateinit var scroll: ScrollView
    lateinit var input: EditText
    lateinit var sendB: Button
    lateinit var stopB: Button
    lateinit var titleV: TextView
    lateinit var statusV: TextView
    lateinit var dot: View
    lateinit var scrim: View
    lateinit var drawer: LinearLayout
    lateinit var hist: LinearLayout
    lateinit var setScroll: ScrollView
    lateinit var setBody: LinearLayout
    lateinit var st: Store
    var cfg = Cfg()
    var chat: Chat? = null
    var busy = false
    @Volatile var stop = false

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        window.statusBarColor = P.bg
        window.navigationBarColor = P.bg
        st = Store(this)
        cfg = load(this)
        buildUi()
        val a = st.all()
        if (a.isEmpty()) newChat() else open(a.first())
    }

    fun open(ch: Chat) {
        chat = ch
        titleV.text = ch.title
        draw()
        state()
    }

    fun newChat() {
        val c = Chat(st.id(), "Новый чат", System.currentTimeMillis(), mutableListOf())
        st.save(c)
        open(c)
        closeHist()
    }

    fun copy(t: String) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("F.T.R", t))
    }

    fun clip(): String {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val c = cm.primaryClip ?: return ""
        return if (c.itemCount > 0) c.getItemAt(0).coerceToText(this).toString() else ""
    }

    fun openUrl(u: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u)))
        } catch (e: Exception) {
            copy(u)
            toast("Ссылка скопирована")
        }
    }

    fun toast(t: String) {
        Toast.makeText(this, t, Toast.LENGTH_SHORT).show()
    }
}
