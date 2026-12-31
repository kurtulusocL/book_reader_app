package com.kurtulusocl.bookreader.ui.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings

/**
 * Helps with phones that stop apps in the background to save battery: tells whether this app is exempt and opens
 * the phone's own screens where the user can exempt it. Nothing is changed by the app itself.
 */
object BatterySettings {

    /** True if the system does not restrict this app's battery use. */
    fun isUnrestricted(context: Context): Boolean =
        context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)

    /** The phone's list of apps with battery optimisation; falls back to this app's own settings page. */
    fun openBatteryOptimization(context: Context) {
        try {
            context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        } catch (error: ActivityNotFoundException) {
            openAppDetails(context)
        }
    }

    /** This app's page in the phone's settings (permissions, battery, launch rules on some phones). */
    fun openAppDetails(context: Context) {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null),
        )
        try {
            context.startActivity(intent)
        } catch (error: ActivityNotFoundException) {
            // This phone has no such screen; nothing else can be done.
        }
    }
}
