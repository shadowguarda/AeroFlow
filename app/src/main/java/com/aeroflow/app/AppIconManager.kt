package com.aeroflow.app

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.aeroflow.core.model.AppIconVariant

/**
 * Switches AeroFlow's active launcher icon via `<activity-alias>` entries without killing the app.
 *
 * Note: Some OEM launchers take 2–10 seconds (or returning to the home screen) to refresh the icon.
 */
object AppIconManager {

    private const val BASE_PACKAGE = "com.aeroflow.app"

    fun applyVariant(context: Context, variant: AppIconVariant) {
        val pm = context.packageManager
        val appPkg = context.packageName

        for (candidate in AppIconVariant.entries) {
            val componentName = ComponentName(appPkg, "$BASE_PACKAGE${candidate.aliasComponentSuffix}")
            val desiredState = if (candidate == variant) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
            if (pm.getComponentEnabledSetting(componentName) != desiredState) {
                pm.setComponentEnabledSetting(
                    componentName,
                    desiredState,
                    PackageManager.DONT_KILL_APP
                )
            }
        }
    }

    fun getActiveVariant(context: Context): AppIconVariant {
        val pm = context.packageManager
        val appPkg = context.packageName
        for (candidate in AppIconVariant.entries) {
            val componentName = ComponentName(appPkg, "$BASE_PACKAGE${candidate.aliasComponentSuffix}")
            val state = pm.getComponentEnabledSetting(componentName)
            if (state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
                return candidate
            }
        }
        return AppIconVariant.DEFAULT
    }
}
