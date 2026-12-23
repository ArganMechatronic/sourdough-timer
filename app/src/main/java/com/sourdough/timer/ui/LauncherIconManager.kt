package com.sourdough.timer.ui

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/**
 * Switches the Android home-screen launcher icon between the standard Crumb boule
 * and the festive Christmas Santa-hat Crumb icon using manifest activity-aliases.
 */
object LauncherIconManager {

    const val DEFAULT_ALIAS = "com.sourdough.timer.MainActivityDefault"
    const val CHRISTMAS_ALIAS = "com.sourdough.timer.MainActivityChristmas"

    fun applyChristmasIcon(context: Context, christmasEnabled: Boolean) {
        try {
            val pm = context.packageManager
            val defaultComponent = ComponentName(context.packageName, DEFAULT_ALIAS)
            val christmasComponent = ComponentName(context.packageName, CHRISTMAS_ALIAS)

            // Enable target alias first so Android always sees an active launcher entry
            val enableTarget = if (christmasEnabled) christmasComponent else defaultComponent
            val disableTarget = if (christmasEnabled) defaultComponent else christmasComponent

            pm.setComponentEnabledSetting(
                enableTarget,
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP
            )
            pm.setComponentEnabledSetting(
                disableTarget,
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP
            )
        } catch (_: Exception) {
            // Ignore in test environments or launchers that restrict component toggles
        }
    }
}
