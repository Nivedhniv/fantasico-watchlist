package com.example.dowatch

import android.text.TextUtils
import android.view.View
import android.widget.TextView
import androidx.core.view.doOnLayout

private const val PREVIEW_LINES = 5

internal fun TextView.bindAbout(overview: String?, toggle: TextView) {
    val body = this
    text = overview?.takeIf { it.isNotBlank() } ?: context.getString(R.string.about_empty)
    maxLines = PREVIEW_LINES
    ellipsize = TextUtils.TruncateAt.END
    toggle.visibility = View.GONE
    toggle.setOnClickListener(null)

    // Inspect the actual text layout, including wrapping at the current font size.
    doOnLayout {
        val lines = body.layout ?: return@doOnLayout
        val overflow = lines.lineCount > PREVIEW_LINES ||
            (lines.lineCount == PREVIEW_LINES && lines.getEllipsisCount(PREVIEW_LINES - 1) > 0)
        if (!overflow) return@doOnLayout

        var expanded = false
        toggle.visibility = View.VISIBLE
        toggle.setText(R.string.about_more)
        toggle.setOnClickListener {
            expanded = !expanded
            body.maxLines = if (expanded) Int.MAX_VALUE else PREVIEW_LINES
            body.ellipsize = if (expanded) null else TextUtils.TruncateAt.END
            toggle.setText(if (expanded) R.string.about_less else R.string.about_more)
        }
    }
}
