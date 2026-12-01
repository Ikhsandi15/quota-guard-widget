package com.quotaguard.widget.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.widget.RemoteViews
import com.quotaguard.widget.MainActivity
import com.quotaguard.widget.R
import com.quotaguard.widget.monitor.DataQuotaMonitor
import com.quotaguard.widget.monitor.SecurityIndicatorScanner
import com.quotaguard.widget.monitor.SecurityLevel

class QuotaGuardWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, appWidgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(
                ComponentName(context, QuotaGuardWidgetProvider::class.java)
            )
            onUpdate(context, manager, ids)
        }
    }

    companion object {
        const val ACTION_REFRESH = "com.quotaguard.widget.ACTION_REFRESH"

        fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val report = SecurityIndicatorScanner.scan(context)
            val views = RemoteViews(context.packageName, R.layout.widget_quota_guard)

            views.setTextViewText(R.id.tvStatusBadge, report.level.label)
            val badgeColor = when (report.level) {
                SecurityLevel.SAFE -> Color.parseColor("#22C55E")
                SecurityLevel.WARNING -> Color.parseColor("#F59E0B")
                SecurityLevel.ALERT -> Color.parseColor("#EF4444")
            }
            views.setTextColor(R.id.tvStatusBadge, badgeColor)

            views.setTextViewText(
                R.id.tvMobileToday,
                DataQuotaMonitor.formatBytes(report.mobileTodayBytes)
            )
            views.setTextViewText(
                R.id.tvWifiToday,
                DataQuotaMonitor.formatBytes(report.wifiTodayBytes)
            )

            val dnsLabel = if (report.isPrivateDnsActive) "DNS ON" else "DNS OFF"
            views.setTextViewText(
                R.id.tvTempDns,
                "${String.format("%.1f", report.batteryTempCelsius)}°C • $dnsLabel"
            )

            val topApp = report.topApps.firstOrNull()
            val topAppText = if (topApp != null) {
                "Top: ${topApp.appName} (${DataQuotaMonitor.formatBytes(topApp.totalBytes)})"
            } else if (!report.hasUsagePermission) {
                "Tap untuk aktifkan izin Usage Access"
            } else {
                "Top App: Belum ada data"
            }
            views.setTextViewText(R.id.tvTopApp, topAppText)

            val noteText = report.warnings.firstOrNull() ?: "Semua indikator normal"
            views.setTextViewText(R.id.tvSecurityNote, noteText)

            val openAppIntent = Intent(context, MainActivity::class.java)
            val openAppPending = PendingIntent.getActivity(
                context,
                0,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widgetRoot, openAppPending)

            val refreshIntent = Intent(context, QuotaGuardWidgetProvider::class.java).apply {
                action = ACTION_REFRESH
            }
            val refreshPending = PendingIntent.getBroadcast(
                context,
                1,
                refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.btnRefresh, refreshPending)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
