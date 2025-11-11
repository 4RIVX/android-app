package com.example.trailmate

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface RunDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRun(run: RunEntity)

    @Query("SELECT * FROM runs ORDER BY timestamp DESC")
    fun getAllRuns(): Flow<List<RunEntity>>

    @Query("SELECT * FROM runs WHERE isSynced = 0")
    suspend fun getUnsyncedRuns(): List<RunEntity>

    @Update
    suspend fun updateRun(run: RunEntity)

    @Delete
    suspend fun deleteRun(run: RunEntity)

    @Query("SELECT SUM(distanceMeters) FROM runs")
    fun getTotalDistance(): Flow<Float?>

    @Query("SELECT SUM(durationMillis) FROM runs")
    fun getTotalDuration(): Flow<Long?>
}
