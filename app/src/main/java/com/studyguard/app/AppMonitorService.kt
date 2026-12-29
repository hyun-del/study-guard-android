package com.studyguard.app

import android.Manifest
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/**
 * 감시 대상 앱의 포그라운드 사용을 추적하는 포그라운드 서비스.
 *
 * - 연속 사용 10분: 감시 대상 앱(들)을 끊지 않고 10분 이상 쓰면 발동
 * - 하루 누적 60분: 감시 대상 6개 앱의 오늘 합산 사용이 60분 이상이면 발동 (자정 기준 자동 초기화)
 * - 공부 인증 통과 시 allowUntil 까지만 임시 허용하고, 끝나면 다시 감시
 * - 기준 초과 시 GuardActivity(짤 17장 폭격 + 3단계 확인)를 띄운다
 */
class AppMonitorService : Service() {

    companion object {
        private const val TAG = "AppMonitorService"
        private const val CHANNEL_ID = "study_guard_monitor"
        private const val NOTIFICATION_ID = 1001

        private const val TICK_INTERVAL_MS = 1_000L
        private const val DAILY_REFRESH_MS = 5_000L
        private const val NOTIFICATION_MIN_GAP_MS = 2_000L
        private const val GATE_STALE_MS = 25_000L

        const val ACTION_START = "com.studyguard.app.action.START_MONITOR"
        const val ACTION_STOP = "com.studyguard.app.action.STOP_MONITOR"

        @Volatile
        var isRunning: Boolean = false
            private set

        fun start(context: Context) {
            val intent = Intent(context, AppMonitorService::class.java).setAction(ACTION_START)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, AppMonitorService::class.java))
            } catch (t: Throwable) {
                Log.w(TAG, "stopService failed", t)
            }
        }
    }

    private val handler = Handler(Looper.getMainLooper())

    private var isTicking = false
    private var startedForeground = false

    private var sessionStartMs = 0L
    private var lastDailyRefreshMs = 0L
    private var cachedDailyMs = 0L

    private var currentForegroundPkg: String? = null
    private var lastEventQueryEndMs = 0L
    private var needsForegroundResync = true

    private var lastNotificationAtMs = 0L
    private var lastNotificationKey = ""

    private val ticker = object : Runnable {
        override fun run() {
            try {
                tick()
            } catch (t: Throwable) {
                Log.w(TAG, "tick failed", t)
            }
            handler.postDelayed(this, TICK_INTERVAL_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        ensureForeground()
        if (!isTicking) {
            isTicking = true
            handler.removeCallbacks(ticker)
            handler.post(ticker)
        }
        return START_STICKY
    }

    override fun onDestroy() {
        isTicking = false
        handler.removeCallbacks(ticker)
        isRunning = false
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun ensureForeground() {
        if (startedForeground) return
        val notification = buildNotification(
            getString(R.string.notification_title),
            getString(R.string.notification_text)
        )
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            startedForeground = true
        } catch (t: Throwable) {
            Log.e(TAG, "startForeground failed", t)
            stopSelf()
        }
    }

    private fun tick() {
        val now = System.currentTimeMillis()
        val prefs = getSharedPreferences(GuardConfig.PREFS_NAME, Context.MODE_PRIVATE)
        val editor = prefs.edit()

        if (!UsageRepository.hasUsageAccess(this)) {
            sessionStartMs = 0L
            needsForegroundResync = true
            editor.putLong(GuardConfig.KEY_CONTINUOUS_MS, 0L)
                .putLong(GuardConfig.KEY_LAST_TICK_AT, now)
                .apply()
            maybeNotify(now, "권한 필요", "설정에서 '사용 정보 접근'을 허용해 주세요")
            return
        }

        // 화면이 꺼져 있거나 잠금 화면이면 사용 중이 아닌 것으로 본다
        val power = getSystemService(Context.POWER_SERVICE) as? PowerManager
        val keyguard = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val interactive = power?.isInteractive ?: true
        val locked = keyguard?.isKeyguardLocked ?: false
        if (!interactive || locked) {
            sessionStartMs = 0L
            currentForegroundPkg = null
            needsForegroundResync = true
            editor.putLong(GuardConfig.KEY_CONTINUOUS_MS, 0L)
                .putLong(GuardConfig.KEY_LAST_TICK_AT, now)
                .apply()
            return
        }

        // 공부 인증으로 임시 허용 중인 시간대
        val allowUntil = prefs.getLong(GuardConfig.KEY_ALLOW_UNTIL, 0L)
        if (allowUntil > now) {
            sessionStartMs = 0L
            needsForegroundResync = true
            editor.putLong(GuardConfig.KEY_CONTINUOUS_MS, 0L)
                .putLong(GuardConfig.KEY_LAST_TICK_AT, now)
                .apply()
            val remainMin = ((allowUntil - now + 59_999L) / 60_000L).coerceAtLeast(1L)
            maybeNotify(now, "공부 인증 완료 · 임시 허용 중", "약 ${remainMin}분 남았어요. 끝나면 다시 감시합니다.")
            return
        }
        if (allowUntil != 0L) {
            // 임시 허용이 막 끝났다 → 오늘 누적과 현재 포그라운드를 새로 계산해 다시 감시한다
            editor.putLong(GuardConfig.KEY_ALLOW_UNTIL, 0L).apply()
            sessionStartMs = 0L
            lastDailyRefreshMs = 0L
            needsForegroundResync = true
        }

        // 짤 폭격 화면이 이미 떠 있는지 확인 (heartbeat가 오래되면 강제로 해제)
        if (prefs.getBoolean(GuardConfig.KEY_GATE_SHOWING, false)) {
            val heartbeat = prefs.getLong(GuardConfig.KEY_GATE_HEARTBEAT, 0L)
            if (now - heartbeat <= GATE_STALE_MS) {
                needsForegroundResync = true
                return
            }
            Log.w(TAG, "stale gate flag cleared")
            prefs.edit().putBoolean(GuardConfig.KEY_GATE_SHOWING, false).apply()
            needsForegroundResync = true
        }

        val fg = refreshForeground(now)
        refreshDailyIfNeeded(now, prefs, force = lastDailyRefreshMs == 0L)

        if (fg == null || !GuardConfig.isMonitored(fg)) {
            sessionStartMs = 0L
            editor.putLong(GuardConfig.KEY_CONTINUOUS_MS, 0L)
                .putString(GuardConfig.KEY_FOREGROUND_PACKAGE, fg ?: "")
                .putLong(GuardConfig.KEY_LAST_TICK_AT, now)
                .apply()
            maybeNotify(
                now,
                getString(R.string.notification_title),
                "오늘 ${Formats.formatMinutesShort(cachedDailyMs)} 사용"
            )
            return
        }

        if (sessionStartMs == 0L) sessionStartMs = now
        val continuousMs = now - sessionStartMs

        editor.putLong(GuardConfig.KEY_CONTINUOUS_MS, continuousMs)
            .putLong(GuardConfig.KEY_TODAY_MS, cachedDailyMs)
            .putString(GuardConfig.KEY_FOREGROUND_PACKAGE, fg)
            .putLong(GuardConfig.KEY_LAST_TICK_AT, now)
            .apply()

        val reason = when {
            cachedDailyMs >= GuardConfig.DAILY_LIMIT_MS -> GuardConfig.REASON_DAILY
            continuousMs >= GuardConfig.CONTINUOUS_LIMIT_MS -> GuardConfig.REASON_CONTINUOUS
            else -> null
        }

        if (reason != null) {
            launchGate(reason, fg)
        } else {
            maybeNotify(
                now,
                getString(R.string.notification_title),
                "오늘 ${Formats.formatMinutesShort(cachedDailyMs)} · 연속 ${Formats.formatMinutesShort(continuousMs)} / 10분"
            )
        }
    }

    /**
     * 이전 틱 이후 발생한 포그라운드 전환 이벤트만 증분으로 읽어 현재 앱을 갱신한다.
     * 서비스 시작 직후, 잠금 해제 직후, 임시 허용 종료 직후 등에는 오늘 처음부터 다시 훑어 동기화한다.
     */
    private fun refreshForeground(now: Long): String? {
        if (needsForegroundResync || lastEventQueryEndMs == 0L) {
            return resyncForeground(now)
        }
        val usm = getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return currentForegroundPkg
        val begin = lastEventQueryEndMs
        if (now <= begin) return currentForegroundPkg
        val events = try {
            usm.queryEvents(begin, now)
        } catch (t: Throwable) {
            null
        }
        if (events != null) {
            val event = UsageEvents.Event()
            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                if (event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND) {
                    val pkg = event.packageName
                    if (!pkg.isNullOrEmpty()) {
                        currentForegroundPkg = pkg
                    }
                }
            }
            lastEventQueryEndMs = now
        }
        return currentForegroundPkg
    }

    private fun resyncForeground(now: Long): String? {
        val usm = getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return currentForegroundPkg
        val events = try {
            usm.queryEvents(UsageRepository.startOfDay(now), now)
        } catch (t: Throwable) {
            null
        }
        if (events != null) {
            val event = UsageEvents.Event()
            var fg: String? = null
            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                when (event.eventType) {
                    UsageEvents.Event.MOVE_TO_FOREGROUND -> {
                        val pkg = event.packageName
                        if (!pkg.isNullOrEmpty()) fg = pkg
                    }
                    UsageEvents.Event.MOVE_TO_BACKGROUND -> {
                        val pkg = event.packageName
                        if (!pkg.isNullOrEmpty() && fg == pkg) fg = null
                    }
                }
            }
            currentForegroundPkg = fg
            lastEventQueryEndMs = now
            needsForegroundResync = false
        }
        return currentForegroundPkg
    }

    private fun refreshDailyIfNeeded(now: Long, prefs: SharedPreferences, force: Boolean) {
        if (!force && now - lastDailyRefreshMs < DAILY_REFRESH_MS) return
        cachedDailyMs = UsageRepository.todayMonitoredUsageMs(this, now)
        lastDailyRefreshMs = now
        prefs.edit().putLong(GuardConfig.KEY_TODAY_MS, cachedDailyMs).apply()
    }

    private fun launchGate(reason: String, packageName: String) {
        val prefs = getSharedPreferences(GuardConfig.PREFS_NAME, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        prefs.edit()
            .putBoolean(GuardConfig.KEY_GATE_SHOWING, true)
            .putLong(GuardConfig.KEY_GATE_HEARTBEAT, now)
            .apply()

        vibrate()

        val intent = GuardActivity.createIntent(this, reason, packageName).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
        }
        try {
            startActivity(intent)
            maybeNotify(now, "🚨 잠깐! 공부 확인이 필요해요", "짤 폭격 화면에서 진짜 공부용인지 확인하세요", force = true)
        } catch (t: Throwable) {
            Log.e(TAG, "GuardActivity launch failed", t)
            prefs.edit().putBoolean(GuardConfig.KEY_GATE_SHOWING, false).apply()
        }
    }

    private fun vibrate() {
        try {
            val pattern = longArrayOf(0L, 300L, 150L, 300L, 150L, 500L)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                manager?.defaultVibrator?.vibrate(VibrationEffect.createWaveform(pattern, -1))
            } else {
                @Suppress("DEPRECATION")
                val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                vibrator?.vibrate(VibrationEffect.createWaveform(pattern, -1))
            }
        } catch (t: Throwable) {
            Log.w(TAG, "vibrate failed", t)
        }
    }

    private fun maybeNotify(now: Long, title: String, text: String, force: Boolean = false) {
        val key = "$title|$text"
        if (!force) {
            if (key == lastNotificationKey) return
            if (now - lastNotificationAtMs < NOTIFICATION_MIN_GAP_MS) return
        }
        lastNotificationKey = key
        lastNotificationAtMs = now
        val canNotify = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (!canNotify) return
        try {
            NotificationManagerCompat.from(this).notify(NOTIFICATION_ID, buildNotification(title, text))
        } catch (t: Throwable) {
            Log.w(TAG, "notification update failed", t)
        }
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.channel_name),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = getString(R.string.channel_description)
                    setShowBadge(false)
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    private fun buildNotification(title: String, text: String): Notification {
        ensureChannel()
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_guard)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }
}
