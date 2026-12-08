package com.gymvip.mobile.di

import com.gymvip.mobile.data.local.DatabaseDriverFactory
import com.gymvip.mobile.data.local.GymVipDatabase
import com.gymvip.mobile.data.local.SecureTokenStore
import com.gymvip.mobile.domain.repository.*
import com.gymvip.mobile.domain.usecase.*
import io.ktor.client.engine.HttpClientEngine
import org.koin.core.component.KoinComponent
import org.koin.core.component.get
import org.koin.mp.KoinPlatformTools

object AppContainer : KoinComponent {

    private var initialized = false

    lateinit var database: GymVipDatabase
        private set

    lateinit var secureTokenStore: SecureTokenStore
        private set

    lateinit var memberApi: com.gymvip.mobile.data.remote.api.MemberApi
        private set

    lateinit var membershipPlansRepository: com.gymvip.mobile.data.repository.MembershipPlansRepository
        private set

    lateinit var getOwnMembershipAccessUseCase: GetOwnMembershipAccessUseCase
        private set
    lateinit var ownLoyaltyUseCases: OwnLoyaltyUseCases
        private set
    lateinit var getAssignedBenefitAgendaUseCase: GetAssignedBenefitAgendaUseCase
        private set
    lateinit var ownBenefitsUseCases: OwnBenefitsUseCases
        private set

    lateinit var supplementOrderApi: com.gymvip.mobile.data.remote.api.SupplementOrderApi
        private set

    val signupApi: com.gymvip.mobile.data.remote.api.MemberSignupApi get() = get()
    val pendingCheckoutRepository: com.gymvip.mobile.data.repository.PendingCheckoutRepository get() = get()

    lateinit var authRepository: AuthRepository
        private set

    lateinit var memberRepository: MemberRepository
        private set

    lateinit var catalogRepository: CatalogRepository
        private set

    lateinit var favoriteRepository: FavoriteRepository
        private set

    lateinit var faqRepository: FaqRepository
        private set

    lateinit var inboxRepository: InboxRepository
        private set

    lateinit var gymServiceRepository: GymServiceRepository
        private set

    lateinit var legalConsentRepository: LegalConsentRepository
        private set

    lateinit var configRepository: ConfigRepository
        private set

    lateinit var enterpriseTrainingRepository: com.gymvip.mobile.features.training.EnterpriseTrainingRepository
        private set

    lateinit var journalRepository: com.gymvip.mobile.features.journal.JournalRepository
        private set
    lateinit var exerciseCatalogRepository: com.gymvip.mobile.features.exercises.ExerciseCatalogRepository
        private set

    lateinit var saasExperienceApi: com.gymvip.mobile.features.saas.SaasExperienceApi
        private set

    // UseCases
    lateinit var loginUseCase: LoginUseCase
        private set

    lateinit var activateAccountUseCase: ActivateAccountUseCase
        private set

    lateinit var getMembershipSummaryUseCase: GetMembershipSummaryUseCase
        private set

    lateinit var getPaymentHistoryUseCase: GetPaymentHistoryUseCase
        private set

    lateinit var getCatalogUseCase: GetCatalogUseCase
        private set

    lateinit var manageFavoritesUseCase: ManageFavoritesUseCase
        private set

    lateinit var syncFavoritesUseCase: SyncFavoritesUseCase
        private set

    lateinit var getFaqsUseCase: GetFaqsUseCase
        private set

    lateinit var getScheduleNoticeUseCase: GetScheduleNoticeUseCase
        private set

    lateinit var getInboxUseCase: GetInboxUseCase
        private set

    fun initialize(
        driverFactory: DatabaseDriverFactory,
        tokenStore: SecureTokenStore,
        clientEngine: HttpClientEngine? = null
    ) {
        if (initialized) return

        if (KoinPlatformTools.defaultContext().getOrNull() == null) {
            initKoin(driverFactory, tokenStore, clientEngine = clientEngine)
        }

        database = get<GymVipDatabase>()
        secureTokenStore = get<SecureTokenStore>()
        memberApi = get<com.gymvip.mobile.data.remote.api.MemberApi>()
        getScheduleNoticeUseCase = GetScheduleNoticeUseCase(com.gymvip.mobile.data.repository.ScheduleNoticeRepositoryImpl(memberApi, secureTokenStore))
        membershipPlansRepository = com.gymvip.mobile.data.repository.MembershipPlansRepository(memberApi, database)
        getOwnMembershipAccessUseCase = GetOwnMembershipAccessUseCase(
            com.gymvip.mobile.data.repository.OwnMembershipAccessRepositoryImpl(memberApi, database, secureTokenStore)
        )
        ownLoyaltyUseCases = OwnLoyaltyUseCases(com.gymvip.mobile.data.repository.OwnLoyaltyRepositoryImpl(memberApi, database, secureTokenStore))
        ownBenefitsUseCases = OwnBenefitsUseCases(com.gymvip.mobile.data.repository.OwnBenefitsRepositoryImpl(memberApi, database, secureTokenStore))
        getAssignedBenefitAgendaUseCase = GetAssignedBenefitAgendaUseCase(com.gymvip.mobile.data.repository.BenefitAgendaRepositoryImpl(memberApi, secureTokenStore))
        supplementOrderApi = get<com.gymvip.mobile.data.remote.api.SupplementOrderApi>()

        authRepository = get<AuthRepository>()
        memberRepository = get<MemberRepository>()
        catalogRepository = get<CatalogRepository>()
        favoriteRepository = get<FavoriteRepository>()
        faqRepository = get<FaqRepository>()
        inboxRepository = get<InboxRepository>()
        gymServiceRepository = get<GymServiceRepository>()
        legalConsentRepository = get<LegalConsentRepository>()
        configRepository = get<ConfigRepository>()
        enterpriseTrainingRepository = get<com.gymvip.mobile.features.training.EnterpriseTrainingRepository>()

        journalRepository = get<com.gymvip.mobile.features.journal.JournalRepository>()
        exerciseCatalogRepository = com.gymvip.mobile.features.exercises.ExerciseCatalogRepository(database, enterpriseTrainingRepository)
        saasExperienceApi = get<com.gymvip.mobile.features.saas.SaasExperienceApi>()

        loginUseCase = get<LoginUseCase>()
        activateAccountUseCase = get<ActivateAccountUseCase>()
        getMembershipSummaryUseCase = get<GetMembershipSummaryUseCase>()
        getPaymentHistoryUseCase = get<GetPaymentHistoryUseCase>()
        getCatalogUseCase = get<GetCatalogUseCase>()
        manageFavoritesUseCase = get<ManageFavoritesUseCase>()
        syncFavoritesUseCase = get<SyncFavoritesUseCase>()
        getFaqsUseCase = get<GetFaqsUseCase>()
        getInboxUseCase = get<GetInboxUseCase>()

        initialized = true
    }

    val isInitialized: Boolean get() = initialized
}
