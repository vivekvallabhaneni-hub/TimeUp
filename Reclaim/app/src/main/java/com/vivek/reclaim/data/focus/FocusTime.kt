package com.vivek.reclaim.data.focus

import android.content.Context
import android.provider.Settings

object FocusTime {
    /** How many times the phone has started up. Tells the uptime clock apart from before and after a restart. */
    fun bootCount(context: Context): Int =
        runCatching { Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT) }.getOrDefault(-1)
}
