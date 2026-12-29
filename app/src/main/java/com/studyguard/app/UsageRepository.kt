package com.studyguard.app

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.Process
import java.util.Calendar

/**
 * UsageStatsManager로 오늘 하루의 감시 대상 앱 사용 시간을 계산한다.
 * 자정(start of day)부터 지금까지의 UsageEvents를 순서대로 훑어
 * 앱이 포그라운드에 있던 구간을 합산하므로, 현재 사용 중인 시간도 실시간으로 반영된다.
 */
object UsageRepository {

    fun hasUsageAccess(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun startOfDay(now: Long): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = now
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    /**
     * 자정부터 now까지 감시 대상 패키지별 포그라운드 사용 시간(ms).
     * UsageEvents에는 포그라운드로 올라온 앱의 이벤트가 시간순으로 들어 있으므로,
     * "현재 포그라운드 앱" 하나를 추적하면서 앱이 바뀌거나 백그라운드로 갈 때 구간을 닫는다.
     */
    fun todayUsageByPackage(context: Context, now: Long): Map<String, Long> {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return emptyMap()
        val start = startOfDay(now)
        if (now <= start) return emptyMap()
        val events = try {
            usm.queryEvents(start, now)
        } catch (t: Throwable) {
            null
        } ?: return emptyMap()

        val totals = HashMap<String, Long>()
        val event = UsageEvents.Event()
        var fgPackage: String? = null
        var fgStart = 0L

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            when (event.eventType) {
                UsageEvents.Event.MOVE_TO_FOREGROUND -> {
                    val pkg = event.packageName ?: continue
                    if (fgPackage == pkg) continue
                    if (fgPackage != null) {
                        closeSession(totals, fgPackage, fgStart, event.timeStamp)
                    }
                    fgPackage = pkg
                    fgStart = event.timeStamp
                }
                UsageEvents.Event.MOVE_TO_BACKGROUND -> {
                    val pkg = event.packageName ?: continue
                    if (fgPackage == pkg) {
                        closeSession(totals, fgPackage, fgStart, event.timeStamp)
                        fgPackage = null
                        fgStart = 0L
                    }
                }
            }
        }
        if (fgPackage != null) {
            closeSession(totals, fgPackage, fgStart, now)
        }
        return totals
    }

    private fun closeSession(totals: MutableMap<String, Long>, pkg: String, start: Long, end: Long) {
        if (end > start && GuardConfig.isMonitored(pkg)) {
            totals[pkg] = (totals[pkg] ?: 0L) + (end - start)
        }
    }

    fun todayMonitoredUsageMs(context: Context, now: Long): Long =
        todayUsageByPackage(context, now).values.sum()

    fun todayUsageByGroup(context: Context, now: Long): List<Pair<MonitoredAppGroup, Long>> {
        val map = todayUsageByPackage(context, now)
        return GuardConfig.APP_GROUPS.map { group ->
            group to group.packages.sumOf { pkg -> map[pkg] ?: 0L }
        }
    }
}
