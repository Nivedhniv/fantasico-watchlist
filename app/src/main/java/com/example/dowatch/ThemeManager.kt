package com.example.dowatch

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Typeface
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.edit
import androidx.core.graphics.createBitmap
import androidx.core.view.doOnPreDraw
import androidx.interpolator.view.animation.FastOutSlowInInterpolator
import com.google.android.material.card.MaterialCardView
import com.google.android.material.color.DynamicColors
import com.google.android.material.color.MaterialColors

object ThemeManager {

    private const val PREFS_NAME = "DowatchPrefs"
    private const val KEY_APP_THEME = "app_theme"
    private const val FADE_DURATION_MS = 260L

    const val THEME_DYNAMIC = "dynamic"
    const val THEME_PINK = "pink"
    const val THEME_PURPLE = "purple"
    const val THEME_BLUE = "blue"
    const val THEME_YELLOW = "yellow"
    const val THEME_MONO = "mono"

    private data class ThemeOption(
        val key: String,
        val containerId: Int,
        val cardId: Int,
        val labelId: Int
    )

    private var pendingSnapshot: Bitmap? = null

    private val themeOptions = listOf(
        ThemeOption(THEME_DYNAMIC, R.id.theme_dynamic, R.id.theme_dynamic_card, R.id.theme_dynamic_label),
        ThemeOption(THEME_PINK, R.id.theme_pink, R.id.theme_pink_card, R.id.theme_pink_label),
        ThemeOption(THEME_PURPLE, R.id.theme_purple, R.id.theme_purple_card, R.id.theme_purple_label),
        ThemeOption(THEME_BLUE, R.id.theme_blue, R.id.theme_blue_card, R.id.theme_blue_label),
        ThemeOption(THEME_YELLOW, R.id.theme_yellow, R.id.theme_yellow_card, R.id.theme_yellow_label),
        ThemeOption(THEME_MONO, R.id.theme_mono, R.id.theme_mono_card, R.id.theme_mono_label)
    )

    fun getSelectedTheme(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_APP_THEME, THEME_DYNAMIC) ?: THEME_DYNAMIC
    }

    fun setTheme(context: Context, themeKey: String): Boolean {
        val current = getSelectedTheme(context)
        if (current == themeKey) return false
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            putString(KEY_APP_THEME, themeKey)
        }
        return true
    }

    fun applyTheme(activity: Activity) {
        when (getSelectedTheme(activity)) {
            THEME_PINK -> activity.setTheme(R.style.Theme_DoWatch_Pink)
            THEME_PURPLE -> activity.setTheme(R.style.Theme_DoWatch_Purple)
            THEME_BLUE -> activity.setTheme(R.style.Theme_DoWatch_Blue)
            THEME_YELLOW -> activity.setTheme(R.style.Theme_DoWatch_Yellow)
            THEME_MONO -> activity.setTheme(R.style.Theme_DoWatch_Mono)
            else -> {
                activity.setTheme(R.style.Theme_DoWatch)
                DynamicColors.applyToActivityIfAvailable(activity)
            }
        }
    }

    fun bindThemePicker(root: View, activity: Activity) {
        val selectedKey = getSelectedTheme(activity)
        val strokeWidthPx = (3f * activity.resources.displayMetrics.density).toInt()
        val strokeColor = MaterialColors.getColor(
            root,
            androidx.appcompat.R.attr.colorPrimary
        )

        themeOptions.forEach { option ->
            val container = root.findViewById<View>(option.containerId) ?: return@forEach
            val card = root.findViewById<MaterialCardView>(option.cardId)
            val label = root.findViewById<TextView>(option.labelId)
            val isSelected = option.key == selectedKey

            card?.apply {
                strokeWidth = if (isSelected) strokeWidthPx else 0
                this.strokeColor = strokeColor
            }
            label?.typeface = if (isSelected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT

            container.setOnClickListener {
                if (!setTheme(activity, option.key)) return@setOnClickListener

                captureSnapshot(activity)

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    activity.overrideActivityTransition(Activity.OVERRIDE_TRANSITION_OPEN, 0, 0)
                    activity.overrideActivityTransition(Activity.OVERRIDE_TRANSITION_CLOSE, 0, 0)
                } else {
                    @Suppress("DEPRECATION")
                    activity.overridePendingTransition(0, 0)
                }
                activity.recreate()
            }
        }
    }

    fun playPendingRevealIfAny(activity: Activity) {
        val snapshot = pendingSnapshot ?: return
        pendingSnapshot = null

        val decorView = activity.window?.decorView as? ViewGroup ?: run {
            recycleSafely(snapshot)
            return
        }

        val overlay = ImageView(activity).apply {
            setImageBitmap(snapshot)
            scaleType = ImageView.ScaleType.FIT_XY
            isClickable = false
            isFocusable = false
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        decorView.addView(overlay)
        overlay.bringToFront()

        overlay.doOnPreDraw {
            overlay.animate()
                .alpha(0f)
                .setDuration(FADE_DURATION_MS)
                .setInterpolator(FastOutSlowInInterpolator())
                .withEndAction {
                    decorView.removeView(overlay)
                    recycleSafely(snapshot)
                }
                .start()
        }
    }

    private fun captureSnapshot(activity: Activity) {
        pendingSnapshot?.let { recycleSafely(it) }
        pendingSnapshot = null

        val decorView = activity.window?.decorView ?: return
        if (decorView.width <= 0 || decorView.height <= 0) return

        pendingSnapshot = try {
            createBitmap(decorView.width, decorView.height).also { bmp ->
                decorView.draw(Canvas(bmp))
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun recycleSafely(bitmap: Bitmap) {
        if (!bitmap.isRecycled) {
            bitmap.recycle()
        }
    }
}
