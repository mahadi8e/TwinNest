package top.niunaijun.blackboxa.view.main

import android.animation.ValueAnimator
import android.os.Build
import android.view.View
import android.view.animation.DecelerateInterpolator

internal object TwinNestMotion {
    fun enabled(): Boolean = Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled()

    fun reset(view: View) {
        view.animate().cancel()
        view.alpha = 1f
        view.translationX = 0f
    }

    fun enter(view: View, direction: Int) {
        reset(view)
        if (!enabled()) return
        view.alpha = 0.76f
        view.translationX = direction * 14f * view.resources.displayMetrics.density
        view.animate().alpha(1f).translationX(0f)
            .setDuration(220L).setInterpolator(DecelerateInterpolator()).start()
    }
}
