package com.aeroflow.accessibility

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.aeroflow.core.model.VendorBatteryInfo

/**
 * Detects OEM-specific background battery/autostart restrictions and builds safe
 * one-tap [Intent]s with clean fallbacks to App Details Settings.
 */
object VendorBatterySurvival {

    const val OEM_COLOROS_REALME = "ColorOS / Realme UI"
    const val OEM_HYPEROS_MIUI = "HyperOS / MIUI"
    const val OEM_ORIGINOS_FUNTOUCH = "OriginOS / FuntouchOS"
    const val OEM_OXYGENOS = "OxygenOS"
    const val OEM_ONE_UI = "One UI"
    const val OEM_STOCK = "Stock Android"

    /**
     * Detects battery survival guidance for the current device manufacturer.
     */
    fun detect(): VendorBatteryInfo = detect(Build.MANUFACTURER.orEmpty())

    /**
     * Pure Kotlin overload for JVM unit testing OEM manufacturer mappings.
     */
    fun detect(manufacturer: String): VendorBatteryInfo {
        val raw = manufacturer.trim()
        val normalized = raw.lowercase()
        return when {
            normalized.contains("realme") ||
                normalized.contains("oppo") ||
                normalized.contains("coloros") -> VendorBatteryInfo(
                manufacturer = raw.ifEmpty { "Unknown" },
                oemFamily = OEM_COLOROS_REALME,
                guidance = "Disable battery optimization, allow Background Activity, and enable Auto-launch in App Management so AeroFlow stays alive.",
                supportsAutostart = true,
                supportsUnrestrictedBattery = true
            )

            normalized.contains("xiaomi") ||
                normalized.contains("redmi") ||
                normalized.contains("poco") ||
                normalized.contains("blackshark") -> VendorBatteryInfo(
                manufacturer = raw.ifEmpty { "Unknown" },
                oemFamily = OEM_HYPEROS_MIUI,
                guidance = "Enable Autostart in Security settings and set Battery Saver to 'No restrictions' to prevent HyperOS/MIUI from killing gesture tracking.",
                supportsAutostart = true,
                supportsUnrestrictedBattery = true
            )

            normalized.contains("vivo") ||
                normalized.contains("iqoo") -> VendorBatteryInfo(
                manufacturer = raw.ifEmpty { "Unknown" },
                oemFamily = OEM_ORIGINOS_FUNTOUCH,
                guidance = "Allow Autostart and High Background Power Consumption in iManager / Battery settings so the camera service stays active.",
                supportsAutostart = true,
                supportsUnrestrictedBattery = true
            )

            normalized.contains("oneplus") -> VendorBatteryInfo(
                manufacturer = raw.ifEmpty { "Unknown" },
                oemFamily = OEM_OXYGENOS,
                guidance = "Set Battery Usage to Unrestricted, allow Background Activity, and enable Auto-launch for reliable always-on gesture control.",
                supportsAutostart = true,
                supportsUnrestrictedBattery = true
            )

            normalized.contains("samsung") -> VendorBatteryInfo(
                manufacturer = raw.ifEmpty { "Unknown" },
                oemFamily = OEM_ONE_UI,
                guidance = "Set Battery to 'Unrestricted' and add AeroFlow to 'Never sleeping apps' in Device Care to keep gestures responsive.",
                supportsAutostart = false,
                supportsUnrestrictedBattery = true
            )

            else -> VendorBatteryInfo(
                manufacturer = raw.ifEmpty { "Unknown" },
                oemFamily = OEM_STOCK,
                guidance = "Set AeroFlow's battery usage to Unrestricted so Android does not pause background gesture tracking.",
                supportsAutostart = false,
                supportsUnrestrictedBattery = true
            )
        }
    }

    /**
     * Builds an intent requesting unrestricted battery optimization for AeroFlow.
     */
    fun buildUnrestrictedBatteryIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Uri.parse("package:${context.packageName}")
        )
    }

    /**
     * Builds an intent opening the system-wide Battery Optimization list.
     */
    fun buildBatteryOptimizationSettingsIntent(): Intent {
        return Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
    }

    /**
     * Builds an intent opening AeroFlow's App Details settings page as a guaranteed fallback.
     */
    fun buildAppDetailsIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)
        )
    }

    /**
     * Builds ordered OEM-specific Autostart / background-launch intents, ending with
     * [buildAppDetailsIntent] as the final fallback.
     */
    fun buildAutostartIntents(
        context: Context,
        manufacturer: String = Build.MANUFACTURER.orEmpty()
    ): List<Intent> {
        val normalized = manufacturer.trim().lowercase()
        val intents = mutableListOf<Intent>()

        when {
            normalized.contains("realme") ||
                normalized.contains("oppo") ||
                normalized.contains("coloros") -> {
                intents += componentIntent(
                    "com.coloros.safecenter",
                    "com.coloros.safecenter.permission.startup.StartupAppListActivity"
                )
                intents += componentIntent(
                    "com.coloros.safecenter",
                    "com.coloros.safecenter.startupapp.StartupAppListActivity"
                )
                intents += componentIntent(
                    "com.oplus.safecenter",
                    "com.oplus.safecenter.permission.startup.StartupAppListActivity"
                )
                intents += componentIntent(
                    "com.oppo.safe",
                    "com.oppo.safe.permission.startup.StartupAppListActivity"
                )
            }

            normalized.contains("xiaomi") ||
                normalized.contains("redmi") ||
                normalized.contains("poco") ||
                normalized.contains("blackshark") -> {
                intents += componentIntent(
                    "com.miui.securitycenter",
                    "com.miui.permcenter.autostart.AutoStartManagementActivity"
                )
                intents += componentIntent(
                    "com.miui.securitycenter",
                    "com.miui.powercenter.PowerSettings"
                )
            }

            normalized.contains("vivo") ||
                normalized.contains("iqoo") -> {
                intents += componentIntent(
                    "com.vivo.permissionmanager",
                    "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"
                )
                intents += componentIntent(
                    "com.iqoo.secure",
                    "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager"
                )
                intents += componentIntent(
                    "com.iqoo.secure",
                    "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity"
                )
            }

            normalized.contains("oneplus") -> {
                intents += componentIntent(
                    "com.oneplus.security",
                    "com.oneplus.security.chainlaunch.view.ChainLaunchAppListActivity"
                )
                intents += componentIntent(
                    "com.oplus.safecenter",
                    "com.oplus.safecenter.permission.startup.StartupAppListActivity"
                )
            }

            normalized.contains("samsung") -> {
                intents += componentIntent(
                    "com.samsung.android.lool",
                    "com.samsung.android.sm.battery.ui.BatteryActivity"
                )
                intents += componentIntent(
                    "com.samsung.android.sm",
                    "com.samsung.android.sm.ui.battery.BatteryActivity"
                )
            }
        }

        intents += buildAppDetailsIntent(context)
        return intents
    }

    /**
     * Launches the first intent in [intents] that resolves and starts without throwing
     * [ActivityNotFoundException] or [SecurityException]. Always attempts [buildAppDetailsIntent]
     * as a final fallback if every intent in [intents] fails.
     */
    fun launchFirstAvailable(context: Context, intents: List<Intent>): Boolean {
        val candidates = intents.toMutableList()
        candidates += buildAppDetailsIntent(context)

        for (rawIntent in candidates) {
            val intent = if (context !is Activity) {
                Intent(rawIntent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            } else {
                rawIntent
            }
            try {
                context.startActivity(intent)
                return true
            } catch (_: ActivityNotFoundException) {
                // Try next OEM intent candidate.
            } catch (_: SecurityException) {
                // OEM activity not exported or requires signature permission.
            } catch (_: Throwable) {
                // Guard against vendor ROM quirks cleanly.
            }
        }
        return false
    }

    private fun componentIntent(packageName: String, className: String): Intent {
        return Intent().apply {
            component = ComponentName(packageName, className)
        }
    }
}
