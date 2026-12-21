package com.aeroflow.data.db

import com.aeroflow.core.model.CustomGestureDefinition
import com.aeroflow.core.ports.CustomGestureRepository
import com.aeroflow.core.util.AeroResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomCustomGestureRepository(
    private val dao: CustomGestureDao
) : CustomGestureRepository {

    override fun observeCustomGestures(): Flow<List<CustomGestureDefinition>> =
        dao.observeAll().map { entities -> entities.map { it.toDomain() } }

    override suspend fun getAllCustomGestures(): List<CustomGestureDefinition> =
        dao.getAll().map { it.toDomain() }

    override suspend fun getById(id: String): CustomGestureDefinition? =
        dao.getById(id)?.toDomain()

    override suspend fun upsert(definition: CustomGestureDefinition): AeroResult<Unit> = runCatching {
        require(definition.id.isNotBlank()) { "Custom gesture id cannot be blank" }
        require(definition.name.isNotBlank()) { "Custom gesture name cannot be blank" }
        require(definition.threshold in 0.1f..1.0f) { "Threshold must be between 0.1 and 1.0" }
        dao.upsert(CustomGestureEntity.fromDomain(definition))
    }.fold(
        onSuccess = { AeroResult.Success(Unit) },
        onFailure = { AeroResult.Error(it.message ?: "Failed to save custom gesture", it) }
    )

    override suspend fun delete(id: String): AeroResult<Unit> = runCatching {
        dao.deleteById(id)
    }.fold(
        onSuccess = { AeroResult.Success(Unit) },
        onFailure = { AeroResult.Error(it.message ?: "Failed to delete custom gesture", it) }
    )

    suspend fun deleteAll(): AeroResult<Unit> = runCatching {
        dao.deleteAll()
    }.fold(
        onSuccess = { AeroResult.Success(Unit) },
        onFailure = { AeroResult.Error(it.message ?: "Failed to delete all custom gestures", it) }
    )
}
