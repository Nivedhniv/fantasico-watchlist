package com.example.dowatch

import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.ViewConfiguration
import kotlin.math.abs
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.bumptech.glide.Glide
import com.example.dowatch.data.Show
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

internal fun Show.releaseDay(): LocalDate? =
    releaseDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

internal fun Show.isNewRelease(today: LocalDate): Boolean =
    status == "Released" || (status == "Upcoming" && releaseDay()?.isAfter(today) == false)

internal class ReleaseCarousel(
    root: View,
    private val openTrending: (CarouselItem, ImageView) -> Unit,
    private val plan: (Show) -> Unit,
    private val remove: (Show) -> Unit
) : RecyclerView.Adapter<ReleaseCarousel.Card>() {
    private val section = root.findViewById<View>(R.id.released)
    private val heading = root.findViewById<TextView>(R.id.releaseHeading)
    private val pager = root.findViewById<ViewPager2>(R.id.releasePager)
    private val dots = root.findViewById<android.widget.LinearLayout>(R.id.releaseDots)
    private var items = emptyList<CarouselItem>()
    private var releases = emptyList<Show>()
    private var trending = emptyList<TmdbSearchResult>()

    // With multiple titles, duplicate the last and first at opposite ends.
    // Once scrolling stops, snap to the identical real page without animating.
    private fun logical(page: Int) = if (items.size < 2) 0 else Math.floorMod(page - 1, items.size)
    private fun physical(index: Int) = if (items.size < 2) 0 else index + 1
    private var active = false
    private var opening = false
    private var deferredRender = false
    private var deferredFirst = false
    private var touching = false
    private var pressingDots = false
    private var firstDot = 0
    private val advance = Runnable {
        if (canAdvance()) pager.setCurrentItem(pager.currentItem + 1, true)
    }

    private fun canAdvance() = active && !opening && !touching && !pressingDots && items.size > 1 &&
        pager.scrollState == ViewPager2.SCROLL_STATE_IDLE

    private fun restartTimer() {
        pager.removeCallbacks(advance)
        if (canAdvance()) pager.postDelayed(advance, 5_000L)
    }

    fun setActive(enabled: Boolean) {
        active = enabled
        pressingDots = false
        touching = false
        if (enabled) resumeAfterOpen() else if (!opening) zoom(false)
        restartTimer()
    }

    // Keep the source pose stable while the details screen samples its bounds.
    private fun freezeForOpen(): Boolean {
        if (!active || opening || pager.scrollState != ViewPager2.SCROLL_STATE_IDLE) return false
        opening = true
        pager.removeCallbacks(advance)
        pager.animate().cancel()
        pager.isUserInputEnabled = false
        return true
    }

    fun resumeAfterOpen() {
        if (!opening) return
        opening = false
        pager.isUserInputEnabled = items.size > 1
        if (deferredRender) {
            render(deferredFirst)
            deferredRender = false
            deferredFirst = false
        }
        if (pager.scaleX != 1f || pager.scaleY != 1f) zoom(false)
        restartTimer()
    }

    private fun zoom(enlarge: Boolean) {
        if (opening) return
        val scale = if (enlarge) 1.025f else 1f
        pager.animate().scaleX(scale).scaleY(scale).setDuration(150)
            .setInterpolator(android.view.animation.DecelerateInterpolator()).start()
    }

    init {
        pager.adapter = this
        pager.offscreenPageLimit = 1
        pager.setPageTransformer { page, position ->
            val scale = 1f - 0.07f * abs(position).coerceAtMost(1f)
            page.scaleX = scale
            page.scaleY = scale
        }
        val list = pager.getChildAt(0) as RecyclerView
        // Allow each poster shadow to extend through the pager's internal list.
        list.clipChildren = false
        list.clipToPadding = false
        pager.clipChildren = false
        pager.clipToPadding = false
        list.addOnItemTouchListener(object : RecyclerView.SimpleOnItemTouchListener() {
            override fun onInterceptTouchEvent(rv: RecyclerView, event: MotionEvent): Boolean {
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        touching = true
                        restartTimer()
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        touching = false
                        restartTimer()
                    }
                }
                return false
            }
        })
        pager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                if (items.isNotEmpty()) updateHeading(logical(position))
            }

            override fun onPageScrollStateChanged(state: Int) {
                when (state) {
                    ViewPager2.SCROLL_STATE_DRAGGING -> zoom(true)
                    ViewPager2.SCROLL_STATE_IDLE -> {
                        touching = false
                        zoom(false)
                        val real = physical(logical(pager.currentItem))
                        if (items.size > 1 && real != pager.currentItem) pager.setCurrentItem(real, false)
                    }
                }
                restartTimer()
            }
        })
        bindDots()
    }

    @Suppress("ClickableViewAccessibility")
    private fun bindDots() {
        val slop = ViewConfiguration.get(dots.context).scaledTouchSlop
        val step = 28f * dots.resources.displayMetrics.density
        var origin = 0f
        var stepsTaken = 0
        var moved = false
        dots.setOnTouchListener { _, e ->
            if (opening || items.size < 2) return@setOnTouchListener false
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    pressingDots = true
                    restartTimer()
                    origin = e.x
                    stepsTaken = 0
                    moved = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val delta = origin - e.x
                    if (abs(delta) > slop) {
                        if (!moved) {
                            dots.parent.requestDisallowInterceptTouchEvent(true)
                            zoom(true)
                            moved = true
                        }
                        val steps = 1 + ((abs(delta) - slop) / step).toInt()
                        if (steps > stepsTaken) {
                            stepsTaken = steps
                            pager.setCurrentItem((pager.currentItem + 1).coerceAtMost(itemCount - 1), true)
                        }
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (!moved && e.actionMasked == MotionEvent.ACTION_UP) {
                        val nearest = (0 until dots.childCount).minByOrNull {
                            val dot = dots.getChildAt(it)
                            abs(dot.x + dot.width / 2f - e.x)
                        }
                        if (nearest != null) {
                            val dot = dots.getChildAt(nearest)
                            if (abs(dot.x + dot.width / 2f - e.x) <= step / 2)
                                pager.setCurrentItem(physical(firstDot + nearest), true)
                        }
                    }
                    pressingDots = false
                    zoom(false)
                    restartTimer()
                }
            }
            true
        }
    }

    private fun updateHeading(position: Int) {
        dots.visibility = if (items.size > 1) View.VISIBLE else View.GONE
        val count = minOf(items.size, 7)
        val start = (position - count / 2).coerceIn(0, items.size - count)
        firstDot = start
        val dp = dots.resources.displayMetrics.density
        if (dots.childCount != count) {
            dots.removeAllViews()
            repeat(count) {
                val size = (7 * dp).toInt()
                val params = android.widget.LinearLayout.LayoutParams(size, size)
                params.marginStart = (3 * dp).toInt()
                params.marginEnd = params.marginStart
                dots.addView(View(dots.context).apply {
                    background = android.graphics.drawable.GradientDrawable().apply {
                        shape = android.graphics.drawable.GradientDrawable.OVAL
                        setColor(heading.currentTextColor)
                    }
                }, params)
            }
        }
        repeat(count) {
            val active = start + it == position
            val scale = if (active) 1.2f else 0.85f
            dots.getChildAt(it).animate().alpha(if (active) 1f else 0.3f)
                .scaleX(scale).scaleY(scale).setDuration(160).start()
        }
        heading.text = if (items.getOrNull(position)?.release == null) {
            heading.context.getString(R.string.trending_pages, position + 1, items.size)
        } else if (items.size > 1) {
            heading.context.getString(R.string.release_pages, position + 1, items.size)
        } else heading.context.getString(R.string.release_heading)
    }

    fun submit(releases: List<Show>) {
        val hasNew = releases.any { next -> this.releases.none { it.id == next.id } }
        this.releases = releases
        render(hasNew)
    }

    fun submitTrending(results: List<TmdbSearchResult>) {
        trending = results
        render(false)
    }

    private fun render(showFirst: Boolean) {
        if (opening) {
            deferredRender = true
            deferredFirst = deferredFirst || showFirst
            return
        }
        val next = carouselItems(releases, trending)
        if (items == next) return
        val previous = logical(pager.currentItem)
        val id = items.getOrNull(previous)?.key
        items = next
        section.visibility = if (items.isEmpty()) View.GONE else View.VISIBLE
        pager.isUserInputEnabled = items.size > 1
        notifyDataSetChanged()
        restartTimer()
        if (items.isEmpty()) return
        val index = if (showFirst) 0 else items.indexOfFirst { it.key == id }
            .takeIf { it >= 0 } ?: previous.coerceAtMost(items.lastIndex)
        pager.setCurrentItem(physical(index), false)
        updateHeading(index)
    }

    class Card(view: View) : RecyclerView.ViewHolder(view)

    override fun getItemCount() = if (items.size > 1) items.size + 2 else items.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Card(LayoutInflater.from(parent.context).inflate(R.layout.new_releases, parent, false))

    override fun onBindViewHolder(holder: Card, position: Int) {
        val item = items[logical(position)]
        val show = item.release
        with(holder.itemView) {
            val glow = findViewById<PosterGlow>(R.id.posterGlow)
            Glide.with(this).art(item.poster, item.key)
                .disallowHardwareConfig()
                .into(glow.target(findViewById<ImageView>(R.id.releasePoster)))
            findViewById<TextView>(R.id.releaseTitle).text = item.title
            val label = findViewById<TextView>(R.id.releaseDateLabel)
            val actions = findViewById<View>(R.id.releaseActions)
            val add = findViewById<View>(R.id.releasePlan)
            val delete = findViewById<View>(R.id.releaseRemove)
            if (show == null) {
                setOnClickListener {
                    val index = holder.bindingAdapterPosition
                    if (index != RecyclerView.NO_POSITION && pager.scrollState == ViewPager2.SCROLL_STATE_IDLE) {
                        if (index == pager.currentItem) {
                            if (freezeForOpen()) openTrending(item, findViewById(R.id.releasePoster))
                        } else if (!opening) pager.setCurrentItem(index, true)
                    }
                }
                label.text = item.summary
                actions.visibility = View.GONE
                add.setOnClickListener(null)
                delete.setOnClickListener(null)
                return
            }
            setOnClickListener {
                if (holder.bindingAdapterPosition == pager.currentItem && freezeForOpen()) {
                    try {
                        findViewById<ImageView>(R.id.releasePoster).openPoster(
                            android.content.Intent(context, usr_details::class.java).putExtra("SHOW_ID", show.id))
                    } catch (e: android.content.ActivityNotFoundException) {
                        resumeAfterOpen()
                        android.util.Log.w("DoWatch", "Could not open release", e)
                    }
                }
            }
            actions.visibility = View.VISIBLE
            label.text = when (val day = show.releaseDay()) {
                null -> context.getString(R.string.release_unknown)
                LocalDate.now() -> context.getString(R.string.release_today)
                else -> context.getString(R.string.release_on,
                    day.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)))
            }
            add.setOnClickListener { plan(show) }
            delete.setOnClickListener { remove(show) }
        }
    }
}
