package com.example.nova

import android.content.Context
import android.graphics.*
import android.os.SystemClock
import android.view.View
import kotlin.math.max
import kotlin.math.sin

enum class Mood { IDLE, THINKING, HAPPY, SAD, SLEEPY }

/** Mascota original dibujada con Canvas; colores, orejas, ojos y accesorios vienen de MascotStyle. */
class MascotView(ctx: Context) : View(ctx) {
    var mood = Mood.IDLE
        set(v) { field = v; invalidate() }
    var style = MascotStyle()
        set(v) { field = v; invalidate() }

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private fun strokePaint() = Paint(Paint.ANTI_ALIAS_FLAG).also {
        it.style = Paint.Style.STROKE; it.strokeCap = Paint.Cap.ROUND
    }
    private val line = strokePaint()
    private val stem = strokePaint()
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { isFakeBoldText = true }
    private val r = RectF()
    private val path = Path()
    private var nextBlink = 0L
    private var blinkEnd = 0L

    private fun shade(c: Int, f: Float): Int {
        val hsv = FloatArray(3); Color.colorToHSV(c, hsv)
        hsv[2] = (hsv[2] * f).coerceIn(0f, 1f)
        return Color.HSVToColor(hsv)
    }
    private fun lum(c: Int) = (0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c)) / 255.0

    override fun onDraw(c: Canvas) {
        val s = style
        val w = width.toFloat(); val h = height.toFloat()
        val now = SystemClock.uptimeMillis()
        if (now > nextBlink) { blinkEnd = now + 140; nextBlink = now + 2500 + (now % 2000) }
        val blinking = now < blinkEnd
        val bob = sin(now / 450.0).toFloat() * h * 0.025f

        // tinta de ojos/boca: oscura sobre pantalla clara, clara sobre pantalla oscura
        val ink = if (lum(s.screen) > 0.5) 0xFF2B2250.toInt() else 0xFFF2F0FF.toInt()
        line.color = ink; line.strokeWidth = w * 0.03f
        stem.color = shade(s.body, 0.5f); stem.strokeWidth = w * 0.03f
        txt.color = ink; txt.textSize = w * 0.18f

        val pulse = 0.5f + 0.5f * sin(now / 150.0).toFloat()
        val moodColor = when (mood) {
            Mood.THINKING -> Color.argb((120 + 135 * pulse).toInt(), 255, 214, 64)
            Mood.HAPPY -> 0xFF5CE08A.toInt()
            Mood.SAD -> 0xFF6E8BFF.toInt()
            else -> s.accent
        }
        val topAcc = s.accessory == Accessory.BEANIE || s.accessory == Accessory.CROWN

        c.save(); c.translate(0f, bob)

        // antena (se omite si hay gorro o corona)
        if (!topAcc) {
            c.drawLine(w * .5f, h * .28f, w * .5f, h * .13f, stem)
            fill.color = moodColor
            c.drawCircle(w * .5f, h * .11f, w * .055f, fill)
        }

        // orejas
        fill.color = s.ear
        when (s.ears) {
            EarShape.ROUND -> {
                c.drawCircle(w * .2f, h * .34f, w * .1f, fill); c.drawCircle(w * .8f, h * .34f, w * .1f, fill)
            }
            EarShape.CAT -> {
                path.reset(); path.moveTo(w * .12f, h * .38f); path.lineTo(w * .17f, h * .10f)
                path.lineTo(w * .42f, h * .28f); path.close(); c.drawPath(path, fill)
                path.reset(); path.moveTo(w * .88f, h * .38f); path.lineTo(w * .83f, h * .10f)
                path.lineTo(w * .58f, h * .28f); path.close(); c.drawPath(path, fill)
            }
            EarShape.NONE -> {}
        }

        // cuerpo y pantalla
        fill.color = s.body
        r.set(w * .1f, h * .26f, w * .9f, h * .92f); c.drawRoundRect(r, w * .28f, w * .28f, fill)
        fill.color = s.screen
        r.set(w * .2f, h * .4f, w * .8f, h * .8f); c.drawRoundRect(r, w * .16f, w * .16f, fill)

        if (mood == Mood.HAPPY) {
            fill.color = (s.accent and 0x00FFFFFF) or 0x66000000
            c.drawCircle(w * .28f, h * .7f, w * .045f, fill); c.drawCircle(w * .72f, h * .7f, w * .045f, fill)
        }

        // ojos
        val ey = h * .56f
        val (rx, ry) = when (s.eyes) {
            EyeStyle.DOTS -> (w * .065f) to (w * .065f)
            EyeStyle.OVAL -> (w * .055f) to (w * .085f)
            EyeStyle.BIG -> (w * .085f) to (w * .085f)
        }
        for (ex in floatArrayOf(w * .38f, w * .62f)) {
            when {
                mood == Mood.SLEEPY || (blinking && mood != Mood.HAPPY) ->
                    c.drawLine(ex - rx, ey, ex + rx, ey, line)
                mood == Mood.HAPPY -> {
                    r.set(ex - rx, ey - ry, ex + rx, ey + ry); c.drawArc(r, 200f, 140f, false, line)
                }
                else -> {
                    fill.color = ink; r.set(ex - rx, ey - ry, ex + rx, ey + ry); c.drawOval(r, fill)
                    val ox = if (mood == Mood.THINKING) rx * .35f * sin(now / 500.0).toFloat() else 0f
                    fill.color = s.screen
                    c.drawCircle(ex + ox - rx * .25f, ey - ry * .3f, rx * .3f, fill)
                }
            }
        }

        // boca
        val cx = w * .5f; val my = h * .68f
        when (mood) {
            Mood.SAD -> {
                r.set(cx - w * .06f, my, cx + w * .06f, my + w * .1f); c.drawArc(r, 200f, 140f, false, line)
                fill.color = 0xFF6E8BFF.toInt(); c.drawCircle(w * .72f, ey + ry * 1.7f, w * .022f, fill)
            }
            Mood.THINKING -> c.drawCircle(cx, my + w * .02f, w * .025f, line)
            Mood.SLEEPY -> {
                c.drawLine(cx - w * .04f, my + w * .02f, cx + w * .04f, my + w * .02f, line)
                c.drawText("z", w * .78f, h * .22f, txt)
            }
            else -> { r.set(cx - w * .07f, my - w * .04f, cx + w * .07f, my + w * .06f); c.drawArc(r, 20f, 140f, false, line) }
        }

        // accesorios
        when (s.accessory) {
            Accessory.BEANIE -> {
                fill.color = s.accent
                path.reset(); path.moveTo(w * .22f, h * .32f); path.quadTo(w * .5f, 0f, w * .78f, h * .32f); path.close()
                c.drawPath(path, fill)
                fill.color = shade(s.accent, .75f)
                r.set(w * .2f, h * .29f, w * .8f, h * .35f); c.drawRoundRect(r, w * .03f, w * .03f, fill)
                fill.color = moodColor; c.drawCircle(w * .5f, h * .13f, w * .05f, fill)
            }
            Accessory.CROWN -> {
                fill.color = 0xFFFFC94D.toInt()
                path.reset(); path.moveTo(w * .30f, h * .31f); path.lineTo(w * .30f, h * .14f)
                path.lineTo(w * .40f, h * .22f); path.lineTo(w * .50f, h * .10f); path.lineTo(w * .60f, h * .22f)
                path.lineTo(w * .70f, h * .14f); path.lineTo(w * .70f, h * .31f); path.close()
                c.drawPath(path, fill)
                fill.color = moodColor; c.drawCircle(w * .5f, h * .24f, w * .028f, fill)
            }
            Accessory.GLASSES -> {
                val rr = max(rx, ry) * 1.55f
                line.strokeWidth = w * .022f
                c.drawCircle(w * .38f, ey, rr, line); c.drawCircle(w * .62f, ey, rr, line)
                c.drawLine(w * .38f + rr, ey, w * .62f - rr, ey, line)
            }
            Accessory.BOW -> {
                val cy = h * .865f
                fill.color = s.accent
                path.reset()
                path.moveTo(w * .5f, cy); path.lineTo(w * .34f, cy - h * .045f); path.lineTo(w * .34f, cy + h * .045f); path.close()
                path.moveTo(w * .5f, cy); path.lineTo(w * .66f, cy - h * .045f); path.lineTo(w * .66f, cy + h * .045f); path.close()
                c.drawPath(path, fill)
                fill.color = shade(s.accent, .7f); c.drawCircle(w * .5f, cy, w * .028f, fill)
            }
            Accessory.NONE -> {}
        }

        c.restore()
        postInvalidateDelayed(40)
    }
}
