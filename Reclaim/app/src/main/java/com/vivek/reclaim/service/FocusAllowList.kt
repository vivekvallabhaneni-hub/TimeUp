package com.vivek.reclaim.service

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import java.util.concurrent.ConcurrentHashMap

/** Which apps stay open during any focus session, shared by both blockers. */
class FocusAllowList(private val context: Context) {

    private val noLauncherIcon = ConcurrentHashMap<String, Boolean>()

    /** Reclaim, the home screen, calls and the permission pop-ups. */
    fun alwaysAllowed(): Set<String> {
        val found = mutableSetOf(
            context.packageName,
            "android",
            "com.android.systemui",
            "com.android.phone",
            "com.android.incallui",
            "com.android.dialer",
            "com.google.android.dialer",
            "com.android.server.telecom",
            "com.android.emergency",
            "com.google.android.permissioncontroller",
            "com.android.permissioncontroller",
        )
        listOf(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), Intent(Intent.ACTION_DIAL)).forEach { intent ->
            runCatching {
                context.packageManager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
                    .forEach { found += it.activityInfo.packageName }
            }
        }
        return found
    }

    /**
     * System windows such as gesture bars, share sheets and phone-maker overlays belong to apps with no launcher icon.
     * Every app a person can open from the home screen has one, so those are the ones a focus session closes.
     * This does not depend on the phone's brand.
     */
    fun isSystemWindow(packageName: String): Boolean =
        noLauncherIcon.getOrPut(packageName) { context.packageManager.getLaunchIntentForPackage(packageName) == null }
}
