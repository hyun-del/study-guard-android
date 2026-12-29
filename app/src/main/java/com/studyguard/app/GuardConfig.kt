package com.studyguard.app

data class MonitoredAppGroup(
    val label: String,
    val packages: List<String>
)

object GuardConfig {

    // SharedPreferences
    const val PREFS_NAME = "study_guard_prefs"

    const val KEY_MONITORING_ENABLED = "monitoring_enabled"
    const val KEY_ALLOW_UNTIL = "allow_until_ms"
    const val KEY_ALLOW_MINUTES = "allow_minutes"
    const val KEY_CONTINUOUS_MS = "continuous_ms"
    const val KEY_TODAY_MS = "today_ms"
    const val KEY_FOREGROUND_PACKAGE = "foreground_package"
    const val KEY_LAST_TICK_AT = "last_tick_at"
    const val KEY_GATE_SHOWING = "gate_showing"
    const val KEY_GATE_HEARTBEAT = "gate_heartbeat"
    const val KEY_LOGS_JSON = "logs_json"
    const val KEY_STUDY_COUNT = "study_count"
    const val KEY_DEFEND_COUNT = "defend_count"

    // 제한 시간 규칙: 한 번 켰을 때 연속 10분, 하루 누적 60분
    const val CONTINUOUS_LIMIT_MS = 10L * 60L * 1000L
    const val DAILY_LIMIT_MS = 60L * 60L * 1000L

    // 공부 인증 통과 시 임시 허용 시간(분)
    const val DEFAULT_ALLOW_MINUTES = 15
    val ALLOW_MINUTES_OPTIONS = listOf(15, 20, 30)

    // 발동 사유
    const val REASON_CONTINUOUS = "continuous"
    const val REASON_DAILY = "daily"
    const val REASON_TEST = "test"

    // 감시 대상 앱 6개 (네이버 시리즈는 구버전/대체 패키지까지 함께 감시)
    val APP_GROUPS: List<MonitoredAppGroup> = listOf(
        MonitoredAppGroup("인스타그램", listOf("com.instagram.android")),
        MonitoredAppGroup("X (트위터)", listOf("com.twitter.android")),
        MonitoredAppGroup("유튜브", listOf("com.google.android.youtube")),
        MonitoredAppGroup("네이버 웹툰", listOf("com.nhn.android.webtoon")),
        MonitoredAppGroup("네이버 시리즈", listOf("com.nhn.android.nstore", "com.naver.series")),
        MonitoredAppGroup("크롬", listOf("com.android.chrome"))
    )

    private val PACKAGE_TO_LABEL: Map<String, String> = buildMap {
        APP_GROUPS.forEach { group ->
            group.packages.forEach { pkg -> put(pkg, group.label) }
        }
    }

    val MONITORED_PACKAGES: Set<String> = PACKAGE_TO_LABEL.keys

    fun isMonitored(packageName: String?): Boolean =
        packageName != null && PACKAGE_TO_LABEL.containsKey(packageName)

    fun appLabel(packageName: String?): String =
        if (packageName.isNullOrEmpty()) "" else PACKAGE_TO_LABEL[packageName] ?: packageName

    val SUBJECTS = listOf("수학", "영어", "국어", "탐구", "정보/코딩", "기타")

    // 번들된 짤 17장 (res/drawable/meme_01.jpg ~ meme_17.jpg)
    val MEME_RES_IDS: List<Int> = listOf(
        R.drawable.meme_01,
        R.drawable.meme_02,
        R.drawable.meme_03,
        R.drawable.meme_04,
        R.drawable.meme_05,
        R.drawable.meme_06,
        R.drawable.meme_07,
        R.drawable.meme_08,
        R.drawable.meme_09,
        R.drawable.meme_10,
        R.drawable.meme_11,
        R.drawable.meme_12,
        R.drawable.meme_13,
        R.drawable.meme_14,
        R.drawable.meme_15,
        R.drawable.meme_16,
        R.drawable.meme_17
    )
}
