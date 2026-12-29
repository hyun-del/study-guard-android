package com.studyguard.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.LayoutInflater
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.studyguard.app.databinding.ActivityMainBinding
import com.studyguard.app.databinding.ItemAppUsageBinding
import com.studyguard.app.databinding.ItemStudyLogBinding

class MainActivity : AppCompatActivity() {

    companion object {
        private const val USAGE_REFRESH_MS = 3_000L
        private const val UI_REFRESH_MS = 1_000L
    }

    private lateinit var binding: ActivityMainBinding
    private val handler = Handler(Looper.getMainLooper())
    private var lastUsageRefreshMs = 0L
    private var cachedGroups: List<Pair<MonitoredAppGroup, Long>> = emptyList()

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (!granted) {
                Toast.makeText(
                    this,
                    "알림 권한이 없어도 감시는 되지만 상태 알림이 보이지 않을 수 있어요.",
                    Toast.LENGTH_LONG
                ).show()
            }
            proceedStartMonitoring()
        }

    private val refreshRunnable = object : Runnable {
        override fun run() {
            refreshUi()
            handler.postDelayed(this, UI_REFRESH_MS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.rootScroll) { v, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        binding.btnUsagePerm.setOnClickListener {
            openUsageAccessSettings()
        }
        binding.btnOverlayPerm.setOnClickListener {
            openOverlaySettings()
        }
        binding.btnToggleService.setOnClickListener {
            onToggleClicked()
        }
        binding.btnTestGuard.setOnClickListener {
            startActivity(GuardActivity.createIntent(this, GuardConfig.REASON_TEST, null))
        }
    }

    private fun openUsageAccessSettings() {
        try {
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        } catch (t: Throwable) {
            Toast.makeText(
                this,
                "설정 화면을 열지 못했어요. 설정 → 애플리케이션 → 특별한 앱 접근 → 사용 정보 접근에서 허용해 주세요.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun openOverlaySettings() {
        try {
            startActivity(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
            )
        } catch (t: Throwable) {
            try {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
            } catch (t2: Throwable) {
                Toast.makeText(
                    this,
                    "설정 화면을 열지 못했어요. 설정 → 애플리케이션 → 공부 감시자 → 다른 앱 위에 표시에서 허용해 주세요.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun onToggleClicked() {
        val prefs = getSharedPreferences(GuardConfig.PREFS_NAME, MODE_PRIVATE)

        if (AppMonitorService.isRunning) {
            prefs.edit().putBoolean(GuardConfig.KEY_MONITORING_ENABLED, false).apply()
            AppMonitorService.stop(this)
            refreshUi()
            Toast.makeText(this, "감시를 중지했어요.", Toast.LENGTH_SHORT).show()
            return
        }

        if (!UsageRepository.hasUsageAccess(this)) {
            Toast.makeText(this, "'사용 정보 접근' 권한을 먼저 허용해 주세요.", Toast.LENGTH_LONG).show()
            openUsageAccessSettings()
            return
        }
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(
                this,
                "'다른 앱 위에 표시' 권한이 없으면 공부 중인 앱 위로 짤 폭격 화면이 뜨지 않을 수 있어요.",
                Toast.LENGTH_LONG
            ).show()
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            proceedStartMonitoring()
        }
    }

    private fun proceedStartMonitoring() {
        val prefs = getSharedPreferences(GuardConfig.PREFS_NAME, MODE_PRIVATE)
        try {
            AppMonitorService.start(this)
            prefs.edit().putBoolean(GuardConfig.KEY_MONITORING_ENABLED, true).apply()
            Toast.makeText(this, "공부 감시를 시작했어요!", Toast.LENGTH_SHORT).show()
        } catch (t: Throwable) {
            prefs.edit().putBoolean(GuardConfig.KEY_MONITORING_ENABLED, false).apply()
            Toast.makeText(this, "감시 서비스를 시작하지 못했어요: ${t.message}", Toast.LENGTH_LONG).show()
        }
        refreshUi()
    }

    override fun onResume() {
        super.onResume()
        val prefs = getSharedPreferences(GuardConfig.PREFS_NAME, MODE_PRIVATE)
        if (prefs.getBoolean(GuardConfig.KEY_MONITORING_ENABLED, false) && !AppMonitorService.isRunning) {
            try {
                AppMonitorService.start(this)
            } catch (t: Throwable) {
                // 백그라운드 시작 제한 등으로 실패해도 화면은 계속 정상 동작
            }
        }
        lastUsageRefreshMs = 0L
        handler.removeCallbacks(refreshRunnable)
        handler.post(refreshRunnable)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(refreshRunnable)
    }

    private fun refreshUi() {
        val now = System.currentTimeMillis()
        val prefs = getSharedPreferences(GuardConfig.PREFS_NAME, MODE_PRIVATE)

        val hasUsage = UsageRepository.hasUsageAccess(this)
        val hasOverlay = Settings.canDrawOverlays(this)
        binding.tvUsagePermStatus.text =
            if (hasUsage) "사용 정보 접근: 허용됨 ✅" else "사용 정보 접근: 허용 안 됨 ❌"
        binding.tvUsagePermStatus.setTextColor(
            ContextCompat.getColor(this, if (hasUsage) R.color.green else R.color.red)
        )
        binding.tvOverlayPermStatus.text =
            if (hasOverlay) "다른 앱 위에 표시: 허용됨 ✅" else "다른 앱 위에 표시: 허용 안 됨 ❌"
        binding.tvOverlayPermStatus.setTextColor(
            ContextCompat.getColor(this, if (hasOverlay) R.color.green else R.color.red)
        )

        val running = AppMonitorService.isRunning
        binding.btnToggleService.text = if (running) "감시 중지" else "감시 시작"
        binding.btnToggleService.backgroundTintList = ColorStateList.valueOf(
            ContextCompat.getColor(this, if (running) R.color.surface2 else R.color.red)
        )
        binding.btnToggleService.setTextColor(
            ContextCompat.getColor(this, if (running) R.color.text else R.color.white)
        )

        binding.tvServiceStatus.text = when {
            running -> "● 감시 중"
            prefs.getBoolean(GuardConfig.KEY_MONITORING_ENABLED, false) -> "● 시작 준비 중..."
            else -> "● 감시 중지됨"
        }
        binding.tvServiceStatus.setTextColor(
            ContextCompat.getColor(this, if (running) R.color.green else R.color.muted)
        )

        if (lastUsageRefreshMs == 0L || now - lastUsageRefreshMs >= USAGE_REFRESH_MS) {
            cachedGroups = UsageRepository.todayUsageByGroup(this, now)
            lastUsageRefreshMs = now
            renderAppUsage(cachedGroups)
        }

        val todayTotal = cachedGroups.sumOf { it.second }
        binding.tvTodayTotal.text = "${Formats.formatDuration(todayTotal)} / 60분"
        binding.tvTodayTotal.setTextColor(
            ContextCompat.getColor(
                this,
                if (todayTotal >= GuardConfig.DAILY_LIMIT_MS) R.color.red else R.color.amber
            )
        )

        val continuous = if (running) prefs.getLong(GuardConfig.KEY_CONTINUOUS_MS, 0L) else 0L
        binding.tvContinuousNow.text = "${Formats.formatDuration(continuous)} / 10분"
        binding.tvContinuousNow.setTextColor(
            ContextCompat.getColor(
                this,
                if (continuous >= GuardConfig.CONTINUOUS_LIMIT_MS) R.color.red else R.color.text
            )
        )

        val allowUntil = prefs.getLong(GuardConfig.KEY_ALLOW_UNTIL, 0L)
        if (allowUntil > now) {
            val remainSec = (allowUntil - now + 999L) / 1000L
            binding.tvAllowRemaining.text = "임시 허용 중 · ${remainSec / 60}분 ${remainSec % 60}초 남음"
            binding.tvAllowRemaining.setTextColor(ContextCompat.getColor(this, R.color.green))
        } else {
            binding.tvAllowRemaining.text = "없음"
            binding.tvAllowRemaining.setTextColor(ContextCompat.getColor(this, R.color.muted))
        }

        binding.tvCounts.text =
            "딴짓 방어 ${StudyLogStore.defendCount(this)}회 · 공부 인증 ${StudyLogStore.studyCount(this)}회"
        renderLogs(StudyLogStore.readRecent(this, 10))
    }

    private fun renderAppUsage(groups: List<Pair<MonitoredAppGroup, Long>>) {
        val container = binding.appUsageContainer
        container.removeAllViews()
        val inflater = LayoutInflater.from(this)
        groups.forEach { (group, ms) ->
            val item = ItemAppUsageBinding.inflate(inflater, container, false)
            item.tvAppName.text = group.label
            item.tvAppTime.text = Formats.formatDuration(ms)
            item.tvAppTime.setTextColor(
                ContextCompat.getColor(this, if (ms >= GuardConfig.DAILY_LIMIT_MS) R.color.red else R.color.amber)
            )
            container.addView(item.root)
        }
    }

    private fun renderLogs(logs: List<StudyLog>) {
        val container = binding.logsContainer
        container.removeAllViews()
        val inflater = LayoutInflater.from(this)

        if (logs.isEmpty()) {
            val empty = TextView(this)
            empty.text = "아직 기록이 없어요. 공부 인증·딴짓 방어 기록이 여기에 쌓여요."
            empty.setTextColor(ContextCompat.getColor(this, R.color.muted))
            empty.textSize = 13f
            container.addView(empty)
            return
        }

        logs.forEach { log ->
            val item = ItemStudyLogBinding.inflate(inflater, container, false)
            val isStudy = log.type == "study"
            item.tvLogBadge.text =
                if (isStudy) "공부 인증 · ${log.subject.ifBlank { "기타" }}" else "딴짓 방어"
            item.tvLogBadge.setTextColor(
                ContextCompat.getColor(this, if (isStudy) R.color.green else R.color.red)
            )
            val reasonLabel = when (log.reason) {
                GuardConfig.REASON_DAILY -> "하루 60분 초과"
                GuardConfig.REASON_CONTINUOUS -> "연속 10분 초과"
                else -> ""
            }
            item.tvLogMeta.text = listOfNotNull(
                Formats.formatDateTime(log.timeMs).takeIf { log.timeMs > 0L },
                log.app.takeIf { it.isNotBlank() },
                reasonLabel.takeIf { it.isNotBlank() }
            ).joinToString(" · ")
            item.tvLogText.text = log.text
            container.addView(item.root)
        }
    }
}
