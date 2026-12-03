package com.gymvip.mobile.di

import com.gymvip.mobile.data.local.DatabaseDriverFactory
import com.gymvip.mobile.data.local.GymVipDatabase
import com.gymvip.mobile.data.local.SecureTokenStore
import com.gymvip.mobile.data.remote.api.*
import com.gymvip.mobile.data.repository.*
import com.gymvip.mobile.data.sync.SyncQueueManager
import com.gymvip.mobile.domain.repository.*
import com.gymvip.mobile.domain.usecase.*
import com.gymvip.mobile.features.training.EnterpriseTrainingApi
import com.gymvip.mobile.features.training.EnterpriseTrainingRepository
import io.ktor.client.engine.HttpClientEngine
import org.koin.core.context.startKoin
import org.koin.core.module.Module
import org.koin.dsl.KoinAppDeclaration
import org.koin.dsl.module

fun appModules(
    driverFactory: DatabaseDriverFactory,
    tokenStore: SecureTokenStore,
    clientEngine: HttpClientEngine? = null
): List<Module> = listOf(
    module {
        single { driverFactory.createDriver() }
        single { GymVipDatabase(get()) }
        single { tokenStore }
        single { GymVipHttpClient.create(engine = clientEngine ?: getPlatformHttpEngine(), tokenStore = get()) }
        single { AuthApi(get()) }
        single { com.gymvip.mobile.data.remote.api.MemberSignupApi(get()) }
        single { MemberApi(get()) }
        single { SupplementOrderApi(get()) }
        single { CatalogApi(get()) }
        single { FavoriteApi(get()) }
        single { EnterpriseTrainingApi(get()) }
        single { com.gymvip.mobile.features.staff.StaffApi(get()) }
        single { com.gymvip.mobile.features.exercises.ExerciseCatalogRepository(get(), get()) }
        single { com.gymvip.mobile.features.saas.SaasExperienceApi(get()) }
        single { SyncQueueManager(get(), get()) }
    },
    module {
        single<AuthRepository> { AuthRepositoryImpl(get(), get(), get(), get()) }
        single<MemberRepository> { MemberRepositoryImpl(get(), get()) }
        single<CatalogRepository> { CatalogRepositoryImpl(get(), get(), get()) }
        single<FavoriteRepository> { FavoriteRepositoryImpl(get(), get(), get(), get()) }
        single<FaqRepository> { FaqRepositoryImpl(get(), get()) }
        single<InboxRepository> { InboxRepositoryImpl(get(), get()) }
        single<GymServiceRepository> { GymServiceRepositoryImpl(get(), get()) }
        single<LegalConsentRepository> { LegalConsentRepositoryImpl(get(), get()) }
        single<ConfigRepository> { ConfigRepositoryImpl(get()) }
        single { PendingCheckoutRepository(get()) }
        single { OfflineCartRepository(get()) }
        single { EnterpriseTrainingRepository(get(), get(), get()) }
        single { com.gymvip.mobile.features.gyms.BranchSelectionRepository(get(), get(), get(), get()) }
        single { com.gymvip.mobile.features.journal.JournalRepository(get()) }
    },
    module {
        factory { LoginUseCase(get()) }
        factory { ActivateAccountUseCase(get()) }
        factory { GetMembershipSummaryUseCase(get()) }
        factory { GetPaymentHistoryUseCase(get()) }
        factory { GetCatalogUseCase(get()) }
        factory { ManageFavoritesUseCase(get()) }
        factory { SyncFavoritesUseCase(get()) }
        factory { GetFaqsUseCase(get()) }
        factory { GetInboxUseCase(get()) }
    }
)

fun initKoin(
    driverFactory: DatabaseDriverFactory,
    tokenStore: SecureTokenStore,
    appDeclaration: KoinAppDeclaration = {},
    clientEngine: HttpClientEngine? = null
) = startKoin {
    appDeclaration()
    modules(appModules(driverFactory, tokenStore, clientEngine))
}

