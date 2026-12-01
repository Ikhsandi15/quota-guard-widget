package com.quotaguard.widget.monitor

enum class SecurityLevel(val label: String) {
    SAFE("AMAN"),
    WARNING("WASPADA"),
    ALERT("PERLU CEK")
}

data class AppDataUsage(
    val packageName: String,
    val appName: String,
    val totalBytes: Long,
    val backgroundBytes: Long
)

data class SecurityReport(
    val level: SecurityLevel,
    val mobileTodayBytes: Long,
    val wifiTodayBytes: Long,
    val mobileMonthBytes: Long,
    val topApps: List<AppDataUsage>,
    val accessibilityCount: Int,
    val accessibilityApps: List<String>,
    val deviceAdminCount: Int,
    val deviceAdminApps: List<String>,
    val isPrivateDnsActive: Boolean,
    val batteryTempCelsius: Float,
    val warnings: List<String>,
    val hasUsagePermission: Boolean,
    val lastUpdatedMillis: Long
)
