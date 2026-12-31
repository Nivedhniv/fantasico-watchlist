package com.example.dowatch

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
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
                val gain = 215f / maxOf(80f * total, maxOf(r, g, b))
                paint.color = Color.rgb((r * gain).toInt(), (g * gain).toInt(), (b * gain).toInt())
                paint.setShadowLayer(14f * dp, 0f, 2f * dp, (paint.color and 0xffffff) or 0x70000000)
            }
            invalidate()
        }
    }

    override fun onDraw(canvas: Canvas) {
        val inset = 17f * dp
        canvas.drawRoundRect(inset, inset, width - inset, height - inset, 20f * dp, 20f * dp, paint)
    }
}
