package com.screenquest.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

data class SavedMissionTemplate(
    val title: String,
    val detail: String,
    val minutes: Int,
    val category: String,
    val needsApproval: Boolean
)

data class SavedScreenQuestState(
    val balance: Int,
    val spent: Int,
    val missionStates: List<Int>,
    val isNewDay: Boolean
)

object ScreenQuestPersistence {
    private const val PREFS = "screenquest_state"
    private const val DAY = "day"
    private const val BALANCE = "balance"
    private const val SPENT = "spent"
    private const val MISSIONS = "missions"
    private const val REMAINDER_MS = "sub_minute_ms"
    private const val CUSTOM_MISSIONS = "custom_missions"

    fun loadCustomMissions(context: Context): List<SavedMissionTemplate> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(CUSTOM_MISSIONS, "[]") ?: "[]"
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val item = array.optJSONObject(index) ?: return@mapNotNull null
                val title = item.optString("title").trim()
                val minutes = item.optInt("minutes", 0)
                if (title.isBlank() || minutes !in 1..180) return@mapNotNull null
                SavedMissionTemplate(
                    title = title,
                    detail = item.optString("detail", "Custom task"),
                    minutes = minutes,
                    category = item.optString("category", "Custom"),
                    needsApproval = item.optBoolean("needsApproval", true)
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveCustomMissions(context: Context, missions: List<SavedMissionTemplate>) {
        val array = JSONArray()
        missions.forEach { mission ->
            array.put(JSONObject().apply {
                put("title", mission.title)
                put("detail", mission.detail)
                put("minutes", mission.minutes)
                put("category", mission.category)
                put("needsApproval", mission.needsApproval)
            })
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(CUSTOM_MISSIONS, array.toString())
            .apply()
    }

    fun load(context: Context): SavedScreenQuestState {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val today = LocalDate.now().toString()
        val previousDay = prefs.getString(DAY, null)
        if (previousDay != null && previousDay != today) {
            prefs.edit()
                .putString(DAY, today)
                .putInt(BALANCE, 0)
                .putInt(SPENT, 0)
                .putString(MISSIONS, "0,0,0,0,0")
                .putLong(REMAINDER_MS, 0L)
                .apply()
            return SavedScreenQuestState(0, 0, emptyList(), true)
        }
        val raw = prefs.getString(MISSIONS, "") ?: ""
        val states = raw.split(',').mapNotNull { it.toIntOrNull() }
        return SavedScreenQuestState(
            balance = prefs.getInt(BALANCE, 75),
            spent = prefs.getInt(SPENT, 25),
            missionStates = states,
            isNewDay = false
        )
    }

    fun save(context: Context, balance: Int, spent: Int, missionStates: List<Int>) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(DAY, LocalDate.now().toString())
            .putInt(BALANCE, balance)
            .putInt(SPENT, spent)
            .putString(MISSIONS, missionStates.joinToString(","))
            .apply()
    }
}
