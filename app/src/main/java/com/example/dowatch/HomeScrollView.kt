package com.example.dowatch

import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.widget.ScrollView
import kotlin.math.abs

/** Observe downward pulls without taking horizontal touches from the carousel or rows. */
class HomeScrollView(context: Context, attrs: AttributeSet) : ScrollView(context, attrs) {
    var onPull: (Float) -> Unit = {}
    var onRefresh: () -> Unit = {}
    var refreshing = false
    private val threshold = 80f * resources.displayMetrics.density
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var startX = 0f
    private var startY = 0f
    private var tracking = false
    private var pulling = false

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        val dy = event.y - startY
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startX = event.x
                startY = event.y
                tracking = !refreshing && scrollY == 0 && !canScrollVertically(-1)
                pulling = false
            }
            MotionEvent.ACTION_MOVE -> if (tracking) {
                val dx = abs(event.x - startX)
                if (!pulling && maxOf(dx, abs(dy)) > slop) {
                    pulling = dy > dx
                    tracking = pulling
                }
                if (pulling) onPull((dy / threshold).coerceIn(0f, 1f))
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_DOWN -> {
                if (pulling) {
                    onPull(0f)
                    if (event.actionMasked == MotionEvent.ACTION_UP && dy >= threshold &&
                        !refreshing && !canScrollVertically(-1)) onRefresh()
                }
                tracking = false
                pulling = false
            }
        }
        return super.dispatchTouchEvent(event)
    }
}
