/*
 * One UI + HyperOS Spring Motion Engine
 * Animates GPU-composited properties only: scaleX, scaleY, translationY, alpha.
 * Supports per-app custom launch styles + real RenderEffect blur transitions.
 */
package com.oneflow.launcher.ui

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.view.HapticFeedbackConstants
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
                        .scaleX(0.86f)
                        .scaleY(0.86f)
                        .setDuration(55L)
                        .setInterpolator(DecelerateInterpolator())
                        .start()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    springTo(v, DynamicAnimation.SCALE_X, 1f, SpringForce.STIFFNESS_MEDIUM, 0.56f)
                    springTo(v, DynamicAnimation.SCALE_Y, 1f, SpringForce.STIFFNESS_MEDIUM, 0.56f)
                }
            }
            false
        }
    }

    fun launchAppWithAnimation(
        context: Context,
        anchorView: View,
        app: AppInfo,
        animStyle: Int,
        homeLayer: View? = null
    ) {
        anchorView.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
            component = app.componentName
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
        }

        // One UI workspace depth zoom-in as app launches
        homeLayer?.animate()
            ?.scaleX(1.07f)
            ?.scaleY(1.07f)
            ?.alpha(0.75f)
            ?.setDuration(160L)
            ?.start()

        val options = when (animStyle) {
            2 -> ActivityOptions.makeScaleUpAnimation(
                anchorView, 0, 0, anchorView.width.coerceAtLeast(1), anchorView.height.coerceAtLeast(1)
            )
            3 -> ActivityOptions.makeCustomAnimation(
                context, android.R.anim.fade_in, android.R.anim.fade_out
            )
            else -> ActivityOptions.makeClipRevealAnimation(
                anchorView, 0, 0, anchorView.width.coerceAtLeast(1), anchorView.height.coerceAtLeast(1)
            )
        }

        runCatching {
            context.startActivity(intent, options.toBundle())
        }.onFailure {
            context.startActivity(intent)
        }
    }

    fun animateHomeReturn(homeLayer: View, durationScale: Float, baseBlur: Float) {
        homeLayer.scaleX = 1.10f
        homeLayer.scaleY = 1.10f
        homeLayer.alpha = 0.72f
        BlurHelper.setViewBlur(homeLayer, baseBlur)

        val stiffness = (SpringForce.STIFFNESS_LOW / durationScale).coerceIn(130f, 480f)
        springTo(homeLayer, DynamicAnimation.SCALE_X, 1f, stiffness, 0.86f)
        springTo(homeLayer, DynamicAnimation.SCALE_Y, 1f, stiffness, 0.86f)
        springTo(homeLayer, DynamicAnimation.ALPHA, 1f, stiffness, SpringForce.DAMPING_RATIO_NO_BOUNCY)
    }

    fun openDrawer(drawer: View, homeLayer: View, durationScale: Float, enableBlur: Boolean) {
        drawer.visibility = View.VISIBLE
        drawer.alpha = 0f
        drawer.translationY = drawer.resources.displayMetrics.heightPixels * 0.14f

        if (enableBlur) {
            BlurHelper.setViewBlur(homeLayer, 36f)
        }

        val stiffness = (SpringForce.STIFFNESS_MEDIUM / durationScale).coerceIn(200f, 880f)
        springTo(drawer, DynamicAnimation.TRANSLATION_Y, 0f, stiffness, 0.86f)
        springTo(drawer, DynamicAnimation.ALPHA, 1f, stiffness, SpringForce.DAMPING_RATIO_NO_BOUNCY)

        homeLayer.animate()
            .scaleX(0.92f)
            .scaleY(0.92f)
            .alpha(0.55f)
            .setDuration((210L * durationScale).toLong())
            .start()
    }

    fun closeDrawer(drawer: View, homeLayer: View, durationScale: Float, baseBlur: Float) {
        val travel = drawer.resources.displayMetrics.heightPixels * 0.12f
        drawer.animate()
            .translationY(travel)
            .alpha(0f)
            .setDuration((180L * durationScale).toLong())
            .withEndAction {
                drawer.visibility = View.GONE
                drawer.translationY = 0f
            }
            .start()

        BlurHelper.setViewBlur(homeLayer, baseBlur)
        val stiffness = (SpringForce.STIFFNESS_MEDIUM / durationScale).coerceIn(200f, 880f)
        springTo(homeLayer, DynamicAnimation.SCALE_X, 1f, stiffness, 0.84f)
        springTo(homeLayer, DynamicAnimation.SCALE_Y, 1f, stiffness, 0.84f)
        springTo(homeLayer, DynamicAnimation.ALPHA, 1f, stiffness, SpringForce.DAMPING_RATIO_NO_BOUNCY)
    }

    fun enterEditMode(homeLayer: View, editOverlay: View, durationScale: Float) {
        editOverlay.visibility = View.VISIBLE
        editOverlay.alpha = 0f
        editOverlay.animate().alpha(1f).setDuration((180L * durationScale).toLong()).start()

        val stiffness = (SpringForce.STIFFNESS_MEDIUM / durationScale).coerceIn(200f, 850f)
        springTo(homeLayer, DynamicAnimation.SCALE_X, 0.82f, stiffness, 0.82f)
        springTo(homeLayer, DynamicAnimation.SCALE_Y, 0.82f, stiffness, 0.82f)
        springTo(homeLayer, DynamicAnimation.TRANSLATION_Y, -34f, stiffness, 0.85f)
    }

    fun exitEditMode(homeLayer: View, editOverlay: View, durationScale: Float) {
        editOverlay.animate()
            .alpha(0f)
            .setDuration((150L * durationScale).toLong())
            .withEndAction { editOverlay.visibility = View.GONE }
            .start()

        val stiffness = (SpringForce.STIFFNESS_MEDIUM / durationScale).coerceIn(200f, 850f)
        springTo(homeLayer, DynamicAnimation.SCALE_X, 1f, stiffness, 0.82f)
        springTo(homeLayer, DynamicAnimation.SCALE_Y, 1f, stiffness, 0.82f)
        springTo(homeLayer, DynamicAnimation.TRANSLATION_Y, 0f, stiffness, 0.85f)
    }

    fun openModal(scrim: View, card: View, homeLayer: View, durationScale: Float, blur: Boolean) {
        scrim.visibility = View.VISIBLE
        scrim.alpha = 0f
        scrim.animate().alpha(1f).setDuration((160L * durationScale).toLong()).start()
        if (blur) BlurHelper.setViewBlur(homeLayer, 26f)

        card.scaleX = 0.84f
        card.scaleY = 0.84f
        card.alpha = 0f
        val stiffness = (SpringForce.STIFFNESS_MEDIUM / durationScale).coerceIn(240f, 900f)
        springTo(card, DynamicAnimation.SCALE_X, 1f, stiffness, 0.74f)
        springTo(card, DynamicAnimation.SCALE_Y, 1f, stiffness, 0.74f)
        springTo(card, DynamicAnimation.ALPHA, 1f, stiffness, SpringForce.DAMPING_RATIO_NO_BOUNCY)
    }

    fun closeModal(scrim: View, card: View, homeLayer: View, durationScale: Float, baseBlur: Float) {
        BlurHelper.setViewBlur(homeLayer, baseBlur)
        card.animate()
            .scaleX(0.88f)
            .scaleY(0.88f)
            .alpha(0f)
            .setDuration((130L * durationScale).toLong())
            .start()
        scrim.animate()
            .alpha(0f)
            .setDuration((140L * durationScale).toLong())
            .withEndAction { scrim.visibility = View.GONE }
            .start()
    }

    fun openBottomSheet(scrim: View, sheet: View, durationScale: Float) {
        scrim.visibility = View.VISIBLE
        scrim.alpha = 0f
        scrim.animate().alpha(1f).setDuration((160L * durationScale).toLong()).start()

        sheet.translationY = 420f
        val stiffness = (SpringForce.STIFFNESS_MEDIUM / durationScale).coerceIn(220f, 880f)
        springTo(sheet, DynamicAnimation.TRANSLATION_Y, 0f, stiffness, 0.86f)
    }

    fun closeBottomSheet(scrim: View, sheet: View, durationScale: Float) {
        sheet.animate()
            .translationY(480f)
            .setDuration((160L * durationScale).toLong())
            .start()
        scrim.animate()
            .alpha(0f)
            .setDuration((160L * durationScale).toLong())
            .withEndAction {
                scrim.visibility = View.GONE
                sheet.translationY = 0f
            }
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
