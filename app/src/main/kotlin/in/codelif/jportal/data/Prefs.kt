package `in`.codelif.jportal.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.SetSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

enum class ThemeMode { System, Light, Dark }
enum class Palette { Wallpaper, JPortal }
enum class AppIcon { Frog, Classic }

/** user settings, each one a state flow so compose redraws when it changes */
class Prefs(context: Context) {
    private val sp: SharedPreferences = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private inner class Pref<T>(private val key: String, default: T, private val read: (String, T) -> T, private val write: SharedPreferences.Editor.(String, T) -> Unit) {
        private val flow = MutableStateFlow(read(key, default))
        val state: StateFlow<T> = flow.asStateFlow()
        fun set(value: T) {
            flow.value = value
            sp.edit().apply { write(key, value) }.apply()
        }
    }

    private fun <E : Enum<E>> enumPref(key: String, default: E, values: Array<E>) = Pref(
        key, default,
        { k, d -> sp.getString(k, null)?.let { s -> values.firstOrNull { it.name == s } } ?: d },
        { k, v -> putString(k, v.name) },
    )

    private val themeMode = enumPref("theme", ThemeMode.System, ThemeMode.entries.toTypedArray())
    private val palette = enumPref("palette", Palette.Wallpaper, Palette.entries.toTypedArray())
    private val icon = enumPref("icon", AppIcon.Frog, AppIcon.entries.toTypedArray())
    private val amoled = Pref("amoled", false, { k, d -> sp.getBoolean(k, d) }, { k, v -> putBoolean(k, v) })
    private val target = Pref("target", 75, { k, d -> sp.getInt(k, d) }, { k, v -> putInt(k, v) })
    private val semester = Pref<String?>("semester", null, { k, d -> sp.getString(k, d) }, { k, v -> putString(k, v) })
    private val photo = Pref("show_photo", false, { k, d -> sp.getBoolean(k, d) }, { k, v -> putBoolean(k, v) })
    private val lastMarks = Pref<String?>("marks_seen", null, { k, d -> sp.getString(k, d) }, { k, v -> putString(k, v) })
    private val calSync = Pref("cal_sync", false, { k, d -> sp.getBoolean(k, d) }, { k, v -> putBoolean(k, v) })
    private val calendar = Pref<Long?>("cal_id", null, { k, _ -> sp.getLong(k, -1).takeIf { it >= 0 } }, { k, v -> if (v == null) remove(k) else putLong(k, v) })
    private val calDenied = Pref("cal_denied", false, { k, d -> sp.getBoolean(k, d) }, { k, v -> putBoolean(k, v) })
    private val updateCheck = Pref("update_check", false, { k, d -> sp.getBoolean(k, d) }, { k, v -> putBoolean(k, v) })
    private val lowAttendance = Pref("low_attendance", false, { k, d -> sp.getBoolean(k, d) }, { k, v -> putBoolean(k, v) })
    private val plannerBatch = Pref<String?>("planner_batch", null, { k, d -> sp.getString(k, d) }, { k, v -> putString(k, v) })
    private val electives = Pref<Map<String, Map<String, Set<String>>>>(
        "planner_electives", emptyMap(),
        { k, d -> sp.getString(k, null)?.let { runCatching { Json.decodeFromString(PICKS, it) }.getOrNull() } ?: d },
        { k, v -> putString(k, Json.encodeToString(PICKS, v)) },
    )
    private val timeline = Pref("planner_timeline", true, { k, d -> sp.getBoolean(k, d) }, { k, v -> putBoolean(k, v) })

    val themeModeState get() = themeMode.state
    val paletteState get() = palette.state
    val iconState get() = icon.state
    val amoledState get() = amoled.state
    val targetState get() = target.state
    /** registration code the user pinned, null means follow the current semester */
    val semesterState get() = semester.state
    /** fingerprint of the last marks we showed, for the "new marks" card */
    val marksSeenState get() = lastMarks.state
    /** profile photo off until tapped, people open this app around other people */
    val photoState get() = photo.state
    /** upcoming papers go to [calendarState] */
    val calendarSyncState get() = calSync.state
    val calendarState get() = calendar.state
    /** sync flipped off because calendar access went away */
    val calendarDeniedState get() = calDenied.state
    /** asking github for a newer version, off until someone turns it on */
    val updateCheckState get() = updateCheck.state
    /** a [in.codelif.jportal.domain.BatchPath] key picked by hand, null means whatever the portal says */
    val plannerBatchState get() = plannerBatch.state
    /** phase key to category to the elective subjects picked. a phase missing here was never set, so it gets prefilled */
    val electivesState get() = electives.state
    val timelineState get() = timeline.state
    /** daily reminder for subjects under the target, off until someone turns it on */
    val lowAttendanceState get() = lowAttendance.state

    fun setThemeMode(v: ThemeMode) = themeMode.set(v)
    fun setPalette(v: Palette) = palette.set(v)
    fun setIcon(v: AppIcon) = icon.set(v)
    fun setAmoled(v: Boolean) = amoled.set(v)
    fun setTarget(v: Int) = target.set(v.coerceIn(1, 100))
    fun setSemester(code: String?) = semester.set(code)
    fun setMarksSeen(v: String?) = lastMarks.set(v)
    fun setPhoto(v: Boolean) = photo.set(v)
    fun setCalendarSync(v: Boolean) = calSync.set(v)
    fun setCalendar(id: Long?) = calendar.set(id)
    fun setCalendarDenied(v: Boolean) = calDenied.set(v)
    fun setUpdateCheck(v: Boolean) = updateCheck.set(v)
    fun setPlannerBatch(key: String?) = plannerBatch.set(key)
    fun setElectives(phase: String, picks: Map<String, Set<String>>) = electives.set(electives.state.value + (phase to picks))
    fun setLowAttendance(v: Boolean) = lowAttendance.set(v)
    fun setTimeline(v: Boolean) = timeline.set(v)

    fun clearAccountBits() {
        semester.set(null)
        lastMarks.set(null)
        photo.set(false)
        plannerBatch.set(null)
        electives.set(emptyMap())
    }

    private companion object {
        val PICKS = MapSerializer(String.serializer(), MapSerializer(String.serializer(), SetSerializer(String.serializer())))
    }
}
