package app.dingen.android.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Choices that belong to this device, not to the account, as in the web
 * app's local preferences: the duration filter per list, the area filter
 * and view of Today, and which areas are folded in the menu.
 */
class DevicePrefs(context: Context) {
    private val prefs = context.getSharedPreferences("device", Context.MODE_PRIVATE)

    private var durations by mutableStateOf(prefs.getString(KEY_DURATIONS, "") ?: "")
    var todayArea: String? by mutableStateOf(prefs.getString(KEY_TODAY_AREA, null))
        private set
    var todayByProject: Boolean by mutableStateOf(prefs.getBoolean(KEY_TODAY_GROUPED, false))
        private set
    var shownCompleted: Set<String> by mutableStateOf(prefs.getStringSet(KEY_SHOWN_COMPLETED, emptySet())?.toSet() ?: emptySet())
        private set

    /** The sound when you check something off (entities.md 11): on unless switched off, for this device only. */
    var completionSound: Boolean by mutableStateOf(prefs.getBoolean(KEY_COMPLETION_SOUND, true))
        private set

    fun chooseCompletionSound(on: Boolean) {
        completionSound = on
        prefs.edit().putBoolean(KEY_COMPLETION_SOUND, on).apply()
    }

    /** Whether the completed section of a project or area page is open (per device, as in the web app). */
    fun toggleCompleted(page: String) {
        shownCompleted = if (page in shownCompleted) shownCompleted - page else shownCompleted + page
        prefs.edit().putStringSet(KEY_SHOWN_COMPLETED, shownCompleted).apply()
    }

    var collapsedAreas: Set<String> by mutableStateOf(prefs.getStringSet(KEY_COLLAPSED, emptySet())?.toSet() ?: emptySet())
        private set

    /** The duration filter of a list ("today" or "anytime"): at most this many minutes, or null. */
    fun durationFilter(list: String): Int? = readDurationFilter(durations, list)

    fun setDurationFilter(list: String, max: Int?) {
        durations = writeDurationFilter(durations, list, max)
        prefs.edit().putString(KEY_DURATIONS, durations).apply()
    }

    fun chooseTodayArea(areaId: String?) {
        todayArea = areaId
        prefs.edit().putString(KEY_TODAY_AREA, areaId).apply()
    }

    fun chooseTodayByProject(grouped: Boolean) {
        todayByProject = grouped
        prefs.edit().putBoolean(KEY_TODAY_GROUPED, grouped).apply()
    }

    fun toggleArea(areaId: String) {
        collapsedAreas = if (areaId in collapsedAreas) collapsedAreas - areaId else collapsedAreas + areaId
        prefs.edit().putStringSet(KEY_COLLAPSED, collapsedAreas).apply()
    }

    companion object {
        private const val KEY_DURATIONS = "durationFilter"
        private const val KEY_COMPLETION_SOUND = "completionSound"
        private const val KEY_TODAY_AREA = "todayArea"
        private const val KEY_TODAY_GROUPED = "todayByProject"
        private const val KEY_COLLAPSED = "collapsedAreas"
        private const val KEY_SHOWN_COMPLETED = "shownCompleted"

        /** The stored filters, `today:15,anytime:30`, as the web app keeps them. */
        fun readDurationFilter(raw: String, list: String): Int? {
            for (entry in raw.split(',')) {
                val (name, value) = entry.split(':').let { (it.getOrNull(0) ?: "") to (it.getOrNull(1) ?: "") }
                if (name != list) continue
                return value.toIntOrNull()?.takeIf { it > 0 }
            }
            return null
        }

        fun writeDurationFilter(raw: String, list: String, max: Int?): String {
            val others = raw.split(',').filter { it.isNotEmpty() && !it.startsWith("$list:") }
            return (if (max == null) others else others + "$list:$max").joinToString(",")
        }
    }
}
