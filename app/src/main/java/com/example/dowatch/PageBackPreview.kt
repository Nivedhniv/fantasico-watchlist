package com.example.dowatch

import android.animation.ValueAnimator
import android.graphics.Outline
import android.view.View
import android.view.ViewOutlineProvider
import android.view.animation.DecelerateInterpolator
import androidx.activity.BackEventCompat
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import kotlin.math.sqrt

// These pages have a translucent window so the real previous screen stays visible.
internal fun AppCompatActivity.installPageBackPreview() {
    if (android.os.Build.VERSION.SDK_INT < 34 || !ValueAnimator.areAnimatorsEnabled()) return
    window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT))
    val page = findViewById<View>(R.id.main)
    val originalOutline = page.outlineProvider
    val originalClip = page.clipToOutline
    val callback = object : OnBackPressedCallback(true), DefaultLifecycleObserver {
        private var amount = 0f
        private var initial = 0f
        private var closing = false
        private var animation: ValueAnimator? = null
        private val outline = object : ViewOutlineProvider() {
            override fun getOutline(view: View, out: Outline) {
                val radius = 32f * resources.displayMetrics.density * amount / view.scaleX
                out.setRoundRect(0, 0, view.width, view.height, radius)
            }
        }

        private fun render(progress: Float) {
            amount = progress.coerceIn(0f, 1f)
            // Half the screen area remains visible at full gesture progress.
            val scale = sqrt(1f - 0.5f * amount)
            page.scaleX = scale
            page.scaleY = scale
            page.outlineProvider = if (amount == 0f) originalOutline else outline
            page.clipToOutline = amount > 0f || originalClip
            page.invalidateOutline()
        }

        override fun handleOnBackStarted(backEvent: BackEventCompat) {
            if (closing) return
            animation?.cancel()
            initial = amount
        }

        override fun handleOnBackProgressed(backEvent: BackEventCompat) {
            if (!closing) render(initial + (1f - initial) * backEvent.progress)
        }

        override fun handleOnBackCancelled() {
            if (closing) return
            animation?.cancel()
            animation = ValueAnimator.ofFloat(amount, 0f).apply {
                duration = 200L
                interpolator = DecelerateInterpolator()
                addUpdateListener { render(it.animatedValue as Float) }
                start()
            }
        }

        override fun handleOnBackPressed() {
            if (closing) return
            closing = true
            animation?.cancel()
            if (amount == 0f) {
                finish()
                return
            }
            page.animate().alpha(0f).setDuration(140L).withEndAction {
                overrideActivityTransition(android.app.Activity.OVERRIDE_TRANSITION_CLOSE, 0, 0)
                finish()
            }.start()
        }

        override fun onDestroy(owner: LifecycleOwner) {
            animation?.cancel()
            page.animate().cancel()
        }
    }
    lifecycle.addObserver(callback)
    onBackPressedDispatcher.addCallback(this, callback)
}
