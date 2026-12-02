package com.example.nova

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.example.nova.control.ControlService
import com.example.nova.data.Db

class MainActivity : Activity() {
    private val BG = 0xFF14111F.toInt()
    private val CARD = 0xFF1F1B33.toInt()
    private val FIELD = 0xFF2A2545.toInt()
    private val TEXT = 0xFFF2F0FF.toInt()
    private val SUB = 0xFF9C97B8.toInt()
    private val ACCENT = 0xFF7C5CFF.toInt()
    private val OK = 0xFF5CE08A.toInt()
    private val WARN = 0xFFFFB84D.toInt()
    private val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    private val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
    private val handler = Handler(Looper.getMainLooper())

    private lateinit var prefs: SharedPreferences
    private lateinit var mascotView: MascotView
    private lateinit var accStatus: TextView
    private lateinit var ovStatus: TextView
    private lateinit var mascotBtn: TextView
    private lateinit var nameF: EditText
    private lateinit var userF: EditText
    private lateinit var personaF: EditText
    private lateinit var urlF: EditText
    private lateinit var modelF: EditText
    private lateinit var keyF: EditText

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

    private fun field(hint: String, value: String, pw: Boolean = false) = EditText(this).apply {
        if (pw) inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        setSingleLine(true); setText(value); this.hint = hint
        setTextColor(TEXT); setHintTextColor(SUB); textSize = 14f
        background = bg(FIELD, 12); setPadding(dp(12), dp(10), dp(12), dp(10))
        layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(8) }
    }

    private fun row(name: String, status: TextView, btn: String, go: () -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        setPadding(0, dp(8), 0, dp(4))
        val col = LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.VERTICAL
            addView(label(name, 14f, TEXT)); addView(status)
        }
        addView(col, LinearLayout.LayoutParams(0, WRAP, 1f))
        addView(pill(btn, ACCENT, go))
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.statusBarColor = BG; window.navigationBarColor = BG
        prefs = Config.prefs(this)

        // Cabecera
        mascotView = MascotView(this)
        val titles = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(label("Nova", 24f, TEXT, true))
            addView(label("Tu compañera flotante con IA", 13f, SUB))
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            addView(mascotView, LinearLayout.LayoutParams(dp(72), dp(72)))
            addView(titles, LinearLayout.LayoutParams(WRAP, WRAP).apply { marginStart = dp(12) })
        }

        // Permisos
        accStatus = label("", 13f, SUB); ovStatus = label("", 13f, SUB)
        val perms = card(
            label("PERMISOS", 12f, SUB, true),
            row("Accesibilidad (ver y tocar la pantalla)", accStatus, "Activar") {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            },
            row("Mostrar sobre otras apps (la mascota)", ovStatus, "Permitir") {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            }
        )

        // Tú y ella
        nameF = field("Nombre de tu compañera", prefs.getString("name", "Nova") ?: "Nova")
        userF = field("¿Cómo te llamas?", prefs.getString("user", "") ?: "")
        personaF = field("Personalidad", prefs.getString("persona", "") ?: "").apply {
            setSingleLine(false); minLines = 3; gravity = Gravity.TOP
            filters = arrayOf(InputFilter.LengthFilter(600))
            hint = "Personalidad (déjalo vacío para la normal). Ej: tranquila, bromista, habla con cariño."
        }
        val who = card(label("TÚ Y TU COMPAÑERA", 12f, SUB, true), nameF, userF, personaF)

        // Cerebro
        urlF = field("URL de la API", prefs.getString("base", "https://api.groq.com/openai/v1") ?: "")
        modelF = field("Modelo", prefs.getString("model", "openai/gpt-oss-120b") ?: "")
        keyF = field("API key", prefs.getString("key", "") ?: "", pw = true)
        val presets = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(spaced(pill("Groq", FIELD) {
                urlF.setText("https://api.groq.com/openai/v1"); modelF.setText("openai/gpt-oss-120b")
            }))
            addView(spaced(pill("OpenAI", FIELD) {
                urlF.setText("https://api.openai.com/v1"); modelF.setText("gpt-4o-mini")
            }))
        }
        val brain = card(
            label("CEREBRO (IA)", 12f, SUB, true), presets, urlF, modelF, keyF,
            label("La clave se guarda cifrada en tu teléfono.", 12f, SUB).apply { setPadding(0, dp(8), 0, 0) }
        )

        // Mascota y privacidad
        val look = card(
            label("MASCOTA", 12f, SUB, true),
            label("Colores, orejas, ojos, accesorios y tamaño.", 13f, TEXT).apply { setPadding(0, dp(6), 0, dp(4)) },
            spaced(pill("Personalizar", ACCENT) { startActivity(Intent(this@MainActivity, StyleActivity::class.java)) })
        )
        val privacy = card(
            label("PRIVACIDAD", 12f, SUB, true),
            label("Tus conversaciones se guardan solo en este teléfono. Nunca se guarda el contenido de tu pantalla.", 13f, TEXT)
                .apply { setPadding(0, dp(6), 0, dp(4)) },
            spaced(pill("Borrar historial y datos", 0xFFB3425A.toInt()) { confirmWipe() })
        )

        mascotBtn = TextView(this).apply {
            textSize = 16f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE)
            gravity = Gravity.CENTER; setPadding(dp(16), dp(16), dp(16), dp(16))
            layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(18) }
            setOnClickListener { toggleMascot() }
        }
        val foot = label(
            "Toca la mascota para abrir el chat. Mantenla pulsada para detener una tarea.", 12f, SUB
        ).apply { setPadding(dp(4), dp(12), dp(4), dp(24)) }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(16), dp(18), dp(8))
            addView(header); addView(perms); addView(who); addView(brain); addView(look); addView(privacy)
            addView(mascotBtn); addView(foot)
        }
        setContentView(ScrollView(this).apply { setBackgroundColor(BG); addView(root) })
    }

    private fun save() {
        prefs.edit()
            .putString("name", nameF.text.toString().trim())
            .putString("user", userF.text.toString().trim())
            .putString("persona", personaF.text.toString().trim())
            .putString("base", urlF.text.toString().trim())
            .putString("model", modelF.text.toString().trim())
            .putString("key", keyF.text.toString().trim())
            .apply()
    }

    private fun confirmWipe() {
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("¿Borrar todo?")
            .setMessage("Se borran las conversaciones y lo que recuerda de ti. Tus ajustes se quedan.")
            .setPositiveButton("Borrar") { _, _ ->
                Db.get(this).clearAll()
                Toast.makeText(this, "Historial borrado", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun toggleMascot() {
        save()
        if (CompanionService.running) {
            stopService(Intent(this, CompanionService::class.java))
        } else if (!Settings.canDrawOverlays(this)) {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        } else {
            if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
            startForegroundService(Intent(this, CompanionService::class.java))
        }
        handler.postDelayed({ refresh() }, 400)
    }

    private fun setStatus(t: TextView, ok: Boolean, yes: String, no: String) {
        t.text = if (ok) "●  $yes" else "●  $no"
        t.setTextColor(if (ok) OK else WARN)
    }

    private fun refresh() {
        val acc = ControlService.instance != null
        val ov = Settings.canDrawOverlays(this)
        setStatus(accStatus, acc, "Conectado", "Sin conectar")
        setStatus(ovStatus, ov, "Permitido", "Falta permiso")
        val on = CompanionService.running
        mascotBtn.text = if (on) "Ocultar mascota" else "Mostrar mascota"
        mascotBtn.background = bg(if (on) 0xFF4A4568.toInt() else ACCENT, 26)
        mascotView.style = MascotStyle.load(this)
        mascotView.mood = if (acc && ov && keyF.text.isNotBlank()) Mood.HAPPY else Mood.IDLE
    }

    override fun onResume() { super.onResume(); refresh(); handler.postDelayed({ refresh() }, 700) }
    override fun onPause() { save(); super.onPause() }
}
