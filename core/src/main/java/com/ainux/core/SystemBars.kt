package com.ainux.core

import android.app.Activity
import android.content.res.Configuration
import android.graphics.Color
import android.view.View
import android.view.ViewGroup
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.updatePadding

/**
 * Immersive system bars: the window draws behind the status and navigation bars and every screen
 * pads the views that sit under them. Call [edgeToEdge] before setContentView and [apply] on the
 * views that must stay clear of the bars (app bars, bottom navigation, drawers, sheets).
 */
object SystemBars {

    fun edgeToEdge(activity: Activity) {
        val window = activity.window
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        val night = (activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = !night
            isAppearanceLightNavigationBars = !night
        }
    }

    /** Pads [view] with the system bar + display cutout insets on the requested edges. */
    fun apply(view: View, top: Boolean = false, bottom: Boolean = false, left: Boolean = true, right: Boolean = true) {
        val initialLeft = view.paddingLeft
        val initialTop = view.paddingTop
        val initialRight = view.paddingRight
        val initialBottom = view.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(view) { target, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            target.updatePadding(
                left = initialLeft + if (left) bars.left else 0,
                top = initialTop + if (top) bars.top else 0,
                right = initialRight + if (right) bars.right else 0,
                bottom = initialBottom + if (bottom) bars.bottom else 0
            )
            insets
        }
        ViewCompat.requestApplyInsets(view)
    }

    /** Grows a fixed height app bar so that its content stays below the status bar. */
    fun applyToAppBar(view: View) {
        val baseHeight = view.layoutParams.height
        val baseTop = view.paddingTop
        ViewCompat.setOnApplyWindowInsetsListener(view) { target, insets ->
            val top = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            ).top
            target.updatePadding(top = baseTop + top)
            if (baseHeight > 0) {
                target.layoutParams = target.layoutParams.apply { height = baseHeight + top }
            }
            insets
        }
        ViewCompat.requestApplyInsets(view)
    }

    /** Same as [apply], but grows the margins instead of the padding (floating views, FABs). */
    fun applyMargin(view: View, top: Boolean = false, bottom: Boolean = false) {
        val params = view.layoutParams as? ViewGroup.MarginLayoutParams ?: return
        val initialTop = params.topMargin
        val initialBottom = params.bottomMargin
        ViewCompat.setOnApplyWindowInsetsListener(view) { target, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            target.layoutParams = (target.layoutParams as ViewGroup.MarginLayoutParams).apply {
                topMargin = initialTop + if (top) bars.top else 0
                bottomMargin = initialBottom + if (bottom) bars.bottom else 0
            }
            insets
        }
        ViewCompat.requestApplyInsets(view)
    }

    /**
     * Marks [view] as the last view above the navigation bar: the bottom inset is taken away
     * before the insets reach its children, so a page that sits on top of a bottom navigation
     * bar does not pad itself a second time.
     */
    fun consumeBottom(view: View) {
        ViewCompat.setOnApplyWindowInsetsListener(view) { _, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            insets.inset(0, 0, 0, bars.bottom)
        }
        ViewCompat.requestApplyInsets(view)
    }
}
