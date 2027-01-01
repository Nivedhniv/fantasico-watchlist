package com.example.dowatch

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Matrix
import android.graphics.RectF
import android.view.ViewTreeObserver
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import android.view.View
import android.widget.ImageView
import com.bumptech.glide.request.target.DrawableImageViewTarget

class PosterGlow(context: Context, attrs: AttributeSet) : View(context, attrs) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dp = resources.displayMetrics.density

    fun target(image: ImageView) = object : DrawableImageViewTarget(image) {
        override fun setResource(resource: Drawable?) {
            super.setResource(resource)
            val bitmap = (resource as? BitmapDrawable)?.bitmap
            paint.clearShadowLayer()
            paint.color = Color.TRANSPARENT
            if (bitmap != null && !bitmap.isRecycled) {
                // Sample a small grid and favor saturated midtones over black borders.
                var r = 0f
                var g = 0f
                var b = 0f
                var total = 0f
                for (y in 0..7) for (x in 0..7) {
                    val pixel = bitmap.getPixel((2*x+1)*bitmap.width/16, (2*y+1)*bitmap.height/16)
                    val red = Color.red(pixel)
                    val green = Color.green(pixel)
                    val blue = Color.blue(pixel)
                    val chroma = maxOf(red, green, blue) - minOf(red, green, blue)
                    val weight = 1f + chroma * chroma / 512f
                    r += red * weight
                    g += green * weight
                    b += blue * weight
                    total += weight
                }
                val gain = 255f / maxOf(80f * total, maxOf(r, g, b))
                paint.color = Color.rgb((r * gain).toInt(), (g * gain).toInt(), (b * gain).toInt())
                paint.setShadowLayer(100f * dp, 0f, -30f * dp, (paint.color and 0xffffff) or 0x70000000)
            }
            layer?.invalidate()
        }
    }

    private var layer: HomeGlowLayer? = null
    private val transform = Matrix()
    private val bounds = RectF()
    private val previous = RectF()

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        val home = generateSequence(parent) { it.parent }
            .filterIsInstance<android.widget.ScrollView>()
            .firstOrNull { it.id == R.id.content }
        layer = (home?.parent as? View)?.findViewById(R.id.homeGlowLayer)
        layer?.register(this)
    }

    override fun onDetachedFromWindow() {
        layer?.unregister(this)
        layer = null
        super.onDetachedFromWindow()
    }

    internal fun updateBounds(host: View): Boolean {
        previous.set(bounds)
        if (!isShown || width == 0 || height == 0) {
            bounds.setEmpty()
        } else {
            // Include page translation, swipe scaling and Home's scroll offset.
            transform.reset()
            transformMatrixToGlobal(transform)
            host.transformMatrixToLocal(transform)
            val inset = 17f * dp
            bounds.set(inset, inset, width - inset, height - inset)
            transform.mapRect(bounds)
        }
        return bounds != previous
    }

    internal fun drawGlow(canvas: Canvas) {
        if (paint.alpha == 0 || bounds.isEmpty || bounds.right <= 0f ||
            bounds.left >= canvas.width || bounds.bottom < 0f) return
        canvas.drawRoundRect(bounds, 20f * dp, 20f * dp, paint)
    }
}

// Draw below the scrolling content, outside all page and RecyclerView clips.
class HomeGlowLayer(context: Context, attrs: AttributeSet) : View(context, attrs),
    ViewTreeObserver.OnPreDrawListener {
    private val posters = mutableSetOf<PosterGlow>()

    internal fun register(poster: PosterGlow) {
        posters.add(poster)
        invalidate()
    }

    internal fun unregister(poster: PosterGlow) {
        posters.remove(poster)
        invalidate()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        viewTreeObserver.addOnPreDrawListener(this)
    }

    override fun onDetachedFromWindow() {
        viewTreeObserver.removeOnPreDrawListener(this)
        super.onDetachedFromWindow()
    }

    override fun onPreDraw(): Boolean {
        var changed = false
        for (poster in posters) {
            if (poster.updateBounds(this)) changed = true
        }
        if (changed) invalidate()
        return true
    }

    override fun onDraw(canvas: Canvas) {
        for (poster in posters) poster.drawGlow(canvas)
    }
}
