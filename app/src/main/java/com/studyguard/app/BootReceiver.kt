package com.studyguard.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

/**
 * 재부팅 또는 앱 업데이트 후, 사용자가 감시를 켜 둔 상태라면 감시 서비스를 다시 시작한다.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null) return
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) return

        val prefs = context.getSharedPreferences(GuardConfig.PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(GuardConfig.KEY_MONITORING_ENABLED, false)) return

        try {
            AppMonitorService.start(context)
        } catch (t: Throwable) {
            Log.w("BootReceiver", "감시 서비스 자동 시작 실패", t)
        }
    }
}
