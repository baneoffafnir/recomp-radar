package app.radar.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode { System, Dark, Light }

data class Prefs(
    val theme: ThemeMode = ThemeMode.Dark,
    val amoled: Boolean = false,
    val dynamicColor: Boolean = false,
    val readerMode: Boolean = true,
    val compactCards: Boolean = false,
    /** On dual-screen handhelds: open articles and videos on the other screen. */
    val secondScreen: Boolean = true,
    /** Per-source overrides of the catalog's "enabled" default. */
    val sourceOverrides: Map<String, Boolean> = emptyMap(),
    val hiddenCategories: Set<String> = emptySet(),
    val notifications: Boolean = false,
    val notifyCategories: Set<String> = setOf("releases"),
    val checkHours: Int = 6,
) {
    fun isEnabled(source: Source) = sourceOverrides[source.id] ?: source.enabled
}

/** User settings, backed by SharedPreferences and exposed as a StateFlow. */
class Settings(context: Context) {
    private val sp: SharedPreferences = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val _prefs = MutableStateFlow(read())
    val prefs: StateFlow<Prefs> = _prefs.asStateFlow()

    private fun read() = Prefs(
        theme = runCatching { ThemeMode.valueOf(sp.getString("theme", null) ?: "Dark") }.getOrDefault(ThemeMode.Dark),
        amoled = sp.getBoolean("amoled", false),
        dynamicColor = sp.getBoolean("dynamicColor", false),
        readerMode = sp.getBoolean("readerMode", true),
        compactCards = sp.getBoolean("compactCards", false),
        secondScreen = sp.getBoolean("secondScreen", true),
        sourceOverrides = (sp.getStringSet("sourceOverrides", emptySet()) ?: emptySet()).mapNotNull {
            val i = it.lastIndexOf('=')
            if (i <= 0) null else it.substring(0, i) to (it.substring(i + 1) == "1")
        }.toMap(),
        hiddenCategories = sp.getStringSet("hiddenCategories", emptySet())?.toSet() ?: emptySet(),
        notifications = sp.getBoolean("notifications", false),
        notifyCategories = sp.getStringSet("notifyCategories", null)?.toSet() ?: setOf("releases"),
        checkHours = sp.getInt("checkHours", 6),
    )

    fun update(change: (Prefs) -> Prefs) {
        val next = change(_prefs.value)
        sp.edit {
            putString("theme", next.theme.name)
            putBoolean("amoled", next.amoled)
            putBoolean("dynamicColor", next.dynamicColor)
            putBoolean("readerMode", next.readerMode)
            putBoolean("compactCards", next.compactCards)
            putBoolean("secondScreen", next.secondScreen)
            putStringSet("sourceOverrides", next.sourceOverrides.map { (k, v) -> "$k=${if (v) 1 else 0}" }.toSet())
            putStringSet("hiddenCategories", next.hiddenCategories)
            putBoolean("notifications", next.notifications)
            putStringSet("notifyCategories", next.notifyCategories)
            putInt("checkHours", next.checkHours)
        }
        _prefs.value = next
    }

    // Read markers and the last visit are kept apart from the settings above: they change constantly.
    private val _read = MutableStateFlow(loadRead())
    val read: StateFlow<Set<String>> = _read.asStateFlow()

    private fun loadRead(): Set<String> =
        sp.getString("readIds", "")!!.split(',').filter { it.isNotEmpty() }.toCollection(LinkedHashSet())

    fun markRead(id: String) {
        if (id in _read.value) return
        val next = LinkedHashSet(_read.value).apply { add(id) }
        while (next.size > 3000) next.remove(next.first())
        _read.value = next
        sp.edit { putString("readIds", next.joinToString(",")) }
    }

    fun markAllRead(ids: Collection<String>) {
        val next = LinkedHashSet(_read.value).apply { addAll(ids) }
        while (next.size > 3000) next.remove(next.first())
        _read.value = next
        sp.edit { putString("readIds", next.joinToString(",")) }
    }

    var lastNotified: Long
        get() = sp.getLong("lastNotified", 0)
        set(v) = sp.edit { putLong("lastNotified", v) }

    var catalogCheckedAt: Long
        get() = sp.getLong("catalogCheckedAt", 0)
        set(v) = sp.edit { putLong("catalogCheckedAt", v) }

    /** App build that downloaded the cached catalog. After an update the bundled one may be newer. */
    var catalogAppVersion: Long
        get() = sp.getLong("catalogAppVersion", 0)
        set(v) = sp.edit { putLong("catalogAppVersion", v) }
}
