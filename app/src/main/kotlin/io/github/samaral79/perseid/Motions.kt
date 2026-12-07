package io.github.samaral79.perseid

import android.view.View
import android.view.animation.OvershootInterpolator
import android.view.animation.PathInterpolator

/** The one curve for everything that is not deliberately playful. */
val Ease = PathInterpolator(0.22f, 1f, 0.36f, 1f)

/** Grows from the middle with a little bounce. */
fun View.popIn() {
    alpha = 0f
    scaleX = 0.7f
    scaleY = 0.7f
    animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(300).setInterpolator(OvershootInterpolator(1.8f)).start()
}

/** Slides in from [distance] pixels to the right. */
fun View.slideIn(delay: Long, distance: Float) {
    alpha = 0f
    translationX = distance
    animate().alpha(1f).translationX(0f).setStartDelay(delay).setDuration(320)
        .setInterpolator(Ease).start()
}

/** A quick pulse, to show that a value changed. */
fun View.bump() {
    scaleX = 1.3f
    scaleY = 1.3f
    animate().scaleX(1f).scaleY(1f).setDuration(260).setInterpolator(OvershootInterpolator(2f)).start()
}
