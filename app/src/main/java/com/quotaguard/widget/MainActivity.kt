package com.quotaguard.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import com.quotaguard.widget.databinding.ActivityMainBinding
import com.quotaguard.widget.monitor.DataQuotaMonitor
import com.quotaguard.widget.monitor.SecurityIndicatorScanner
import com.quotaguard.widget.monitor.SecurityLevel
import com.quotaguard.widget.widget.QuotaGuardWidgetProvider

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.btnGrantUsage.setOnClickListener {
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        }

        binding.btnRefreshMain.setOnClickListener {
            refreshDashboard()
            triggerWidgetUpdate()
        }
    }

    override fun onResume() {
        super.onResume()
        refreshDashboard()
    }

    private fun refreshDashboard() {
        val report = SecurityIndicatorScanner.scan(this)

        binding.btnGrantUsage.visibility =
            if (report.hasUsagePermission) View.GONE else View.VISIBLE

        binding.tvOverallStatus.text = "Status Keamanan: ${report.level.label}"
        binding.tvOverallStatus.setTextColor(
            when (report.level) {
                SecurityLevel.SAFE -> Color.parseColor("#22C55E")
                SecurityLevel.WARNING -> Color.parseColor("#F59E0B")
                SecurityLevel.ALERT -> Color.parseColor("#EF4444")
            }
        )

        binding.tvQuotaSummary.text = buildString {
            appendLine("📊 PEMAKAIAN KUOTA")
            appendLine("• Seluler Hari Ini: ${DataQuotaMonitor.formatBytes(report.mobileTodayBytes)}")
            appendLine("• Wi-Fi Hari Ini: ${DataQuotaMonitor.formatBytes(report.wifiTodayBytes)}")
            append("• Seluler Bulan Ini: ${DataQuotaMonitor.formatBytes(report.mobileMonthBytes)}")
        }

        binding.tvSecurityIndicators.text = buildString {
            appendLine("🛡️ INDIKATOR KEAMANAN")
            appendLine("• Private DNS: ${if (report.isPrivateDnsActive) "Aktif" else "Tidak Aktif"}")
            appendLine("• Suhu Baterai: ${String.format("%.1f", report.batteryTempCelsius)}°C")
            appendLine("• Accessibility Services: ${report.accessibilityCount} (${report.accessibilityApps.joinToString().ifEmpty { "-" }})")
            appendLine("• Device Admin Apps: ${report.deviceAdminCount} (${report.deviceAdminApps.joinToString().ifEmpty { "-" }})")
            if (report.warnings.isNotEmpty()) {
                appendLine("\n⚠️ Catatan:")
                report.warnings.forEach { appendLine("  - $it") }
            }
        }

        binding.tvTopAppsDetail.text = buildString {
            appendLine("📱 TOP APP PEMAKAI DATA HARI INI")
            if (report.topApps.isEmpty()) {
                append("Belum ada data (pastikan izin Usage Access aktif).")
            } else {
                report.topApps.forEachIndexed { idx, app ->
                    appendLine(
                        "${idx + 1}. ${app.appName}: ${DataQuotaMonitor.formatBytes(app.totalBytes)} " +
                            "(Bg: ${DataQuotaMonitor.formatBytes(app.backgroundBytes)})"
                    )
                }
            }
        }
    }

    private fun triggerWidgetUpdate() {
        val intent = Intent(this, QuotaGuardWidgetProvider::class.java).apply {
            action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
        }
        val ids = AppWidgetManager.getInstance(this)
            .getAppWidgetIds(ComponentName(this, QuotaGuardWidgetProvider::class.java))
        intent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
        sendBroadcast(intent)
    }
}
