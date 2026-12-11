package com.glasscanvas.app.data.db

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface PresetDao {
    @Query("SELECT * FROM presets ORDER BY isBuiltIn DESC, updatedAtEpochMs DESC, name ASC")
    fun observeAll(): Flow<List<PresetEntity>>

    @Query("SELECT * FROM presets ORDER BY isBuiltIn DESC, updatedAtEpochMs DESC, name ASC")
    suspend fun getAll(): List<PresetEntity>

    @Query("SELECT * FROM presets WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): PresetEntity?

    @Query("SELECT COUNT(*) FROM presets")
    suspend fun count(): Int

    @Upsert
    suspend fun upsert(entity: PresetEntity)

    @Upsert
    suspend fun upsertAll(entities: List<PresetEntity>)

    @Query("DELETE FROM presets WHERE id = :id")
    suspend fun deleteById(id: String)
}
