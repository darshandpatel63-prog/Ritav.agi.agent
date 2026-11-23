package ai.ritav.agiagent.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import ai.ritav.agiagent.domain.GovernorMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.ritavPrefsDataStore by preferencesDataStore(name = "ritav_user_prefs")

enum class AppThemeMode(val label: String) {
    SYSTEM("System"),
    DARK("Dark"),
    LIGHT("Light");

    companion object {
        fun fromName(name: String?): AppThemeMode =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: SYSTEM
    }
}

data class UserSettingsState(
    val languageCode: String = "en",
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val darkTheme: Boolean = true,
    val reducedMotion: Boolean = false,
    val governorMode: GovernorMode = GovernorMode.BALANCED,
    val globalAutoSwitch: Boolean = false,
    val show3dParallax: Boolean = true,
    val sensorGesturesEnabled: Boolean = true,
    val sensorSensitivity: Float = 1.0f,
    val shakeToAutoLayout: Boolean = false,
    val favoriteAccessory: String = "NONE"
)

class PreferencesRepository(private val context: Context) {
    private object Keys {
        val LANGUAGE = stringPreferencesKey("language_code")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val REDUCED_MOTION = booleanPreferencesKey("reduced_motion")
        val GOVERNOR_MODE = stringPreferencesKey("governor_mode")
        val GLOBAL_AUTO_SWITCH = booleanPreferencesKey("global_auto_switch")
        val SHOW_3D_PARALLAX = booleanPreferencesKey("show_3d_parallax")
        val SENSOR_GESTURES_ENABLED = booleanPreferencesKey("sensor_gestures_enabled")
        val SENSOR_SENSITIVITY = floatPreferencesKey("sensor_sensitivity")
        val SHAKE_TO_AUTO_LAYOUT = booleanPreferencesKey("shake_to_auto_layout")
        val FAVORITE_ACCESSORY = stringPreferencesKey("favorite_accessory")
    }

    val settingsFlow: Flow<UserSettingsState> = context.ritavPrefsDataStore.data.map { prefs ->
        // Default strictly follows user's mobile system theme (SYSTEM) unless explicitly set!
        val mode = prefs[Keys.THEME_MODE]?.let { AppThemeMode.fromName(it) } ?: AppThemeMode.SYSTEM
        UserSettingsState(
            languageCode = prefs[Keys.LANGUAGE] ?: "en",
            themeMode = mode,
            darkTheme = when (mode) {
                AppThemeMode.DARK -> true
                AppThemeMode.LIGHT -> false
                AppThemeMode.SYSTEM -> prefs[Keys.DARK_THEME] ?: true
            },
            reducedMotion = prefs[Keys.REDUCED_MOTION] ?: false,
            governorMode = prefs[Keys.GOVERNOR_MODE]?.let {
                runCatching { GovernorMode.valueOf(it) }.getOrNull()
            } ?: GovernorMode.BALANCED,
            globalAutoSwitch = prefs[Keys.GLOBAL_AUTO_SWITCH] ?: false,
            show3dParallax = prefs[Keys.SHOW_3D_PARALLAX] ?: true,
            sensorGesturesEnabled = prefs[Keys.SENSOR_GESTURES_ENABLED] ?: true,
            sensorSensitivity = (prefs[Keys.SENSOR_SENSITIVITY] ?: 1.0f).coerceIn(0.4f, 1.8f),
            shakeToAutoLayout = prefs[Keys.SHAKE_TO_AUTO_LAYOUT] ?: false,
            favoriteAccessory = prefs[Keys.FAVORITE_ACCESSORY] ?: "NONE"
        )
    }

    suspend fun setLanguage(code: String) {
        context.ritavPrefsDataStore.edit { it[Keys.LANGUAGE] = code }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.ritavPrefsDataStore.edit {
            it[Keys.THEME_MODE] = mode.name
            if (mode == AppThemeMode.DARK) it[Keys.DARK_THEME] = true
            if (mode == AppThemeMode.LIGHT) it[Keys.DARK_THEME] = false
        }
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        setThemeMode(if (enabled) AppThemeMode.DARK else AppThemeMode.LIGHT)
    }

    suspend fun setReducedMotion(enabled: Boolean) {
        context.ritavPrefsDataStore.edit { it[Keys.REDUCED_MOTION] = enabled }
    }

    suspend fun setGovernorMode(mode: GovernorMode) {
        context.ritavPrefsDataStore.edit { it[Keys.GOVERNOR_MODE] = mode.name }
    }

    suspend fun setGlobalAutoSwitch(enabled: Boolean) {
        context.ritavPrefsDataStore.edit { it[Keys.GLOBAL_AUTO_SWITCH] = enabled }
    }

    suspend fun setShow3dParallax(enabled: Boolean) {
        context.ritavPrefsDataStore.edit { it[Keys.SHOW_3D_PARALLAX] = enabled }
    }

    suspend fun setSensorGesturesEnabled(enabled: Boolean) {
        context.ritavPrefsDataStore.edit { it[Keys.SENSOR_GESTURES_ENABLED] = enabled }
    }

    suspend fun setSensorSensitivity(value: Float) {
        context.ritavPrefsDataStore.edit { it[Keys.SENSOR_SENSITIVITY] = value.coerceIn(0.4f, 1.8f) }
    }

    suspend fun setShakeToAutoLayout(enabled: Boolean) {
        context.ritavPrefsDataStore.edit { it[Keys.SHAKE_TO_AUTO_LAYOUT] = enabled }
    }

    suspend fun setFavoriteAccessory(accessoryName: String) {
        context.ritavPrefsDataStore.edit { it[Keys.FAVORITE_ACCESSORY] = accessoryName }
    }
}
