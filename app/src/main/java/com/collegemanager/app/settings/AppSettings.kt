package com.collegemanager.app.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private val Context.appDataStore by preferencesDataStore(name = "app_settings_prefs")

/**
 * Persisted settings backed by Jetpack DataStore.
 * themeMode: 0 = System, 1 = Light, 2 = Dark, 3 = AMOLED Black
 * accentArgb: ARGB int seed color, or [ACCENT_DYNAMIC] for Material You.
 * vibrantPop: heavy accent borders vs subtle tonal styling.
 * appIcon: key selecting the enabled launcher activity-alias.
 */
object AppSettings {
    const val THEME_SYSTEM = 0
    const val THEME_LIGHT = 1
    const val THEME_DARK = 2
    const val THEME_AMOLED = 3
    const val THEME_CYBER = 4

    const val ACCENT_DYNAMIC = -1

    data class AccentPreset(val argb: Int, val label: String)

    /** Curated seed colors for the grid picker. */
    val ACCENT_PRESETS = listOf(
        AccentPreset(0xFF2563EB.toInt(), "Blue"),
        AccentPreset(0xFF0EA5E9.toInt(), "Azure"),
        AccentPreset(0xFF06B6D4.toInt(), "Cyan"),
        AccentPreset(0xFF059669.toInt(), "Emerald"),
        AccentPreset(0xFF16A34A.toInt(), "Green"),
        AccentPreset(0xFFD97706.toInt(), "Amber"),
        AccentPreset(0xFFEA580C.toInt(), "Orange"),
        AccentPreset(0xFFDC2626.toInt(), "Crimson"),
        AccentPreset(0xFFE11D48.toInt(), "Rose"),
        AccentPreset(0xFF7C3AED.toInt(), "Deep Purple"),
        AccentPreset(0xFF8B5CF6.toInt(), "Violet"),
        AccentPreset(0xFFEC4899.toInt(), "Pink")
    )

    const val ICON_DEFAULT = "default"
    const val ICON_MINIMAL = "minimal"
    const val ICON_WAVE = "wave"
    const val ICON_MONO = "mono"
    val APP_ICONS = listOf(
        Triple(ICON_DEFAULT, "Data Node", "Node matrix (default)"),
        Triple(ICON_MINIMAL, "Minimal", "Single ring"),
        Triple(ICON_WAVE, "Wave", "Fluid waves"),
        Triple(ICON_MONO, "Mono", "Line-art M")
    )

    private val KEY_THEME_MODE = intPreferencesKey("theme_mode")
    private val KEY_ACCENT = intPreferencesKey("accent_argb")
    private val KEY_POP = booleanPreferencesKey("vibrant_pop")
    private val KEY_ICON = stringPreferencesKey("app_icon")
    private val KEY_NOTIF = booleanPreferencesKey("notifications_enabled")
    private val KEY_CGPA = floatPreferencesKey("target_cgpa")
    private val KEY_SMOOTH = booleanPreferencesKey("smooth_120fps")
    private val KEY_AUTO_MUTE = booleanPreferencesKey("auto_mute_classes")
    const val MARKS_DETAILED = 0
    const val MARKS_COMBINED = 1
    const val MARKS_DIRECT = 2

    private val KEY_BIOMETRIC = booleanPreferencesKey("biometric_lock")
    private val KEY_MARKS_STRUCTURE = intPreferencesKey("marks_structure")
    private val KEY_FINAL_MAX = intPreferencesKey("predictor_final_max")
    private val KEY_TARGET1 = floatPreferencesKey("predictor_target1_pct")
    private val KEY_TARGET2 = floatPreferencesKey("predictor_target2_pct")
    private val KEY_HAPTICS = booleanPreferencesKey("haptics_enabled")
    private val KEY_HAPTIC_INTENSITY = intPreferencesKey("haptics_intensity")
    private val KEY_STYLES = stringPreferencesKey("item_styles")
    private val KEY_APP_FONT = stringPreferencesKey("app_font")
    private val KEY_CURRENT_SEMESTER = intPreferencesKey("current_semester")
    private val KEY_PROMPTED_PERMS = booleanPreferencesKey("has_prompted_permissions")
    private val KEY_STARTUP_TAB = stringPreferencesKey("startup_tab")
    private val KEY_TIME_24H = booleanPreferencesKey("time_format_24h")
    private val KEY_FIRST_DAY = intPreferencesKey("first_day_of_week")
    private val KEY_FESTIVAL = booleanPreferencesKey("festival_greetings")
    private val KEY_CONFIRM_DELETE = booleanPreferencesKey("confirm_before_delete")
    private val KEY_KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
    private val KEY_UPDATE_AUTO_CHECK = booleanPreferencesKey("update_auto_check")
    private val KEY_UPDATE_WIFI_ONLY = booleanPreferencesKey("update_wifi_only")
    private val KEY_UPDATE_LAST_CHECK = longPreferencesKey("update_last_check")
    private val KEY_UPDATE_SKIPPED = stringPreferencesKey("update_skipped_version")

    /** Per-item visual customization persisted as a JSON map in DataStore. */
    data class ItemStyle(
        val colorArgb: Int = 0,      // 0 = theme default
        val underline: Boolean = false,
        val fontStyle: Int = 0,      // 0 normal, 1 italic, 2 bold
        val fontName: String = ""    // "" = default font, else Google Font name
    )

    private lateinit var store: androidx.datastore.core.DataStore<androidx.datastore.preferences.core.Preferences>
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _themeMode = kotlinx.coroutines.flow.MutableStateFlow(THEME_CYBER)
    val themeMode: StateFlow<Int> = _themeMode

    private val _accentArgb = kotlinx.coroutines.flow.MutableStateFlow(ACCENT_DYNAMIC)
    val accentArgb: StateFlow<Int> = _accentArgb

    private val _vibrantPop = kotlinx.coroutines.flow.MutableStateFlow(false)
    val vibrantPop: StateFlow<Boolean> = _vibrantPop

    private val _appIcon = kotlinx.coroutines.flow.MutableStateFlow(ICON_DEFAULT)
    val appIcon: StateFlow<String> = _appIcon

    private val _notificationsEnabled = kotlinx.coroutines.flow.MutableStateFlow(true)
    val notificationsEnabled: StateFlow<Boolean> = _notificationsEnabled

    private val _targetCgpa = kotlinx.coroutines.flow.MutableStateFlow(8.0f)
    val targetCgpa: StateFlow<Float> = _targetCgpa

    private val _smooth120 = kotlinx.coroutines.flow.MutableStateFlow(false)
    val smooth120: StateFlow<Boolean> = _smooth120

    private val _autoMute = kotlinx.coroutines.flow.MutableStateFlow(false)
    val autoMute: StateFlow<Boolean> = _autoMute

    private val _biometricLock = kotlinx.coroutines.flow.MutableStateFlow(false)
    val biometricLock: StateFlow<Boolean> = _biometricLock

    private val _marksStructure = kotlinx.coroutines.flow.MutableStateFlow(MARKS_DETAILED)
    val marksStructure: StateFlow<Int> = _marksStructure

    private val _predictorFinalMax = kotlinx.coroutines.flow.MutableStateFlow(60)
    val predictorFinalMax: StateFlow<Int> = _predictorFinalMax

    private val _predictorTarget1 = kotlinx.coroutines.flow.MutableStateFlow(90f)
    val predictorTarget1: StateFlow<Float> = _predictorTarget1

    private val _predictorTarget2 = kotlinx.coroutines.flow.MutableStateFlow(80f)
    val predictorTarget2: StateFlow<Float> = _predictorTarget2

    private val _hapticsEnabled = kotlinx.coroutines.flow.MutableStateFlow(true)
    val hapticsEnabled: StateFlow<Boolean> = _hapticsEnabled

    private val _hapticsIntensity = kotlinx.coroutines.flow.MutableStateFlow(1)
    val hapticsIntensity: StateFlow<Int> = _hapticsIntensity

    private val _itemStyles = kotlinx.coroutines.flow.MutableStateFlow<Map<String, ItemStyle>>(emptyMap())
    val itemStyles: StateFlow<Map<String, ItemStyle>> = _itemStyles

    private val _appFont = kotlinx.coroutines.flow.MutableStateFlow("")
    val appFont: StateFlow<String> = _appFont

    fun init(context: Context) {
        val appContext = context.applicationContext
        store = appContext.appDataStore
        migrateLegacy(appContext)
        scope.launch {
            store.data.map { it[KEY_THEME_MODE] ?: THEME_CYBER }
                .stateIn(scope, SharingStarted.Eagerly, THEME_CYBER)
                .collect { _themeMode.value = it }
        }
        scope.launch {
            store.data.map { it[KEY_ACCENT] ?: ACCENT_DYNAMIC }
                .stateIn(scope, SharingStarted.Eagerly, ACCENT_DYNAMIC)
                .collect { _accentArgb.value = it }
        }
        scope.launch {
            store.data.map { it[KEY_POP] ?: false }
                .stateIn(scope, SharingStarted.Eagerly, true)
                .collect { _vibrantPop.value = it }
        }
        scope.launch {
            store.data.map { it[KEY_ICON] ?: ICON_DEFAULT }
                .stateIn(scope, SharingStarted.Eagerly, ICON_DEFAULT)
                .collect { _appIcon.value = it }
        }
        scope.launch {
            store.data.map { it[KEY_NOTIF] ?: true }
                .stateIn(scope, SharingStarted.Eagerly, true)
                .collect { _notificationsEnabled.value = it }
        }
        scope.launch {
            store.data.map { it[KEY_CGPA] ?: 8.0f }
                .stateIn(scope, SharingStarted.Eagerly, 8.0f)
                .collect { _targetCgpa.value = it }
        }
        scope.launch {
            store.data.map { it[KEY_SMOOTH] ?: false }
                .stateIn(scope, SharingStarted.Eagerly, false)
                .collect { _smooth120.value = it }
        }
        scope.launch {
            store.data.map { it[KEY_AUTO_MUTE] ?: false }
                .stateIn(scope, SharingStarted.Eagerly, false)
                .collect { _autoMute.value = it }
        }
        scope.launch {
            store.data.map { it[KEY_BIOMETRIC] ?: false }
                .stateIn(scope, SharingStarted.Eagerly, false)
                .collect { _biometricLock.value = it }
        }
        scope.launch {
            store.data.map { it[KEY_MARKS_STRUCTURE] ?: MARKS_DETAILED }
                .stateIn(scope, SharingStarted.Eagerly, MARKS_DETAILED)
                .collect { _marksStructure.value = it }
        }
        scope.launch {
            store.data.map { it[KEY_FINAL_MAX] ?: 60 }
                .stateIn(scope, SharingStarted.Eagerly, 60)
                .collect { _predictorFinalMax.value = it }
        }
        scope.launch {
            store.data.map { it[KEY_TARGET1] ?: 90f }
                .stateIn(scope, SharingStarted.Eagerly, 90f)
                .collect { _predictorTarget1.value = it }
        }
        scope.launch {
            store.data.map { it[KEY_TARGET2] ?: 80f }
                .stateIn(scope, SharingStarted.Eagerly, 80f)
                .collect { _predictorTarget2.value = it }
        }
        scope.launch {
            store.data.map { it[KEY_HAPTICS] ?: true }
                .stateIn(scope, SharingStarted.Eagerly, true)
                .collect { _hapticsEnabled.value = it }
        }
        scope.launch {
            store.data.map { it[KEY_HAPTIC_INTENSITY] ?: 1 }
                .stateIn(scope, SharingStarted.Eagerly, 1)
                .collect { _hapticsIntensity.value = it }
        }
        scope.launch {
            store.data.map { prefs ->
                val raw = prefs[KEY_STYLES] ?: return@map emptyMap<String, ItemStyle>()
                try {
                    val obj = org.json.JSONObject(raw)
                    obj.keys().asSequence().associateWith { key ->
                        val o = obj.getJSONObject(key)
                        ItemStyle(
                            colorArgb = o.optInt("c", 0),
                            underline = o.optBoolean("u", false),
                            fontStyle = o.optInt("f", 0),
                            fontName = o.optString("n", "")
                        )
                    }
                } catch (e: Exception) { emptyMap() }
            }.stateIn(scope, SharingStarted.Eagerly, emptyMap())
                .collect { _itemStyles.value = it }
        }
        scope.launch {
            store.data.map { it[KEY_APP_FONT] ?: "" }
                .stateIn(scope, SharingStarted.Eagerly, "")
                .collect { _appFont.value = it }
        }
        scope.launch {
            store.data.map { it[KEY_CURRENT_SEMESTER] ?: 1 }
                .stateIn(scope, SharingStarted.Eagerly, 1)
                .collect { _currentSemester.value = it.coerceIn(1, 8) }
        }
        scope.launch {
            store.data.map { it[KEY_PROMPTED_PERMS] ?: false }
                .stateIn(scope, SharingStarted.Eagerly, false)
                .collect { _promptedPermissions.value = it }
        }
        scope.launch {
            store.data.map { it[KEY_STARTUP_TAB] ?: "schedule" }
                .stateIn(scope, SharingStarted.Eagerly, "schedule")
                .collect { _startupTab.value = it }
        }
        scope.launch {
            store.data.map { it[KEY_TIME_24H] ?: false }
                .stateIn(scope, SharingStarted.Eagerly, false)
                .collect { _timeFormat24h.value = it }
        }
        scope.launch {
            store.data.map { it[KEY_FIRST_DAY] ?: 1 }
                .stateIn(scope, SharingStarted.Eagerly, 1)
                .collect { _firstDayOfWeek.value = if (it == 7) 7 else 1 }
        }
        scope.launch {
            store.data.map { it[KEY_FESTIVAL] ?: true }
                .stateIn(scope, SharingStarted.Eagerly, true)
                .collect { _festivalGreetings.value = it }
        }
        scope.launch {
            store.data.map { it[KEY_CONFIRM_DELETE] ?: true }
                .stateIn(scope, SharingStarted.Eagerly, true)
                .collect { _confirmBeforeDelete.value = it }
        }
        scope.launch {
            store.data.map { it[KEY_KEEP_SCREEN_ON] ?: false }
                .stateIn(scope, SharingStarted.Eagerly, false)
                .collect { _keepScreenOn.value = it }
        }
        scope.launch {
            store.data.map { it[KEY_UPDATE_AUTO_CHECK] ?: true }
                .stateIn(scope, SharingStarted.Eagerly, true)
                .collect { _updateAutoCheck.value = it }
        }
        scope.launch {
            store.data.map { it[KEY_UPDATE_WIFI_ONLY] ?: false }
                .stateIn(scope, SharingStarted.Eagerly, false)
                .collect { _updateWifiOnly.value = it }
        }
        scope.launch {
            store.data.map { it[KEY_UPDATE_LAST_CHECK] ?: 0L }
                .stateIn(scope, SharingStarted.Eagerly, 0L)
                .collect { _updateLastCheck.value = it }
        }
        scope.launch {
            store.data.map { it[KEY_UPDATE_SKIPPED] ?: "" }
                .stateIn(scope, SharingStarted.Eagerly, "")
                .collect { _updateSkippedVersion.value = it }
        }
    }

    /** One-time migration from the previous SharedPreferences store. */
    private fun migrateLegacy(context: Context) {
        val legacy: SharedPreferences =
            context.getSharedPreferences("app_settings", Context.MODE_PRIVATE)
        if (legacy.all.isEmpty()) return
        scope.launch {
            store.edit { p ->
                if (p[KEY_THEME_MODE] == null) {
                    p[KEY_THEME_MODE] = legacy.getInt("theme_mode", THEME_CYBER)
                }
                if (p[KEY_ACCENT] == null) {
                    p[KEY_ACCENT] = when (legacy.getString("accent", "dynamic")) {
                        "blue" -> 0xFF0B57D0.toInt()
                        "emerald" -> 0xFF146C43.toInt()
                        "purple" -> 0xFF6750A4.toInt()
                        "orange" -> 0xFFB45309.toInt()
                        else -> ACCENT_DYNAMIC
                    }
                }
                if (p[KEY_NOTIF] == null) {
                    p[KEY_NOTIF] = legacy.getBoolean("notifications_enabled", true)
                }
                if (p[KEY_CGPA] == null) {
                    p[KEY_CGPA] = legacy.getFloat("target_cgpa", 8.0f)
                }
            }
            legacy.edit().clear().apply()
        }
    }

    fun setThemeMode(mode: Int) {
        _themeMode.value = mode
        scope.launch { store.edit { it[KEY_THEME_MODE] = mode } }
    }

    fun setAccentArgb(argb: Int) {
        _accentArgb.value = argb
        scope.launch { store.edit { it[KEY_ACCENT] = argb } }
    }

    fun setVibrantPop(enabled: Boolean) {
        _vibrantPop.value = enabled
        scope.launch { store.edit { it[KEY_POP] = enabled } }
    }

    fun setAppIcon(key: String) {
        _appIcon.value = key
        scope.launch { store.edit { it[KEY_ICON] = key } }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        _notificationsEnabled.value = enabled
        scope.launch { store.edit { it[KEY_NOTIF] = enabled } }
    }

    fun setTargetCgpa(cgpa: Float) {
        _targetCgpa.value = cgpa
        scope.launch { store.edit { it[KEY_CGPA] = cgpa } }
    }

    fun setSmooth120(enabled: Boolean) {
        _smooth120.value = enabled
        scope.launch { store.edit { it[KEY_SMOOTH] = enabled } }
    }

    fun setAutoMute(enabled: Boolean) {
        _autoMute.value = enabled
        scope.launch { store.edit { it[KEY_AUTO_MUTE] = enabled } }
    }

    fun setBiometricLock(enabled: Boolean) {
        _biometricLock.value = enabled
        scope.launch { store.edit { it[KEY_BIOMETRIC] = enabled } }
    }

    fun setMarksStructure(structure: Int) {
        _marksStructure.value = structure
        scope.launch { store.edit { it[KEY_MARKS_STRUCTURE] = structure } }
    }

    fun setPredictorFinalMax(max: Int) {
        _predictorFinalMax.value = max
        scope.launch { store.edit { it[KEY_FINAL_MAX] = max } }
    }

    fun setPredictorTarget1(pct: Float) {
        _predictorTarget1.value = pct
        scope.launch { store.edit { it[KEY_TARGET1] = pct } }
    }

    fun setPredictorTarget2(pct: Float) {
        _predictorTarget2.value = pct
        scope.launch { store.edit { it[KEY_TARGET2] = pct } }
    }

    fun setHapticsEnabled(enabled: Boolean) {
        _hapticsEnabled.value = enabled
        scope.launch { store.edit { it[KEY_HAPTICS] = enabled } }
    }

    fun setHapticsIntensity(intensity: Int) {
        _hapticsIntensity.value = intensity
        scope.launch { store.edit { it[KEY_HAPTIC_INTENSITY] = intensity } }
    }

    /** Persist (or clear, when style is null/default) a per-item style. */
    fun setItemStyle(id: String, style: ItemStyle?) {
        val current = _itemStyles.value.toMutableMap()
        if (style == null || (style.colorArgb == 0 && !style.underline &&
                style.fontStyle == 0 && style.fontName.isEmpty())) {
            current.remove(id)
        } else {
            current[id] = style
        }
        _itemStyles.value = current
        val obj = org.json.JSONObject()
        current.forEach { (k, v) ->
            obj.put(k, org.json.JSONObject()
                .put("c", v.colorArgb).put("u", v.underline)
                .put("f", v.fontStyle).put("n", v.fontName))
        }
        scope.launch { store.edit { it[KEY_STYLES] = obj.toString() } }
    }

    /** App-wide downloadable font ("" = system default). */
    fun setAppFont(name: String) {
        _appFont.value = name
        scope.launch { store.edit { it[KEY_APP_FONT] = name } }
    }

    private val _currentSemester = kotlinx.coroutines.flow.MutableStateFlow(1)
    val currentSemester: StateFlow<Int> = _currentSemester

    private val _promptedPermissions = kotlinx.coroutines.flow.MutableStateFlow(false)
    val promptedPermissions: StateFlow<Boolean> = _promptedPermissions

    private val _startupTab = kotlinx.coroutines.flow.MutableStateFlow("schedule")
    val startupTab: StateFlow<String> = _startupTab

    private val _timeFormat24h = kotlinx.coroutines.flow.MutableStateFlow(false)
    val timeFormat24h: StateFlow<Boolean> = _timeFormat24h

    private val _firstDayOfWeek = kotlinx.coroutines.flow.MutableStateFlow(1)
    val firstDayOfWeek: StateFlow<Int> = _firstDayOfWeek

    private val _festivalGreetings = kotlinx.coroutines.flow.MutableStateFlow(true)
    val festivalGreetings: StateFlow<Boolean> = _festivalGreetings

    private val _confirmBeforeDelete = kotlinx.coroutines.flow.MutableStateFlow(true)
    val confirmBeforeDelete: StateFlow<Boolean> = _confirmBeforeDelete

    private val _keepScreenOn = kotlinx.coroutines.flow.MutableStateFlow(false)
    val keepScreenOn: StateFlow<Boolean> = _keepScreenOn

    private val _updateAutoCheck = kotlinx.coroutines.flow.MutableStateFlow(true)
    val updateAutoCheck: StateFlow<Boolean> = _updateAutoCheck

    private val _updateWifiOnly = kotlinx.coroutines.flow.MutableStateFlow(false)
    val updateWifiOnly: StateFlow<Boolean> = _updateWifiOnly

    private val _updateLastCheck = kotlinx.coroutines.flow.MutableStateFlow(0L)
    val updateLastCheck: StateFlow<Long> = _updateLastCheck

    private val _updateSkippedVersion = kotlinx.coroutines.flow.MutableStateFlow("")
    val updateSkippedVersion: StateFlow<String> = _updateSkippedVersion

    fun setCurrentSemester(sem: Int) {
        _currentSemester.value = sem.coerceIn(1, 8)
        scope.launch { store.edit { it[KEY_CURRENT_SEMESTER] = _currentSemester.value } }
    }

    fun setPromptedPermissions(done: Boolean) {
        _promptedPermissions.value = done
        scope.launch { store.edit { it[KEY_PROMPTED_PERMS] = done } }
    }

    fun setStartupTab(route: String) {
        _startupTab.value = route
        scope.launch { store.edit { it[KEY_STARTUP_TAB] = route } }
    }

    fun setTimeFormat24h(enabled: Boolean) {
        _timeFormat24h.value = enabled
        scope.launch { store.edit { it[KEY_TIME_24H] = enabled } }
    }

    fun setFirstDayOfWeek(dow: Int) {
        _firstDayOfWeek.value = if (dow == 7) 7 else 1
        scope.launch { store.edit { it[KEY_FIRST_DAY] = _firstDayOfWeek.value } }
    }

    fun setFestivalGreetings(enabled: Boolean) {
        _festivalGreetings.value = enabled
        scope.launch { store.edit { it[KEY_FESTIVAL] = enabled } }
    }

    fun setConfirmBeforeDelete(enabled: Boolean) {
        _confirmBeforeDelete.value = enabled
        scope.launch { store.edit { it[KEY_CONFIRM_DELETE] = enabled } }
    }

    fun setKeepScreenOn(enabled: Boolean) {
        _keepScreenOn.value = enabled
        scope.launch { store.edit { it[KEY_KEEP_SCREEN_ON] = enabled } }
    }

    fun setUpdateAutoCheck(enabled: Boolean) {
        _updateAutoCheck.value = enabled
        scope.launch { store.edit { it[KEY_UPDATE_AUTO_CHECK] = enabled } }
    }

    fun setUpdateWifiOnly(enabled: Boolean) {
        _updateWifiOnly.value = enabled
        scope.launch { store.edit { it[KEY_UPDATE_WIFI_ONLY] = enabled } }
    }

    /** Records that an update check just ran (epoch millis). */
    fun markUpdateChecked(atMillis: Long = System.currentTimeMillis()) {
        _updateLastCheck.value = atMillis
        if (::store.isInitialized) {
            scope.launch { store.edit { it[KEY_UPDATE_LAST_CHECK] = atMillis } }
        }
    }

    fun setUpdateSkippedVersion(tag: String) {
        _updateSkippedVersion.value = tag
        scope.launch { store.edit { it[KEY_UPDATE_SKIPPED] = tag } }
    }

    /** Wipes every preference back to factory defaults (data tables untouched). */
    fun resetToDefaults() {
        scope.launch {
            store.edit { it.clear() }
        }
        _themeMode.value = THEME_CYBER
        _accentArgb.value = ACCENT_DYNAMIC
        _vibrantPop.value = false
        _appIcon.value = ICON_DEFAULT
        _notificationsEnabled.value = true
        _targetCgpa.value = 8.0f
        _smooth120.value = false
        _autoMute.value = false
        _biometricLock.value = false
        _marksStructure.value = MARKS_DETAILED
        _predictorFinalMax.value = 60
        _predictorTarget1.value = 90f
        _predictorTarget2.value = 80f
        _hapticsEnabled.value = true
        _hapticsIntensity.value = 1
        _itemStyles.value = emptyMap()
        _appFont.value = ""
        _currentSemester.value = 1
        _promptedPermissions.value = false
        _startupTab.value = "schedule"
        _timeFormat24h.value = false
        _firstDayOfWeek.value = 1
        _festivalGreetings.value = true
        _confirmBeforeDelete.value = true
        _keepScreenOn.value = false
        _updateAutoCheck.value = true
        _updateWifiOnly.value = false
        _updateLastCheck.value = 0L
        _updateSkippedVersion.value = ""
    }

}
