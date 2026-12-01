package com.quotaguard.widget.monitor

import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.os.BatteryManager
import android.os.Build
import android.provider.Settings

object SecurityIndicatorScanner {

    fun scan(context: Context): SecurityReport {
        val now = System.currentTimeMillis()
        val todayStart = DataQuotaMonitor.getTodayStartMillis()
        val monthStart = DataQuotaMonitor.getMonthStartMillis()
        val hasPerm = DataQuotaMonitor.hasUsageStatsPermission(context)

        @Suppress("DEPRECATION")
        val mobileToday = DataQuotaMonitor.getDeviceTotalBytes(
            context, ConnectivityManager.TYPE_MOBILE, todayStart, now
        )
        @Suppress("DEPRECATION")
        val wifiToday = DataQuotaMonitor.getDeviceTotalBytes(
            context, ConnectivityManager.TYPE_WIFI, todayStart, now
        )
        @Suppress("DEPRECATION")
        val mobileMonth = DataQuotaMonitor.getDeviceTotalBytes(
            context, ConnectivityManager.TYPE_MOBILE, monthStart, now
        )

        val topApps = DataQuotaMonitor.getTopAppsToday(context, limit = 5)
        val accessibilityApps = getEnabledAccessibilityApps(context)
        val deviceAdminApps = getActiveDeviceAdminApps(context)
        val privateDns = isPrivateDnsActive(context)
        val batteryTemp = getBatteryTempCelsius(context)

        val warnings = mutableListOf<String>()
        if (!hasPerm) {
            warnings.add("Izin Usage Access belum aktif (kuota tidak terbaca)")
        }
        if (accessibilityApps.isNotEmpty()) {
            warnings.add("${accessibilityApps.size} app punya akses Accessibility")
        }
        if (deviceAdminApps.isNotEmpty()) {
            warnings.add("${deviceAdminApps.size} app aktif sebagai Device Admin")
        }
        if (!privateDns) {
            warnings.add("Private DNS belum aktif (disarankan pakai AdGuard/NextDNS)")
        }
        if (batteryTemp >= 40.0f) {
            warnings.add("Suhu baterai tinggi (${String.format("%.1f", batteryTemp)}°C)")
        }

        val highBgApp = topApps.firstOrNull { it.backgroundBytes > 200L * 1024 * 1024 }
        if (highBgApp != null) {
            warnings.add(
                "${highBgApp.appName} pakai ${DataQuotaMonitor.formatBytes(highBgApp.backgroundBytes)} di background"
            )
        }

        val level = when {
            accessibilityApps.size >= 2 || deviceAdminApps.isNotEmpty() || highBgApp != null -> SecurityLevel.ALERT
            warnings.isNotEmpty() -> SecurityLevel.WARNING
            else -> SecurityLevel.SAFE
        }

        return SecurityReport(
            level = level,
            mobileTodayBytes = mobileToday,
            wifiTodayBytes = wifiToday,
            mobileMonthBytes = mobileMonth,
            topApps = topApps,
            accessibilityCount = accessibilityApps.size,
            accessibilityApps = accessibilityApps,
            deviceAdminCount = deviceAdminApps.size,
            deviceAdminApps = deviceAdminApps,
            isPrivateDnsActive = privateDns,
            batteryTempCelsius = batteryTemp,
            warnings = warnings,
            hasUsagePermission = hasPerm,
            lastUpdatedMillis = now
        )
    }

    private fun getEnabledAccessibilityApps(context: Context): List<String> {
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return emptyList()

        if (enabled.isBlank()) return emptyList()
        val pm = context.packageManager
        return enabled.split(":")
            .mapNotNull { component ->
                val pkg = component.substringBefore("/")
                if (pkg.isBlank()) return@mapNotNull null
                try {
                    val info = pm.getApplicationInfo(pkg, 0)
                    pm.getApplicationLabel(info).toString()
                } catch (_: PackageManager.NameNotFoundException) {
                    pkg
                }
            }
            .distinct()
    }

    private fun getActiveDeviceAdminApps(context: Context): List<String> {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val admins = dpm.activeAdmins ?: return emptyList()
        val pm = context.packageManager
        return admins.map { admin ->
            try {
                val info = pm.getApplicationInfo(admin.packageName, 0)
                pm.getApplicationLabel(info).toString()
            } catch (_: PackageManager.NameNotFoundException) {
                admin.packageName
            }
        }.distinct()
    }

    private fun isPrivateDnsActive(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return false
        val props = cm.getLinkProperties(network) ?: return false
        return props.isPrivateDnsActive
    }

    private fun getBatteryTempCelsius(context: Context): Float {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val tempTenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        return tempTenths / 10f
    }
}
