package com.aeroflow.data.db

import com.aeroflow.core.model.AppProfile
import com.aeroflow.core.ports.ProfileRepository
import com.aeroflow.core.util.AeroResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class RoomProfileRepository(
    private val dao: AppProfileDao
) : ProfileRepository {

    private val seedMutex = Mutex()

    private suspend fun ensureSeeded() {
        if (dao.count() > 0) return
        seedMutex.withLock {
            if (dao.count() == 0) {
                val starters = StarterProfiles.createAll()
                dao.upsertAll(starters.mapIndexed { idx, profile ->
                    val priority = if (profile.isDefault) -1 else 100 - idx
                    AppProfileEntity.fromDomain(profile, priority = priority)
                })
            }
        }
    }

    override fun observeProfiles(): Flow<List<AppProfile>> =
        dao.observeAll()
            .onStart { ensureSeeded() }
            .map { entities -> entities.map { it.toDomain() } }

    override suspend fun getAllProfiles(): List<AppProfile> {
        ensureSeeded()
        return dao.getAll().map { it.toDomain() }
    }

    override suspend fun getProfileById(id: String): AppProfile? {
        ensureSeeded()
        return dao.getById(id)?.toDomain()
    }

    override suspend fun findProfileForPackage(packageName: String): AppProfile? {
        ensureSeeded()
        val entities = dao.getAll()
        if (packageName.isNotBlank()) {
            val matching = entities
                .filter { !it.isDefault && it.enabled }
                .map { it to it.toDomain() }
                .filter { (_, profile) -> packageName in profile.targetPackages }
                .maxByOrNull { (entity, _) -> entity.priority }
            if (matching != null) return matching.second
        }
        return entities.firstOrNull { it.isDefault }?.toDomain()
    }

    override suspend fun upsertProfile(profile: AppProfile): AeroResult<Unit> = runCatching {
        ensureSeeded()
        require(profile.id.isNotBlank()) { "Profile id cannot be blank" }
        require(profile.name.isNotBlank()) { "Profile name cannot be blank" }
        val existingPriority = dao.getById(profile.id)?.priority
        val priority = existingPriority ?: if (profile.isDefault) -1 else 10
        dao.upsert(AppProfileEntity.fromDomain(profile, priority = priority))
    }.fold(
        onSuccess = { AeroResult.Success(Unit) },
        onFailure = { AeroResult.Error(it.message ?: "Failed to save profile", it) }
    )

    override suspend fun deleteProfile(id: String): AeroResult<Unit> = runCatching {
        val target = dao.getById(id)
        if (target?.isDefault == true) {
            throw IllegalArgumentException("The Global Default profile cannot be deleted.")
        }
        dao.deleteById(id)
    }.fold(
        onSuccess = { AeroResult.Success(Unit) },
        onFailure = { AeroResult.Error(it.message ?: "Failed to delete profile", it) }
    )

    override suspend fun resetDefaults(): AeroResult<Unit> = runCatching {
        dao.deleteAll()
        val starters = StarterProfiles.createAll()
        dao.upsertAll(starters.mapIndexed { idx, profile ->
            val priority = if (profile.isDefault) -1 else 100 - idx
            AppProfileEntity.fromDomain(profile, priority = priority)
        })
    }.fold(
        onSuccess = { AeroResult.Success(Unit) },
        onFailure = { AeroResult.Error(it.message ?: "Failed to reset starter profiles", it) }
    )
}
