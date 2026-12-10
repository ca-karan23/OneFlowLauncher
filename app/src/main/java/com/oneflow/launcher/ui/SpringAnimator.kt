/*
 * Design Direction: One UI Spring Motion Physics
 * Strictly animates GPU-composited properties: scaleX, scaleY, translationY, alpha.
 * Interactive press feedback responds in 60ms (<100ms target).
 */
package com.oneflow.launcher.ui

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import com.oneflow.launcher.data.AppInfo

object SpringAnimator {

    fun attachOneUiPressEffect(view: View) {
        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.animate()
                        .scaleX(0.88f)
                        .scaleY(0.88f)
                        .setDuration(60L)
                        .setInterpolator(DecelerateInterpolator())
                        .start()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    springTo(v, DynamicAnimation.SCALE_X, 1f, SpringForce.STIFFNESS_MEDIUM, 0.58f)
                    springTo(v, DynamicAnimation.SCALE_Y, 1f, SpringForce.STIFFNESS_MEDIUM, 0.58f)
                }
            }
            false
        }
    }

    fun launchAppWithAnimation(
        context: Context,
        anchorView: View,
        app: AppInfo,
        homeLayer: View? = null
    ) {
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
            component = app.componentName
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
        }

        // Subtle One UI workspace zoom-in as the app launches
        homeLayer?.animate()
            ?.scaleX(1.04f)
            ?.scaleY(1.04f)
            ?.alpha(0.85f)
            ?.setDuration(140L)
            ?.start()

        val options = ActivityOptions.makeClipRevealAnimation(
            anchorView,
            0,
            0,
            anchorView.width.coerceAtLeast(1),
            anchorView.height.coerceAtLeast(1)
        )
        runCatching {
            context.startActivity(intent, options.toBundle())
        }.onFailure {
            context.startActivity(intent)
        }
    }

    fun animateHomeReturn(homeLayer: View, durationScale: Float) {
        homeLayer.scaleX = 1.07f
        homeLayer.scaleY = 1.07f
        homeLayer.alpha = 0.78f

        val stiffness = (SpringForce.STIFFNESS_LOW / durationScale).coerceIn(140f, 520f)
        springTo(homeLayer, DynamicAnimation.SCALE_X, 1f, stiffness, SpringForce.DAMPING_RATIO_NO_BOUNCY)
        springTo(homeLayer, DynamicAnimation.SCALE_Y, 1f, stiffness, SpringForce.DAMPING_RATIO_NO_BOUNCY)
        springTo(homeLayer, DynamicAnimation.ALPHA, 1f, stiffness, SpringForce.DAMPING_RATIO_NO_BOUNCY)
    }

    fun openDrawer(drawer: View, homeLayer: View, durationScale: Float) {
        drawer.visibility = View.VISIBLE
        drawer.alpha = 0f
        drawer.translationY = drawer.resources.displayMetrics.heightPixels * 0.14f

        val stiffness = (SpringForce.STIFFNESS_MEDIUM / durationScale).coerceIn(220f, 900f)
        springTo(drawer, DynamicAnimation.TRANSLATION_Y, 0f, stiffness, 0.85f)
        springTo(drawer, DynamicAnimation.ALPHA, 1f, stiffness, SpringForce.DAMPING_RATIO_NO_BOUNCY)

        homeLayer.animate()
            .scaleX(0.94f)
            .scaleY(0.94f)
            .alpha(0.35f)
            .setDuration((200L * durationScale).toLong())
            .start()
    }

    fun closeDrawer(drawer: View, homeLayer: View, durationScale: Float) {
        val travel = drawer.resources.displayMetrics.heightPixels * 0.12f
        drawer.animate()
            .translationY(travel)
            .alpha(0f)
            .setDuration((170L * durationScale).toLong())
            .withEndAction {
                drawer.visibility = View.GONE
                drawer.translationY = 0f
            }
            .start()

        val stiffness = (SpringForce.STIFFNESS_MEDIUM / durationScale).coerceIn(220f, 900f)
        springTo(homeLayer, DynamicAnimation.SCALE_X, 1f, stiffness, 0.85f)
        springTo(homeLayer, DynamicAnimation.SCALE_Y, 1f, stiffness, 0.85f)
        springTo(homeLayer, DynamicAnimation.ALPHA, 1f, stiffness, SpringForce.DAMPING_RATIO_NO_BOUNCY)
    }

    fun openFolder(scrim: View, card: View, durationScale: Float) {
        scrim.visibility = View.VISIBLE
        scrim.alpha = 0f
        scrim.animate().alpha(1f).setDuration((160L * durationScale).toLong()).start()

        card.scaleX = 0.82f
        card.scaleY = 0.82f
        card.alpha = 0f
        val stiffness = (SpringForce.STIFFNESS_MEDIUM / durationScale).coerceIn(240f, 900f)
        springTo(card, DynamicAnimation.SCALE_X, 1f, stiffness, 0.72f)
        springTo(card, DynamicAnimation.SCALE_Y, 1f, stiffness, 0.72f)
        springTo(card, DynamicAnimation.ALPHA, 1f, stiffness, SpringForce.DAMPING_RATIO_NO_BOUNCY)
    }

    fun closeFolder(scrim: View, card: View, durationScale: Float) {
        card.animate()
            .scaleX(0.86f)
            .scaleY(0.86f)
            .alpha(0f)
            .setDuration((130L * durationScale).toLong())
            .start()
        scrim.animate()
            .alpha(0f)
            .setDuration((140L * durationScale).toLong())
            .withEndAction { scrim.visibility = View.GONE }
            .start()
    }

    private fun springTo(
        view: View,
        property: DynamicAnimation.ViewProperty,
        target: Float,
        stiffness: Float,
        dampingRatio: Float
    ) {
        SpringAnimation(view, property, target).apply {
            spring.stiffness = stiffness
            spring.dampingRatio = dampingRatio
            start()
        }
    }
}
