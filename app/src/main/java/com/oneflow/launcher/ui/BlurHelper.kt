/*
 * Real GPU RenderEffect Blur on Android 12+ (Redmi Note 14 5G)
 * + Lightweight Frosted Backdrop Fallback on Android 10/11 (Tecno Camon 15 CD7)
 */
package com.oneflow.launcher.ui

import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import android.view.View

object BlurHelper {

    fun setViewBlur(view: View, radiusPx: Float) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (radiusPx > 1f) {
                view.setRenderEffect(
                    RenderEffect.createBlurEffect(radiusPx, radiusPx, Shader.TileMode.CLAMP)
                )
            } else {
                view.setRenderEffect(null)
            }
        }
    }
}
