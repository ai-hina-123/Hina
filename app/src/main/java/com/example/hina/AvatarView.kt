package com.example.hina

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

class AvatarView(context: Context) : View(context) {

    private class Bubble(val text: String, val born: Float, val side: Float)

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val frame = RectF()
    private val dst = RectF()
    private val box = RectF()
    private val bubbles = ArrayList<Bubble>()
    private val imgs = arrayOfNulls<Bitmap>(4)
    private val d = context.resources.displayMetrics.density

    private var t = 0f
    private var lastNanos = 0L
    private var blinkStart = -1f
    private var nextBlink = 2f
    private var happyUntil = -1f
    private var mood = 0
    private var moodSince = 0f
    private var flip = false

    init {
        reloadImages()
    }

    // Phone ke andar saved 4 images dobara load karta hai
    fun reloadImages() {
        for (i in 0 until 4) {
            val f = File(context.filesDir, "hina_img_" + i + ".jpg")
            imgs[i] = if (f.exists()) BitmapFactory.decodeFile(f.absolutePath) else null
        }
        invalidate()
    }

    // 0 = calm, 1 = listening, 2 = thinking, 3 = speaking
    fun setMood(m: Int) {
        mood = m
        moodSince = t
    }

    fun happy() {
        happyUntil = t + 2.5f
    }

    fun say(text: String) {
        var shown = text
        if (shown.length > 80) shown = shown.substring(0, 80) + "..."
        flip = !flip
        bubbles.add(Bubble(shown, t, if (flip) -1f else 1f))
        while (bubbles.size > 3) bubbles.removeAt(0)
    }

    private fun wrap(text: String): List<String> {
        if (text.length <= 24) return listOf(text)
        val mid = text.length / 2
        var cut = text.lastIndexOf(' ', mid)
        val after = text.indexOf(' ', mid)
        if (cut < 0 || (after >= 0 && after - mid < mid - cut)) cut = after
        if (cut < 0) return listOf(text)
        return listOf(text.substring(0, cut).trim(), text.substring(cut).trim())
    }

    private fun pick(blinking: Boolean): Bitmap? {
        val base = imgs.firstOrNull { it != null }
        val open = imgs[0] ?: base
        val closed = imgs[1] ?: open
        val glad = imgs[2] ?: open
        val think = imgs[3] ?: open
        if (blinking && (mood == 0 || mood == 1) && t >= happyUntil) return closed
        if (t < happyUntil) return glad
        if (mood == 2) return think
        if (mood == 3) {
            return if ((t / 1.6f).toInt() % 2 == 0) glad else open
        }
        return open
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val now = System.nanoTime()
        if (lastNanos != 0L) {
            var dt = (now - lastNanos) / 1_000_000_000f
            if (dt > 0.1f) dt = 0.1f
            t += dt
        }
        lastNanos = now

        if (mood != 0 && t - moodSince > 40f) mood = 0

        val w = width.toFloat()
        val h = height.toFloat()
        val radius = 28f * d
        val pad = 4f * d
        frame.set(pad, pad, w - pad, h - pad)

        // palak jhapakna
        if (blinkStart < 0f && t >= nextBlink) blinkStart = t
        var blinking = false
        if (blinkStart >= 0f) {
            if (t - blinkStart < 0.16f) {
                blinking = true
            } else {
                blinkStart = -1f
                nextBlink = t + 2f + (Math.random() * 3.0).toFloat()
            }
        }

        val bmp = pick(blinking)
        if (bmp != null) {
            canvas.save()
            path.reset()
            path.addRoundRect(frame, radius, radius, Path.Direction.CW)
            canvas.clipPath(path)

            val breathe = 1.03f + 0.01f * sin(t * 1.6f)
            val sc = max(frame.width() / bmp.width, frame.height() / bmp.height)
            val dw = bmp.width * sc
            val dh = bmp.height * sc
            val left = frame.left + (frame.width() - dw) / 2f
            canvas.rotate(sin(t * 0.8f) * 0.4f, frame.centerX(), frame.bottom)
            canvas.scale(breathe, breathe, frame.centerX(), frame.top)
            dst.set(left, frame.top, left + dw, frame.top + dh)
            paint.style = Paint.Style.FILL
            canvas.drawBitmap(bmp, null, dst, paint)
            canvas.restore()
        } else {
            paint.style = Paint.Style.FILL
            paint.color = Color.parseColor("#7FDBFF")
            paint.textAlign = Paint.Align.CENTER
            paint.textSize = 16f * d
            canvas.drawText("Hina ki images chuno", w / 2f, h / 2f - 10f * d, paint)
            canvas.drawText("Upar gear (Settings) mein jao", w / 2f, h / 2f + 16f * d, paint)
        }

        // neon border
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 6f * d
        paint.color = Color.parseColor("#00E5FF")
        paint.alpha = (40 + 25 * (1 + sin(t * 2f))).toInt()
        canvas.drawRoundRect(frame, radius, radius, paint)
        paint.strokeWidth = 1.5f * d
        paint.color = Color.parseColor("#00E5FF")
        paint.alpha = 200
        canvas.drawRoundRect(frame, radius, radius, paint)
        paint.alpha = 255

        // mood badge
        val label = if (t < happyUntil) {
            "Happy"
        } else {
            when (mood) {
                1 -> "Listening"
                2 -> "Thinking"
                3 -> "Speaking"
                else -> "Calm"
            }
        }
        paint.style = Paint.Style.FILL
        paint.textAlign = Paint.Align.LEFT
        paint.textSize = 13f * d
        val tw0 = paint.measureText(label)
        val bx = frame.right - tw0 - 34f * d
        val by = frame.bottom - 40f * d
        box.set(bx - 10f * d, by - 20f * d, bx + tw0 + 24f * d, by + 8f * d)
        paint.color = Color.parseColor("#CC0F2250")
        canvas.drawRoundRect(box, 14f * d, 14f * d, paint)
        paint.color = Color.parseColor("#00E5FF")
        canvas.drawCircle(bx, by - 6f * d, 4f * d, paint)
        paint.color = Color.WHITE
        canvas.drawText(label, bx + 10f * d, by - 1f * d, paint)

        // floating text bubbles
        val iter = bubbles.iterator()
        while (iter.hasNext()) {
            val b = iter.next()
            val age = t - b.born
            if (age > 4f) {
                iter.remove()
                continue
            }
            val alpha = if (age > 3f) ((4f - age) * 255f).toInt() else 255
            val lines = wrap(b.text)
            paint.textSize = 15f * d
            paint.textAlign = Paint.Align.LEFT
            var tw = 0f
            for (ln in lines) tw = max(tw, paint.measureText(ln))
            val lh = 20f * d
            val top = h * 0.30f - age * 22f * d
            var x = w / 2f + b.side * w * 0.12f - tw / 2f
            x = max(12f * d, min(x, w - tw - 12f * d))
            box.set(x - 10f * d, top, x + tw + 10f * d, top + lh * lines.size + 8f * d)
            paint.style = Paint.Style.FILL
            paint.color = Color.parseColor("#1E3A6E")
            paint.alpha = alpha * 225 / 255
            canvas.drawRoundRect(box, 12f * d, 12f * d, paint)
            paint.color = Color.WHITE
            paint.alpha = alpha
            for (i in lines.indices) {
                canvas.drawText(lines[i], x, top + lh * (i + 1), paint)
            }
            paint.alpha = 255
        }

        postInvalidateOnAnimation()
    }
}
