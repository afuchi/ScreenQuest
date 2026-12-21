package com.screenquest.app.data

import android.content.Context
import java.time.LocalDate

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

    fun load(context: Context): SavedScreenQuestState {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val today = LocalDate.now().toString()
        val previousDay = prefs.getString(DAY, null)
        if (previousDay != null && previousDay != today) {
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
