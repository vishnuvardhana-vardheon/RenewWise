package com.vardheon.renewwise

import android.app.ActivityManager
import android.content.Context
import androidx.compose.runtime.compositionLocalOf

/** True when the app should go easy on this phone: flat cards, solid headers, smaller scan images. */
val LocalLite = compositionLocalOf { false }

object DeviceProfile {
    /** Phones with under about 2.5 GB of RAM, or ones Android itself marks as low-RAM. */
    private const val LOW_RAM_BYTES = 2_500_000_000L

    fun isLowEnd(context: Context): Boolean {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val info = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        return am.isLowRamDevice || info.totalMem in 1..LOW_RAM_BYTES
    }

    /** [mode]: 0 automatic, 1 always lite, 2 never lite. */
    fun lite(context: Context, mode: Int): Boolean = when (mode) {
        1 -> true
        2 -> false
        else -> isLowEnd(context)
    }

    /** Longest side, in pixels, of the picture handed to text recognition. Smaller on weak phones. */
    fun scanSize(lite: Boolean): Int = if (lite) 1280 else 2048
}
