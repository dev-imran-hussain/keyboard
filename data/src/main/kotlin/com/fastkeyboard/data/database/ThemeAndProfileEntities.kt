package com.fastkeyboard.data.database

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "themes")
data class ThemeEntity(
    @PrimaryKey
    val id: String,
    val name: String,
    val type: String,
    @ColumnInfo(name = "background_path")
    val backgroundPath: String?,
    @ColumnInfo(name = "font_name")
    val fontName: String?,
    @ColumnInfo(name = "custom_font_path")
    val customFontPath: String?,
    @ColumnInfo(name = "key_style")
    val keyStyle: String,
    val transparency: Float,
    @ColumnInfo(name = "show_key_borders")
    val showKeyBorders: Boolean,
    @ColumnInfo(name = "is_rgb_animated")
    val isRgbAnimated: Boolean,
    @ColumnInfo(name = "is_built_in")
    val isBuiltIn: Boolean,
    @ColumnInfo(name = "palette_json")
    val paletteJson: String,
    @ColumnInfo(name = "created_at")
    val createdAt: Long
)

@Entity(
    tableName = "keyboard_profiles",
    foreignKeys = [
        ForeignKey(
            entity = ThemeEntity::class,
            parentColumns = ["id"],
            childColumns = ["theme_id"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["theme_id"], name = "idx_profile_theme_id"),
        Index(value = ["name"], unique = true, name = "idx_profile_name")
    ]
)
data class KeyboardProfileEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    @ColumnInfo(name = "theme_id")
    val themeId: String?,
    val language: String,
    @ColumnInfo(name = "settings_json")
    val settingsJson: String,
    @ColumnInfo(name = "is_default")
    val isDefault: Boolean,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long
)

@Dao
interface ThemeDao {
    @Query("SELECT * FROM themes ORDER BY is_built_in DESC, created_at ASC")
    fun observeAll(): Flow<List<ThemeEntity>>

    @Query("SELECT * FROM themes WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ThemeEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ThemeEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(entities: List<ThemeEntity>)

    @Query("DELETE FROM themes WHERE id = :id AND is_built_in = 0")
    suspend fun deleteCustom(id: String)
}

@Dao
interface ProfileDao {
    @Query("SELECT * FROM keyboard_profiles ORDER BY is_default DESC, id ASC")
    fun observeAll(): Flow<List<KeyboardProfileEntity>>

    @Query("SELECT * FROM keyboard_profiles WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): KeyboardProfileEntity?

    @Query("SELECT COUNT(*) FROM keyboard_profiles")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: KeyboardProfileEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: KeyboardProfileEntity): Long

    @Query("DELETE FROM keyboard_profiles WHERE id = :id AND is_default = 0")
    suspend fun deleteNonDefault(id: Long)
}
