package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.data.model.ActionLogEntity
import com.example.data.model.ModelProfileEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DeskDiveDao {
    @Query("SELECT * FROM model_profiles ORDER BY isActive DESC, id ASC")
    fun observeModelProfiles(): Flow<List<ModelProfileEntity>>

    @Query("SELECT * FROM model_profiles")
    suspend fun getAllModelProfilesOnce(): List<ModelProfileEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProfile(profile: ModelProfileEntity): Long

    @Update
    suspend fun updateProfile(profile: ModelProfileEntity)

    @Query("DELETE FROM model_profiles WHERE id = :id")
    suspend fun deleteProfileById(id: Int)

    @Query("UPDATE model_profiles SET isActive = (id = :activeId)")
    suspend fun setActiveProfile(activeId: Int)

    @Transaction
    suspend fun activateProfile(activeId: Int) {
        setActiveProfile(activeId)
    }

    @Query("SELECT * FROM action_logs ORDER BY timestamp DESC LIMIT 100")
    fun observeActionLogs(): Flow<List<ActionLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertActionLog(log: ActionLogEntity)

    @Query("DELETE FROM action_logs")
    suspend fun clearActionLogs()
}
