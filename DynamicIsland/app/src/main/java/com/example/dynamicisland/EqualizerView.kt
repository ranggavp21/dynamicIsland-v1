package com.example.dynamicisland

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** Animasi bar musik. */
class EqualizerView(ctx: Context) : View(ctx) {
    var isPlaying = true
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1DB954") }
    private val phases = floatArrayOf(0f, 0.35f, 0.7f, 0.2f)
    private var t = 0f
    private val anim = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 900
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener { t = it.animatedValue as Float; invalidate() }
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); anim.start() }
    override fun onDetachedFromWindow() { anim.cancel(); super.onDetachedFromWindow() }

    override fun onDraw(canvas: Canvas) {
        val n = phases.size
        val bw = width / (n * 2f - 1)
        for (i in 0 until n) {
            val f = if (isPlaying) 0.25f + 0.75f * abs(sin((t + phases[i]) * PI.toFloat())) else 0.2f
            val h = height * f
            val left = i * 2 * bw
            canvas.drawRoundRect(left, height - h, left + bw, height.toFloat(), bw / 2, bw / 2, paint)
        }
    }
}
