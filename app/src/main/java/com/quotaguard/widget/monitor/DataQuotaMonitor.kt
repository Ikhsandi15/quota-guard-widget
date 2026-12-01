package com.quotaguard.widget.monitor

import android.app.AppOpsManager
import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.os.Process
import java.util.Calendar

object DataQuotaMonitor {

    fun hasUsageStatsPermission(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = appOps.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun getTodayStartMillis(): Long {
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    fun getMonthStartMillis(): Long {
        val cal = Calendar.getInstance()
        cal.set(Calendar.DAY_OF_MONTH, 1)
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    @Suppress("DEPRECATION")
    fun getDeviceTotalBytes(
        context: Context,
        networkType: Int,
        startMillis: Long,
        endMillis: Long
    ): Long {
        if (!hasUsageStatsPermission(context)) return 0L
        return try {
            val nsm = context.getSystemService(Context.NETWORK_STATS_SERVICE) as NetworkStatsManager
            val bucket = nsm.querySummaryForDevice(networkType, null, startMillis, endMillis)
            bucket.rxBytes + bucket.txBytes
        } catch (_: Exception) {
            0L
        }
    }

    @Suppress("DEPRECATION")
    fun getTopAppsToday(context: Context, limit: Int = 5): List<AppDataUsage> {
        if (!hasUsageStatsPermission(context)) return emptyList()
        val nsm = context.getSystemService(Context.NETWORK_STATS_SERVICE) as NetworkStatsManager
        val pm = context.packageManager
        val start = getTodayStartMillis()
        val end = System.currentTimeMillis()

        val usageByUid = mutableMapOf<Int, Pair<Long, Long>>() // uid -> (total, background)

        listOf(ConnectivityManager.TYPE_MOBILE, ConnectivityManager.TYPE_WIFI).forEach { type ->
            try {
                val stats = nsm.querySummary(type, null, start, end)
                val bucket = NetworkStats.Bucket()
                while (stats.hasNextBucket()) {
                    stats.getNextBucket(bucket)
                    val uid = bucket.uid
                    if (uid <= 1000) continue // skip system/root buckets
                    val bytes = bucket.rxBytes + bucket.txBytes
                    val bgBytes = if (bucket.state == NetworkStats.Bucket.STATE_DEFAULT) bytes else 0L
                    val prev = usageByUid[uid] ?: (0L to 0L)
                    usageByUid[uid] = (prev.first + bytes) to (prev.second + bgBytes)
                }
                stats.close()
            } catch (_: Exception) {
                // Ignore query errors on restricted devices
            }
        }

        return usageByUid.entries
            .sortedByDescending { it.value.first }
            .take(limit)
            .mapNotNull { (uid, pair) ->
                val pkgs = pm.getPackagesForUid(uid)
                val pkg = pkgs?.firstOrNull() ?: return@mapNotNull null
                val appName = try {
                    val info = pm.getApplicationInfo(pkg, 0)
                    pm.getApplicationLabel(info).toString()
                } catch (_: PackageManager.NameNotFoundException) {
                    pkg
                }
                AppDataUsage(
                    packageName = pkg,
                    appName = appName,
                    totalBytes = pair.first,
                    backgroundBytes = pair.second
                )
            }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024) return String.format("%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024) return String.format("%.1f MB", mb)
        val gb = mb / 1024.0
        return String.format("%.2f GB", gb)
    }
}
