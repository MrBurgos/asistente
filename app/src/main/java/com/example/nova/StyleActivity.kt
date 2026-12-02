package com.example.nova

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*

class StyleActivity : Activity() {
    private val BG = 0xFF14111F.toInt()
    private val CARD = 0xFF1F1B33.toInt()
    private val FIELD = 0xFF2A2545.toInt()
    private val TEXT = 0xFFF2F0FF.toInt()
    private val SUB = 0xFF9C97B8.toInt()
    private val ACCENT = 0xFF7C5CFF.toInt()
    private val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    private val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
    private val PALETTE = intArrayOf(
        0xFF7C5CFF.toInt(), 0xFFFF6B9A.toInt(), 0xFF4DABF7.toInt(), 0xFF51CF66.toInt(),
        0xFFFFB84D.toInt(), 0xFFFF6B6B.toInt(), 0xFFF2F0FF.toInt(), 0xFF2B2250.toInt()
    )

    private lateinit var preview: MascotView
    private lateinit var looksBox: LinearLayout
    private lateinit var sizeLabel: TextView
    private lateinit var sizeBar: SeekBar
    private var style = MascotStyle()
    private var previewMood = Mood.IDLE
    private val refreshers = mutableListOf<() -> Unit>()

    // ---------- helpers de interfaz ----------
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun bg(color: Int, r: Int) = GradientDrawable().apply { setColor(color); cornerRadius = dp(r).toFloat() }
    private fun label(t: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = t; textSize = size; setTextColor(color); if (bold) typeface = Typeface.DEFAULT_BOLD
    }
    private fun pill(t: String, color: Int, onClick: () -> Unit) = TextView(this).apply {
        text = t; setTextColor(Color.WHITE); textSize = 13f; gravity = Gravity.CENTER
        setPadding(dp(14), dp(8), dp(14), dp(8)); background = bg(color, 18)
        setOnClickListener { onClick() }
    }
    private fun spaced(v: View) = v.apply {
        layoutParams = LinearLayout.LayoutParams(WRAP, WRAP).apply { marginEnd = dp(8); topMargin = dp(8) }
    }
    private fun card(vararg children: View) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(14), dp(16), dp(14))
        background = bg(CARD, 20)
        layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(14) }
        children.forEach { addView(it) }
    }
    private fun hscroll(v: View) = HorizontalScrollView(this).apply {
        isHorizontalScrollBarEnabled = false; addView(v)
    }
    private fun dlg() = AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
    private fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_SHORT).show()

    private fun <T> chips(items: List<Pair<String, T>>, current: () -> T, pick: (T) -> Unit): View {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val views = items.map { (name, v) -> spaced(pill(name, FIELD) { pick(v) }).also { row.addView(it) } }
        refreshers.add {
            items.forEachIndexed { i, p -> views[i].background = bg(if (current() == p.second) ACCENT else FIELD, 18) }
        }
        return hscroll(row)
    }

    private fun swatch(color: Int, onClick: () -> Unit) = View(this).apply {
        background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(color); setStroke(dp(1), 0x55FFFFFF) }
        layoutParams = LinearLayout.LayoutParams(dp(30), dp(30)).apply { marginEnd = dp(8) }
        setOnClickListener { onClick() }
    }

    private fun colorRow(name: String, get: () -> Int, set: (Int) -> Unit): View {
        val cur = View(this).apply {
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(get()); setStroke(dp(2), 0xAAFFFFFF.toInt()) }
            layoutParams = LinearLayout.LayoutParams(dp(22), dp(22)).apply { marginEnd = dp(10) }
        }
        refreshers.add { (cur.background as GradientDrawable).setColor(get()) }
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(10), 0, dp(6)); addView(cur); addView(label(name, 14f, TEXT))
        }
        val sw = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            PALETTE.forEach { col -> addView(swatch(col) { set(col) }) }
            addView(TextView(this@StyleActivity).apply {
                text = "🎨"; textSize = 15f; gravity = Gravity.CENTER; background = bg(FIELD, 15)
                layoutParams = LinearLayout.LayoutParams(dp(30), dp(30))
                setOnClickListener { showColorDialog(get(), set) }
            })
        }
        return LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; addView(top); addView(hscroll(sw)) }
    }

    private fun showColorDialog(initial: Int, set: (Int) -> Unit) {
        val hsv = FloatArray(3); Color.colorToHSV(initial, hsv)
        val box = View(this).apply {
            setBackgroundColor(Color.HSVToColor(hsv)); layoutParams = LinearLayout.LayoutParams(MATCH, dp(48))
        }
        fun bar(title: String, mx: Int, init: Int, onChange: (Int) -> Unit): View {
            val sb = SeekBar(this).apply {
                max = mx; progress = init
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(s: SeekBar?, p: Int, u: Boolean) {
                        onChange(p); box.setBackgroundColor(Color.HSVToColor(hsv))
                    }
                    override fun onStartTrackingTouch(s: SeekBar?) {}
                    override fun onStopTrackingTouch(s: SeekBar?) {}
                })
            }
            return LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; addView(label(title, 12f, SUB)); addView(sb) }
        }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(10), dp(20), 0)
            addView(box)
            addView(bar("Tono", 360, hsv[0].toInt()) { hsv[0] = it.toFloat() })
            addView(bar("Intensidad", 100, (hsv[1] * 100).toInt()) { hsv[1] = it / 100f })
            addView(bar("Brillo", 100, (hsv[2] * 100).toInt()) { hsv[2] = it / 100f })
        }
        dlg().setTitle("Color").setView(col)
            .setPositiveButton("Usar") { _, _ -> set(Color.HSVToColor(hsv)) }
            .setNegativeButton("Cancelar", null).show()
    }

    private fun askText(title: String, hint: String, ok: String, onOk: (String) -> Unit) {
        val et = EditText(this).apply { this.hint = hint; setSingleLine(true) }
        dlg().setTitle(title).setView(et)
            .setPositiveButton(ok) { _, _ -> onOk(et.text.toString()) }
            .setNegativeButton("Cancelar", null).show()
    }

    // ---------- estado ----------
    private fun update(s: MascotStyle) {
        style = s; preview.style = s
        MascotStyle.save(this, s)
        if (CompanionService.running)
            startService(Intent(this, CompanionService::class.java).setAction("RELOAD"))
        refreshAll()
    }
    private fun refreshAll() = refreshers.forEach { it() }

    private fun refreshLooks() {
        looksBox.removeAllViews()
        val names = MascotStyle.looks(this).keys().asSequence().toList()
        if (names.isEmpty()) looksBox.addView(label("Aún no tienes looks guardados.", 13f, SUB))
        names.forEach { n ->
            val p = spaced(pill(n, FIELD) {
                MascotStyle.fromCode(MascotStyle.looks(this@StyleActivity).optString(n))?.let { update(it) }
            })
            p.setOnLongClickListener {
                dlg().setTitle("¿Borrar «$n»?")
                    .setPositiveButton("Borrar") { _, _ -> MascotStyle.deleteLook(this@StyleActivity, n); refreshLooks() }
                    .setNegativeButton("Cancelar", null).show()
                true
            }
            looksBox.addView(p)
        }
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.statusBarColor = BG; window.navigationBarColor = BG
        style = MascotStyle.load(this)
        preview = MascotView(this); preview.style = style

        val head = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            addView(pill("‹ Atrás", FIELD) { finish() })
            addView(label("Tu mascota", 22f, TEXT, true), LinearLayout.LayoutParams(WRAP, WRAP).apply { marginStart = dp(14) })
        }

        val previewBox = FrameLayout(this).apply {
            addView(preview, FrameLayout.LayoutParams(dp(140), dp(140), Gravity.CENTER))
        }
        val moods = chips(
            listOf("Normal" to Mood.IDLE, "Pensando" to Mood.THINKING, "Contenta" to Mood.HAPPY,
                   "Triste" to Mood.SAD, "Dormida" to Mood.SLEEPY),
            { previewMood }
        ) { previewMood = it; preview.mood = it; refreshAll() }
        val previewCard = card(previewBox, moods)

        val colors = card(
            label("COLORES", 12f, SUB, true),
            colorRow("Cuerpo", { style.body }) { update(style.copy(body = it)) },
            colorRow("Orejas", { style.ear }) { update(style.copy(ear = it)) },
            colorRow("Pantalla", { style.screen }) { update(style.copy(screen = it)) },
            colorRow("Acento (antena y accesorios)", { style.accent }) { update(style.copy(accent = it)) }
        )

        sizeLabel = label("", 14f, TEXT).apply { setPadding(0, dp(12), 0, 0) }
        sizeBar = SeekBar(this).apply {
            max = 72; progress = style.size - 56
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, u: Boolean) { sizeLabel.text = "Tamaño: ${56 + p}" }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {
                    val v = 56 + (s?.progress ?: 32)
                    if (v != style.size) update(style.copy(size = v))
                }
            })
        }
        refreshers.add {
            sizeLabel.text = "Tamaño: ${style.size}"
            if (sizeBar.progress != style.size - 56) sizeBar.progress = style.size - 56
        }

        fun sub(t: String) = label(t, 14f, TEXT).apply { setPadding(0, dp(10), 0, 0) }
        val shape = card(
            label("FORMA", 12f, SUB, true),
            sub("Orejas"), chips(EarShape.values().map { it.label to it }, { style.ears }) { update(style.copy(ears = it)) },
            sub("Ojos"), chips(EyeStyle.values().map { it.label to it }, { style.eyes }) { update(style.copy(eyes = it)) },
            sub("Accesorio"), chips(Accessory.values().map { it.label to it }, { style.accessory }) { update(style.copy(accessory = it)) },
            sizeLabel, sizeBar,
            label("El tamaño se aplica al soltar.", 12f, SUB)
        )

        looksBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(spaced(pill("Guardar look", ACCENT) {
                askText("Nombre del look", "Ej: Gatito", "Guardar") { n ->
                    if (MascotStyle.putLook(this@StyleActivity, n, style)) { refreshLooks(); toast("Guardado") }
                    else toast("Máximo ${MascotStyle.MAX_LOOKS} looks")
                }
            }))
            addView(spaced(pill("Copiar código", FIELD) {
                (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                    .setPrimaryClip(ClipData.newPlainText("look", style.toCode()))
                toast("Código copiado")
            }))
            addView(spaced(pill("Importar", FIELD) {
                askText("Pega un código", "PA1:…", "Importar") { code ->
                    val s = MascotStyle.fromCode(code)
                    if (s == null) toast("Código no válido") else update(s)
                }
            }))
            addView(spaced(pill("Restablecer", FIELD) { update(MascotStyle()) }))
        }
        val looksCard = card(
            label("LOOKS", 12f, SUB, true), hscroll(actions),
            label("Guardados (mantén pulsado para borrar)", 12f, SUB).apply { setPadding(0, dp(12), 0, dp(4)) },
            looksBox
        )

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(16), dp(18), dp(24))
            addView(head); addView(previewCard); addView(colors); addView(shape); addView(looksCard)
        }
        setContentView(ScrollView(this).apply { setBackgroundColor(BG); addView(root) })
        refreshAll(); refreshLooks()
    }
}
