package com.example.dowatch

import android.animation.ArgbEvaluator
import android.annotation.SuppressLint
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import androidx.viewpager2.adapter.FragmentStateAdapter
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.color.MaterialColors
import kotlin.math.abs
import kotlin.math.roundToInt

class MainActivity : AppCompatActivity() {

    private lateinit var viewPager: ViewPager2
    private lateinit var navPillContainer: View
    private lateinit var navCard: com.google.android.material.card.MaterialCardView
    private lateinit var searchButton: ImageButton
    private var openingSearch = false
    private val launchSearch = Runnable {
        if (openingSearch && !isFinishing && !isDestroyed) {
            startActivity(Intent(this, Search::class.java))
        }
    }
    private lateinit var navIndicator: View
    private lateinit var navTabs: List<View>
    private lateinit var navIcons: List<ImageView>
    private lateinit var navLabels: List<TextView>

    private val argbEvaluator = ArgbEvaluator()
    private val pressInterpolator = DecelerateInterpolator()
    private val releaseInterpolator = OvershootInterpolator(1.6f)

    private var activeTint: Int = 0
    private var inactiveTint: Int = 0
    private var iconShiftPx: Float = 0f

    private var isNavbarCompact = false

    private var navTouchSlop: Float = 0f
    private var navDownX: Float = 0f
    private var isDraggingNav: Boolean = false
    private var dragStartProgress: Float = 0f
    private var currentNavProgress: Float = 0f

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        viewPager = findViewById(R.id.viewPager)
        navPillContainer = findViewById(R.id.nav_pill_container)
        navIndicator = findViewById(R.id.nav_indicator)

        navCard = findViewById(R.id.nav_card)
        searchButton = findViewById(R.id.nav_search)
        val surfaceColor = MaterialColors.getColor(
            navCard,
            com.google.android.material.R.attr.colorSurface,
            MaterialColors.getColor(navCard, com.google.android.material.R.attr.colorSecondary)
        )
        val onSurfaceColor = MaterialColors.getColor(
            navCard,
            com.google.android.material.R.attr.colorOnSurface
        )

        // Glassmorphism surface tint (~70% opacity) & subtle translucent edge highlight (~25% opacity)
        val glassBg = androidx.core.graphics.ColorUtils.setAlphaComponent(surfaceColor, 180)
        val glassStroke = androidx.core.graphics.ColorUtils.setAlphaComponent(onSurfaceColor, 65)

        // Keep the indicator and its shadow visible beyond the rounded outline.
        navCard.clipToOutline = false
        navCard.setCardBackgroundColor(glassBg)
        navCard.strokeColor = glassStroke
        navCard.strokeWidth = (1.2f * resources.displayMetrics.density).toInt()

        navTabs = listOf(
            findViewById(R.id.nav_home),
            findViewById(R.id.nav_explore),
            findViewById(R.id.nav_account)
        )
        navIcons = listOf(
            findViewById(R.id.nav_home_icon),
            findViewById(R.id.nav_explore_icon),
            findViewById(R.id.nav_account_icon)
        )
        navLabels = listOf(
            findViewById(R.id.nav_home_text),
            findViewById(R.id.nav_explore_text),
            findViewById(R.id.nav_account_text)
        )

        activeTint = MaterialColors.getColor(
            viewPager,
            com.google.android.material.R.attr.colorOnPrimary
        )
        inactiveTint = MaterialColors.getColor(
            viewPager,
            com.google.android.material.R.attr.colorOnSecondary
        )
        iconShiftPx = 8f * resources.displayMetrics.density
        navTouchSlop = ViewConfiguration.get(this).scaledTouchSlop.toFloat()

        val backToHomeCallback = object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() {
                navigateToTab(TAB_HOME)
            }
        }
        onBackPressedDispatcher.addCallback(this, backToHomeCallback)

        viewPager.adapter = object : FragmentStateAdapter(this) {
            override fun getItemCount(): Int = TAB_COUNT

            override fun createFragment(position: Int): Fragment {
                return when (position) {
                    TAB_HOME -> HomeFragment()
                    TAB_EXPLORE -> ExploreFragment()
                    TAB_ACCOUNT -> AccountFragment()
                    else -> HomeFragment()
                }
            }
        }
        val initialTab = savedInstanceState?.getInt(KEY_CURRENT_TAB, TAB_HOME) ?: TAB_HOME
        viewPager.offscreenPageLimit = TAB_COUNT - 1
        viewPager.setCurrentItem(initialTab, false)
        backToHomeCallback.isEnabled = initialTab != TAB_HOME
        // Disable direct page swiping on Home so horizontal movie rows never conflict.
        viewPager.isUserInputEnabled = initialTab != TAB_HOME

        viewPager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageScrolled(
                position: Int,
                positionOffset: Float,
                positionOffsetPixels: Int
            ) {
                if (!isDraggingNav) {
                    val progress = (position + positionOffset)
                        .coerceIn(0f, (TAB_COUNT - 1).toFloat())
                    applyNavProgress(progress)
                }
            }

            override fun onPageSelected(position: Int) {
                setNavbarCompact(false)
                navTabs.forEachIndexed { index, tab ->
                    tab.isSelected = index == position
                }
                backToHomeCallback.isEnabled = position != TAB_HOME
            }

            override fun onPageScrollStateChanged(state: Int) {
                if (state == ViewPager2.SCROLL_STATE_IDLE) {
                    viewPager.isUserInputEnabled = (viewPager.currentItem != TAB_HOME)
                }
            }
        })

        // Follow the measured tab width when the available window shrinks.
        navTabs.first().addOnLayoutChangeListener { _, left, _, right, _, oldLeft, _, oldRight, _ ->
            val width = right - left
            if (width > 0 && width != oldRight - oldLeft) {
                val inset = (navIndicator.layoutParams as android.view.ViewGroup.MarginLayoutParams).marginStart
                val params = navIndicator.layoutParams
                params.width = (width - 2 * inset).coerceAtLeast(1)
                navIndicator.layoutParams = params
                applyNavProgress(currentNavProgress)
            }
        }

        navIndicator.post {
            applyNavProgress(viewPager.currentItem.toFloat())
            navTabs.forEachIndexed { index, tab ->
                tab.isSelected = index == viewPager.currentItem
            }
        }

        navPillContainer.setOnTouchListener { _, event ->
            val tabWidth = navTabs[0].width.toFloat().takeIf { it > 0f }
                ?: (80f * resources.displayMetrics.density)
            val pageWidth = viewPager.width.toFloat().takeIf { it > 0f } ?: 1f

            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    if (isNavbarCompact) {
                        setNavbarCompact(false)
                    }
                    if (openingSearch) return@setOnTouchListener false
                    settleControls()
                    // Local coordinates move with the stretched pill.
                    navDownX = event.rawX
                    isDraggingNav = false
                    dragStartProgress = currentNavProgress
                    animateIndicatorScale(true)
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - navDownX
                    if (!isDraggingNav && abs(dx) > navTouchSlop) {
                        isDraggingNav = true
                        viewPager.beginFakeDrag()
                    }
                    if (isDraggingNav) {
                        val rawProgress = dragStartProgress + dx / tabWidth
                        val targetProgress = rawProgress.coerceIn(0f, (TAB_COUNT - 1).toFloat())
                        pullEdge((rawProgress - targetProgress) * tabWidth)
                        val deltaProgress = targetProgress - currentNavProgress
                        if (viewPager.isFakeDragging) {
                            viewPager.fakeDragBy(-deltaProgress * pageWidth)
                        }
                        applyNavProgress(targetProgress)
                    }
                    true
                }

                MotionEvent.ACTION_UP -> {
                    settleControls()
                    animateIndicatorScale(false)
                    if (isDraggingNav) {
                        isDraggingNav = false
                        val targetTab = currentNavProgress.roundToInt().coerceIn(0, TAB_COUNT - 1)
                        if (viewPager.isFakeDragging) {
                            viewPager.endFakeDrag()
                        }
                        viewPager.setCurrentItem(targetTab, true)
                    } else {
                        val tappedTab = (event.x / tabWidth).toInt().coerceIn(0, TAB_COUNT - 1)
                        navigateToTab(tappedTab)
                    }
                    true
                }

                MotionEvent.ACTION_CANCEL -> {
                    settleControls()
                    animateIndicatorScale(false)
                    if (isDraggingNav) {
                        isDraggingNav = false
                        val targetTab = currentNavProgress.roundToInt().coerceIn(0, TAB_COUNT - 1)
                        if (viewPager.isFakeDragging) {
                            viewPager.endFakeDrag()
                        }
                        viewPager.setCurrentItem(targetTab, true)
                    }
                    true
                }

                else -> false
            }
        }

        searchButton.setOnTouchListener { _, event ->
            if (!openingSearch && !isDraggingNav) {
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        setNavbarCompact(false)
                        searchButton.animate().cancel()
                        searchButton.animate().scaleX(0.87f).scaleY(0.87f)
                            .translationX(-dp(4f)).setDuration(75L)
                            .setInterpolator(pressInterpolator).start()
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> settleControls()
                }
            }
            false // Keep normal click handling, including accessibility clicks.
        }
        searchButton.setOnClickListener {
            if (openingSearch || isDraggingNav) return@setOnClickListener
            openingSearch = true
            setNavbarCompact(false)
            // Start from a compressed pose even for quick taps and keyboard clicks.
            searchButton.animate().cancel()
            navCard.animate().cancel()
            searchButton.scaleX = 0.88f
            searchButton.scaleY = 0.88f
            searchButton.translationX = -dp(5f)
            navCard.translationX = -dp(6f)
            navCard.scaleX = 0.985f
            settleControls(230L, OvershootInterpolator(2.6f))
            if (android.animation.ValueAnimator.areAnimatorsEnabled()) {
                searchButton.postDelayed(launchSearch, 145L)
            } else {
                launchSearch.run()
            }
        }
    }

    private fun dp(value: Float) = value * resources.displayMetrics.density

    private fun pullEdge(extra: Float) {
        navCard.animate().cancel()
        searchButton.animate().cancel()
        // Saturating resistance keeps long drags within the screen margins.
        val pull = extra / (abs(extra) + dp(36f))
        val amount = abs(pull)
        navCard.translationX = dp(5f) * pull
        navCard.scaleX = 1f + 0.032f * amount
        navCard.scaleY = 1f - 0.022f * amount
        searchButton.translationX = dp(7f) * pull
        searchButton.scaleX = 1f - 0.04f * amount
        searchButton.scaleY = 1f + 0.025f * amount
    }

    private fun settleControls(
        duration: Long = 300L,
        curve: OvershootInterpolator = releaseInterpolator
    ) {
        for (control in listOf<View>(navCard, searchButton)) {
            control.animate().cancel()
            control.animate().translationX(0f).scaleX(1f).scaleY(1f)
                .setDuration(duration).setInterpolator(curve).start()
        }
    }

    override fun onPause() {
        searchButton.removeCallbacks(launchSearch)
        openingSearch = false
        for (control in listOf<View>(navCard, searchButton)) {
            control.animate().cancel()
            control.translationX = 0f
            control.scaleX = 1f
            control.scaleY = 1f
        }
        super.onPause()
    }

    fun navigateToTab(index: Int, smoothScroll: Boolean = true) {
        val target = index.coerceIn(0, TAB_COUNT - 1)
        if (viewPager.currentItem != target) {
            viewPager.setCurrentItem(target, smoothScroll)
        }
    }

    fun navigateToHomeSection(sectionTitleId: Int) {
        navigateToTab(TAB_HOME, true)
        viewPager.postDelayed({
            val homeFragment = supportFragmentManager.findFragmentByTag("f$TAB_HOME") as? HomeFragment
                ?: supportFragmentManager.fragments.filterIsInstance<HomeFragment>().firstOrNull()
            homeFragment?.scrollToSection(sectionTitleId)
        }, 220L)
    }

    fun setNavbarCompact(compact: Boolean) {
        if (isNavbarCompact == compact) return
        isNavbarCompact = compact

        val navLayout = findViewById<View>(R.id.linearLayout) ?: return
        navLayout.pivotY = navLayout.height.toFloat()
        if (navLayout.height == 0) {
            navLayout.post {
                navLayout.pivotY = navLayout.height.toFloat()
            }
        }
        navLayout.animate().cancel()
        navLayout.animate()
            .scaleX(if (compact) 0.74f else 1.0f)
            .scaleY(if (compact) 0.74f else 1.0f)
            .alpha(if (compact) 0.88f else 1.0f)
            .setDuration(240L)
            .setInterpolator(if (compact) DecelerateInterpolator() else OvershootInterpolator(1.25f))
            .start()
    }

    private fun animateIndicatorScale(pressed: Boolean) {
        navIndicator.animate().cancel()
        navIndicator.animate()
            .scaleX(if (pressed) 1.10f else 1.0f)
            .scaleY(if (pressed) 1.12f else 1.0f)
            .setDuration(if (pressed) 130L else 220L)
            .setInterpolator(if (pressed) pressInterpolator else releaseInterpolator)
            .start()
    }

    private fun applyNavProgress(progress: Float) {
        currentNavProgress = progress
        val tabWidth = navTabs[0].width.toFloat().takeIf { it > 0f }
            ?: (80f * resources.displayMetrics.density)
        navIndicator.translationX = progress * tabWidth

        for (i in 0 until TAB_COUNT) {
            val activeFactor = (1f - abs(progress - i)).coerceIn(0f, 1f)

            val icon = navIcons[i]
            val scale = 1.2f - (0.2f * activeFactor)
            icon.scaleX = scale
            icon.scaleY = scale
            icon.translationY = -iconShiftPx * activeFactor
            val tintedColor = argbEvaluator.evaluate(activeFactor, inactiveTint, activeTint) as Int
            icon.imageTintList = ColorStateList.valueOf(tintedColor)

            val label = navLabels[i]
            label.alpha = activeFactor
            label.visibility = if (activeFactor > 0.01f) View.VISIBLE else View.INVISIBLE
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (::viewPager.isInitialized) {
            outState.putInt(KEY_CURRENT_TAB, viewPager.currentItem)
        }
    }

    companion object {
        const val TAB_HOME = 0
        const val TAB_EXPLORE = 1
        const val TAB_ACCOUNT = 2
        private const val TAB_COUNT = 3
        private const val KEY_CURRENT_TAB = "current_tab"
    }
}
