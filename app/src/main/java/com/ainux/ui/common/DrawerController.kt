package com.ainux.ui.common

import android.view.View

/**
 * Side panel for the two swipeable pages of the main pager.
 *
 * The pages live inside a ViewPager2, and a DrawerLayout there can end up showing only its
 * scrim: the panel is a sibling that ViewPager2 keeps re-measuring while the pager settles, and
 * the drawer's own offset animation is not re-applied. This controller is deliberately dumb:
 * the panel is a plain sibling of the page (so it also covers the app bar), the scrim is another
 * sibling, and opening/closing is an explicit translation animation on the panel itself.
 *
 * Edge dragging is intentionally not supported: it would fight with the pager's horizontal swipe.
 * Open the panel with the app bar button, close it with the scrim, the back gesture or any
 * action that leaves the page.
 */
class DrawerController(private val panel: View, private val scrim: View) {

    var isOpen = false
        private set

    private val width: Int
        get() = panel.layoutParams?.width?.takeIf { it > 0 }
            ?: (panel.resources.displayMetrics.density * 300f).toInt()

    init {
        panel.visibility = View.GONE
        scrim.visibility = View.GONE
        scrim.setOnClickListener { close() }
        panel.isClickable = true
        panel.isFocusable = true
    }

    fun open() {
        if (isOpen) return
        isOpen = true
        panel.animate().cancel()
        scrim.animate().cancel()
        panel.translationX = -width.toFloat()
        panel.visibility = View.VISIBLE
        scrim.alpha = 0f
        scrim.visibility = View.VISIBLE
        panel.animate().translationX(0f).setDuration(DURATION).start()
        scrim.animate().alpha(1f).setDuration(DURATION).start()
    }

    fun close() {
        if (!isOpen) return
        isOpen = false
        panel.animate().cancel()
        scrim.animate().cancel()
        panel.animate().translationX(-width.toFloat()).setDuration(DURATION)
            .withEndAction { if (!isOpen) panel.visibility = View.GONE }
            .start()
        scrim.animate().alpha(0f).setDuration(DURATION)
            .withEndAction { if (!isOpen) scrim.visibility = View.GONE }
            .start()
    }

    private companion object {
        const val DURATION = 220L
    }
}
