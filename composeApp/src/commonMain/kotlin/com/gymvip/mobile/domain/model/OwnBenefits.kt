package com.gymvip.mobile.domain.model

import com.gymvip.mobile.domain.error.AppError

val benefitCategories = mapOf("TRAINING" to "Entrenamiento", "WELLBEING" to "Bienestar", "EXPERIENCE" to "Experiencias")
val benefitSortOrders = mapOf("NEWEST" to "Más recientes", "COST_ASC" to "Menos puntos primero")
val benefitRequestStates = mapOf("REQUESTED" to "Pendiente de cumplimiento", "FULFILLED" to "Cumplido", "CANCELLED" to "Cancelado y puntos reintegrados")
val benefitEligibility = mapOf("READY" to "Disponible en esta consulta", "ALREADY_REQUESTED" to "Ya tienes una solicitud no cancelada", "NOT_ENROLLED" to "Requiere inscripción voluntaria en puntos", "TIER_REVIEW" to "El nivel requiere revisión del gimnasio", "LEVEL_REQUIRED" to "Todavía no alcanzas el nivel mínimo", "NO_CAPACITY" to "Sin cupos", "LOW_POINTS" to "Puntos insuficientes", "UNAVAILABLE" to "No disponible")
data class BenefitPreferences(val categories: List<String>, val sortOrder: String, val onlyAffordable: Boolean, val revision: Int)
data class OwnBenefit(val id: String, val code: String, val title: String, val terms: String, val category: String, val pointsCost: Int, val capacity: Int, val remaining: Int, val minimumTier: String, val expiresOn: String, val status: String, val revision: Int, val canRequest: Boolean, val eligibility: String)
data class OwnBenefitRequest(val id: String, val code: String, val benefitId: String, val title: String, val terms: String, val expiresOn: String, val pointsCost: Int, val status: String, val revision: Int, val branchName: String, val canCancel: Boolean, val appointment: BenefitAppointment? = null)
data class OwnBenefits(val accountId: String, val clientId: String, val organizationId: String, val branchId: String, val branchName: String, val generatedAt: String, val today: String, val enrolled: Boolean, val pointsBalance: Int, val balanceRevision: Int, val preferences: BenefitPreferences, val items: List<OwnBenefit>, val page: Int, val hasNext: Boolean, val requests: List<OwnBenefitRequest>, val requestPage: Int, val hasMoreRequests: Boolean, val sourceOrigin: String, val isCached: Boolean = false)
data class BenefitDraft(val accountId: String, val sourceOrigin: String, val clientId: String, val organizationId: String, val branchId: String, val action: String, val entityId: String?, val expectedRevision: Int, val expectedBalanceRevision: Int?, val categories: List<String>?, val sortOrder: String?, val onlyAffordable: Boolean?, val label: String, val pointsCost: Int?)
data class PendingBenefitAction(val action: String, val label: String, val preparedAt: String)

fun prepareBenefitAction(snapshot: OwnBenefits, action: String, entityId: String? = null, preferences: BenefitPreferences? = null): BenefitDraft {
    fun invalid(): Nothing = throw AppError.Validation("Actualiza con conexión, revisa las condiciones y selecciona una operación disponible.")
    if (snapshot.isCached || action !in setOf("PREFERENCES", "REDEEM", "CANCEL")) invalid()
    var revision = 0; var balanceRevision: Int? = null; var label = "Preferencias de beneficios"; var cost: Int? = null
    if (action == "PREFERENCES") {
        val p = preferences ?: invalid()
        if (entityId != null || p.categories.isEmpty() || p.categories.size > 3 || p.categories.distinct().size != p.categories.size || !benefitCategories.keys.containsAll(p.categories) || p.sortOrder !in benefitSortOrders) invalid()
        if (p.categories.toSet() == snapshot.preferences.categories.toSet() && p.sortOrder == snapshot.preferences.sortOrder && p.onlyAffordable == snapshot.preferences.onlyAffordable) throw AppError.Validation("No hay cambios de personalización para guardar.")
        revision = snapshot.preferences.revision
    } else {
        balanceRevision = snapshot.balanceRevision
        if (action == "REDEEM") { val item = snapshot.items.firstOrNull { it.id == entityId } ?: invalid(); if (!item.canRequest || !snapshot.enrolled || item.pointsCost > snapshot.pointsBalance) invalid(); revision = item.revision; label = item.title; cost = item.pointsCost }
        else { val item = snapshot.requests.firstOrNull { it.id == entityId } ?: invalid(); if (!item.canCancel || item.status != "REQUESTED") invalid(); revision = item.revision; label = item.title; cost = item.pointsCost }
    }
    if (revision !in 0..2147483646 || balanceRevision != null && balanceRevision !in 0..2147483646) invalid()
    return BenefitDraft(snapshot.accountId, snapshot.sourceOrigin, snapshot.clientId, snapshot.organizationId, snapshot.branchId, action, entityId, revision, balanceRevision, if (action == "PREFERENCES") preferences!!.categories.sorted() else null, if (action == "PREFERENCES") preferences!!.sortOrder else null, if (action == "PREFERENCES") preferences!!.onlyAffordable else null, label, cost)
}
