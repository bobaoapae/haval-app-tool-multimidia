package br.com.redesurftank.havalshisuku.projectors

import android.app.Presentation
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.Display

abstract class BaseProjector(outerContext: Context, display: Display) : Presentation(outerContext, display) {
    protected val handler = Handler(Looper.getMainLooper())
    fun ensureUi(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else handler.post(block)
    }
    abstract fun carMainScreenOff();
    abstract fun carMainScreenOn();

    /** The start hold ended: show what the current state allows. UI thread. */
    protected abstract fun onCarStartHoldEnded()

    private val carStartHoldEnded = Runnable { onCarStartHoldEnded() }

    /**
     * True while the car's start animation must stay visible (see [CarStartHold]). Whoever is told
     * to stay hidden is called back at the end, so no show path needs its own timer.
     */
    protected fun isHeldByCarStart(screenOn: Boolean): Boolean {
        val remainingMs = CarStartHold.remainingMs(screenOn)
        if (remainingMs <= 0L) return false
        handler.removeCallbacks(carStartHoldEnded)
        handler.postDelayed(carStartHoldEnded, remainingMs)
        return true
    }

    override fun onStop() {
        handler.removeCallbacks(carStartHoldEnded)
        super.onStop()
    }
}