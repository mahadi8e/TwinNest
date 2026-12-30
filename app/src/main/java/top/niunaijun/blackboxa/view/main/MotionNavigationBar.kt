package top.niunaijun.blackboxa.view.main

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.animation.DecelerateInterpolator
import android.widget.LinearLayout
import androidx.core.content.ContextCompat
import top.niunaijun.blackboxa.R

/** A single themed pill moves between destinations instead of swapping backgrounds. */
class MotionNavigationBar @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.tn_nav_selected)
    }
    private val pill = RectF()
    private val goal = RectF()
    private var selectedIndex = 0
    private var animateNext = false
    private var animator: ValueAnimator? = null

    fun select(index: Int, animate: Boolean) {
        if (index !in 0 until childCount) return
        selectedIndex = index
        animateNext = animate && TwinNestMotion.enabled()
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            val params = child.layoutParams as LayoutParams
            val weight = if (i == index) 1.65f else 1f
            if (params.weight != weight) {
                params.weight = weight
                child.layoutParams = params
            }
        }
        requestLayout()
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        val child = getChildAt(selectedIndex) ?: return
        val target = RectF(child.left.toFloat(), child.top.toFloat(), child.right.toFloat(), child.bottom.toFloat())
        if (target == goal && !animateNext) return
        animator?.cancel()
        goal.set(target)
        val from = RectF(pill)
        val animate = animateNext && !from.isEmpty && TwinNestMotion.enabled()
        animateNext = false
        if (!animate) {
            pill.set(goal)
            invalidate()
            return
        }
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 260L
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                val f = it.animatedValue as Float
                pill.set(
                    from.left + (target.left - from.left) * f,
                    from.top + (target.top - from.top) * f,
                    from.right + (target.right - from.right) * f,
                    from.bottom + (target.bottom - from.bottom) * f
                )
                invalidate()
            }
            start()
        }
    }

    override fun dispatchDraw(canvas: Canvas) {
        if (!pill.isEmpty) {
            val radius = minOf(20f * resources.displayMetrics.density, pill.height() / 2f)
            canvas.drawRoundRect(pill, radius, radius, paint)
        }
        super.dispatchDraw(canvas)
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        animator = null
        pill.set(goal)
        super.onDetachedFromWindow()
    }
}
