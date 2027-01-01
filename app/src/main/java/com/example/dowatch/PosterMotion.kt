package com.example.dowatch

import android.animation.ValueAnimator
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import android.content.Intent
import android.graphics.*
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.ImageView
import androidx.activity.BackEventCompat
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.doOnPreDraw
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import java.lang.ref.WeakReference
import kotlin.math.abs
import kotlin.math.max
import android.view.animation.DecelerateInterpolator

// Transition timing (milliseconds), radius (dp) and landing scale.
private const val OPEN_MS = 1000
private const val CLOSE_MS = 400
private const val EXPANDED_RADIUS_DP = 36f
private const val LANDING_MS = 320L
private const val LANDING_DIP = 0.975f
private const val LANDING_REBOUND = 1.012f

// Only a token crosses the activity boundary. The source window owns its image.
private const val ORIGIN = "dowatch.posterOrigin"
private var token = 0L
private var lastImage = WeakReference<ImageView>(null)

internal fun ImageView.openPoster(intent: Intent) {
    if (!isAttachedToWindow) return
    lastImage = WeakReference(this)
    context.startActivity(intent.putExtra(ORIGIN, ++token).addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION))
}

internal fun AppCompatActivity.installPosterMotion(restored: Boolean): Deferred<Unit> {
    val image = lastImage.get()?.takeIf { intent.getLongExtra(ORIGIN, -1) == token }
    if (!ValueAnimator.areAnimatorsEnabled() || image == null) return CompletableDeferred(Unit)
    val motion = PosterMotion(this, image)
    onBackPressedDispatcher.addCallback(this, motion)
    lifecycle.addObserver(motion)
    motion.enter(restored)
    if (restored) motion.opened.complete(Unit)
    return motion.opened
}

private class PosterMotion(
    private val screen: AppCompatActivity, source: ImageView
) : OnBackPressedCallback(true), DefaultLifecycleObserver {
    val opened = CompletableDeferred<Unit>()
    private val origin = WeakReference(source)
    private val original = WeakReference(source.drawable)
    private val content = screen.findViewById<View>(R.id.main)
    private val host = content.parent as ViewGroup
    private val poster = PosterFrame(screen, (source.drawable as? BitmapDrawable)?.bitmap)
    private var progress = 0f
    private var animator: ValueAnimator? = null
    private var returning = false
    private var valid = false
    private var gestureStart = 1f

    fun enter(restored: Boolean) {
        host.addView(poster, 0, ViewGroup.LayoutParams(-1, -1))
        content.alpha = if (restored) 1f else 0f
        progress = content.alpha
        host.doOnPreDraw {
            if (!returning) {
                valid = locate()
                if (valid && !restored) {
                    // Render the original crop at rest before advancing the animation clock.
                    origin.get()?.let { poster.prepareOpening(it) }
                    draw(0f, opening = true)
                } else {
                    draw(progress)
                }
                if (!restored) animateTo(1f, opening = true)
            }
        }
    }

    private fun locate(): Boolean {
        val image = origin.get() ?: return false
        if (!image.isAttachedToWindow || !image.isShown || image.drawable !== original.get() ||
            !poster.hasImage || !image.getGlobalVisibleRect(Rect())) return false
        val matrix = Matrix()
        image.transformMatrixToGlobal(matrix)
        val origin = IntArray(2)
        val destination = IntArray(2)
        image.getLocationOnScreen(origin)
        poster.getLocationOnScreen(destination)
        poster.start.set(0f, 0f, image.width.toFloat(), image.height.toFloat())
        matrix.mapRect(poster.start)
        poster.start.offsetTo((origin[0] - destination[0]).toFloat(), (origin[1] - destination[1]).toFloat())
        val card = image.parent as? androidx.cardview.widget.CardView
        poster.radius = (card?.radius ?: 0f) * poster.start.width() / image.width.coerceAtLeast(1)
        return !poster.start.isEmpty
    }

    private fun draw(value: Float, opening: Boolean = false) {
        progress = value.coerceIn(0f, 1f)
        content.alpha = if (valid) ((progress - 0.55f) / 0.45f).coerceIn(0f, 1f) else progress
        poster.visibility = if (valid && (opening || progress > 0f) && progress < 1f) View.VISIBLE else View.INVISIBLE
        if (poster.visibility == View.VISIBLE) poster.update(progress, opening)
    }

    private fun stop() {
        animator?.removeAllListeners()
        animator?.cancel()
        animator = null
    }

    private fun animateTo(end: Float, opening: Boolean = false) {
        stop()
        animator = ValueAnimator.ofFloat(progress, end).apply {
            duration = ((if (end == 0f) CLOSE_MS else OPEN_MS) * abs(progress - end)).toLong()
            interpolator = DecelerateInterpolator(1.5f)
            val trace = if (opening && BuildConfig.DEBUG) OpeningTrace() else null
            addUpdateListener {
                trace?.frame()
                draw(it.animatedValue as Float, opening)
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    if (end == 1f) {
                        trace?.report()
                        opened.complete(Unit)
                    } else {
                        if (valid && locate()) bounceAtOrigin()
                        screen.finish()
                        @Suppress("DEPRECATION")
                        screen.overridePendingTransition(0, 0)
                    }
                }
            })
            start()
        }
    }

    private fun bounceAtOrigin() {
        val image = origin.get() ?: return
        val card = image.parent as? androidx.cardview.widget.CardView ?: image
        // Scale the card inside the sheet cell, leaving its grid sizing intact.
        ValueAnimator.ofFloat(1f, LANDING_DIP, LANDING_REBOUND, 1f).apply {
            duration = LANDING_MS
            interpolator = android.animation.TimeInterpolator { fraction ->
                val segment = fraction * 3f
                val local = segment - segment.toInt()
                (segment.toInt() + local * local * (3f - 2f * local)) / 3f
            }
            addUpdateListener {
                val scale = it.animatedValue as Float
                card.scaleX = scale
                card.scaleY = scale
            }
            start()
        }
    }

    override fun handleOnBackStarted(backEvent: BackEventCompat) {
        if (returning) return
        stop()
        valid = locate()
        gestureStart = progress
    }

    override fun handleOnBackProgressed(backEvent: BackEventCompat) {
        if (!returning) draw(gestureStart * (1f - backEvent.progress))
    }

    override fun handleOnBackCancelled() {
        if (!returning) animateTo(1f)
    }

    override fun handleOnBackPressed() {
        if (returning) return
        returning = true
        valid = locate()
        animateTo(0f)
    }

    override fun onDestroy(owner: LifecycleOwner) {
        stop()
        opened.cancel()
    }
}

private class PosterFrame(screen: AppCompatActivity, private val bitmap: Bitmap?) : View(screen) {
    val start = RectF()
    var radius = 0f
    val hasImage get() = bitmap != null && !bitmap.isRecycled
    private val rect = RectF()
    private val clip = Path()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val dp = resources.displayMetrics.density
    private var blur = 0
    private val soft by lazy {
        bitmap?.let { Bitmap.createScaledBitmap(it, 22, max(1, 22 * it.height / it.width), true) }
    }

    private val sourceCrop = RectF()
    private val drawBounds = RectF()
    private var cropMix = 1f

    fun prepareOpening(source: ImageView) {
        val drawable = source.drawable ?: return
        if (source.width == 0 || source.height == 0) return
        // Preserve ImageView's actual crop, including padding and pixel rounding.
        sourceCrop.set(drawable.bounds)
        source.imageMatrix.mapRect(sourceCrop)
        sourceCrop.offset(source.paddingLeft.toFloat(), source.paddingTop.toFloat())
        val sx = start.width() / source.width
        val sy = start.height() / source.height
        sourceCrop.set(start.left + sourceCrop.left * sx, start.top + sourceCrop.top * sy,
            start.left + sourceCrop.right * sx, start.top + sourceCrop.bottom * sy)
    }

    fun update(progress: Float, opening: Boolean) {
        cropMix = if (opening && !sourceCrop.isEmpty) (progress / 0.12f).coerceIn(0f, 1f) else 1f
        val t = (progress / 0.78f).coerceIn(0f, 1f)
        rect.set(start.left * (1-t), start.top * (1-t),
            start.right + (width-start.right)*t, start.bottom + (height-start.bottom)*t)
        clip.reset()
        val corner = radius + (EXPANDED_RADIUS_DP * dp - radius) * t
        clip.addRoundRect(rect, corner, corner, Path.Direction.CW)
        // Expansion 0–78%, blur 32–78%, details fade 55–100%.
        val next = (20 * ((progress - 0.32f) / 0.46f).coerceIn(0f, 1f)).toInt()
        if (next != blur && Build.VERSION.SDK_INT >= 31) {
            setRenderEffect(if (next == 0) null else PosterBlur.effect(next, dp))
        }
        blur = next
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val image = bitmap ?: return
        if (image.isRecycled || rect.isEmpty) return
        canvas.save()
        canvas.clipPath(clip)
        val scale = max(rect.width()/image.width, rect.height()/image.height)
        val w = image.width * scale
        val h = image.height * scale
        val bounds = drawBounds
        bounds.set(rect.centerX()-w/2, rect.centerY()-h/2, rect.centerX()+w/2, rect.centerY()+h/2)
        if (cropMix < 1f) {
            // Ease out only the source crop offset, never the expansion itself.
            val initialScale = max(start.width()/image.width, start.height()/image.height)
            val dx = sourceCrop.centerX() - start.centerX()
            val dy = sourceCrop.centerY() - start.centerY()
            val dw = (sourceCrop.width() - image.width * initialScale) / 2f
            val dh = (sourceCrop.height() - image.height * initialScale) / 2f
            val remaining = 1f - cropMix
            bounds.set(bounds.left + (dx-dw)*remaining, bounds.top + (dy-dh)*remaining,
                bounds.right + (dx+dw)*remaining, bounds.bottom + (dy+dh)*remaining)
        }
        paint.alpha = 255
        canvas.drawBitmap(image, null, bounds, paint)
        if (Build.VERSION.SDK_INT < 31 && blur > 0) {
            paint.alpha = blur * 255 / 20
            soft?.let { canvas.drawBitmap(it, null, bounds, paint) }
        }
        canvas.restore()
    }
}

// Reuse the same 20 blur radii across opening, returning and repeated visits.
@androidx.annotation.RequiresApi(31)
private object PosterBlur {
    private val effects = arrayOfNulls<RenderEffect>(21)
    private var density = 0f
    fun effect(level: Int, dp: Float): RenderEffect {
        if (density != dp) {
            effects.fill(null)
            density = dp
        }
        return effects[level] ?: RenderEffect.createBlurEffect(
            level * dp, level * dp, Shader.TileMode.CLAMP
        ).also { effects[level] = it }
    }
}

// Debug-only animator callback spacing. This does not measure GPU presentation time.
private class OpeningTrace {
    private var previous = 0L
    private var longest = 0L
    private var callbacks = 0
    fun frame() {
        val now = System.nanoTime()
        if (previous != 0L) longest = maxOf(longest, now - previous)
        previous = now
        callbacks++
    }
    fun report() {
        android.util.Log.d("PosterMotion", "Opening: $callbacks callbacks, longest gap ${longest / 1_000_000f} ms")
    }
}
