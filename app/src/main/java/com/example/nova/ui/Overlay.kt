package com.example.nova.ui

import android.app.Service
import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.WindowManager.LayoutParams as WLP
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.example.nova.Config
import com.example.nova.MascotStyle
import com.example.nova.MascotView
import com.example.nova.Mood
import com.example.nova.data.Msg
import com.example.nova.session.Session
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Todo lo que se ve encima de otras apps: la mascota, su burbuja (confirmaciones y avisos con el chat
 * oculto) y la ventana de chat. Orden de capas: chat (abajo), burbuja, mascota (arriba).
 * Es la única "superficie" de mensajes: nada de cuadros duplicados.
 */
class Overlay(private val svc: Service) : Session.Ui {

    private val PANEL = 0xF2231F3A.toInt()
    private val FIELD = 0xFF2A2545.toInt()
    private val TEXT = 0xFFF2F0FF.toInt()
    private val SUB = 0xFF9C97B8.toInt()
    private val ACCENT = 0xFF7C5CFF.toInt()
    private val MATCH = LinearLayout.LayoutParams.MATCH_PARENT
    private val WRAP = LinearLayout.LayoutParams.WRAP_CONTENT

    private val wm = svc.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val h = Handler(Looper.getMainLooper())
    private val session = Session(svc.applicationContext, this)
    private var look = MascotStyle.load(svc)
    private var working = false

    // mascota
    private lateinit var mascot: MascotView
    private lateinit var mlp: WLP
    // burbuja
    private lateinit var bubbleRoot: LinearLayout
    private lateinit var bubbleText: TextView
    private lateinit var confirmRow: LinearLayout
    private lateinit var blp: WLP
    private var bubbleShown = false
    private var hiding = false
    private var confirming = false
    private var confirmAnswer: ((Boolean) -> Unit)? = null
    // chat
    private lateinit var chatRoot: LinearLayout
    private lateinit var chatLp: WLP
    private lateinit var chatList: LinearLayout
    private lateinit var chatScroll: ScrollView
    private lateinit var chatInput: EditText
    private lateinit var chatStatus: TextView
    private lateinit var chatStop: TextView

    private val toIdle = Runnable { mascot.mood = Mood.IDLE; resetSleep() }
    private val fallAsleep = Runnable { if (!working) mascot.mood = Mood.SLEEPY }
    private val hideBubble = Runnable {
        if (!confirming) {
            hiding = true
            bubbleRoot.animate().alpha(0f).setDuration(200).withEndAction {
                if (hiding) { bubbleRoot.visibility = View.GONE; bubbleShown = false }
            }.start()
        }
    }

    private fun dp(v: Int) = (v * svc.resources.displayMetrics.density).toInt()
    private fun bg(color: Int, r: Int) = GradientDrawable().apply { setColor(color); cornerRadius = dp(r).toFloat() }
    private fun wrapLp(marginStart: Int = 0) =
        LinearLayout.LayoutParams(WRAP, WRAP).apply { this.marginStart = marginStart }

    // ------------------------------------------------------------------ ciclo de vida

    fun start() {
        buildChat()
        buildBubble()
        buildMascot()
        say("¡Hola! Soy " + Config.name(svc) + ". Tócame para hablar.", 4000)
        resetSleep()
    }

    fun destroy() {
        h.removeCallbacksAndMessages(null)
        runCatching { wm.removeView(mascot) }
        runCatching { wm.removeView(bubbleRoot) }
        runCatching { wm.removeView(chatRoot) }
    }

    fun applyStyle() {
        look = MascotStyle.load(svc)
        mascot.style = look
        val m = dp(look.size)
        mlp.width = m; mlp.height = m
        wm.updateViewLayout(mascot, mlp)
        if (bubbleShown) placeBubble()
    }

    // ------------------------------------------------------------------ mascota

    private var sx = 0; private var sy = 0; private var dx = 0f; private var dy = 0f
    private var moved = false; private var longPressed = false
    private val longPress = Runnable { longPressed = true; if (working) session.stop() }

    private fun buildMascot() {
        mascot = MascotView(svc)
        mascot.style = look
        val m = dp(look.size)
        mlp = WLP(m, m, WLP.TYPE_APPLICATION_OVERLAY, WLP.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.START; x = dp(16); y = dp(200)
        }
        mascot.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    sx = mlp.x; sy = mlp.y; dx = e.rawX; dy = e.rawY; moved = false; longPressed = false
                    h.postDelayed(longPress, 700)
                }
                MotionEvent.ACTION_MOVE -> {
                    val mx = (e.rawX - dx).toInt(); val my = (e.rawY - dy).toInt()
                    if (abs(mx) > dp(6) || abs(my) > dp(6)) { moved = true; h.removeCallbacks(longPress) }
                    if (moved) {
                        mlp.x = sx + mx; mlp.y = sy + my
                        wm.updateViewLayout(mascot, mlp)
                        if (bubbleShown) placeBubble()
                    }
                }
                MotionEvent.ACTION_UP -> {
                    h.removeCallbacks(longPress)
                    if (!moved && !longPressed) { wake(); onTap() }
                }
                MotionEvent.ACTION_CANCEL -> h.removeCallbacks(longPress)
            }
            true
        }
        wm.addView(mascot, mlp)
    }

    private fun onTap() {
        when {
            confirming -> {}
            chatVisible() -> hideChat()
            else -> showChat()
        }
    }

    private fun resetSleep() { h.removeCallbacks(fallAsleep); h.postDelayed(fallAsleep, 90_000) }
    private fun wake() { if (mascot.mood == Mood.SLEEPY) mascot.mood = Mood.IDLE; resetSleep() }

    // ------------------------------------------------------------------ burbuja

    private fun chip(label: String, color: Int, onClick: () -> Unit) = TextView(svc).apply {
        text = label; setTextColor(0xFFFFFFFF.toInt()); textSize = 14f; gravity = Gravity.CENTER
        setPadding(dp(20), dp(8), dp(20), dp(8)); background = bg(color, 18)
        layoutParams = wrapLp(dp(8))
        setOnClickListener { onClick() }
    }

    private fun buildBubble() {
        bubbleText = TextView(svc).apply {
            textSize = 14f; setTextColor(TEXT); maxLines = 5; ellipsize = TextUtils.TruncateAt.END
        }
        confirmRow = LinearLayout(svc).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.END; visibility = View.GONE
            setPadding(0, dp(8), 0, 0)
            addView(chip("No", 0xFF4A4568.toInt()) { answerConfirm(false) })
            addView(chip("Sí", ACCENT) { answerConfirm(true) })
        }
        bubbleRoot = LinearLayout(svc).apply {
            orientation = LinearLayout.VERTICAL; visibility = View.GONE; alpha = 0f
            setPadding(dp(14), dp(10), dp(14), dp(10)); background = bg(PANEL, 16)
            addView(bubbleText); addView(confirmRow)
        }
        blp = WLP(WLP.WRAP_CONTENT, WLP.WRAP_CONTENT, WLP.TYPE_APPLICATION_OVERLAY,
            WLP.FLAG_NOT_FOCUSABLE or WLP.FLAG_NOT_TOUCHABLE, PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START }
        wm.addView(bubbleRoot, blp)
    }

    private fun say(t: String, ms: Long, confirm: Boolean = false) {
        h.removeCallbacks(hideBubble)
        hiding = false
        bubbleRoot.animate().cancel()
        confirming = confirm
        bubbleText.text = t
        confirmRow.visibility = if (confirm) View.VISIBLE else View.GONE
        blp.flags = if (confirm) WLP.FLAG_NOT_FOCUSABLE else (WLP.FLAG_NOT_FOCUSABLE or WLP.FLAG_NOT_TOUCHABLE)
        placeBubble()
        if (!bubbleShown) { bubbleRoot.alpha = 0f; bubbleRoot.visibility = View.VISIBLE; bubbleShown = true }
        bubbleRoot.animate().alpha(1f).setDuration(150).start()
        if (ms > 0) h.postDelayed(hideBubble, ms)
    }

    /** Al costado de la mascota (el lado con más espacio), centrada con ella. */
    private fun placeBubble() {
        val dm = svc.resources.displayMetrics
        val m = dp(look.size); val gap = dp(6)
        val roomRight = dm.widthPixels - (mlp.x + m) - gap - dp(8)
        val roomLeft = mlp.x - gap - dp(8)
        val right = roomRight >= roomLeft
        val room = max(if (right) roomRight else roomLeft, dp(140))
        val maxW = min(dp(260), room)
        bubbleText.maxWidth = maxW - dp(28)
        bubbleRoot.measure(
            View.MeasureSpec.makeMeasureSpec(maxW, View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        val bw = bubbleRoot.measuredWidth; val bh = bubbleRoot.measuredHeight
        val x = if (right) mlp.x + m + gap else mlp.x - bw - gap
        blp.x = x.coerceIn(dp(4), max(dp(4), dm.widthPixels - bw - dp(4)))
        blp.y = (mlp.y + (m - bh) / 2).coerceIn(dp(24), max(dp(24), dm.heightPixels - bh - dp(24)))
        wm.updateViewLayout(bubbleRoot, blp)
    }

    private fun answerConfirm(ok: Boolean) {
        confirming = false
        val a = confirmAnswer
        confirmAnswer = null
        a?.invoke(ok)
        say(if (ok) "Ok, sigo…" else "Cancelado.", 2500)
    }

    // ------------------------------------------------------------------ chat

    private fun chatVisible() = chatRoot.visibility == View.VISIBLE

    private fun pillText(label: String, color: Int, onClick: () -> Unit) = TextView(svc).apply {
        text = label; setTextColor(0xFFFFFFFF.toInt()); textSize = 13f; gravity = Gravity.CENTER
        setPadding(dp(12), dp(7), dp(12), dp(7)); background = bg(color, 16)
        setOnClickListener { onClick() }
    }

    private fun buildChat() {
        val dm = svc.resources.displayMetrics
        val height = min((dm.heightPixels * 0.45f).toInt(), dp(380))

        chatList = LinearLayout(svc).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(10), dp(6), dp(10), dp(6))
        }
        chatScroll = ScrollView(svc).apply { addView(chatList) }

        val title = TextView(svc).apply {
            text = Config.name(svc); textSize = 16f; setTextColor(TEXT); typeface = Typeface.DEFAULT_BOLD
        }
        val header = LinearLayout(svc).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(10), dp(10), dp(4))
            addView(title, LinearLayout.LayoutParams(0, WRAP, 1f))
            addView(pillText("Ocultar", FIELD) { hideChat() }, wrapLp())
            addView(pillText("Cerrar chat", FIELD) { session.close() }, wrapLp(dp(8)))
        }

        chatStatus = TextView(svc).apply {
            textSize = 12f; setTextColor(SUB); maxLines = 1; ellipsize = TextUtils.TruncateAt.END
        }
        chatStop = pillText("Detener", 0xFFB3425A.toInt()) { session.stop() }
        chatStop.visibility = View.GONE
        val statusRow = LinearLayout(svc).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(2), dp(10), dp(2))
            addView(chatStatus, LinearLayout.LayoutParams(0, WRAP, 1f))
            addView(chatStop, wrapLp())
        }

        chatInput = EditText(svc).apply {
            hint = "Escribe…"; setHintTextColor(SUB); setTextColor(TEXT); textSize = 15f
            setSingleLine(true); imeOptions = EditorInfo.IME_ACTION_SEND
            background = bg(FIELD, 20); setPadding(dp(14), dp(8), dp(14), dp(8))
            setOnEditorActionListener { _, id, _ ->
                if (id == EditorInfo.IME_ACTION_SEND) { sendFromInput(); true } else false
            }
        }
        val sendBtn = TextView(svc).apply {
            text = "➤"; textSize = 16f; setTextColor(0xFFFFFFFF.toInt()); gravity = Gravity.CENTER
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(ACCENT) }
            setOnClickListener { sendFromInput() }
        }
        val inputRow = LinearLayout(svc).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(4), dp(10), dp(10))
            addView(chatInput, LinearLayout.LayoutParams(0, WRAP, 1f))
            addView(sendBtn, LinearLayout.LayoutParams(dp(42), dp(42)).apply { marginStart = dp(8) })
        }

        chatRoot = LinearLayout(svc).apply {
            orientation = LinearLayout.VERTICAL; visibility = View.GONE; background = bg(PANEL, 22)
            addView(header)
            addView(chatScroll, LinearLayout.LayoutParams(MATCH, 0, 1f))
            addView(statusRow)
            addView(inputRow)
        }
        chatLp = WLP(WLP.MATCH_PARENT, height, WLP.TYPE_APPLICATION_OVERLAY,
            WLP.FLAG_NOT_TOUCH_MODAL or WLP.FLAG_NOT_FOCUSABLE or WLP.FLAG_NOT_TOUCHABLE, PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            horizontalMargin = 0.03f; y = dp(48)
            softInputMode = WLP.SOFT_INPUT_ADJUST_NOTHING
        }
        wm.addView(chatRoot, chatLp)   // se agrega primero: queda debajo de burbuja y mascota
    }

    private fun showChat() {
        chatRoot.visibility = View.VISIBLE
        chatList.removeAllViews()
        session.history().forEach { addBubble(it) }
        applyChatState()
    }

    private fun hideChat() {
        hideKeyboard()
        chatRoot.visibility = View.GONE
        applyChatState()
    }

    /** Visible y sin trabajo en curso = enfocable (se puede escribir). Trabajando = no enfocable,
     *  para que la app de abajo siga siendo la ventana activa que el agente lee. */
    private fun applyChatState() {
        var f = WLP.FLAG_NOT_TOUCH_MODAL
        if (!chatVisible() || working) f = f or WLP.FLAG_NOT_FOCUSABLE
        if (!chatVisible()) f = f or WLP.FLAG_NOT_TOUCHABLE
        chatLp.flags = f
        wm.updateViewLayout(chatRoot, chatLp)
        chatInput.isEnabled = !working
        chatInput.hint = if (working) "Trabajando…" else "Escribe…"
        chatStop.visibility = if (working) View.VISIBLE else View.GONE
    }

    private fun hideKeyboard() {
        val imm = svc.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(chatInput.windowToken, 0)
    }

    private fun sendFromInput() {
        val t = chatInput.text.toString().trim()
        if (t.isEmpty()) return
        chatInput.setText("")
        session.send(t)
    }

    private fun addBubble(m: Msg) {
        val tv = TextView(svc).apply {
            text = m.text; textSize = 14f; setPadding(dp(12), dp(8), dp(12), dp(8))
        }
        val lp = LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = dp(4) }
        when (m.role) {
            "user" -> {
                tv.setTextColor(0xFFFFFFFF.toInt()); tv.background = bg(ACCENT, 16)
                lp.gravity = Gravity.END; lp.marginStart = dp(48)
            }
            "assistant" -> {
                tv.setTextColor(TEXT); tv.background = bg(FIELD, 16)
                lp.gravity = Gravity.START; lp.marginEnd = dp(48)
            }
            else -> {
                tv.setTextColor(SUB); tv.textSize = 12f
                lp.gravity = Gravity.START; lp.marginEnd = dp(24)
            }
        }
        chatList.addView(tv, lp)
        while (chatList.childCount > 80) chatList.removeViewAt(0)
        chatScroll.post { chatScroll.fullScroll(View.FOCUS_DOWN) }
    }

    // ------------------------------------------------------------------ Session.Ui

    override fun onMessage(m: Msg) {
        if (chatVisible()) addBubble(m)
        else if (m.role == "assistant") say(m.text.take(220), 7000)
    }

    override fun onStatus(text: String?) {
        chatStatus.text = text ?: ""
        if (text != null && !chatVisible() && !confirming) say(text, 4000)
    }

    override fun onMood(mood: Mood) {
        mascot.mood = mood
        h.removeCallbacks(toIdle)
        if (mood == Mood.HAPPY || mood == Mood.SAD) h.postDelayed(toIdle, 6000)
    }

    override fun onWorking(working: Boolean) {
        this.working = working
        if (working) hideKeyboard()
        applyChatState()
    }

    override fun onConfirm(question: String, answer: (Boolean) -> Unit) {
        confirmAnswer = answer
        mascot.mood = Mood.THINKING
        say(question, 0, true)
    }

    override fun onClosed() {
        working = false
        hideChat()
        chatList.removeAllViews()
        mascot.mood = Mood.IDLE
        say("Chat cerrado. Toca para empezar otro.", 3500)
    }
}
