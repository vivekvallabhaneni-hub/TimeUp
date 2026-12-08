package com.vivek.reclaim.domain

enum class PhoneBrand { VIVO, XIAOMI, SAMSUNG, OPPO, HUAWEI, OTHER }

data class BrandGuide(val brand: PhoneBrand, val title: String, val steps: List<String>)

/**
 * What to change on each phone maker's system so it stops switching Reclaim off in the background. Phone makers
 * rename these pages between versions, so the wording is a guide, not an exact path.
 */
object BatteryGuide {

    /** Steps that help on every phone. */
    val common: List<String> = listOf(
        "Open your recent apps, then lock Reclaim so it is skipped by “clear all”.",
        "Never swipe Reclaim away from recent apps. Phones treat that as a force-stop and switch Accessibility off.",
        "In Reclaim's app info, set Battery to Unrestricted (or “No restrictions”).",
    )

    val all: List<BrandGuide> = listOf(
        BrandGuide(
            PhoneBrand.VIVO, "vivo and iQOO",
            listOf(
                "Settings › Battery › Background power consumption management › Reclaim › Allow high background power consumption.",
                "Settings › Apps › Autostart (or Permission management › Autostart) › turn Reclaim on.",
                "Recent apps: pull the Reclaim card down, or tap the lock, to lock it.",
            ),
        ),
        BrandGuide(
            PhoneBrand.XIAOMI, "Xiaomi, Redmi and POCO",
            listOf(
                "Settings › Apps › Manage apps › Reclaim › Autostart › turn on.",
                "Same page › Battery saver › No restrictions.",
                "Recent apps: press and hold the Reclaim card, then tap the lock.",
            ),
        ),
        BrandGuide(
            PhoneBrand.SAMSUNG, "Samsung",
            listOf(
                "Settings › Battery › Background usage limits › Never sleeping apps › add Reclaim.",
                "Settings › Apps › Reclaim › Battery › Unrestricted.",
                "Recent apps: tap the Reclaim icon at the top of its card, then “Keep open”.",
            ),
        ),
        BrandGuide(
            PhoneBrand.OPPO, "Oppo, Realme and OnePlus",
            listOf(
                "Settings › Battery › More battery settings (or App battery management) › Reclaim › Allow background activity.",
                "Settings › Apps › Auto launch (or App management) › turn Reclaim on.",
                "Recent apps: pull the Reclaim card down to lock it.",
            ),
        ),
        BrandGuide(
            PhoneBrand.HUAWEI, "Huawei and Honor",
            listOf(
                "Settings › Battery › App launch › Reclaim › turn off “Manage automatically”.",
                "Then switch on Auto-launch, Secondary launch and Run in background.",
                "Recent apps: pull the Reclaim card down to lock it.",
            ),
        ),
        BrandGuide(
            PhoneBrand.OTHER, "Google Pixel, Motorola, Nothing and others",
            listOf(
                "Settings › Apps › Reclaim › Battery › Unrestricted.",
                "If your phone has an “Autostart” or “Background activity” switch for apps, turn it on for Reclaim.",
            ),
        ),
    )

    fun brandOf(manufacturer: String?, brand: String? = null): PhoneBrand {
        val name = "${manufacturer.orEmpty()} ${brand.orEmpty()}".lowercase()
        return when {
            "vivo" in name || "iqoo" in name -> PhoneBrand.VIVO
            "xiaomi" in name || "redmi" in name || "poco" in name -> PhoneBrand.XIAOMI
            "samsung" in name -> PhoneBrand.SAMSUNG
            "oppo" in name || "realme" in name || "oneplus" in name -> PhoneBrand.OPPO
            "huawei" in name || "honor" in name -> PhoneBrand.HUAWEI
            else -> PhoneBrand.OTHER
        }
    }

    fun guideFor(brand: PhoneBrand): BrandGuide = all.first { it.brand == brand }
}
