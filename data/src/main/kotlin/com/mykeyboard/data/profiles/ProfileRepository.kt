package com.mykeyboard.data.profiles

import android.content.Context
import android.os.UserManager
import com.mykeyboard.core.coroutines.DispatcherProvider
import com.mykeyboard.core.model.BuiltInThemes
import com.mykeyboard.core.model.KeyboardProfile
import com.mykeyboard.core.model.LanguageId
import com.mykeyboard.core.model.LayoutFormFactor
import com.mykeyboard.core.model.TypingPreferences
import com.mykeyboard.data.database.AppDatabase
import com.mykeyboard.data.database.KeyboardProfileEntity
import com.mykeyboard.data.preferences.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject

interface ProfileRepository {
    val profiles: StateFlow<List<KeyboardProfile>>
    suspend fun switchProfile(profileId: Long): Result<KeyboardProfile>
    suspend fun createProfile(
        name: String,
        themeId: String?,
        language: LanguageId,
        typing: TypingPreferences,
        formFactor: LayoutFormFactor = LayoutFormFactor.DOCKED,
        gamingModeEnabled: Boolean = false
    ): Result<KeyboardProfile>

    suspend fun updateCurrentProfileFromSettings(): Result<Unit>
    suspend fun deleteProfile(profileId: Long)
}

class RoomProfileRepository(
    context: Context,
    private val databaseProvider: () -> AppDatabase,
    private val settingsRepository: SettingsRepository,
    private val dispatchers: DispatcherProvider
) : ProfileRepository {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + dispatchers.io)

    private val defaultProfile = KeyboardProfile(
        id = 1L,
        name = "Default",
        themeId = BuiltInThemes.Dark.id,
        language = LanguageId.ENGLISH,
        typing = TypingPreferences(),
        isDefault = true
    )

    private val _profiles = MutableStateFlow(listOf(defaultProfile))
    override val profiles: StateFlow<List<KeyboardProfile>> = _profiles.asStateFlow()

    @Volatile
    private var initialized = false

    init {
        ensureHydrated()
    }

    fun ensureHydrated() {
        if (initialized || !isUserUnlocked()) return
        synchronized(this) {
            if (initialized || !isUserUnlocked()) return
            initialized = true
        }
        scope.launch {
            val db = databaseProvider()
            val dao = db.profileDao()
            if (dao.count() == 0) {
                val now = System.currentTimeMillis()
                dao.upsert(defaultProfile.copy(createdAt = now, updatedAt = now).toEntity())
            }
            dao.observeAll().collect { rows ->
                val mapped = rows.mapNotNull { runCatching { it.toModel() }.getOrNull() }
                _profiles.value = mapped.ifEmpty { listOf(defaultProfile) }
            }
        }
    }

    override suspend fun switchProfile(profileId: Long): Result<KeyboardProfile> {
        val target = _profiles.value.firstOrNull { it.id == profileId }
            ?: if (isUserUnlocked()) {
                databaseProvider().profileDao().getById(profileId)?.toModel()
            } else {
                null
            }
            ?: return Result.failure(IllegalArgumentException("Profile not found"))

        settingsRepository.update { current ->
            val ensuredEnabled = if (target.language in current.enabledLanguages) {
                current.enabledLanguages
            } else {
                current.enabledLanguages + target.language
            }
            current.copy(
                language = current.language.copy(
                    activeLanguage = target.language,
                    enabledLanguages = ensuredEnabled
                ),
                typing = target.typing,
                appearance = current.appearance.copy(
                    activeThemeId = target.themeId ?: BuiltInThemes.Dark.id,
                    activeProfileId = target.id
                ),
                advanced = current.advanced.copy(
                    formFactor = target.formFactor,
                    gamingModeEnabled = target.gamingModeEnabled
                )
            )
        }
        return Result.success(target)
    }

    override suspend fun createProfile(
        name: String,
        themeId: String?,
        language: LanguageId,
        typing: TypingPreferences,
        formFactor: LayoutFormFactor,
        gamingModeEnabled: Boolean
    ): Result<KeyboardProfile> {
        if (!isUserUnlocked()) return Result.failure(IllegalStateException("Device is locked"))
        ensureHydrated()
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return Result.failure(IllegalArgumentException("Profile name required"))
        return runCatching {
            val now = System.currentTimeMillis()
            val model = KeyboardProfile(
                id = 0L,
                name = trimmed,
                themeId = themeId ?: BuiltInThemes.Dark.id,
                language = language,
                typing = typing,
                formFactor = formFactor,
                gamingModeEnabled = gamingModeEnabled,
                isDefault = false,
                createdAt = now,
                updatedAt = now
            )
            val insertedId = databaseProvider().profileDao().insert(model.toEntity())
            model.copy(id = insertedId)
        }
    }

    override suspend fun updateCurrentProfileFromSettings(): Result<Unit> {
        if (!isUserUnlocked()) return Result.success(Unit)
        ensureHydrated()
        val settings = settingsRepository.settings.value
        val existing = _profiles.value.firstOrNull { it.id == settings.activeProfileId }
            ?: return Result.success(Unit)
        return runCatching {
            val updated = existing.copy(
                themeId = settings.activeThemeId,
                language = settings.activeLanguage,
                typing = settings.typing,
                formFactor = settings.advanced.formFactor,
                gamingModeEnabled = settings.advanced.gamingModeEnabled,
                updatedAt = System.currentTimeMillis()
            )
            databaseProvider().profileDao().upsert(updated.toEntity())
            Unit
        }
    }

    override suspend fun deleteProfile(profileId: Long) {
        if (!isUserUnlocked()) return
        ensureHydrated()
        val target = _profiles.value.firstOrNull { it.id == profileId } ?: return
        if (target.isDefault) return
        databaseProvider().profileDao().deleteNonDefault(profileId)
        if (settingsRepository.settings.value.activeProfileId == profileId) {
            switchProfile(_profiles.value.first { it.isDefault }.id)
        }
    }

    private fun isUserUnlocked(): Boolean {
        val um = appContext.getSystemService(UserManager::class.java) ?: return true
        return um.isUserUnlocked
    }
}

internal fun KeyboardProfile.toEntity(): KeyboardProfileEntity {
    val json = JSONObject().apply {
        put("keySizeScale", typing.keySizeScale.toDouble())
        put("keyboardHeightScale", typing.keyboardHeightScale.toDouble())
        put("featureHubHeightScale", typing.featureHubHeightScale.toDouble())
        put("featureHubBottomPaddingDp", typing.featureHubBottomPaddingDp.toDouble())
        put("hapticEnabled", typing.hapticEnabled)
        put("hapticIntensity", typing.hapticIntensity.toDouble())
        put("soundEnabled", typing.soundEnabled)
        put("soundVolume", typing.soundVolume.toDouble())
        put("longPressDelayMs", typing.longPressDelayMs)
        put("backspaceRepeatIntervalMs", typing.backspaceRepeatIntervalMs)
        put("showKeyPreviewPopup", typing.showKeyPreviewPopup)
        put("formFactor", formFactor.name)
        put("gamingModeEnabled", gamingModeEnabled)
    }.toString()
    return KeyboardProfileEntity(
        id = id,
        name = name,
        themeId = themeId,
        language = language.bcp47,
        settingsJson = json,
        isDefault = isDefault,
        createdAt = createdAt,
        updatedAt = updatedAt
    )
}

internal fun KeyboardProfileEntity.toModel(): KeyboardProfile {
    val obj = JSONObject(settingsJson)
    val parsedLang = LanguageId.entries.firstOrNull { it.bcp47 == language } ?: LanguageId.ENGLISH
    val typing = TypingPreferences(
        keySizeScale = obj.optDouble("keySizeScale", 1.0).toFloat(),
        keyboardHeightScale = obj.optDouble("keyboardHeightScale", 1.0).toFloat(),
        featureHubHeightScale = obj.optDouble("featureHubHeightScale", 1.0).toFloat(),
        featureHubBottomPaddingDp = obj.optDouble("featureHubBottomPaddingDp", 5.0).toFloat(),
        hapticEnabled = obj.optBoolean("hapticEnabled", true),
        hapticIntensity = obj.optDouble("hapticIntensity", 0.6).toFloat(),
        soundEnabled = obj.optBoolean("soundEnabled", false),
        soundVolume = obj.optDouble("soundVolume", 0.5).toFloat(),
        longPressDelayMs = obj.optLong("longPressDelayMs", 350L),
        backspaceRepeatIntervalMs = obj.optLong("backspaceRepeatIntervalMs", 55L),
        showKeyPreviewPopup = obj.optBoolean("showKeyPreviewPopup", true)
    )
    val parsedFormFactor = obj.optString("formFactor", LayoutFormFactor.DOCKED.name).let {
        runCatching { LayoutFormFactor.valueOf(it) }.getOrDefault(LayoutFormFactor.DOCKED)
    }
    val gaming = obj.optBoolean("gamingModeEnabled", false)
    return KeyboardProfile(
        id = id,
        name = name,
        themeId = themeId,
        language = parsedLang,
        typing = typing,
        formFactor = parsedFormFactor,
        gamingModeEnabled = gaming,
        isDefault = isDefault,
        createdAt = createdAt,
        updatedAt = updatedAt
    )
}
