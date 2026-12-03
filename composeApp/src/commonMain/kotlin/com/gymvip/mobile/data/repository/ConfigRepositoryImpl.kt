package com.gymvip.mobile.data.repository

import com.gymvip.mobile.data.local.GymVipDatabase
import com.gymvip.mobile.domain.repository.ConfigRepository
import com.gymvip.mobile.domain.repository.PreferredBranch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class ConfigRepositoryImpl(private val database: GymVipDatabase) : ConfigRepository {

    override val receptionWhatsAppNumber: String
        get() = com.gymvip.mobile.config.RuntimeSettings.receptionWhatsAppNumber

    private val _themePreference = MutableStateFlow("SYSTEM") // SYSTEM, DARK, LIGHT, DARK_GOLD
    private val _fontScale = MutableStateFlow(0f) // 0f = Sistema SO, 1.0f, 1.15f, 1.3f
    private val _highContrast = MutableStateFlow(false)
    private val _reduceMotion = MutableStateFlow(false)
    private val _showGuides = MutableStateFlow(true)
    private val preferredBranch = MutableStateFlow<PreferredBranch?>(null)
    private val accountMutex = Mutex()
    private val _lastSavedEpochMs = MutableStateFlow<Long?>(null)

    private val deviceScope = "__device__"
    private val deviceKeys = setOf("onboarding_completed", "permissions_explainer_completed")
    private var activeAccountId: String? = null
    private val avatarStore = mutableMapOf<String, String>()

    private val localDefaults = mapOf(
        "feature_promotions_highlight" to true,
        "feature_favorites_notes_enabled" to true,
        "feature_gym_explorer" to true,
        "feature_online_payments" to false,
        "feature_training" to true,
        "feature_trainer_booking" to false,
        "feature_group_classes" to true,
        "feature_rewards" to false,
        "feature_offline_workout" to true
    )

    private fun read(scope: String, key: String): String? =
        database.gymVipDatabaseQueries.selectPreference(scope, key).executeAsOneOrNull()

    private fun write(scope: String, key: String, value: String) {
        database.gymVipDatabaseQueries.upsertPreference(scope, key, value)
    }

    override suspend fun setActiveAccount(accountId: String?) = accountMutex.withLock {
        val resolved = accountId?.takeIf(String::isNotBlank)
        if (activeAccountId == resolved) return@withLock
        activeAccountId = resolved
        _themePreference.value = resolved?.let { read(it, "theme") }
            ?.takeIf { it in setOf("SYSTEM", "DARK", "LIGHT", "DARK_GOLD", "BLUE_DARK", "BLUE_LIGHT") } ?: "SYSTEM"
        _fontScale.value = resolved?.let { read(it, "font_scale") }
            ?.toFloatOrNull()?.let { if (it <= 0f) 0f else it.coerceIn(0.85f, 1.4f) } ?: 0f
        _highContrast.value = resolved?.let { read(it, "high_contrast") } == "true"
        _reduceMotion.value = resolved?.let { read(it, "reduce_motion") } == "true"
        _showGuides.value = resolved?.let { read(it, "show_guides") }?.toBooleanStrictOrNull() ?: true
        preferredBranch.value = resolved?.let { scope ->
            val branchId = read(scope, "preferred_branch_id")?.takeIf(String::isNotBlank) ?: return@let null
            val branchName = read(scope, "preferred_branch_name")?.takeIf(String::isNotBlank) ?: return@let null
            PreferredBranch(scope, branchId, branchName)
        }
        _lastSavedEpochMs.value = resolved?.let { read(it, "appearance_saved_at_ms") }?.toLongOrNull()
    }

    override suspend fun fetchNoticeBanner(): String? {
        val remoteNotice = com.gymvip.mobile.config.SafeRemoteConfig.getString("notice_banner_text", "")
        return if (remoteNotice.isNotBlank()) remoteNotice else null
    }

    override suspend fun isFeatureEnabled(featureKey: String, defaultValue: Boolean): Boolean {
        val remoteValue = com.gymvip.mobile.config.SafeRemoteConfig.getBoolean(featureKey, defaultValue)
        val value = localDefaults[featureKey]
        return if (value is Boolean && !remoteValue) defaultValue else remoteValue
    }

    private fun markSavedTimestamp(scope: String) {
        val now = kotlinx.datetime.Clock.System.now().toEpochMilliseconds()
        write(scope, "appearance_saved_at_ms", now.toString())
        _lastSavedEpochMs.value = now
    }

    override fun getLastSavedEpochMs(): Flow<Long?> = _lastSavedEpochMs.asStateFlow()

    override fun getThemePreference(): Flow<String> = _themePreference.asStateFlow()

    override suspend fun setThemePreference(theme: String) {
        if (theme in listOf("SYSTEM", "DARK", "LIGHT", "DARK_GOLD", "BLUE_DARK", "BLUE_LIGHT")) {
            val scope = activeAccountId ?: return
            write(scope, "theme", theme)
            _themePreference.value = theme
            markSavedTimestamp(scope)
        }
    }

    override fun getFontScale(): Flow<Float> = _fontScale.asStateFlow()

    override suspend fun setFontScale(scale: Float) {
        val scope = activeAccountId ?: return
        val valid = if (scale <= 0f) 0f else scale.coerceIn(0.85f, 1.4f)
        write(scope, "font_scale", valid.toString())
        _fontScale.value = valid
        markSavedTimestamp(scope)
    }

    override fun getHighContrast(): Flow<Boolean> = _highContrast.asStateFlow()

    override suspend fun setHighContrast(enabled: Boolean) {
        val scope = activeAccountId ?: return
        write(scope, "high_contrast", enabled.toString())
        _highContrast.value = enabled
        markSavedTimestamp(scope)
    }

    override fun getReduceMotion(): Flow<Boolean> = _reduceMotion.asStateFlow()

    override suspend fun setReduceMotion(enabled: Boolean) {
        val scope = activeAccountId ?: return
        write(scope, "reduce_motion", enabled.toString())
        _reduceMotion.value = enabled
        markSavedTimestamp(scope)
    }

    override fun getShowGuides(): Flow<Boolean> = _showGuides.asStateFlow()

    override suspend fun setShowGuides(enabled: Boolean) {
        _showGuides.value = enabled
        val scope = activeAccountId ?: return
        write(scope, "show_guides", enabled.toString())
        markSavedTimestamp(scope)
    }

    override suspend fun resetGuidesAndTutorials() {
        _showGuides.value = true
        val scope = activeAccountId ?: return
        write(scope, "show_guides", "true")
        database.gymVipDatabaseQueries.selectPreferencesByAccount(scope).executeAsList()
            .filter { it.preferenceKey.startsWith("help_seen_") }
            .forEach { write(scope, it.preferenceKey, "false") }
    }

    override fun getPreferredBranch(): Flow<PreferredBranch?> = preferredBranch.asStateFlow()

    override suspend fun setPreferredBranch(branchId: String, branchName: String, expectedAccountId: String?): Boolean = accountMutex.withLock {
        val scope = activeAccountId ?: return@withLock false
        if (expectedAccountId != null && scope != expectedAccountId) return@withLock false
        if (branchId.isBlank() || branchName.isBlank()) return@withLock false
        database.transaction {
            write(scope, "preferred_branch_id", branchId)
            write(scope, "preferred_branch_name", branchName)
        }
        preferredBranch.value = PreferredBranch(scope, branchId, branchName)
        true
    }

    override suspend fun getBooleanPreference(key: String, defaultValue: Boolean): Boolean {
        val scope = if (key in deviceKeys) deviceScope else activeAccountId ?: return defaultValue
        return read(scope, key)?.toBooleanStrictOrNull() ?: defaultValue
    }

    override suspend fun setBooleanPreference(key: String, value: Boolean) {
        val scope = if (key in deviceKeys) deviceScope else activeAccountId ?: return
        write(scope, key, value.toString())
    }

    override suspend fun getAvatarSeed(accountId: String): String {
        return avatarStore[accountId] ?: read(accountId, "avatar_seed") ?: accountId.ifBlank { "default_vip" }
    }

    override suspend fun setAvatarSeed(accountId: String, seed: String) {
        write(accountId, "avatar_seed", seed)
        avatarStore[accountId] = seed
    }

    override suspend fun resetAllPreferences() = accountMutex.withLock {
        val scope = activeAccountId ?: return@withLock
        database.gymVipDatabaseQueries.deletePreferencesByAccount(scope)
        _themePreference.value = "SYSTEM"
        _fontScale.value = 0f
        _highContrast.value = false
        _reduceMotion.value = false
        _showGuides.value = true
        preferredBranch.value = null
        markSavedTimestamp(scope)
    }
}
