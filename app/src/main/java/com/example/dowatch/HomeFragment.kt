package com.example.dowatch

import com.example.dowatch.data.Show
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.view.doOnLayout
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.Job
import java.time.LocalDate
import java.util.Calendar

class HomeFragment : Fragment() {

    private val typingHandler = Handler(Looper.getMainLooper())
    private var lastTypedMessage: String? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return inflater.inflate(R.layout.fragment_home, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        updateGreeting(view)
        carousel = ReleaseCarousel(view, ::openTrending, { changeRelease(it, false) }) { show ->
            MaterialAlertDialogBuilder(requireContext())
                .setMessage(getString(R.string.release_confirm, show.title))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.release_remove) { _, _ -> changeRelease(show, true) }
                .show()
        }

        val contentScrollView = view.findViewById<HomeScrollView>(R.id.content)
        val spinner = view.findViewById<View>(R.id.homeRefreshProgress)
        contentScrollView.onPull = { fraction ->
            spinner.visibility = if (fraction > 0f) View.VISIBLE else View.GONE
            spinner.alpha = fraction
            spinner.translationY = fraction * 48f * resources.displayMetrics.density
        }
        contentScrollView.onRefresh = { loadTrending(view, force = true) }

        val dao = (requireActivity().application as Application).database.showDao()
        viewLifecycleOwner.lifecycleScope.launch {
            dao.observeShows().distinctUntilChanged().collect { shows ->
                lastShows = shows
                restoreDates(shows)
                renderShows(view, shows)
            }
        }
        loadTrending(view, force = false)
        val panel = view.findViewById<View>(R.id.toppanel)
        val body = contentScrollView.getChildAt(0)
        val background = android.graphics.drawable.ColorDrawable(
            com.google.android.material.color.MaterialColors.getColor(
                view, com.google.android.material.R.attr.colorOnSurfaceInverse
            )
        )
        panel.background = background
        fun updateHeader(y: Int) {
            val distance = panel.height.coerceAtLeast(1)
            background.alpha = (255f * (y.toFloat() / distance).coerceIn(0f, 1f)).toInt()
        }
        updateHeader(0)
        panel.addOnLayoutChangeListener { _, _, top, _, bottom, _, _, _, _ ->
            val height = bottom - top
            if (body.paddingTop != height) {
                body.setPadding(body.paddingLeft, height, body.paddingRight, body.paddingBottom)
            }
            updateHeader(contentScrollView.scrollY)
        }
        contentScrollView.setOnScrollChangeListener { _, _, scrollY, _, oldScrollY ->
            updateHeader(scrollY)
            val dy = scrollY - oldScrollY
            if (dy > 12) {
                (activity as? MainActivity)?.setNavbarCompact(true)
            } else if (dy < -12) {
                (activity as? MainActivity)?.setNavbarCompact(false)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        carousel?.setActive(true)
        val root = view ?: return
        if (renderedDay != LocalDate.now()) lastShows?.let { renderShows(root, it) }
        updateGreeting(root)
    }

    private var lastShows: List<Show>? = null
    private var renderedDay: LocalDate? = null
    private var trendingJob: Job? = null

    private fun loadTrending(root: View, force: Boolean) {
        val scroll = root.findViewById<HomeScrollView>(R.id.content)
        val spinner = root.findViewById<View>(R.id.homeRefreshProgress)
        trendingJob?.cancel()
        if (force) {
            scroll.refreshing = true
            spinner.alpha = 1f
            spinner.translationY = 48f * resources.displayMetrics.density
            spinner.visibility = View.VISIBLE
            lastShows?.let { restoreDates(it) }
        }
        trendingJob = viewLifecycleOwner.lifecycleScope.launch {
            try {
                val response = if (force) TmdbRetrofitClient.refreshTrending()
                    else TmdbRetrofitClient.api.trendingToday()
                carousel?.submitTrending(response.results.orEmpty())
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.w("DoWatch", "Trending titles unavailable", e)
                if (force) Toast.makeText(root.context, "Couldn’t refresh trending titles", Toast.LENGTH_SHORT).show()
            } finally {
                if (force) {
                    scroll.refreshing = false
                    spinner.visibility = View.GONE
                }
            }
        }
    }

    override fun onPause() {
        carousel?.setActive(false)
        super.onPause()
    }

    override fun onDestroyView() {
        typingHandler.removeCallbacksAndMessages(null)
        lastTypedMessage = null
        carousel = null
        lastShows = null
        renderedDay = null
        trendingJob = null
        super.onDestroyView()
    }

    fun scrollToSection(sectionTitleId: Int) {
        val root = view ?: return
        val scrollView = root.findViewById<ScrollView>(R.id.content) ?: return
        val target = root.findViewById<View>(sectionTitleId) ?: return
        if (scrollView.visibility != View.VISIBLE || target.visibility != View.VISIBLE) return
        scrollView.post {
            scrollView.smoothScrollTo(0, (target.top - scrollView.getChildAt(0).paddingTop - (12 * resources.displayMetrics.density).toInt()).coerceAtLeast(0))
        }
    }

    private var openingDetails: kotlinx.coroutines.Job? = null

    private fun openTrending(item: CarouselItem, origin: ImageView) {
        val sourceCarousel = carousel ?: return
        openingDetails?.cancel()
        openingDetails = viewLifecycleOwner.lifecycleScope.launch {
            var launched = false
            try {
                val target = requireContext().detailsIntent(item.key, item.poster)
                if (isResumed && origin.isAttachedToWindow) {
                    origin.openPoster(target)
                    launched = true
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.w("DoWatch", "Could not open trending title", e)
                Toast.makeText(requireContext(), "Could not open details", Toast.LENGTH_SHORT).show()
            } finally {
                if (!launched) sourceCarousel.resumeAfterOpen()
            }
        }
    }

    private var carousel: ReleaseCarousel? = null
    private var restoring: kotlinx.coroutines.Job? = null

    private fun restoreDates(shows: List<Show>) {
        if (restoring?.isActive == true) return
        val missing = shows.filter { it.status == "Upcoming" && it.releaseDate.isNullOrBlank() }
        if (missing.isEmpty()) return
        val dao = (requireActivity().application as Application).database.showDao()
        restoring = viewLifecycleOwner.lifecycleScope.launch {
            for (show in missing) {
                val id = show.externalId.substringAfter('_').toIntOrNull() ?: continue
                try {
                    val details = when (show.externalId.substringBefore('_')) {
                        "tv" -> TmdbRetrofitClient.api.getTvDetails(id)
                        "movie" -> TmdbRetrofitClient.api.getMovieDetails(id)
                        else -> continue
                    }
                    val date = details.release_date?.takeIf { it.isNotBlank() }
                        ?: details.first_air_date ?: continue
                    dao.restoreReleaseDate(show.id, LocalDate.parse(date).toString())
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    android.util.Log.w("DoWatch", "Could not restore release date for ${show.id}", e)
                }
            }
        }
    }

    private fun changeRelease(show: Show, remove: Boolean) {
        val dao = (requireActivity().application as Application).database.showDao()
        viewLifecycleOwner.lifecycleScope.launch {
            if (remove) dao.delete(show.id) else dao.later(show.id)
        }
    }

    private fun updateGreeting(root: View) {
        val greet = root.findViewById<TextView>(R.id.greeting)
        val prefs = requireContext().getSharedPreferences("DowatchPrefs", Context.MODE_PRIVATE)
        val nickname = prefs.getString("nickname", null)

        val greeting = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 5..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            in 17..20 -> "Good evening"
            else -> "Good night"
        }

        greet.text = if (nickname == null) greeting else "$greeting, $nickname"
    }

    private fun typeMessage(msg: TextView, message: String) {
        if (lastTypedMessage == message) return
        lastTypedMessage = message
        typingHandler.removeCallbacksAndMessages(null)
        msg.text = ""
        message.forEachIndexed { index, _ ->
            typingHandler.postDelayed({
                if (isAdded && view != null) {
                    msg.text = message.substring(0, index + 1)
                }
            }, index * 40L)
        }
    }

    private fun renderShows(root: View, shows: List<Show>) {
        val loading = root.findViewById<FrameLayout>(R.id.loading)
        val content = root.findViewById<ScrollView>(R.id.content)

        val current = root.findViewById<LinearLayout>(R.id.current)
        val upcoming = root.findViewById<LinearLayout>(R.id.upcoming)
        val planning = root.findViewById<LinearLayout>(R.id.planwatch)
        val completed = root.findViewById<LinearLayout>(R.id.completed)
        val dropped = root.findViewById<LinearLayout>(R.id.dropped)

        val today = LocalDate.now()
        renderedDay = today
        val (releases, library) = shows.partition { it.isNewRelease(today) }
        carousel?.submit(releases)

        val groups = library.groupBy { it.status }
        fun preview(row: LinearLayout, titleId: Int, fadeId: Int, status: String) {
            val entries = groups[status].orEmpty().inLibraryOrder(status)
            val title = root.findViewById<TextView>(titleId)
            val fade = root.findViewById<View>(fadeId)
            val scroller = row.parent as android.widget.HorizontalScrollView
            val container = scroller.parent as View
            container.visibility = if (entries.isEmpty()) View.GONE else View.VISIBLE
            title.visibility = container.visibility
            title.contentDescription = getString(R.string.see_all_shows, entries.size, title.text)
            title.setOnClickListener {
                if (childFragmentManager.findFragmentByTag("library") == null) {
                    LibrarySheet.create(status, title.text.toString())
                        .show(childFragmentManager, "library")
                }
            }
            fun updateFade() {
                fade.visibility = if (scroller.canScrollHorizontally(1)) View.VISIBLE else View.GONE
            }
            scroller.setOnScrollChangeListener { _, _, _, _, _ -> updateFade() }
            row.removeAllViews()
            entries.take(10).forEach { show ->
                val card = layoutInflater.inflate(R.layout.moviecard, row, false)
                card.bindMovieCard(show)
                card.setOnClickListener {
                    val intent = Intent(requireContext(), usr_details::class.java)
                    intent.putExtra("SHOW_ID", show.id)
                    card.findViewById<ImageView>(R.id.img).openPoster(intent)
                }
                card.setOnLongClickListener {
                    showMoviePopup(card, show.id)
                    true
                }

                row.addView(card)
            }
            scroller.doOnLayout { updateFade() }
        }

        preview(current, R.id.one, R.id.fade_current, "Currently Watching")
        preview(upcoming, R.id.two, R.id.fade_upcoming, "Upcoming")
        preview(planning, R.id.three, R.id.fade_planwatch, "Plan To Watch")
        preview(completed, R.id.four, R.id.fade_completed, "Completed")
        preview(dropped, R.id.five, R.id.fade_dropped, "Dropped")

        val count = shows.size
        val welcome = root.findViewById<LinearLayout>(R.id.welcome)
        val toppanel = root.findViewById<LinearLayout>(R.id.toppanel)

        if (count == 0) {
            loading.visibility = View.GONE
            welcome.visibility = View.VISIBLE
            content.visibility = View.VISIBLE

            val name = root.findViewById<EditText>(R.id.name)
            val nameok = root.findViewById<Button>(R.id.nameok)
            val msg = root.findViewById<TextView>(R.id.msg)
            val chip = root.findViewById<ImageView>(R.id.chip)

            val prefs = requireContext().getSharedPreferences("DowatchPrefs", Context.MODE_PRIVATE)
            val nickname = prefs.getString("nickname", null)

            if (nickname == null) {
                val message = "Chip chip !! hello Welcome User What should we call you??"
                typeMessage(msg, message)
                name.visibility = View.VISIBLE
                nameok.visibility = View.VISIBLE

                nameok.setOnClickListener {
                    val namestr = name.text.toString().trim()
                    if (namestr.isBlank()) {
                        Toast.makeText(requireContext(), "Enter Nickname", Toast.LENGTH_SHORT).show()
                        return@setOnClickListener
                    } else {
                        prefs.edit()
                            .putString("nickname", namestr)
                            .apply()

                        val imm = requireContext().getSystemService(Context.INPUT_METHOD_SERVICE)
                                as InputMethodManager
                        imm.hideSoftInputFromWindow(name.windowToken, 0)
                        name.clearFocus()

                        val welcomeMsg = "Hey $namestr Search for your favorite shows and to add into your watch list"
                        typeMessage(msg, welcomeMsg)

                        toppanel.visibility = View.INVISIBLE
                        toppanel.post {
                            toppanel.translationY = -toppanel.height.toFloat()
                            toppanel.visibility = View.VISIBLE
                            toppanel.animate()
                                .translationY(0f)
                                .setDuration(300)
                                .start()
                        }

                        updateGreeting(root)
                        chip.setImageResource(R.drawable.happy)
                        nameok.visibility = View.GONE
                        name.visibility = View.GONE
                    }
                }
            } else {
                toppanel.visibility = View.VISIBLE
                chip.setImageResource(R.drawable.happy)
                val welcomeMsg = "Hey $nickname Search for your favorite shows and to add into your watch list"
                typeMessage(msg, welcomeMsg)
                nameok.visibility = View.GONE
                name.visibility = View.GONE
            }
        } else {
            toppanel.visibility = View.VISIBLE
            content.visibility = View.VISIBLE
            loading.visibility = View.GONE
            welcome.visibility = View.GONE
        }
    }

    internal fun showMoviePopup(anchor: View, id: Int) {
        val popupView = layoutInflater.inflate(R.layout.buttongroup, null)

        val popupWindow = PopupWindow(
            popupView,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            true
        )

        val info = popupView.findViewById<LinearLayout>(R.id.info)
        info.setOnClickListener {
            popupWindow.dismiss()
            val intent = Intent(requireContext(), usr_details::class.java)
            intent.putExtra("SHOW_ID", id)
            startActivity(intent)
        }

        val delete = popupView.findViewById<LinearLayout>(R.id.delete)
        delete.setOnClickListener {
            popupWindow.dismiss()
            viewLifecycleOwner.lifecycleScope.launch {
                val app = requireActivity().application as Application
                app.database.showDao().delete(id)
                (childFragmentManager.findFragmentByTag("library") as? LibrarySheet)?.refresh()
                Toast.makeText(requireContext(), "Deleted Show", Toast.LENGTH_SHORT).show()
            }
        }

        // Only a confirmed long press compresses the card. A tap goes straight to zoom.
        val initialX = anchor.scaleX
        val initialY = anchor.scaleY
        anchor.animate().cancel()
        anchor.animate().scaleX(initialX * 0.95f).scaleY(initialY * 0.95f)
            .setDuration(110L)
            .setInterpolator(android.view.animation.DecelerateInterpolator()).start()
        popupWindow.setOnDismissListener {
            anchor.animate().cancel()
            anchor.animate().scaleX(initialX).scaleY(initialY)
                .setDuration(280L)
                .setInterpolator(android.view.animation.OvershootInterpolator(1.7f)).start()
        }

        popupWindow.elevation = 12f
        popupView.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
        popupWindow.showAsDropDown(anchor, (anchor.width - popupView.measuredWidth) / 2,
            -(anchor.height + popupView.measuredHeight) / 2)
    }
}
