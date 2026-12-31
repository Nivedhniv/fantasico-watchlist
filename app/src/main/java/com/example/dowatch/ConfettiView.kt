package com.example.dowatch

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import android.view.animation.DecelerateInterpolator
import kotlin.random.Random

class ConfettiView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private class Particle(
        var x: Float,
        var y: Float,
        var vx: Float,
        var vy: Float,
        var size: Float,
        var color: Int,
        var rotation: Float,
        var rotationSpeed: Float,
        var alpha: Int = 255,
        var isCircle: Boolean = false
    )

    private val particles = mutableListOf<Particle>()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var animator: ValueAnimator? = null

    private val colors = intArrayOf(
        Color.parseColor("#FF4081"), // Pink
        Color.parseColor("#FFD700"), // Gold
        Color.parseColor("#00E676"), // Green
        Color.parseColor("#00B0FF"), // Cyan
        Color.parseColor("#AA00FF"), // Purple
        Color.parseColor("#FF9100"), // Orange
        Color.parseColor("#FF5252")  // Red
    )

    fun startConfetti(originX: Float = width / 2f, originY: Float = height * 0.85f) {
        particles.clear()
        val numParticles = 80

        val startX = if (originX > 0) originX else width / 2f
        val startY = if (originY > 0) originY else height * 0.85f

        for (i in 0 until numParticles) {
            val angle = Random.nextDouble(Math.PI * 0.2, Math.PI * 0.8) // Upwards cone burst
            val speed = Random.nextFloat() * 30f + 12f
            val vx = (Math.cos(angle) * speed * (if (Random.nextBoolean()) 1 else -1)).toFloat()
            val vy = (-Math.sin(angle) * speed - 15f).toFloat()

            particles.add(
                Particle(
                    x = startX,
                    y = startY,
                    vx = vx,
                    vy = vy,
                    size = Random.nextFloat() * 18f + 10f,
                    color = colors[Random.nextInt(colors.size)],
                    rotation = Random.nextFloat() * 360f,
                    rotationSpeed = Random.nextFloat() * 24f - 12f,
                    isCircle = Random.nextBoolean()
                )
            )
        }

        animator?.cancel()
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 2000L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                val progress = anim.animatedValue as Float
                val gravity = 0.9f
                val drag = 0.97f

                particles.forEach { p ->
                    p.x += p.vx
                    p.y += p.vy
                    p.vy += gravity
                    p.vx *= drag
                    p.vy *= drag
                    p.rotation += p.rotationSpeed
                    p.alpha = ((1f - progress) * 255).toInt().coerceIn(0, 255)
                }
                invalidate()
            }
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        particles.forEach { p ->
            if (p.alpha > 0) {
                paint.color = p.color
                paint.alpha = p.alpha
                canvas.save()
                canvas.translate(p.x, p.y)
                canvas.rotate(p.rotation)
                if (p.isCircle) {
                    canvas.drawCircle(0f, 0f, p.size / 2f, paint)
                } else {
                    canvas.drawRect(-p.size / 2f, -p.size / 4f, p.size / 2f, p.size / 4f, paint)
                }
                canvas.restore()
            }
        }
    }
}
