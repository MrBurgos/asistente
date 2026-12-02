package com.example.nova.control

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/** blocked != null significa que NO se debe actuar en esa pantalla (y por qué). */
data class Snap(val pkg: String, val text: String, val blocked: String?)

/**
 * Las "manos y ojos": lee la pantalla en el momento y ejecuta una acción.
 * Reglas fijas en el código (ninguna instrucción del modelo las puede quitar):
 * nunca en apps de banca/pagos/contraseñas, nunca con la pantalla bloqueada,
 * nunca escribe en campos de contraseña, y no guarda nada de lo que lee.
 */
class ControlService : AccessibilityService() {

    companion object {
        @Volatile var instance: ControlService? = null

        private val BLOCKED = Regex(
            "bank|banco|banca|bbva|santander|banorte|banamex|citibanamex|\\bciti\\b|hsbc|scotia|\\bitau|bradesco|" +
            "nubank|nu\\.production|mercadopago|picpay|paypal|venmo|revolut|wallet|cartera|\\bpay\\b|pagos?\\b|" +
            "nequi|yape|binance|coinbase|authenticator|bitwarden|lastpass|1password|keepass",
            RegexOption.IGNORE_CASE
        )
    }

    private var nodes = HashMap<Int, AccessibilityNodeInfo>()

    override fun onServiceConnected() { instance = this }
    override fun onAccessibilityEvent(e: AccessibilityEvent?) {}
    override fun onInterrupt() {}
    override fun onDestroy() { instance = null; super.onDestroy() }

    fun appLabel(pkg: String): String = try {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    } catch (e: Exception) { pkg }

    fun isBlocked(pkg: String): Boolean {
        if (pkg.isEmpty()) return false
        return BLOCKED.containsMatchIn(pkg) || BLOCKED.containsMatchIn(appLabel(pkg))
    }

    fun snapshot(): Snap {
        val km = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        if (km.isKeyguardLocked) return Snap("", "", "La pantalla está bloqueada; no actúo ahí.")
        val root = rootInActiveWindow ?: return Snap("", "(pantalla no disponible)", null)
        val pkg = root.packageName?.toString() ?: ""
        if (isBlocked(pkg)) return Snap(pkg, "", "Esa app parece de banca o pagos; no actúo en ella.")
        nodes = HashMap()
        val sb = StringBuilder()
        walk(root, sb)
        return Snap(pkg, sb.toString().take(6000), null)
    }

    private fun walk(n: AccessibilityNodeInfo, sb: StringBuilder) {
        if (!n.isVisibleToUser) return
        val label = (n.text ?: n.contentDescription)?.toString()?.take(80)
        val interactive = n.isClickable || n.isEditable || n.isScrollable || n.isCheckable
        if (interactive || !label.isNullOrBlank()) {
            val id = nodes.size
            nodes[id] = n
            val kind = when {
                n.isEditable -> "campo"
                n.isCheckable -> "casilla"
                n.isClickable -> "boton"
                n.isScrollable -> "lista"
                else -> "texto"
            }
            val shown = if (n.isPassword) "[OCULTO]" else (label ?: "")
            sb.append("[").append(id).append("] ").append(kind).append(": ").append(shown).append('\n')
        }
        for (i in 0 until n.childCount) n.getChild(i)?.let { walk(it, sb) }
    }

    /** Texto visible del elemento (para pedir confirmación antes de tocarlo). */
    fun describe(id: Int): String {
        val n = nodes[id] ?: return ""
        return (n.text ?: n.contentDescription)?.toString()?.take(60) ?: ""
    }

    fun click(id: Int): Boolean {
        var n: AccessibilityNodeInfo? = nodes[id] ?: return false
        while (n != null && !n.isClickable) n = n.parent
        return n?.performAction(AccessibilityNodeInfo.ACTION_CLICK) ?: false
    }

    fun type(id: Int, text: String): Boolean {
        val n = nodes[id] ?: return false
        if (n.isPassword) return false
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    fun scroll(down: Boolean): Boolean {
        val n = nodes.values.firstOrNull { it.isScrollable } ?: return false
        return n.performAction(
            if (down) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        )
    }

    fun back(): Boolean = performGlobalAction(GLOBAL_ACTION_BACK)
    fun home(): Boolean = performGlobalAction(GLOBAL_ACTION_HOME)

    fun openApp(name: String): Boolean {
        if (name.isBlank()) return false
        val pm = packageManager
        val launch = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(launch, 0)
        val match = apps.firstOrNull { it.loadLabel(pm).toString().equals(name, ignoreCase = true) }
            ?: apps.firstOrNull { it.loadLabel(pm).toString().contains(name, ignoreCase = true) }
            ?: return false
        val pkg = match.activityInfo.packageName
        if (isBlocked(pkg)) return false
        val i = pm.getLaunchIntentForPackage(pkg) ?: return false
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(i)
        return true
    }
}
