package com.mykeyboard.data.themes

import android.content.Context
import android.net.Uri
import android.os.UserManager
import com.mykeyboard.core.coroutines.DispatcherProvider
import com.mykeyboard.core.model.BuiltInThemes
import com.mykeyboard.core.model.FontOption
import com.mykeyboard.core.model.ImportedFontItem
import com.mykeyboard.core.model.KeyStyle
import com.mykeyboard.core.model.ThemeConfig
import com.mykeyboard.core.model.ThemeType
import com.mykeyboard.data.database.AppDatabase
import com.mykeyboard.data.database.ThemeEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.UUID

interface ThemeRepository {
    val themes: StateFlow<List<ThemeConfig>>
    val customFonts: StateFlow<List<ImportedFontItem>>
    fun getThemeOrDefault(themeId: String): ThemeConfig
    suspend fun createCustomPhotoTheme(
        name: String,
        sourceUri: Uri,
        keyStyle: KeyStyle,
        transparency: Float,
        showKeyBorders: Boolean,
        fontName: String,
        customFontPath: String?
    ): Result<ThemeConfig>

    suspend fun saveCustomTheme(theme: ThemeConfig): Result<ThemeConfig>
    suspend fun importCustomFont(sourceUri: Uri): Result<String>
    suspend fun deleteCustomFont(relativePath: String)
    suspend fun deleteCustomTheme(themeId: String)
    fun resolveBackgroundPath(relativePath: String?): String?
    fun resolveFontPath(relativePath: String?): String?
}

class InMemoryThemeRepository(
    initialThemes: List<ThemeConfig> = BuiltInThemes.all
) : ThemeRepository {
    private val _themes = MutableStateFlow(initialThemes)
    override val themes: StateFlow<List<ThemeConfig>> = _themes.asStateFlow()
    private val _customFonts = MutableStateFlow<List<ImportedFontItem>>(emptyList())
    override val customFonts: StateFlow<List<ImportedFontItem>> = _customFonts.asStateFlow()

    override fun getThemeOrDefault(themeId: String): ThemeConfig {
        return _themes.value.firstOrNull { it.id == themeId } ?: BuiltInThemes.Dark
    }

    override suspend fun createCustomPhotoTheme(
        name: String,
        sourceUri: Uri,
        keyStyle: KeyStyle,
        transparency: Float,
        showKeyBorders: Boolean,
        fontName: String,
        customFontPath: String?
    ): Result<ThemeConfig> = Result.failure(UnsupportedOperationException("Use RoomThemeRepository"))

    override suspend fun saveCustomTheme(theme: ThemeConfig): Result<ThemeConfig> {
        _themes.value = (_themes.value.filterNot { it.id == theme.id } + theme)
        return Result.success(theme)
    }

    override suspend fun importCustomFont(sourceUri: Uri): Result<String> =
        Result.failure(UnsupportedOperationException("Use RoomThemeRepository"))

    override suspend fun deleteCustomFont(relativePath: String) {
        _customFonts.value = _customFonts.value.filterNot { it.relativePath == relativePath }
    }

    override suspend fun deleteCustomTheme(themeId: String) {
        _themes.value = _themes.value.filterNot { it.id == themeId && !it.isBuiltIn }
    }

    override fun resolveBackgroundPath(relativePath: String?): String? = null
    override fun resolveFontPath(relativePath: String?): String? = null
}

class RoomThemeRepository(
    context: Context,
    private val databaseProvider: () -> AppDatabase,
    private val assetStorage: ThemeAssetStorage,
    private val dispatchers: DispatcherProvider
) : ThemeRepository {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + dispatchers.io)
    private val _themes = MutableStateFlow(BuiltInThemes.all)
    override val themes: StateFlow<List<ThemeConfig>> = _themes.asStateFlow()
    private val _customFonts = MutableStateFlow(assetStorage.listCustomFonts())
    override val customFonts: StateFlow<List<ImportedFontItem>> = _customFonts.asStateFlow()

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
            val dao = databaseProvider().themeDao()
            dao.insertAllIgnore(BuiltInThemes.all.map { it.toEntity() })
            dao.observeAll().collect { rows ->
                val mapped = rows.mapNotNull { runCatching { it.toConfig() }.getOrNull() }
                _themes.value = if (mapped.isEmpty()) BuiltInThemes.all else mapped
            }
        }
    }

    override fun getThemeOrDefault(themeId: String): ThemeConfig {
        val candidate = _themes.value.firstOrNull { it.id == themeId } ?: return BuiltInThemes.Dark
        if (candidate.type == ThemeType.CUSTOM_PHOTO) {
            val file = assetStorage.resolveAssetFile(candidate.backgroundPath)
            if (file == null) {
                return BuiltInThemes.Dark
            }
        }
        return candidate
    }

    override suspend fun createCustomPhotoTheme(
        name: String,
        sourceUri: Uri,
        keyStyle: KeyStyle,
        transparency: Float,
        showKeyBorders: Boolean,
        fontName: String,
        customFontPath: String?
    ): Result<ThemeConfig> {
        val imported = assetStorage.importBackgroundFromUri(sourceUri).getOrElse {
            return Result.failure(it)
        }
        val base = if (imported.isLightImage) BuiltInThemes.Light else BuiltInThemes.Dark
        val theme = ThemeConfig(
            id = "custom_${UUID.randomUUID()}",
            name = name.trim().ifEmpty { "Custom Photo" },
            type = ThemeType.CUSTOM_PHOTO,
            backgroundPath = imported.relativePath,
            fontName = fontName,
            customFontPath = customFontPath,
            keyStyle = keyStyle,
            transparency = transparency.coerceIn(0.05f, 0.85f),
            showKeyBorders = showKeyBorders,
            isRgbAnimated = false,
            isBuiltIn = false,
            backgroundColor = base.backgroundColor,
            backgroundSecondaryColor = base.backgroundColor,
            keyBackgroundColor = base.keyBackgroundColor,
            functionalKeyBackgroundColor = base.functionalKeyBackgroundColor,
            keyPressedColor = base.keyPressedColor,
            keyTextColor = base.keyTextColor,
            functionalKeyTextColor = base.functionalKeyTextColor,
            accentColor = base.accentColor,
            keyBorderColor = base.keyBorderColor,
            createdAt = System.currentTimeMillis()
        )
        return saveCustomTheme(theme)
    }

    override suspend fun saveCustomTheme(theme: ThemeConfig): Result<ThemeConfig> {
        if (!isUserUnlocked()) return Result.failure(IllegalStateException("Device is locked"))
        ensureHydrated()
        return runCatching {
            val cleanTheme = theme.copy(
                id = theme.id.ifBlank { "custom_${UUID.randomUUID()}" },
                isBuiltIn = false,
                transparency = theme.transparency.coerceIn(0f, 0.88f),
                createdAt = if (theme.createdAt > 0L) theme.createdAt else System.currentTimeMillis()
            )
            databaseProvider().themeDao().upsert(cleanTheme.toEntity())
            _themes.value = _themes.value.filterNot { it.id == cleanTheme.id } + cleanTheme
            cleanTheme
        }
    }

    override suspend fun importCustomFont(sourceUri: Uri): Result<String> {
        return assetStorage.importFontFromUri(sourceUri).onSuccess {
            _customFonts.value = assetStorage.listCustomFonts()
        }
    }

    override suspend fun deleteCustomFont(relativePath: String) {
        assetStorage.deleteAsset(relativePath)
        _customFonts.value = assetStorage.listCustomFonts()
    }

    override suspend fun deleteCustomTheme(themeId: String) {
        if (!isUserUnlocked()) return
        ensureHydrated()
        val existing = databaseProvider().themeDao().getById(themeId) ?: return
        if (existing.isBuiltIn) return
        databaseProvider().themeDao().deleteCustom(themeId)
        assetStorage.deleteAsset(existing.backgroundPath)
        assetStorage.deleteAsset(existing.customFontPath)
    }

    override fun resolveBackgroundPath(relativePath: String?): String? {
        return assetStorage.resolveAssetFile(relativePath)?.absolutePath
    }

    override fun resolveFontPath(relativePath: String?): String? {
        return assetStorage.resolveAssetFile(relativePath)?.absolutePath
    }

    private fun isUserUnlocked(): Boolean {
        val um = appContext.getSystemService(UserManager::class.java) ?: return true
        return um.isUserUnlocked
    }
}

internal fun ThemeConfig.toEntity(): ThemeEntity {
    val json = JSONObject().apply {
        put("bg", backgroundColor)
        put("bg2", backgroundSecondaryColor)
        put("keyBg", keyBackgroundColor)
        put("funcBg", functionalKeyBackgroundColor)
        put("pressed", keyPressedColor)
        put("text", keyTextColor)
        put("funcText", functionalKeyTextColor)
        put("accent", accentColor)
        put("border", keyBorderColor)
    }.toString()
    return ThemeEntity(
        id = id,
        name = name,
        type = type.name,
        backgroundPath = backgroundPath,
        fontName = fontName,
        customFontPath = customFontPath,
        keyStyle = keyStyle.name,
        transparency = transparency,
        showKeyBorders = showKeyBorders,
        isRgbAnimated = isRgbAnimated,
        isBuiltIn = isBuiltIn,
        paletteJson = json,
        createdAt = createdAt
    )
}

internal fun ThemeEntity.toConfig(): ThemeConfig {
    val obj = JSONObject(paletteJson)
    val parsedType = runCatching { ThemeType.valueOf(type) }.getOrDefault(ThemeType.DARK)
    val parsedStyle = runCatching { KeyStyle.valueOf(keyStyle) }.getOrDefault(KeyStyle.ROUNDED)
    return ThemeConfig(
        id = id,
        name = name,
        type = parsedType,
        backgroundPath = backgroundPath,
        fontName = fontName ?: FontOption.DEFAULT.id,
        customFontPath = customFontPath,
        keyStyle = parsedStyle,
        transparency = transparency,
        showKeyBorders = showKeyBorders,
        isRgbAnimated = isRgbAnimated,
        isBuiltIn = isBuiltIn,
        backgroundColor = obj.optInt("bg", BuiltInThemes.Dark.backgroundColor),
        backgroundSecondaryColor = obj.optInt("bg2", BuiltInThemes.Dark.backgroundColor),
        keyBackgroundColor = obj.optInt("keyBg", BuiltInThemes.Dark.keyBackgroundColor),
        functionalKeyBackgroundColor = obj.optInt("funcBg", BuiltInThemes.Dark.functionalKeyBackgroundColor),
        keyPressedColor = obj.optInt("pressed", BuiltInThemes.Dark.keyPressedColor),
        keyTextColor = obj.optInt("text", BuiltInThemes.Dark.keyTextColor),
        functionalKeyTextColor = obj.optInt("funcText", BuiltInThemes.Dark.functionalKeyTextColor),
        accentColor = obj.optInt("accent", BuiltInThemes.Dark.accentColor),
        keyBorderColor = obj.optInt("border", BuiltInThemes.Dark.keyBorderColor),
        createdAt = createdAt
    )
}
