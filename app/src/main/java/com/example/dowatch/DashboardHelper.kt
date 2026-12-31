package com.example.dowatch

import android.animation.ValueAnimator
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import androidx.interpolator.view.animation.FastOutSlowInInterpolator
import com.example.dowatch.data.Show
import com.google.android.material.card.MaterialCardView
import com.google.android.material.color.MaterialColors
import com.google.android.material.progressindicator.LinearProgressIndicator
import java.util.Locale

object DashboardHelper {

    private data class RankInfo(
        val currentRank: String,
        val nextRank: String?,
        val currentThreshold: Int,
        val nextThreshold: Int
    )

    private val countInterpolator = FastOutSlowInInterpolator()
    private const val COUNT_ANIM_DURATION_MS = 420L

    fun bindClicks(root: View, onSectionClick: (Int) -> Unit) {
        root.findViewById<View>(R.id.tileWatching)?.setOnClickListener {
            onSectionClick(R.id.one)
        }
        root.findViewById<View>(R.id.tileUpcoming)?.setOnClickListener {
            onSectionClick(R.id.two)
        }
        root.findViewById<View>(R.id.tilePlanned)?.setOnClickListener {
            onSectionClick(R.id.three)
        }
        root.findViewById<View>(R.id.tileCompleted)?.setOnClickListener {
            onSectionClick(R.id.four)
        }
        root.findViewById<View>(R.id.tileDropped)?.setOnClickListener {
            onSectionClick(R.id.five)
        }
    }

    fun update(root: View, shows: List<Show>) {
        val total = shows.size
        val watching = shows.count { it.status == "Currently Watching" }
        val completed = shows.count { it.status == "Completed" }
        val planned = shows.count { it.status == "Plan To Watch" }
        val upcoming = shows.count { it.status == "Upcoming" }
        val dropped = shows.count { it.status == "Dropped" }

        animateCount(root.findViewById(R.id.totalTitlesCount), total)
        animateCount(root.findViewById(R.id.watchingCount), watching)
        animateCount(root.findViewById(R.id.completedCount), completed)
        animateCount(root.findViewById(R.id.planToWatchCount), planned)
        animateCount(root.findViewById(R.id.upcomingCount), upcoming)
        animateCount(root.findViewById(R.id.droppedCount), dropped)

        // Average rating (only for titles that have been rated > 0)
        val ratedScores = shows.mapNotNull { it.myrating }
            .filter { it > 0f }
            .map { it * 2f }
        val avgRatingText = root.findViewById<TextView>(R.id.avgRatingText)
        avgRatingText?.text = if (ratedScores.isNotEmpty()) {
            String.format(Locale.US, "%.1f", ratedScores.average())
        } else {
            "—"
        }

        // Derive 5 distinct status shades from the current theme's primary & surface colors.
        val primaryColor = MaterialColors.getColor(root, androidx.appcompat.R.attr.colorPrimary)
        val surfaceColor = MaterialColors.getColor(root, com.google.android.material.R.attr.colorSurface)

        val watchingShade = primaryColor
        val completedShade = ColorUtils.blendARGB(primaryColor, surfaceColor, 0.18f)
        val plannedShade = ColorUtils.blendARGB(primaryColor, surfaceColor, 0.35f)
        val upcomingShade = ColorUtils.blendARGB(primaryColor, surfaceColor, 0.50f)
        val droppedShade = ColorUtils.blendARGB(primaryColor, surfaceColor, 0.64f)

        // Segmented status bar
        val barContainer = root.findViewById<LinearLayout>(R.id.statusBarContainer)
        barContainer?.weightSum = total.coerceAtLeast(1).toFloat()
        updateSegment(root.findViewById(R.id.segmentWatching), watching, watchingShade)
        updateSegment(root.findViewById(R.id.segmentCompleted), completed, completedShade)
        updateSegment(root.findViewById(R.id.segmentPlanned), planned, plannedShade)
        updateSegment(root.findViewById(R.id.segmentUpcoming), upcoming, upcomingShade)
        updateSegment(root.findViewById(R.id.segmentDropped), dropped, droppedShade)

        // Matching status dots inside tiles
        root.findViewById<MaterialCardView>(R.id.dotCompleted)?.setCardBackgroundColor(completedShade)
        root.findViewById<MaterialCardView>(R.id.dotPlanned)?.setCardBackgroundColor(plannedShade)
        root.findViewById<MaterialCardView>(R.id.dotUpcoming)?.setCardBackgroundColor(upcomingShade)
        root.findViewById<MaterialCardView>(R.id.dotDropped)?.setCardBackgroundColor(droppedShade)

        // Rank & badge progress
        val rank = computeRank(total)
        root.findViewById<TextView>(R.id.usrbadge)?.text = rank.currentRank

        val progressTitle = root.findViewById<TextView>(R.id.badgeProgressTitle)
        val progressHint = root.findViewById<TextView>(R.id.badgeProgressHint)
        val progressBar = root.findViewById<LinearProgressIndicator>(R.id.badgeProgressBar)

        if (rank.nextRank == null) {
            progressTitle?.text = rank.currentRank
            progressHint?.text = "Max rank reached!"
            progressBar?.setProgressCompat(100, true)
        } else {
            val remaining = (rank.nextThreshold - total).coerceAtLeast(0)
            val span = (rank.nextThreshold - rank.currentThreshold).coerceAtLeast(1)
            val pct = (((total - rank.currentThreshold).toFloat() / span) * 100f)
                .toInt()
                .coerceIn(0, 100)
            progressTitle?.text = "Next: ${rank.nextRank}"
            progressHint?.text = if (remaining == 1) "1 more title" else "$remaining more titles"
            progressBar?.setProgressCompat(pct, true)
        }
    }

    private fun updateSegment(view: View?, count: Int, color: Int) {
        view ?: return
        view.setBackgroundColor(color)
        if (count <= 0) {
            view.visibility = View.GONE
        } else {
            view.visibility = View.VISIBLE
            val params = view.layoutParams as? LinearLayout.LayoutParams
                ?: LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT)
            params.width = 0
            params.height = ViewGroup.LayoutParams.MATCH_PARENT
            params.weight = count.toFloat()
            view.layoutParams = params
        }
    }

    private fun animateCount(textView: TextView?, target: Int) {
        textView ?: return
        val currentText = textView.text?.toString()
        val start = currentText?.toIntOrNull()
        if (start == target) return

        (textView.tag as? ValueAnimator)?.cancel()

        val from = start ?: 0
        if (from == target) {
            textView.text = target.toString()
            return
        }

        val animator = ValueAnimator.ofInt(from, target).apply {
            duration = COUNT_ANIM_DURATION_MS
            interpolator = countInterpolator
            addUpdateListener { anim ->
                textView.text = (anim.animatedValue as Int).toString()
            }
        }
        textView.tag = animator
        animator.start()
    }

    private fun computeRank(total: Int): RankInfo = when {
        total == 0 -> RankInfo("Newbie", "Beginner", 0, 1)
        total < 10 -> RankInfo("Beginner", "Enthusiast", 1, 10)
        total < 25 -> RankInfo("Enthusiast", "Pro", 10, 25)
        total < 50 -> RankInfo("Pro", "Expert", 25, 50)
        total < 75 -> RankInfo("Expert", "Master", 50, 75)
        total < 100 -> RankInfo("Master", "Legend", 75, 100)
        else -> RankInfo("Legend", null, 100, 100)
    }
}
