package com.example.ui.intro

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.min

/** One clock drives the stroke, wordmark and handoff. No decoder or surface is required. */
class GuarlyIntro(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val word = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        textSize = 44f
        letterSpacing = .035f
        color = Color.WHITE
    }
    private val widthOfWord = word.measureText("Guarly")
    private val arc = RectF(-32f, -32f, 32f, 32f)
    private val glow = Paint().apply {
        shader = RadialGradient(0f, 0f, 112f, 0x393DAAFD, 0x003DAAFD, Shader.TileMode.CLAMP)
    }
    private var progress = 0f
    private var clock: ValueAnimator? = null

    fun play(done: Runnable) {
        stop()
        val animation = ValueAnimator.ofFloat(0f, 1f)
        clock = animation
        animation.duration = 1250L
        animation.interpolator = LinearInterpolator()
        animation.addUpdateListener {
            progress = it.animatedFraction
            invalidate()
        }
        animation.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                if (clock === animation) done.run()
            }
        })
        animation.start()
    }

    fun stop() {
        val running = clock
        clock = null
        running?.cancel()
    }

    override fun onDetachedFromWindow() {
        stop()
        super.onDetachedFromWindow()
    }

    private fun phase(start: Float, end: Float): Float {
        val t = ((progress - start) / (end - start)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    override fun onDraw(canvas: Canvas) {
        val scale = min(width / 410f, height / 225f)
        val reveal = phase(.37f, .76f)
        canvas.save()
        canvas.translate(width * .5f, height * .5f)
        canvas.scale(scale, scale)
        canvas.translate(-(widthOfWord + 21f) * .5f * reveal, 0f)
        glow.alpha = (255f * phase(0f, .3f)).toInt()
        canvas.drawCircle(0f, 0f, 112f, glow)
        pen.style = Paint.Style.STROKE
        pen.color = 0xFF83DDFF.toInt()
        pen.strokeWidth = 9f
        canvas.drawArc(arc, -44f, -316f * phase(0f, .44f), false, pen)
        if (progress > .41f) canvas.drawLine(32f, 0f, 32f - 31f * phase(.41f, .54f), 0f, pen)
        word.alpha = (255f * phase(.48f, .78f)).toInt()
        canvas.drawText("Guarly", 53f + 12f * (1f - reveal), 15f, word)
        canvas.restore()
    }
}
