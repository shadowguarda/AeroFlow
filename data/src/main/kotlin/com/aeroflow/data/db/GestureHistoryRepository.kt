package com.aeroflow.data.db

import com.aeroflow.core.util.AeroResult
import kotlinx.coroutines.flow.Flow

class GestureHistoryRepository(
    private val dao: GestureHistoryDao,
    private val maxRetentionCount: Int = 200
) {
    fun observeRecent(limit: Int = 50): Flow<List<GestureHistoryEntity>> =
        dao.observeRecent(limit)

    suspend fun getRecent(limit: Int = 50): List<GestureHistoryEntity> =
        dao.getRecent(limit)

    suspend fun record(
        gestureName: String,
        gestureKey: String,
        confidence: Float,
        actionName: String,
        appPackage: String,
        timestampMs: Long = System.currentTimeMillis()
    ) {
        dao.insert(
            GestureHistoryEntity(
                timestampMs = timestampMs,
                gestureName = gestureName,
                gestureKey = gestureKey,
                confidence = confidence.coerceIn(0f, 1f),
                actionName = actionName,
                appPackage = appPackage
            )
        )
        dao.trimToLatest(maxRetentionCount)
    }

    suspend fun clear(): AeroResult<Unit> = runCatching {
        dao.clear()
    }.fold(
        onSuccess = { AeroResult.Success(Unit) },
        onFailure = { AeroResult.Error(it.message ?: "Failed to clear gesture history", it) }
    )
}
