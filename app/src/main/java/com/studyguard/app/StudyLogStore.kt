package com.studyguard.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class StudyLog(
    val type: String,       // "study" 또는 "defend"
    val subject: String,
    val app: String,
    val reason: String,
    val text: String,
    val timeMs: Long
)

object StudyLogStore {

    private const val MAX_LOGS = 30

    private fun prefs(context: Context) =
        context.getSharedPreferences(GuardConfig.PREFS_NAME, Context.MODE_PRIVATE)

    private fun parseArray(json: String?): JSONArray {
        return try {
            JSONArray(json ?: "[]")
        } catch (t: Throwable) {
            JSONArray()
        }
    }

    private fun prepend(context: Context, entry: JSONObject) {
        val p = prefs(context)
        val old = parseArray(p.getString(GuardConfig.KEY_LOGS_JSON, "[]"))
        val out = JSONArray()
        out.put(entry)
        var i = 0
        while (i < old.length() && out.length() < MAX_LOGS) {
            out.put(old.opt(i))
            i++
        }
        p.edit().putString(GuardConfig.KEY_LOGS_JSON, out.toString()).apply()
    }

    fun addStudy(
        context: Context,
        subject: String,
        appLabel: String,
        reason: String,
        text: String,
        timeMs: Long = System.currentTimeMillis()
    ) {
        val entry = JSONObject()
            .put("type", "study")
            .put("subject", subject)
            .put("app", appLabel)
            .put("reason", reason)
            .put("text", text)
            .put("time", timeMs)
        prepend(context, entry)
        val p = prefs(context)
        p.edit().putInt(GuardConfig.KEY_STUDY_COUNT, p.getInt(GuardConfig.KEY_STUDY_COUNT, 0) + 1).apply()
    }

    fun addDefend(
        context: Context,
        appLabel: String,
        reason: String,
        text: String,
        timeMs: Long = System.currentTimeMillis()
    ) {
        val entry = JSONObject()
            .put("type", "defend")
            .put("subject", "")
            .put("app", appLabel)
            .put("reason", reason)
            .put("text", text)
            .put("time", timeMs)
        prepend(context, entry)
        val p = prefs(context)
        p.edit().putInt(GuardConfig.KEY_DEFEND_COUNT, p.getInt(GuardConfig.KEY_DEFEND_COUNT, 0) + 1).apply()
    }

    fun readRecent(context: Context, limit: Int = 10): List<StudyLog> {
        val arr = parseArray(prefs(context).getString(GuardConfig.KEY_LOGS_JSON, "[]"))
        val result = ArrayList<StudyLog>()
        var i = 0
        while (i < arr.length() && result.size < limit) {
            val obj = arr.optJSONObject(i)
            if (obj != null) {
                result.add(
                    StudyLog(
                        type = obj.optString("type", "study"),
                        subject = obj.optString("subject", ""),
                        app = obj.optString("app", ""),
                        reason = obj.optString("reason", ""),
                        text = obj.optString("text", ""),
                        timeMs = obj.optLong("time", 0L)
                    )
                )
            }
            i++
        }
        return result
    }

    fun studyCount(context: Context): Int =
        prefs(context).getInt(GuardConfig.KEY_STUDY_COUNT, 0)

    fun defendCount(context: Context): Int =
        prefs(context).getInt(GuardConfig.KEY_DEFEND_COUNT, 0)
}
