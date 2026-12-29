package com.healthypack

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.View
import android.view.animation.PathInterpolator
import android.widget.LinearLayout
import android.widget.TextView

private val easeOut = PathInterpolator(.2f, 0f, .15f, 1f)

// Start on attachment so building a page doesn't use up its animation time.
internal class Motion {
    private var cancel: (() -> Unit)? = null

    fun stop() {
        cancel?.invoke()
        cancel = null
    }

    fun play(view: View, millis: Long, frame: (Float) -> Unit) {
        stop()
        if (!ValueAnimator.areAnimatorsEnabled() || millis == 0L) {
            frame(1f)
            return
        }
        frame(0f)
        val animator = ValueAnimator.ofFloat(0f, 1f)
        animator.duration = millis
        animator.interpolator = easeOut
        animator.addUpdateListener { frame(it.animatedFraction) }
        val listener = object : AnimatorListenerAdapter(), View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                animator.start()
            }
            override fun onViewDetachedFromWindow(v: View) = animator.cancel()
            override fun onAnimationEnd(animation: Animator) {
                view.removeOnAttachStateChangeListener(this)
                cancel = null
            }
        }
        cancel = {
            view.removeOnAttachStateChangeListener(listener)
            animator.cancel()
        }
        view.addOnAttachStateChangeListener(listener)
        animator.addListener(listener)
        if (view.isAttachedToWindow) animator.start()
    }
}

// One clock for numbers that belong together, including their bars and goal labels.
internal class Counters {
    private val motion = Motion()
    private val values = Interpolation()

    fun update(view: View, target: DoubleArray, millis: Long = 420,
               initial: DoubleArray = DoubleArray(target.size), draw: (DoubleArray) -> Unit) {
        val changed = values.retarget(target, initial)
        motion.play(view, if (changed) millis else 0) { t -> draw(values.frame(t)) }
    }

    fun clear() {
        motion.stop()
        values.clear()
    }
}

internal fun TextView.display(value: String) {
    if (text != value) text = value
}

internal fun View.enter(x: Float = 0f, y: Float = 0f, millis: Long = 230) {
    Motion().play(this, millis) { t ->
        alpha = t
        translationX = x * (1f - t)
        translationY = y * (1f - t)
    }
}

internal fun View.feedback() {
    val mask = GradientDrawable().apply {
        setColor(android.graphics.Color.WHITE)
        cornerRadius = 16f * resources.displayMetrics.density
    }
    foreground = RippleDrawable(ColorStateList.valueOf(0x22102030), null, mask)
}

internal class Meter(host: MainActivity, private val fill: Int) : View(host) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val track = host.tint(host.gray, 32)
    var fraction = 0.0
        set(value) {
            val next = value.coerceIn(0.0, 1.0)
            if (next != field) {
                field = next
                invalidate()
            }
        }

    override fun onDraw(canvas: Canvas) {
        val h = height.toFloat()
        paint.color = track
        canvas.drawRoundRect(0f, 0f, width.toFloat(), h, h/2, h/2, paint)
        paint.color = fill
        canvas.drawRoundRect(0f, 0f, width * fraction.toFloat(), h, h/2, h/2, paint)
    }
}

// Measure the indicator against actual tab bounds, including RTL and rounding.
internal class TabStrip(context: Context, highlight: Int) : LinearLayout(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = highlight }
    private val motion = Motion()
    private var center = 0f
    private var selected = -1

    fun select(index: Int) {
        if (selected == index) return
        val from = center
        selected = index
        val tab = getChildAt(index)
        if (!isLaidOut) return
        val to = (tab.left + tab.right) / 2f
        motion.play(this, 260) { t ->
            center = from + (to - from) * t
            invalidate()
        }
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        if (changed && selected >= 0) {
            motion.stop()
            val tab = getChildAt(selected)
            center = (tab.left + tab.right) / 2f
        }
    }

    override fun dispatchDraw(canvas: Canvas) {
        if (selected >= 0) {
            val tab = getChildAt(selected)
            val half = tab.width / 2f
            val radius = tab.height / 2f
            canvas.drawRoundRect(center-half, tab.top.toFloat(), center+half, tab.bottom.toFloat(), radius, radius, paint)
        }
        super.dispatchDraw(canvas)
    }
}
