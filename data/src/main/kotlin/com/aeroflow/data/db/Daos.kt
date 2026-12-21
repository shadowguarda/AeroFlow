package com.aeroflow.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CustomGestureDao {
    @Query("SELECT * FROM custom_gestures ORDER BY updatedAtMs DESC")
    fun observeAll(): Flow<List<CustomGestureEntity>>

    @Query("SELECT * FROM custom_gestures ORDER BY updatedAtMs DESC")
    suspend fun getAll(): List<CustomGestureEntity>

    @Query("SELECT * FROM custom_gestures WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): CustomGestureEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: CustomGestureEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<CustomGestureEntity>)

    @Query("DELETE FROM custom_gestures WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM custom_gestures")
    suspend fun deleteAll()
}

@Dao
interface AppProfileDao {
    @Query("SELECT * FROM app_profiles ORDER BY isDefault DESC, priority DESC, name ASC")
    fun observeAll(): Flow<List<AppProfileEntity>>

    @Query("SELECT * FROM app_profiles ORDER BY isDefault DESC, priority DESC, name ASC")
    suspend fun getAll(): List<AppProfileEntity>

    @Query("SELECT * FROM app_profiles WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): AppProfileEntity?

    @Query("SELECT COUNT(*) FROM app_profiles")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: AppProfileEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<AppProfileEntity>)

    @Query("DELETE FROM app_profiles WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM app_profiles")
    suspend fun deleteAll()
}

@Dao
interface GestureHistoryDao {
    @Query("SELECT * FROM gesture_history ORDER BY timestampMs DESC LIMIT :limit")
    fun observeRecent(limit: Int = 50): Flow<List<GestureHistoryEntity>>

    @Query("SELECT * FROM gesture_history ORDER BY timestampMs DESC LIMIT :limit")
    suspend fun getRecent(limit: Int = 50): List<GestureHistoryEntity>

    @Insert
    suspend fun insert(entity: GestureHistoryEntity)

    @Query(
        "DELETE FROM gesture_history WHERE id NOT IN (" +
            "SELECT id FROM gesture_history ORDER BY timestampMs DESC LIMIT :keepCount" +
            ")"
    )
    suspend fun trimToLatest(keepCount: Int = 200)

    @Query("DELETE FROM gesture_history")
    suspend fun clear()
}
