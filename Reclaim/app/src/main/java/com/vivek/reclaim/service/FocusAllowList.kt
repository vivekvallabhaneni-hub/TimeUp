package com.vivek.reclaim.service

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import java.util.concurrent.ConcurrentHashMap

/** Which apps stay open during any focus session, shared by both blockers. */
class FocusAllowList(private val context: Context) {

    private val noLauncherIcon = ConcurrentHashMap<String, Boolean>()

    /** Reclaim, the home screen, calls, permission pop-ups, and Settings and the uninstaller, so apps can always be turned off. */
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
            "com.android.settings",
            "com.android.packageinstaller",
            "com.google.android.packageinstaller",
        )
        listOf(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), Intent(Intent.ACTION_DIAL)).forEach { intent ->
            runCatching {
                context.packageManager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
                    .forEach { found += it.activityInfo.packageName }
            }
        }
        // Some phone makers show App info in an app of their own, so ask which app answers each Settings request.
        val details = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
        listOf(Intent(Settings.ACTION_SETTINGS), Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS), details).forEach { intent ->
            runCatching { context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName }
                .getOrNull()?.let { found += it }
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
