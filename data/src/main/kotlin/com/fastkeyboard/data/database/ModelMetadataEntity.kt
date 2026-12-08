package com.fastkeyboard.data.database

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "model_metadata")
data class ModelMetadataEntity(
    @PrimaryKey
    val id: String,
    @ColumnInfo(name = "model_name")
    val modelName: String,
    @ColumnInfo(name = "model_version")
    val modelVersion: String,
    @ColumnInfo(name = "model_type")
    val modelType: String,
    @ColumnInfo(name = "local_path")
    val localPath: String,
    @ColumnInfo(name = "file_size")
    val fileSize: Long,
    val checksum: String,
    @ColumnInfo(name = "is_installed")
    val isInstalled: Boolean,
    @ColumnInfo(name = "created_at")
    val createdAt: Long
)

@Dao
interface ModelMetadataDao {
    @Query("SELECT * FROM model_metadata ORDER BY is_installed DESC, model_name ASC")
    fun observeAll(): Flow<List<ModelMetadataEntity>>

    @Query("SELECT * FROM model_metadata WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ModelMetadataEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(items: List<ModelMetadataEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: ModelMetadataEntity)

    @Query("DELETE FROM model_metadata WHERE id = :id")
    suspend fun deleteById(id: String)
}
