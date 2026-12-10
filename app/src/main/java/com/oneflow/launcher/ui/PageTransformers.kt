package com.oneflow.launcher.ui

import android.view.View
import androidx.viewpager2.widget.ViewPager2
import kotlin.math.abs

object PageTransformers {

    fun forEffect(effect: Int): ViewPager2.PageTransformer {
        return when (effect) {
            0 -> ViewPager2.PageTransformer { page, _ ->
                page.alpha = 1f
                page.scaleX = 1f
                page.scaleY = 1f
                page.rotationY = 0f
                page.translationX = 0f
            }
            1 -> OneUiDepthTransformer()
            2 -> CubeTransformer()
            3 -> StackTransformer()
            else -> FadeTransformer()
        }
    }

    private class OneUiDepthTransformer : ViewPager2.PageTransformer {
        override fun transformPage(page: View, position: Float) {
            val absPos = abs(position).coerceAtMost(1f)
            val scale = 1f - (0.08f * absPos)
            page.scaleX = scale
            page.scaleY = scale
            page.alpha = 1f - (0.35f * absPos)
            page.rotationY = 0f
            page.translationX = 0f
        }
    }

    private class CubeTransformer : ViewPager2.PageTransformer {
        override fun transformPage(page: View, position: Float) {
            page.cameraDistance = 20000f
            page.pivotX = if (position < 0f) page.width.toFloat() else 0f
            page.pivotY = page.height * 0.5f
            page.rotationY = 28f * position
            page.alpha = 1f - abs(position) * 0.25f
            page.scaleX = 1f
            page.scaleY = 1f
        }
    }

    private class StackTransformer : ViewPager2.PageTransformer {
        override fun transformPage(page: View, position: Float) {
            page.rotationY = 0f
            if (position <= 0f) {
                page.alpha = 1f
                page.translationX = 0f
                page.scaleX = 1f
                page.scaleY = 1f
            } else {
                page.alpha = 1f - position
                page.translationX = page.width * -position * 0.25f
                val scale = 0.88f + (1f - 0.88f) * (1f - position)
                page.scaleX = scale
                page.scaleY = scale
            }
        }
    }

    private class FadeTransformer : ViewPager2.PageTransformer {
        override fun transformPage(page: View, position: Float) {
            page.rotationY = 0f
            page.scaleX = 1f
            page.scaleY = 1f
            page.alpha = (1f - abs(position)).coerceIn(0f, 1f)
        }
    }
}
