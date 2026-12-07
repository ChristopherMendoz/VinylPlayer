package com.chrismdz.vinylplayer.theme

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The user's themes. All of them live in one JSON document under a single key, written in one
 * operation, so the library can never be left half-saved; a damaged entry is skipped on reading instead of
 * losing the rest. Presets are not stored: they come from [ThemePresets].
 *
 * Which theme is active is a setting (`AppSettings.customThemeId`), kept apart so that switching to
 * dark, light or system and back never touches the library.
 */
internal object ThemeRepository {
    private const val PREFERENCES = "vinylplayer_themes"
    private const val KEY = "themes"
    private const val PREVIOUS_KEY = "previous_theme_id"

    private var preferences: SharedPreferences? = null
    private val mutableThemes = MutableStateFlow<List<CustomTheme>>(emptyList())

    /** The user's own themes (not the presets), oldest first. */
    val themes: StateFlow<List<CustomTheme>> = mutableThemes.asStateFlow()

    @Synchronized
    fun init(context: Context) {
        if (preferences != null) return
        val stored = context.applicationContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        preferences = stored
        mutableThemes.value = read(stored.getString(KEY, null))
    }

    /** The theme that was active before the last change of theme, if it still exists. */
    fun previous(): CustomTheme? = find(preferences?.getString(PREVIOUS_KEY, null))

    /** Notes [id] as the theme to go back to. */
    @Synchronized
    fun rememberPrevious(id: String?) {
        preferences?.edit()?.apply { if (id == null) remove(PREVIOUS_KEY) else putString(PREVIOUS_KEY, id) }?.apply()
    }

    /** Presets followed by the user's themes. */
    fun library(): List<CustomTheme> = ThemePresets.all + mutableThemes.value

    fun find(id: String?): CustomTheme? = id?.let { wanted -> library().firstOrNull { it.id == wanted } }

    /** The theme to paint for [id]: that one, or the default preset if it is gone. */
    fun resolve(id: String?): CustomTheme = find(id) ?: ThemePresets.default

    /** Saves [theme] (a new one or a change). A preset is never overwritten: it is saved as a copy of its own. */
    @Synchronized
    fun save(theme: CustomTheme, now: Long = System.currentTimeMillis()): CustomTheme {
        val clean = theme.copy(
            id = if (theme.builtIn) ThemeJson.newId() else theme.id,
            name = theme.name.trim().ifEmpty { "Mi tema" }.take(ThemeLimits.MAX_NAME),
            builtIn = false,
            createdAt = if (theme.createdAt == 0L) now else theme.createdAt,
            modifiedAt = now
        )
        val current = mutableThemes.value
        val updated = if (current.any { it.id == clean.id }) current.map { if (it.id == clean.id) clean else it }
        else (current + clean).takeLast(ThemeLimits.MAX_THEMES)
        write(updated)
        return clean
    }

    @Synchronized
    fun delete(id: String) {
        write(mutableThemes.value.filterNot { it.id == id })
    }

    /** A copy with a new id and the name "… (copia)". Works for presets too. */
    @Synchronized
    fun duplicate(id: String, now: Long = System.currentTimeMillis()): CustomTheme? {
        val source = find(id) ?: return null
        val copy = source.copy(
            id = ThemeJson.newId(),
            name = "${source.name} (copia)".take(ThemeLimits.MAX_NAME),
            builtIn = false, createdAt = now, modifiedAt = now
        )
        write((mutableThemes.value + copy).takeLast(ThemeLimits.MAX_THEMES))
        return copy
    }

    @Synchronized
    fun rename(id: String, name: String) {
        val clean = name.trim().take(ThemeLimits.MAX_NAME)
        if (clean.isEmpty()) return
        write(mutableThemes.value.map { if (it.id == id) it.copy(name = clean, modifiedAt = System.currentTimeMillis()) else it })
    }

    /** Imports a document. On failure nothing changes. */
    @Synchronized
    fun importText(text: String, now: Long = System.currentTimeMillis()): ThemeParse {
        val parsed = ThemeJson.parseImport(text, now)
        if (parsed is ThemeParse.Ok) write((mutableThemes.value + parsed.theme).takeLast(ThemeLimits.MAX_THEMES))
        return parsed
    }

    private fun write(list: List<CustomTheme>) {
        val array = JSONArray().apply { list.forEach { put(ThemeJson.toJson(it)) } }
        preferences?.edit()?.putString(KEY, array.toString())?.apply()
        mutableThemes.value = list
    }

    private fun read(text: String?): List<CustomTheme> {
        if (text.isNullOrBlank()) return emptyList()
        return try {
            val array = JSONArray(text)
            (0 until array.length()).mapNotNull { index -> array.optJSONObject(index)?.let(ThemeJson::parseStored) }
        } catch (error: JSONException) {
            emptyList()
        }
    }
}
