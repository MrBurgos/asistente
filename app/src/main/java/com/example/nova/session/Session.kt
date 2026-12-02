package com.example.nova.session

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.example.nova.Config
import com.example.nova.LlmConfig
import com.example.nova.Mood
import com.example.nova.agent.ScreenAgent
import com.example.nova.brain.Router
import com.example.nova.data.Db
import com.example.nova.data.Msg
import com.example.nova.llm.LlmException
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Una conversación con la compañera. No sabe nada de ventanas: avisa de lo que pasa por [Ui],
 * y [Ui] siempre se llama en el hilo principal.
 * Ocultar el chat NO la termina; solo [close] la termina (y cancela lo que esté ejecutándose).
 */
class Session(private val app: Context, private val ui: Ui) {

    interface Ui {
        fun onMessage(m: Msg)
        fun onStatus(text: String?)
        fun onMood(mood: Mood)
        fun onWorking(working: Boolean)
        fun onConfirm(question: String, answer: (Boolean) -> Unit)
        fun onClosed()
    }

    private val db = Db.get(app)
    private val main = Handler(Looper.getMainLooper())
    private val exec = Executors.newSingleThreadExecutor()
    private val pending = AtomicInteger(0)

    @Volatile private var generation = 0
    @Volatile private var agent: ScreenAgent? = null
    @Volatile private var confirmBox: ArrayBlockingQueue<Boolean>? = null
    @Volatile private var convId = 0L

    private fun post(block: () -> Unit) { main.post { block() } }

    @Synchronized private fun conversation(): Long {
        if (convId == 0L) convId = db.currentConversation()
        return convId
    }

    fun history(): List<Msg> = db.messages(conversation(), 60)

    /** Llamar desde el hilo principal. Los mensajes enviados mientras trabaja esperan su turno. */
    fun send(text: String) {
        val t = text.trim()
        if (t.isEmpty()) return
        val gen = generation
        val conv = conversation()
        val m = db.addMessage(conv, "user", "text", t)
        ui.onMessage(m)
        pending.incrementAndGet()
        ui.onWorking(true)
        exec.execute {
            try {
                if (gen == generation) handle(conv, m.id, t, gen)
            } catch (e: Exception) {
                fail(conv, "Algo falló: " + (e.message ?: "error desconocido"))
            } finally {
                if (pending.decrementAndGet() == 0) post { ui.onWorking(false); ui.onStatus(null) }
            }
        }
    }

    /** Detiene lo que esté haciendo y descarta lo que esperaba en cola. La conversación sigue. */
    fun stop() {
        generation++
        agent?.stopped = true
        confirmBox?.offer(false)
        ui.onStatus("Deteniendo…")
    }

    /** "Cerrar chat": cancela todo y termina la conversación; la siguiente empieza limpia. */
    fun close() {
        generation++
        agent?.stopped = true
        confirmBox?.offer(false)
        val old = convId
        if (old != 0L) db.closeConversation(old)
        convId = 0L
        ui.onClosed()
    }

    // ------------------------------------------------------------------

    private fun handle(conv: Long, msgId: Long, text: String, gen: Int) {
        val cfg = Config.llm(app)
        if (cfg.key.isBlank()) {
            fail(conv, "Necesito tu clave de API. Ponla en la app de " + Config.name(app) + ", en Cerebro.")
            return
        }
        post { ui.onMood(Mood.THINKING); ui.onStatus("Pensando…") }

        val parts = try {
            Router.plan(app, cfg, db.messages(conv, 14).filter { it.id < msgId }, text)
        } catch (e: LlmException) {
            fail(conv, e.message ?: "Error de conexión con la IA."); return
        } catch (e: Exception) {
            fail(conv, "Algo falló al pensar: " + (e.message ?: "")); return
        }

        for (p in parts) {
            if (gen != generation) return
            when (p.kind) {
                "do" -> { if (!runTask(conv, cfg, p.text)) return }
                else -> addAssistant(conv, p.text)
            }
        }
        post { ui.onStatus(null); ui.onMood(Mood.HAPPY) }
    }

    private fun addAssistant(conv: Long, text: String) {
        val m = db.addMessage(conv, "assistant", "text", text)
        post { ui.onMessage(m) }
    }

    private fun fail(conv: Long, text: String) {
        addAssistant(conv, text)
        post { ui.onStatus(null); ui.onMood(Mood.SAD) }
    }

    /** true = seguir con las demás partes del mensaje. */
    private fun runTask(conv: Long, cfg: LlmConfig, task: String): Boolean {
        val ag = ScreenAgent(app, cfg, object : ScreenAgent.Ui {
            override fun status(text: String) { post { ui.onStatus(text) } }
            override fun confirm(question: String): Boolean {
                val box = ArrayBlockingQueue<Boolean>(1)
                confirmBox = box
                post { ui.onConfirm(question) { ok -> box.offer(ok) } }
                val r = box.poll(60, TimeUnit.SECONDS) ?: false
                confirmBox = null
                return r
            }
        })
        agent = ag
        val res = try {
            ag.run(task)
        } catch (e: LlmException) {
            agent = null; fail(conv, e.message ?: "Error de conexión con la IA."); return false
        } catch (e: Exception) {
            agent = null; fail(conv, "Algo falló: " + (e.message ?: "")); return false
        }
        agent = null
        val line = (if (res.ok) "✓ " else "✗ ") + task.take(80) + " — " + res.summary
        val m = db.addMessage(conv, "action", "status", line)
        post { ui.onMessage(m) }
        if (!res.ok) { post { ui.onMood(Mood.SAD) }; return false }
        return true
    }
}
