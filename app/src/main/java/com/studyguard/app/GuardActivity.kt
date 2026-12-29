package com.studyguard.app

import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.WindowManager
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.google.android.material.chip.Chip
import com.studyguard.app.databinding.ActivityGuardBinding

/**
 * 짤 17장 폭격 + 3단계 확인 + 최종 공부 내용 입력 화면.
 * - 뒤로가기로는 닫히지 않는다.
 * - "그만 보고 공부할게요" 계열 버튼 → 홈 화면으로 이동
 * - 최종 입력 통과 → 공부 기록 저장 + 선택한 시간(15/20/30분)만큼 임시 허용
 */
class GuardActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_REASON = "extra_reason"
        const val EXTRA_PACKAGE = "extra_package"
        private const val HEARTBEAT_INTERVAL_MS = 4_000L
        private const val STEP_FINAL = 4

        fun createIntent(context: Context, reason: String, packageName: String?): Intent {
            return Intent(context, GuardActivity::class.java).apply {
                putExtra(EXTRA_REASON, reason)
                putExtra(EXTRA_PACKAGE, packageName)
            }
        }
    }

    private lateinit var binding: ActivityGuardBinding
    private val handler = Handler(Looper.getMainLooper())

    private var step = 0
    private var selectedSubject = GuardConfig.SUBJECTS.first()
    private var allowMinutes = GuardConfig.DEFAULT_ALLOW_MINUTES
    private var reason = GuardConfig.REASON_TEST
    private var sourcePackage: String? = null
    private var finishedFlow = false

    private val heartbeatRunnable = object : Runnable {
        override fun run() {
            markGateShowing()
            handler.postDelayed(this, HEARTBEAT_INTERVAL_MS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityGuardBinding.inflate(layoutInflater)
        setContentView(binding.root)

        applyFullscreenSetup()

        reason = intent.getStringExtra(EXTRA_REASON) ?: GuardConfig.REASON_TEST
        sourcePackage = intent.getStringExtra(EXTRA_PACKAGE)
        if (savedInstanceState != null) {
            step = savedInstanceState.getInt("step", 0).coerceIn(0, STEP_FINAL)
            selectedSubject = savedInstanceState.getString("selected_subject", GuardConfig.SUBJECTS.first())
                ?: GuardConfig.SUBJECTS.first()
            allowMinutes = savedInstanceState.getInt("allow_minutes", GuardConfig.DEFAULT_ALLOW_MINUTES)
        }
        if (GuardConfig.SUBJECTS.none { it == selectedSubject }) {
            selectedSubject = GuardConfig.SUBJECTS.first()
        }
        if (GuardConfig.ALLOW_MINUTES_OPTIONS.none { it == allowMinutes }) {
            allowMinutes = GuardConfig.DEFAULT_ALLOW_MINUTES
        }

        markGateShowing()
        buildMemeWall()
        buildChips()

        // 뒤로가기로 닫히지 않게 막는다
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                // 아무 것도 하지 않음
            }
        })

        binding.yesButton.setOnClickListener { onYesClicked() }
        binding.noButton.setOnClickListener { onNoClicked() }

        ViewCompat.setOnApplyWindowInsetsListener(binding.scrollContainer) { v, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        renderStep()
    }

    private fun applyFullscreenSetup() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val attrs = window.attributes
            attrs.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            window.attributes = attrs
        }
    }

    /**
     * 17장 짤을 3x6 그리드(18칸)에 랜덤하게 깔아 화면 전체를 가득 채운다.
     */
    private fun buildMemeWall() {
        val grid = binding.memeGrid
        grid.removeAllViews()
        grid.columnCount = 3
        grid.rowCount = 6

        val shuffled = GuardConfig.MEME_RES_IDS.shuffled()
        val tiles = (shuffled + shuffled.first()).shuffled()
        binding.heroImage.setImageResource(shuffled.first())

        val density = resources.displayMetrics.density
        val margin = (2 * density).toInt()

        tiles.forEachIndexed { index, resId ->
            val image = ImageView(this)
            image.setImageResource(resId)
            image.scaleType = ImageView.ScaleType.CENTER_CROP
            val params = GridLayout.LayoutParams(
                GridLayout.spec(index / 3, 1, 1f),
                GridLayout.spec(index % 3, 1, 1f)
            )
            params.width = 0
            params.height = 0
            params.setMargins(margin, margin, margin, margin)
            image.layoutParams = params
            grid.addView(image)
        }
    }

    private fun buildChips() {
        val subjectGroup = binding.subjectGroup
        subjectGroup.removeAllViews()
        GuardConfig.SUBJECTS.forEach { label ->
            val chip = createChip(label)
            chip.id = View.generateViewId()
            subjectGroup.addView(chip)
            chip.setOnCheckedChangeListener { _, isChecked ->
                if (isChecked) selectedSubject = label
            }
            chip.isChecked = label == selectedSubject
        }

        val durationGroup = binding.durationGroup
        durationGroup.removeAllViews()
        GuardConfig.ALLOW_MINUTES_OPTIONS.forEach { minutes ->
            val chip = createChip("${minutes}분")
            chip.id = View.generateViewId()
            durationGroup.addView(chip)
            chip.setOnCheckedChangeListener { _, isChecked ->
                if (isChecked) allowMinutes = minutes
            }
            chip.isChecked = minutes == allowMinutes
        }
    }

    private fun createChip(label: String): Chip {
        val chip = Chip(this)
        chip.text = label
        chip.isCheckable = true
        chip.isClickable = true
        chip.textSize = 13f
        chip.setCheckedIconVisible(false)
        chip.chipBackgroundColor =
            ContextCompat.getColorStateList(this, R.color.chip_bg_color)
        chip.setTextColor(
            ContextCompat.getColorStateList(this, R.color.chip_text_color)
        )
        return chip
    }

    private fun renderStep() {
        val isFinal = step == STEP_FINAL
        binding.subjectGroup.visibility = if (isFinal) View.VISIBLE else View.GONE
        binding.durationLabel.visibility = if (isFinal) View.VISIBLE else View.GONE
        binding.durationGroup.visibility = if (isFinal) View.VISIBLE else View.GONE
        binding.studyInput.visibility = if (isFinal) View.VISIBLE else View.GONE
        binding.errorText.visibility = if (isFinal) View.VISIBLE else View.GONE
        binding.errorText.text = ""

        val appName = GuardConfig.appLabel(sourcePackage)
        val red = ContextCompat.getColor(this, R.color.red)
        val amber = ContextCompat.getColor(this, R.color.amber)
        val green = ContextCompat.getColor(this, R.color.green)
        val darkText = ContextCompat.getColor(this, R.color.green_dark)
        val white = ContextCompat.getColor(this, R.color.white)

        when (step) {
            0 -> {
                binding.stepTag.text = when (reason) {
                    GuardConfig.REASON_TEST -> "🚨 짤 폭격 체험!"
                    GuardConfig.REASON_DAILY -> "🚨 오늘 누적 사용 60분 초과!"
                    else -> if (appName.isBlank()) "🚨 연속 사용 10분 초과!"
                    else "🚨 ${appName} 연속 사용 10분 초과!"
                }
                binding.questionText.text = "핸드폰을 공부용으로 사용하고 있나요?"
                binding.subText.text = when (reason) {
                    GuardConfig.REASON_TEST ->
                        "테스트로 짤 폭격을 켰어요. 공부용인지 3단계로 확인해 볼게요."
                    GuardConfig.REASON_DAILY ->
                        "오늘 감시 대상 앱을 합쳐 1시간 넘게 썼어요. 정말 공부용인지 확인해야 해요."
                    else ->
                        if (appName.isBlank())
                            "10분 넘게 연속으로 쓰고 있어요. 지금 당장 책상으로 돌아갈지, 공부용인지 확인해야 해요."
                        else
                            "${appName}을(를) 10분 넘게 연속으로 쓰고 있어요. 지금 당장 책상으로 돌아갈지, 공부용인지 확인해야 해요."
                }
                setYesButton("네, 공부용이에요", green, darkText)
                binding.noButton.text = "아니요, 그만 보고 공부할게요"
            }
            1 -> {
                binding.stepTag.text = "확인 1 / 3"
                binding.questionText.text = "진짜 공부용으로 쓰고 있나요? (1/3)"
                binding.subText.text = "양심에 손을 얹고... 정말 공부 때문에 켜놓은 거 맞죠?"
                setYesButton("진짜 공부용입니다", amber, darkText)
                binding.noButton.text = "들켰다... 끌게요"
            }
            2 -> {
                binding.stepTag.text = "확인 2 / 3"
                binding.questionText.text = "진짜 공부용으로 쓰고 있나요? (2/3)"
                binding.subText.text = "다시 한번 물을게요. 잠깐 딴길로 샌 거라면 지금 끄는 게 제일 멋져요."
                setYesButton("네, 정말이에요", amber, darkText)
                binding.noButton.text = "반성하고 공부할게요"
            }
            3 -> {
                binding.stepTag.text = "확인 3 / 3"
                binding.questionText.text = "마지막 확인! 진짜 공부용으로 쓰고 있나요? (3/3)"
                binding.subText.text = "그렇다면 다음 화면에서 지금 무엇을 공부할지 정확히 입력해야 통과돼요."
                setYesButton("어, 진짜 공부용이야!", red, white)
                binding.noButton.text = "그만 볼게요"
            }
            else -> {
                binding.stepTag.text = "✍️ 최종 확인 · 공부 내용 입력"
                binding.questionText.text = "진짜 공부용이라면 지금 공부할 내용을 정확히 입력해 주세요"
                binding.subText.text = "과목을 고르고, 단원·문제·목표를 10자 이상 두 단어 이상으로 정확히 적어야 통과해요."
                setYesButton("공부 인증 완료하고 통과", green, darkText)
                binding.noButton.text = "그냥 끄고 공부할게요"
            }
        }
    }

    private fun setYesButton(label: String, bgColor: Int, textColor: Int) {
        binding.yesButton.text = label
        binding.yesButton.backgroundTintList = ColorStateList.valueOf(bgColor)
        binding.yesButton.setTextColor(textColor)
    }

    private fun onYesClicked() {
        if (step < STEP_FINAL) {
            step += 1
            renderStep()
            return
        }
        val text = binding.studyInput.text?.toString().orEmpty()
        val error = StudyTextValidator.validate(text)
        if (error != null) {
            binding.errorText.text = error
            return
        }
        completeStudy(text.trim())
    }

    private fun onNoClicked() {
        completeDefend()
    }

    private fun completeDefend() {
        if (finishedFlow) return
        finishedFlow = true
        val isTest = reason == GuardConfig.REASON_TEST
        if (!isTest) {
            StudyLogStore.addDefend(
                this,
                GuardConfig.appLabel(sourcePackage),
                reason,
                "짤 보고 정신 차려서 바로 공부로 복귀함!"
            )
        }
        clearGateFlags()
        goHome()
        Toast.makeText(
            this,
            if (isTest) "테스트 종료! 실제 감시에는 영향이 없어요." else "잘 참았어요! 딴짓 방어 +1 기록했어요 💪",
            Toast.LENGTH_SHORT
        ).show()
        finish()
    }

    private fun completeStudy(text: String) {
        if (finishedFlow) return
        finishedFlow = true
        val isTest = reason == GuardConfig.REASON_TEST

        if (isTest) {
            clearGateFlags()
            Toast.makeText(this, "테스트 통과! 실제 감시에는 영향이 없어요.", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        val now = System.currentTimeMillis()
        val appName = GuardConfig.appLabel(sourcePackage)
        StudyLogStore.addStudy(this, selectedSubject, appName, reason, text, now)

        val allowUntil = now + allowMinutes * 60_000L
        getSharedPreferences(GuardConfig.PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putLong(GuardConfig.KEY_ALLOW_UNTIL, allowUntil)
            .putInt(GuardConfig.KEY_ALLOW_MINUTES, allowMinutes)
            .putBoolean(GuardConfig.KEY_GATE_SHOWING, false)
            .putLong(GuardConfig.KEY_GATE_HEARTBEAT, 0L)
            .apply()

        Toast.makeText(
            this,
            "공부 인증 완료! ${allowMinutes}분 동안만 임시 허용돼요. 열공하세요 🔥",
            Toast.LENGTH_LONG
        ).show()
        finish()
    }

    private fun goHome() {
        try {
            val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(homeIntent)
        } catch (t: Throwable) {
            Toast.makeText(this, "홈 화면으로 이동하지 못했어요. 직접 공부하러 가요!", Toast.LENGTH_SHORT).show()
        }
    }

    private fun markGateShowing() {
        getSharedPreferences(GuardConfig.PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putBoolean(GuardConfig.KEY_GATE_SHOWING, true)
            .putLong(GuardConfig.KEY_GATE_HEARTBEAT, System.currentTimeMillis())
            .apply()
    }

    private fun clearGateFlags() {
        getSharedPreferences(GuardConfig.PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putBoolean(GuardConfig.KEY_GATE_SHOWING, false)
            .putLong(GuardConfig.KEY_GATE_HEARTBEAT, 0L)
            .apply()
    }

    override fun onResume() {
        super.onResume()
        markGateShowing()
        handler.removeCallbacks(heartbeatRunnable)
        handler.post(heartbeatRunnable)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(heartbeatRunnable)
    }

    override fun onStop() {
        super.onStop()
        if (!finishedFlow && !isFinishing && !isChangingConfigurations) {
            // 홈 버튼이나 다른 앱으로 빠져나간 경우: 게이트를 정리하고 딴짓 방어로 기록
            finishedFlow = true
            if (reason != GuardConfig.REASON_TEST) {
                StudyLogStore.addDefend(
                    this,
                    GuardConfig.appLabel(sourcePackage),
                    reason,
                    "짤 폭격 화면을 벗어나 공부로 복귀함!"
                )
            }
            clearGateFlags()
            finish()
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(heartbeatRunnable)
        if (!finishedFlow) {
            finishedFlow = true
            clearGateFlags()
        }
        super.onDestroy()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("step", step)
        outState.putString("selected_subject", selectedSubject)
        outState.putInt("allow_minutes", allowMinutes)
    }
}
