package com.gymvip.mobile.features.saas

import com.gymvip.mobile.data.local.GymVipDatabase
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
internal data class CachedWeek(val plan: WeeklyTrainingPlanDto, val pending: Boolean)

/** Local copies are account-scoped and never reported as server-confirmed. */
class WellnessWeekStore(private val database: GymVipDatabase) {
    private val json = Json { ignoreUnknownKeys = true }
    private val key = "wellness_weeks_v1_json"
    internal fun entries(accountId: String): List<CachedWeek> {
        require(accountId.isNotBlank())
        return database.gymVipDatabaseQueries.selectPreference(accountId, key).executeAsOneOrNull()
            ?.let { json.decodeFromString<List<CachedWeek>>(it) }.orEmpty()
    }
    fun plans(accountId: String): List<WeeklyTrainingPlanDto> = entries(accountId).map { it.plan }
    fun save(accountId: String, plan: WeeklyTrainingPlanDto, pending: Boolean, replacedId: String? = null) {
        require(plan.id.isNotBlank())
        database.transaction {
            val updated = listOf(CachedWeek(plan, pending)) + entries(accountId).filterNot { it.plan.id == plan.id || it.plan.id == replacedId }
            database.gymVipDatabaseQueries.upsertPreference(accountId, key, json.encodeToString(updated))
        }
    }
    fun merge(accountId: String, remote: List<WeeklyTrainingPlanDto>): List<WeeklyTrainingPlanDto> {
        database.transaction {
            val pending = entries(accountId).filter { it.pending }
            val updated = (pending + remote.map { CachedWeek(it, false) }).distinctBy { it.plan.id }
            database.gymVipDatabaseQueries.upsertPreference(accountId, key, json.encodeToString(updated))
        }
        return plans(accountId)
    }
}
