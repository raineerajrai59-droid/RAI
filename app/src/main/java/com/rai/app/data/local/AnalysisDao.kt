package com.rai.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AnalysisDao {

    @Query("SELECT * FROM analysis_records ORDER BY timestampMillis DESC")
    fun observeAll(): Flow<List<AnalysisEntity>>

    @Query("SELECT * FROM analysis_records ORDER BY timestampMillis DESC")
    suspend fun getAllSnapshot(): List<AnalysisEntity>

    @Query("SELECT * FROM analysis_records ORDER BY timestampMillis DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<AnalysisEntity>>

    @Query("SELECT * FROM analysis_records WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): AnalysisEntity?

    @Query("SELECT COUNT(*) FROM analysis_records")
    fun observeCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: AnalysisEntity)

    @Query("DELETE FROM analysis_records WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM analysis_records")
    suspend fun deleteAll()
}
