package com.gymvip.mobile

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.gymvip.mobile.di.AppContainer
import com.gymvip.mobile.notification.syncPushRegistration
import com.gymvip.mobile.features.gyms.GymsExplorerScreen
import com.gymvip.mobile.features.reservations.ClassesReservationsScreen
import com.gymvip.mobile.features.exercises.ExerciseLibraryScreen
import com.gymvip.mobile.features.training.TrainingExperienceScreen
import com.gymvip.mobile.features.training.TrainingProgressScreen
import com.gymvip.mobile.presentation.component.VipDrawerContent
import com.gymvip.mobile.presentation.component.VipNavigationBar
import com.gymvip.mobile.presentation.component.VipTopAppBar
import com.gymvip.mobile.presentation.navigation.AppBackHandler
import com.gymvip.mobile.presentation.navigation.MainTab
import com.gymvip.mobile.presentation.navigation.mainTabs
import com.gymvip.mobile.presentation.navigation.NavDestination
import com.gymvip.mobile.presentation.screen.auth.ActivationScreen
import com.gymvip.mobile.presentation.screen.auth.LoginScreen
import com.gymvip.mobile.presentation.screen.auth.PasswordRecoveryScreen
import com.gymvip.mobile.presentation.screen.catalog.AdminProductScannerScreen
import com.gymvip.mobile.presentation.screen.catalog.CatalogScreen
import com.gymvip.mobile.presentation.screen.catalog.CartScreen
import com.gymvip.mobile.domain.model.ShoppingCart
import com.gymvip.mobile.domain.model.SupplementOrder
import com.gymvip.mobile.domain.model.DigitalPaymentLink
import com.gymvip.mobile.domain.model.OrderStatus
import com.gymvip.mobile.domain.model.*
import com.gymvip.mobile.data.remote.api.SupplementOrderApi
import com.gymvip.mobile.data.repository.CartEditContext
import com.gymvip.mobile.data.repository.CartMutation
import com.gymvip.mobile.data.repository.CartMutationCoordinator
import com.gymvip.mobile.data.repository.CartMutationState
import com.gymvip.mobile.data.repository.cartEditBlockReason
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import com.gymvip.mobile.presentation.screen.faq.FaqScreen
import com.gymvip.mobile.presentation.screen.home.HomeScreen
import com.gymvip.mobile.presentation.screen.inbox.InboxScreen
import com.gymvip.mobile.presentation.screen.legal.TermsAndPrivacyScreen
import com.gymvip.mobile.presentation.screen.membership.MemberCheckInScannerScreen
import com.gymvip.mobile.presentation.screen.membership.MembershipScreen
import com.gymvip.mobile.presentation.screen.permissions.AppPermissionsScreen
import com.gymvip.mobile.presentation.screen.permissions.PostLoginPermissionsScreen
import com.gymvip.mobile.presentation.screen.preferences.PreferencesScreen
import com.gymvip.mobile.presentation.screen.profile.EditProfileScreen
import com.gymvip.mobile.presentation.screen.profile.ProfileScreen
import com.gymvip.mobile.presentation.screen.settings.AccountSecurityScreen
import com.gymvip.mobile.presentation.screen.settings.ConfirmEmailScreen
import com.gymvip.mobile.presentation.screen.settings.SettingsScreen
import com.gymvip.mobile.presentation.screen.services.ServicesScreen
import com.gymvip.mobile.presentation.screen.splash.OnboardingScreen
import com.gymvip.mobile.presentation.screen.splash.SplashScreen
import com.gymvip.mobile.presentation.security.LocalBiometricGate
import com.gymvip.mobile.presentation.theme.GymVipTheme
import com.gymvip.mobile.presentation.viewmodel.AuthViewModel
import com.gymvip.mobile.presentation.viewmodel.CatalogViewModel
import com.gymvip.mobile.presentation.viewmodel.FavoritesViewModel
import com.gymvip.mobile.presentation.viewmodel.HomeViewModel
import com.gymvip.mobile.presentation.viewmodel.InboxViewModel
import com.gymvip.mobile.presentation.viewmodel.MembershipViewModel
import com.gymvip.mobile.presentation.viewmodel.PreferencesViewModel
import com.gymvip.mobile.presentation.viewmodel.ProfileViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalUuidApi::class)
@Composable
fun App(onDarkThemeChanged: ((Boolean) -> Unit)? = null) {
    // Preferencias de tema
    val preferencesViewModel = remember {
        PreferencesViewModel(AppContainer.configRepository)
    }
    val preferencesState by preferencesViewModel.uiState.collectAsState()

    GymVipTheme(
        themePreference = preferencesState.currentTheme,
        fontScale = preferencesState.fontScale,
        highContrast = preferencesState.highContrast,
        reduceMotion = preferencesState.reduceMotion,
        showGuides = preferencesState.showGuides,
        onDarkThemeChanged = onDarkThemeChanged
    ) {
        val authViewModel = remember {
            AuthViewModel(
                loginUseCase = AppContainer.loginUseCase,
                activateAccountUseCase = AppContainer.activateAccountUseCase,
                authRepository = AppContainer.authRepository
            )
        }
        val authState by authViewModel.uiState.collectAsState()
        val preferredBranch = preferencesState.preferredBranch?.takeIf { it.accountId == authState.preferenceAccountId }
        val preferredBranchName = preferredBranch?.name ?: "Sin sede preferida"
        LaunchedEffect(authState.isAuthenticated) {
            while (authState.isAuthenticated) {
                AppContainer.authRepository.validateActiveSession()
                kotlinx.coroutines.delay(15_000)
            }
        }

        LaunchedEffect(authState.preferenceAccountId) {
            val accountId = authState.preferenceAccountId
            AppContainer.configRepository.setActiveAccount(accountId)
            LocalBiometricGate.enabled = if (accountId != null) {
                AppContainer.configRepository.getBooleanPreference("biometric_lock_enabled", false)
            } else false
            if (accountId == null) LocalBiometricGate.unlock()
        }

        LaunchedEffect(authState.isAuthenticated, authState.authenticatedProfile?.accountId, authState.authenticatedProfile?.roles, com.gymvip.mobile.data.remote.api.GymVipHttpClient.baseUrl.trimEnd('/')) {
            val roles = authState.authenticatedProfile?.roles.orEmpty()
            if (authState.isAuthenticated && (roles.any { it == "CLIENTE" || it == "SUPER_ADMIN" } || com.gymvip.mobile.notification.SchedulePushPolicy.canRegisterStaff(roles))) {
                syncPushRegistration()
            }
        }

        var currentDestination by remember { mutableStateOf<NavDestination>(NavDestination.Splash) }
        var currentTab by remember { mutableStateOf(MainTab.HOME) }

        val profileAccountId = authState.authenticatedProfile?.accountId?.takeIf { it.isNotBlank() }
        val pendingPush by com.gymvip.mobile.notification.PushNavigation.pending.collectAsState()
        val inboxRevision by com.gymvip.mobile.notification.PushNavigation.inboxRevision.collectAsState()
        var requestedAffiliationId by remember(profileAccountId) { mutableStateOf<String?>(null) }
        var requestedInboxItem by remember(profileAccountId) { mutableStateOf<com.gymvip.mobile.notification.PushTarget?>(null) }
        val orderScope = profileAccountId?.let { OrderCheckoutScope.fromBackend(it, com.gymvip.mobile.data.remote.api.GymVipHttpClient.baseUrl) }
        var shoppingCart by remember(orderScope) { mutableStateOf(ShoppingCart()) }
        var orders by remember(orderScope) { mutableStateOf<List<SupplementOrder>>(emptyList()) }
        var paymentLink by remember(orderScope) { mutableStateOf<DigitalPaymentLink?>(null) }
        var paymentConfig by remember(orderScope) { mutableStateOf(OrderPaymentConfig()) }
        var cartError by remember(orderScope) { mutableStateOf<String?>(null) }
        var refreshingOrders by remember(orderScope) { mutableStateOf(false) }
        var checkoutAttempt by remember(orderScope) { mutableStateOf<OrderCheckoutAttempt?>(null) }
        var orderBusy by remember(orderScope) { mutableStateOf(false) }
        var cancelAttempts by remember(orderScope) { mutableStateOf<Map<String, OrderCancellationAttempt>>(emptyMap()) }
        var cancelStatuses by remember(orderScope) { mutableStateOf<Map<String, String>>(emptyMap()) }
        var paymentReceipt by remember(orderScope) { mutableStateOf<OrderPaymentReceipt?>(null) }
        var receiptLoading by remember(orderScope) { mutableStateOf(false) }
        var receiptError by remember(orderScope) { mutableStateOf<String?>(null) }
        var checkoutStorageReady by remember(orderScope) { mutableStateOf(false) }
        val pendingCheckouts = AppContainer.pendingCheckoutRepository
        val orderSessionGuard = remember { com.gymvip.mobile.data.remote.api.OrderSessionGuard(AppContainer.secureTokenStore) }
        val orderApi = AppContainer.supplementOrderApi
        val coroutineScope = rememberCoroutineScope()
        val cartMutations = remember(orderScope) { orderScope?.let { CartMutationCoordinator(orderApi, orderSessionGuard, it) } }
        val cartMutationState = cartMutations?.state?.collectAsState()?.value ?: CartMutationState()
        val editContext = CartEditContext(checkoutStorageReady, orderBusy, refreshingOrders, checkoutAttempt)
        val cartBlockReason = cartEditBlockReason(editContext, cartMutationState.isBusy)
        fun mutateCart(action: CartMutation) {
            val coordinator = cartMutations ?: return
            val task = coordinator.prepare(action, shoppingCart,
                CartEditContext(checkoutStorageReady, orderBusy, refreshingOrders, checkoutAttempt)) ?: return
            coroutineScope.launch {
                coordinator.execute(task).onSuccess { shoppingCart = it; cartError = null }
            }
        }
        suspend fun <T> orderCall(block: suspend (SupplementOrderApi) -> Result<T>): Result<T> {
            val scope = orderScope ?: throw kotlinx.coroutines.CancellationException("Session changed")
            return orderSessionGuard.call(scope) { token -> block(orderApi.forSession(scope.accountId, token)) }
        }
        suspend fun refreshOrders() {
            if (refreshingOrders || cartMutations?.state?.value?.isBusy == true) return
            refreshingOrders = true
            cartError = null
            try {
                val scope = orderScope ?: throw kotlinx.coroutines.CancellationException("Session changed")
                if (!checkoutStorageReady) {
                    checkoutAttempt = pendingCheckouts.load(scope)
                    checkoutStorageReady = true
                }
                orderCall { it.cart() }.onSuccess { shoppingCart = it; cartMutations?.clearNotice() }
                    .onFailure { cartError = "No pudimos actualizar el carrito. Intenta nuevamente." }
                orderCall { it.paymentConfig() }.onSuccess { paymentConfig = it }.onFailure { paymentConfig = OrderPaymentConfig() }
                orderCall { it.orders() }.onSuccess { remote ->
                    val tracked = checkoutAttempt
                    val settledOrder = tracked?.orderId?.let { id -> remote.firstOrNull { it.id == id } }
                    if (tracked != null && settledOrder != null && pendingCheckouts.resolve(scope, tracked.requestId, settledOrder)) {
                        checkoutAttempt = null
                    }
                    orders = remote.map { order ->
                        if (order.canShowPickup()) {
                            val ticket = orderCall { it.pickupTicket(order.id) }
                                .onFailure { cartError = "El pedido está disponible. No pudimos cargar el código de retiro; actualiza para reintentar." }.getOrNull()
                            order.copy(pickupToken = ticket?.pickupToken, ticketMetadata = ticket?.metadata)
                        } else order
                    }
                    val digitalId = checkoutAttempt?.orderId?.takeIf { id -> orders.any { it.id == id && !it.resolvesCheckout() } } ?: orders.firstOrNull {
                        it.paymentMethod == "TARJETA_PASARELA" && it.paymentStatus == com.gymvip.mobile.domain.model.PaymentStatus.PENDIENTE
                    }?.id
                    if (digitalId != null) {
                        paymentLink = null
                        orderCall { it.paymentLinkForOrder(digitalId) }.onSuccess { link ->
                            paymentLink = link
                            val pending = checkoutAttempt
                            // A list result must never attach an unbound UUID to the most recent order.
                            if (pending?.orderId != null && pending.orderId == link.orderId &&
                                pendingCheckouts.bindResponse(scope, pending.requestId, link)) {
                                checkoutAttempt = pending.afterDigitalResponse(link)
                            }
                        }.onFailure { cartError = "No pudimos consultar el pago. Actualiza su estado antes de reintentar." }
                    } else paymentLink = null
                }.onFailure { cartError = "No pudimos actualizar los pedidos. Intenta nuevamente." }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                checkoutStorageReady = false
                cartError = "No pudimos recuperar la solicitud guardada. Actualiza antes de confirmar otro pedido."
            } finally {
                refreshingOrders = false
            }
        }
        LaunchedEffect(orderScope, authState.isAuthenticated) {
            if (authState.isAuthenticated && authState.authenticatedProfile?.roles?.contains("CLIENTE") == true) {
                refreshOrders()
            }
        }
        val profileViewModel = if (authState.isAuthenticated && profileAccountId != null) {
            remember(profileAccountId) {
                ProfileViewModel(
                    memberRepository = AppContainer.memberRepository,
                    accountId = profileAccountId,
                    isStaff = authState.authenticatedProfile?.roles?.contains("CLIENTE") != true,
                    initialProfile = authState.authenticatedProfile
                )
            }
        } else null
        DisposableEffect(profileViewModel) {
            onDispose { profileViewModel?.onCleared() }
        }

        val parentDestination = when (val destination = currentDestination) {
            NavDestination.CompanyRequests -> NavDestination.Main(MainTab.HOME)
            is NavDestination.AffiliationTracking -> NavDestination.GymExplorer
            NavDestination.Settings -> NavDestination.Main(MainTab.PROFILE)
            NavDestination.Faq -> NavDestination.Settings
            NavDestination.Services, NavDestination.MemberCheckInScanner,
            NavDestination.ClassReservations -> NavDestination.Main(MainTab.HOME)
            NavDestination.GymExplorer -> if (authState.isAuthenticated) NavDestination.Main(MainTab.HOME) else NavDestination.Login
            NavDestination.MemberSignup -> NavDestination.Login
            NavDestination.ExerciseCatalog, NavDestination.TrainingProgress -> NavDestination.Main(MainTab.TRAINING)
            NavDestination.CommercialChanges, NavDestination.EditProfile, NavDestination.Preferences, NavDestination.Permissions,
            NavDestination.AccountSecurity -> NavDestination.Settings
            NavDestination.ConfirmEmail -> NavDestination.AccountSecurity
            NavDestination.Cart -> NavDestination.Main(MainTab.CATALOG)
            is NavDestination.TermsAndPrivacy -> if (destination.requiresAcceptance) null else NavDestination.Settings
            else -> null
        }
        AppBackHandler(enabled = parentDestination != null) {
            if (authState.directoryOnly && currentDestination == NavDestination.GymExplorer) {
                authViewModel.logout()
                currentDestination = NavDestination.Login
            } else {
                parentDestination?.let { currentDestination = it }
            }
        }

        // Una sesión autenticada no entra al contenido hasta aceptar términos y privacidad.
        LaunchedEffect(authState.isAuthenticated, authState.authenticatedProfile?.accountId, authState.mustChangePassword, authState.directoryOnly) {
            if (authState.mustChangePassword) {
                currentDestination = NavDestination.FirstPassword
                return@LaunchedEffect
            }
            if (authState.directoryOnly) {
                currentDestination = NavDestination.GymExplorer
                return@LaunchedEffect
            }
            if (authState.isAuthenticated) {
                val accountId = authState.authenticatedProfile?.accountId
                if (accountId.isNullOrBlank()) {
                    currentDestination = NavDestination.Login
                    return@LaunchedEffect
                }

                AppContainer.configRepository.setActiveAccount(accountId)
                currentTab = MainTab.HOME

                val consent = AppContainer.legalConsentRepository.fetchConsent(accountId).getOrNull()
                val hasRequiredConsent = consent?.let {
                    it.termsAccepted && it.privacyAcknowledged &&
                        it.documentVersion == com.gymvip.mobile.domain.model.CURRENT_TERMS_VERSION
                } ?: false

                if (!hasRequiredConsent) {
                    currentDestination = NavDestination.TermsAndPrivacy(requiresAcceptance = true)
                } else {
                    val permissionsSeen = AppContainer.configRepository.getBooleanPreference("permissions_explainer_completed", false)
                    if (!permissionsSeen) {
                        currentDestination = NavDestination.PostLoginPermissions
                    } else {
                        when (val destination = currentDestination) {
                            is NavDestination.Splash,
                            is NavDestination.Onboarding,
                            is NavDestination.Login,
                            is NavDestination.Activation,
                            is NavDestination.PasswordRecovery,
                            is NavDestination.PostLoginPermissions -> currentDestination = NavDestination.Main(currentTab)
                            is NavDestination.TermsAndPrivacy -> {
                                if (destination.requiresAcceptance) currentDestination = NavDestination.Main(currentTab)
                            }
                            else -> Unit
                        }
                    }
                }
            } else if (
                currentDestination !is NavDestination.Splash &&
                currentDestination !is NavDestination.Onboarding &&
                currentDestination !is NavDestination.Login &&
                currentDestination !is NavDestination.PasswordRecovery &&
                currentDestination !is NavDestination.Activation &&
                currentDestination !is NavDestination.GymExplorer &&
                currentDestination !is NavDestination.AffiliationTracking
            ) {
                currentTab = MainTab.HOME
                val onboardingSeen = AppContainer.configRepository.getBooleanPreference("onboarding_completed", false)
                currentDestination = if (onboardingSeen) NavDestination.Login else NavDestination.Onboarding
            }
        }

        LaunchedEffect(pendingPush, profileAccountId, authState.isAuthenticated, currentDestination) {
            val target = pendingPush ?: return@LaunchedEffect
            if (target.destination == com.gymvip.mobile.notification.PushDestination.AFFILIATION_TRACKING) {
                if (!authState.isAuthenticated && com.gymvip.mobile.notification.savedAffiliationTrackingCode(target.accountId) != null)
                    currentDestination = NavDestination.AffiliationTracking(target.accountId)
                com.gymvip.mobile.notification.PushNavigation.clear()
                return@LaunchedEffect
            }
            if (!authState.isAuthenticated) return@LaunchedEffect
            val permittedRole = when (target.destination) {
                com.gymvip.mobile.notification.PushDestination.AFFILIATIONS -> authState.authenticatedProfile?.roles?.contains("SUPER_ADMIN") == true
                com.gymvip.mobile.notification.PushDestination.SCHEDULE_INBOX -> com.gymvip.mobile.notification.SchedulePushPolicy.allowed(authState.authenticatedProfile?.roles.orEmpty(), target.itemId)
                else -> authState.authenticatedProfile?.roles?.contains("CLIENTE") == true
            }
            if (target.accountId != profileAccountId || !permittedRole) {
                com.gymvip.mobile.notification.PushNavigation.clear()
                return@LaunchedEffect
            }
            val destination = currentDestination
            if (destination is NavDestination.Splash || destination is NavDestination.Login ||
                destination is NavDestination.PostLoginPermissions ||
                (destination is NavDestination.TermsAndPrivacy && destination.requiresAcceptance)) return@LaunchedEffect
            if (target.destination == com.gymvip.mobile.notification.PushDestination.AFFILIATIONS) {
                requestedAffiliationId = target.itemId
                currentDestination = NavDestination.CompanyRequests
                com.gymvip.mobile.notification.PushNavigation.clear()
                return@LaunchedEffect
            }
            if (target.destination == com.gymvip.mobile.notification.PushDestination.ORDERS) {
                currentDestination = NavDestination.Cart
                com.gymvip.mobile.notification.PushNavigation.clear()
                refreshOrders()
                return@LaunchedEffect
            }
            requestedInboxItem = target
            currentTab = MainTab.INBOX
            currentDestination = NavDestination.Main(MainTab.INBOX)
            com.gymvip.mobile.notification.PushNavigation.clear()
        }

        when (val dest = currentDestination) {
            NavDestination.FirstPassword -> com.gymvip.mobile.presentation.screen.auth.FirstPasswordScreen(authViewModel)
            is NavDestination.Splash -> {
                SplashScreen(
                    onResolved = { isActive ->
                        if (!isActive && !authState.directoryOnly && !authState.mustChangePassword) {
                            coroutineScope.launch {
                                val onboardingSeen = AppContainer.configRepository.getBooleanPreference("onboarding_completed", false)
                                currentDestination = if (onboardingSeen) NavDestination.Login else NavDestination.Onboarding
                            }
                        }
                    },
                    isSessionActive = authState.isAuthenticated || authState.directoryOnly || authState.mustChangePassword
                )
            }

            is NavDestination.Onboarding -> {
                OnboardingScreen(
                    onLogin = {
                        coroutineScope.launch {
                            AppContainer.configRepository.setBooleanPreference("onboarding_completed", true)
                        }
                        currentDestination = NavDestination.Login
                    },
                    onActivate = {
                        coroutineScope.launch {
                            AppContainer.configRepository.setBooleanPreference("onboarding_completed", true)
                        }
                        currentDestination = NavDestination.Activation
                    }
                )
            }

            is NavDestination.PostLoginPermissions -> {
                PostLoginPermissionsScreen(
                    onContinue = {
                        coroutineScope.launch {
                            AppContainer.configRepository.setBooleanPreference("permissions_explainer_completed", true)
                        }
                        currentDestination = NavDestination.Main(currentTab)
                    },
                    onSkip = {
                        coroutineScope.launch {
                            AppContainer.configRepository.setBooleanPreference("permissions_explainer_completed", true)
                        }
                        currentDestination = NavDestination.Main(currentTab)
                    }
                )
            }

            is NavDestination.Login -> {
                LoginScreen(
                    viewModel = authViewModel,
                    onNavigateToActivation = { currentDestination = NavDestination.Activation },
                    onNavigateToRecovery = { currentDestination = NavDestination.PasswordRecovery },
                    onExploreGyms = { currentDestination = NavDestination.GymExplorer },
                    onRegister = { currentDestination = NavDestination.MemberSignup }
                )
            }

            NavDestination.MemberSignup -> {
                com.gymvip.mobile.presentation.screen.auth.MemberSignupScreen(
                    api = AppContainer.signupApi,
                    onExplore = { currentDestination = NavDestination.GymExplorer },
                    onBack = { currentDestination = NavDestination.Login }
                )
            }

            is NavDestination.PasswordRecovery -> {
                PasswordRecoveryScreen(
                    viewModel = authViewModel,
                    onBackToLogin = { currentDestination = NavDestination.Login }
                )
            }

            is NavDestination.AdminScanner -> {
                val userRoles = authState.authenticatedProfile?.roles.orEmpty()
                AdminProductScannerScreen(
                    catalogRepository = AppContainer.catalogRepository,
                    userRoles = userRoles,
                    onBack = { currentDestination = NavDestination.Main(currentTab) }
                )
            }

            is NavDestination.Cart -> {
                if (authState.isAuthenticated && authState.authenticatedProfile?.roles?.contains("CLIENTE") == true) {
                    CartScreen(
                        cart = shoppingCart,
                        activeOrder = orders.firstOrNull { it.id == checkoutAttempt?.orderId && !it.resolvesCheckout() }
                            ?: orders.firstOrNull { it.orderStatus !in setOf(OrderStatus.ENTREGADO, OrderStatus.CANCELADO, OrderStatus.RECHAZADO, OrderStatus.EXPIRADO, OrderStatus.DEVUELTO) },
                        orders = orders,
                        digitalPaymentLink = paymentLink,
                        culqiEnabled = paymentConfig.culqiEnabled,
                        mercadoPagoSandboxEnabled = paymentConfig.mercadoPagoSandboxEnabled,
                        busy = orderBusy || refreshingOrders || !checkoutStorageReady || cartMutationState.isBusy,
                        canEditDraft = cartBlockReason == null,
                        checkoutOrderKnown = !checkoutAttempt?.orderId.isNullOrBlank(),
                        checkoutRetryPending = checkoutAttempt != null,
                        checkoutReconciliationOnly = checkoutAttempt?.reconciliationOnly == true,
                        cancellationStatuses = cancelStatuses,
                        receipt = paymentReceipt,
                        receiptLoading = receiptLoading,
                        receiptError = receiptError,
                        errorMessage = cartMutationState.notice ?: cartError,
                        onQuantityChange = { productId, quantity ->
                            mutateCart(CartMutation.SetQuantity(productId, quantity))
                        },
                        onClearCart = {
                            mutateCart(CartMutation.Clear)
                        },
                        onCheckoutOrder = { method, notes ->
                            if (!checkoutAttempt?.orderId.isNullOrBlank()) {
                                coroutineScope.launch { refreshOrders() }
                            } else if (checkoutStorageReady && !orderBusy && !refreshingOrders && cartMutations?.state?.value?.isBusy != true) {
                                orderBusy = true
                                val candidate = checkoutAttempt ?: OrderCheckoutAttempt(method, notes, Uuid.random().toString())
                                coroutineScope.launch {
                                    try {
                                        if (candidate.method in setOf("CULQI", "MERCADOPAGO_SANDBOX", "TARJETA_PASARELA")) {
                                            val scope = orderScope ?: throw kotlinx.coroutines.CancellationException("Session changed")
                                            val execution = pendingCheckouts.perform(scope, candidate) { command ->
                                                checkoutAttempt = command
                                                orderCall { it.checkoutDigital(command.requestId, command.notes,
                                                    if (command.method == "TARJETA_PASARELA") "CULQI" else command.method) }
                                            }
                                            checkoutAttempt = execution.attempt
                                            execution.result.onSuccess { link ->
                                                checkoutAttempt = execution.attempt.afterDigitalResponse(link)
                                                if (execution.attempt.matchesDigitalResponse(link)) paymentLink = link
                                                cartError = null
                                                refreshOrders()
                                                if (checkoutAttempt != null && paymentLink?.status !in setOf("PENDING", "PAID")) {
                                                    cartError = "El resultado sigue sin confirmar. Actualiza los pedidos o reintenta la misma solicitud."
                                                }
                                            }.onFailure {
                                                cartError = if (execution.attempt.reconciliationOnly)
                                                    "Recuperamos una solicitud anterior. Para proteger tus notas, no las guardamos ni reenviamos. Consulta el estado o pide ayuda al gimnasio."
                                                else "No pudimos confirmar el resultado. Actualiza los pedidos o reintenta la misma solicitud."
                                            }
                                        } else {
                                            checkoutAttempt = candidate
                                            orderCall { it.checkoutCash(candidate.requestId, candidate.notes) }.onSuccess {
                                                checkoutAttempt = null
                                                cartError = null
                                                refreshOrders()
                                            }.onFailure {
                                                if (it is com.gymvip.mobile.domain.error.AppError.Conflict || it is com.gymvip.mobile.domain.error.AppError.Validation) {
                                                    checkoutAttempt = null
                                                    refreshOrders()
                                                }
                                                cartError = "No pudimos confirmar el pedido. Actualiza su estado antes de reintentar."
                                            }
                                        }
                                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                                        throw cancelled
                                    } catch (_: Exception) {
                                        checkoutStorageReady = false
                                        cartError = "No pudimos guardar la solicitud de forma segura. Actualiza antes de continuar."
                                    } finally { orderBusy = false }
                                }
                            }
                        },
                        onRefreshPaymentLink = { coroutineScope.launch { refreshOrders() } },
                        onCancelOrder = { orderId, reason ->
                            val active = orders.firstOrNull { it.id == orderId && it.orderStatus == OrderStatus.PENDIENTE_PAGO }
                            if (active != null && !orderBusy && !refreshingOrders) {
                                orderBusy = true
                                val sandbox = active.needsSandboxCancellation(paymentLink)
                                val attempt = cancelAttempts[active.id] ?: OrderCancellationAttempt(Uuid.random().toString(), reason).also {
                                    cancelAttempts = cancelAttempts + (active.id to it)
                                }
                                coroutineScope.launch {
                                    try {
                                        if (sandbox) {
                                            orderCall { it.cancelSandbox(active.id, attempt.requestId, attempt.reason) }.onSuccess {
                                                cancelStatuses = cancelStatuses + (active.id to it.status)
                                                refreshOrders()
                                            }.onFailure {
                                                cancelStatuses = cancelStatuses + (active.id to "UNKNOWN")
                                                cartError = "No pudimos confirmar la cancelación. Actualiza el pedido o reintenta la misma solicitud."
                                            }
                                        } else orderCall { it.cancel(active.id, attempt.reason) }.onSuccess { refreshOrders() }
                                            .onFailure { cartError = "No pudimos cancelar el pedido. Actualiza su estado." }
                                    } finally { orderBusy = false }
                                }
                            }
                        },
                        onViewReceipt = { orderId ->
                            if (!receiptLoading) {
                                paymentReceipt = null
                                receiptError = null
                                receiptLoading = true
                                coroutineScope.launch {
                                    try {
                                        orderCall { it.paymentReceipt(orderId) }.onSuccess { paymentReceipt = it }
                                            .onFailure { receiptError = "No pudimos cargar la constancia. Cierra y vuelve a consultarla." }
                                    } finally { receiptLoading = false }
                                }
                            }
                        },
                        onRefresh = { coroutineScope.launch { refreshOrders() } },
                        onBack = { currentDestination = NavDestination.Main(MainTab.CATALOG) }
                    )
                }
            }

            is NavDestination.MemberCheckInScanner -> {
                MemberCheckInScannerScreen(
                    memberRepository = AppContainer.memberRepository,
                    onBack = { currentDestination = NavDestination.Main(MainTab.HOME) }
                )
            }

            is NavDestination.GymExplorer -> {
                val preferenceAccount = authState.preferenceAccountId
                key(preferenceAccount) {
                    GymsExplorerScreen(
                        accountId = preferenceAccount ?: "public",
                        preferredBranchId = preferredBranch?.id,
                        repository = AppContainer.enterpriseTrainingRepository,
                        saasApi = AppContainer.saasExperienceApi,
                        canSavePreference = preferenceAccount != null,
                        canReview = authState.authenticatedProfile?.roles?.contains("CLIENTE") == true,
                        canPurchaseMembership = authState.directoryOnly && authState.directoryAccountId != null,
                        onMembershipActivated = { authViewModel.checkSession() },
                        onBack = {
                            if (authState.directoryOnly) authViewModel.logout()
                            currentDestination = if (authState.isAuthenticated) NavDestination.Main(currentTab) else NavDestination.Login
                        }
                    )
                }
            }

            is NavDestination.WellnessPlanner -> {
                com.gymvip.mobile.features.saas.WellnessPlannerScreen(
                    saasApi = AppContainer.saasExperienceApi,
                    onOpenExercises = { currentDestination = NavDestination.ExerciseCatalog },
                    onBack = { currentDestination = NavDestination.Main(MainTab.TRAINING) }
                )
            }

            is NavDestination.Journal -> {
                val profile = authState.authenticatedProfile
                if (authState.isAuthenticated && profile?.roles?.contains("CLIENTE") == true) {
                    com.gymvip.mobile.features.journal.JournalScreen(
                        accountId = profile.accountId,
                        memberName = profile.fullName,
                        repository = AppContainer.journalRepository,
                        onBack = { currentDestination = NavDestination.Main(MainTab.TRAINING) }
                    )
                }
            }

            is NavDestination.ExerciseCatalog -> {
                val accountId = authState.authenticatedProfile?.accountId ?: "public"
                ExerciseLibraryScreen(
                    accountId = accountId,
                    repository = AppContainer.exerciseCatalogRepository,
                    trainingRepository = AppContainer.enterpriseTrainingRepository,
                    onBack = { currentDestination = NavDestination.Main(MainTab.TRAINING) }
                )
            }

            is NavDestination.TrainingProgress -> {
                val accountId = authState.authenticatedProfile?.accountId ?: "public"
                TrainingProgressScreen(
                    accountId = accountId,
                    repository = AppContainer.enterpriseTrainingRepository,
                    onBack = { currentDestination = NavDestination.Main(MainTab.TRAINING) }
                )
            }

            is NavDestination.ClassReservations -> {
                ClassesReservationsScreen(
                    repository = AppContainer.enterpriseTrainingRepository,
                    canReserve = authState.isAuthenticated && authState.authenticatedProfile?.roles?.contains("CLIENTE") == true,
                    onBack = { currentDestination = NavDestination.Main(MainTab.HOME) }
                )
            }

            is NavDestination.Activation -> {
                ActivationScreen(
                    viewModel = authViewModel,
                    onBackToLogin = { currentDestination = NavDestination.Login }
                )
            }

            is NavDestination.Faq -> {
                FaqScreen(
                    getFaqsUseCase = AppContainer.getFaqsUseCase,
                    receptionWhatsAppNumber = AppContainer.configRepository.receptionWhatsAppNumber,
                    onBack = { currentDestination = NavDestination.Settings }
                )
            }

            is NavDestination.Services -> {
                ServicesScreen(
                    repository = AppContainer.gymServiceRepository,
                    onBack = { currentDestination = NavDestination.Main(MainTab.HOME) }
                )
            }

            is NavDestination.Settings -> {
                SettingsScreen(
                    onBack = { currentDestination = NavDestination.Main(MainTab.PROFILE) },
                    onEditProfile = { currentDestination = NavDestination.EditProfile },
                    canEditProfile = authState.authenticatedProfile?.roles?.contains("CLIENTE") == true,
                    onAccountSecurity = { currentDestination = NavDestination.AccountSecurity },
                    onPermissions = { currentDestination = NavDestination.Permissions },
                    onAppearance = { currentDestination = NavDestination.Preferences },
                    onFaq = { currentDestination = NavDestination.Faq },
                    onTermsAndPrivacy = { currentDestination = NavDestination.TermsAndPrivacy() },
                    onLogout = authViewModel::logout,
                    onCommercialChanges = if (com.gymvip.mobile.domain.model.AccountCapabilities(
                            authState.authenticatedProfile?.roles.orEmpty(),
                            authState.authenticatedProfile?.permissions
                        ).canReviewCommercialChanges) {
                        { currentDestination = NavDestination.CommercialChanges }
                    } else null
                )
            }

            is NavDestination.CompanyRequests -> {
                val profile = authState.authenticatedProfile
                if (authState.isAuthenticated && profile != null && "SUPER_ADMIN" in profile.roles) {
                    com.gymvip.mobile.features.saas.CompanyRequestsScreen(
                        api = AppContainer.saasExperienceApi, accountId = profile.accountId,
                        tokenStore = AppContainer.secureTokenStore,
                        initialRequestId = requestedAffiliationId,
                        onBack = { requestedAffiliationId = null; currentDestination = NavDestination.Main(MainTab.HOME) }
                    )
                } else LaunchedEffect(Unit) { currentDestination = NavDestination.Login }
            }
            is NavDestination.AffiliationTracking -> {
                if (authState.isAuthenticated) {
                    LaunchedEffect(Unit) { currentDestination = NavDestination.Main(MainTab.HOME) }
                    return@GymVipTheme
                }
                var code by remember(dest.subscriptionId) { mutableStateOf<String?>(null) }
                var checking by remember(dest.subscriptionId) { mutableStateOf(true) }
                LaunchedEffect(dest.subscriptionId) {
                    code = com.gymvip.mobile.notification.savedAffiliationTrackingCode(dest.subscriptionId)
                    checking = false
                }
                com.gymvip.mobile.presentation.screen.settings.SettingsPage("Seguimiento de afiliación", { currentDestination = NavDestination.GymExplorer }) {
                    if (checking) androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth())
                    else if (code != null) com.gymvip.mobile.features.gyms.CompanyRequestTracking(AppContainer.saasExperienceApi, initialCode = code)
                    else androidx.compose.material3.Text("No pudimos validar el aviso. Consulta tu solicitud con el código de seguimiento en el directorio.")
                }
            }
            is NavDestination.CommercialChanges -> {
                val profile = authState.authenticatedProfile
                val canReview = profile != null && com.gymvip.mobile.domain.model.AccountCapabilities(profile.roles, profile.permissions).canReviewCommercialChanges
                if (authState.isAuthenticated && profile != null && canReview) {
                    com.gymvip.mobile.features.saas.CommercialChangesScreen(
                        api = AppContainer.saasExperienceApi,
                        accountId = profile.accountId,
                        onBack = { currentDestination = NavDestination.Settings }
                    )
                } else {
                    LaunchedEffect(Unit) { currentDestination = NavDestination.Settings }
                }
            }

            is NavDestination.AccountSecurity -> {
                profileViewModel?.let {
                    AccountSecurityScreen(
                        viewModel = it,
                        onBack = { currentDestination = NavDestination.Settings },
                        onChangePassword = { currentDestination = NavDestination.ConfirmEmail },
                        isMember = authState.authenticatedProfile?.roles?.contains("CLIENTE") == true,
                        onAccountDeleted = {
                            authViewModel.logout()
                            currentDestination = NavDestination.Login
                        }
                    )
                }
            }

            is NavDestination.ConfirmEmail -> {
                ConfirmEmailScreen(
                    viewModel = authViewModel,
                    registeredEmail = authState.authenticatedProfile?.email.orEmpty(),
                    onBack = { currentDestination = NavDestination.AccountSecurity }
                )
            }

            is NavDestination.EditProfile -> {
                profileViewModel?.let {
                    EditProfileScreen(viewModel = it, onBack = { currentDestination = NavDestination.Settings })
                }
            }

            is NavDestination.TermsAndPrivacy -> {
                val accountId = authState.authenticatedProfile?.accountId ?: "unknown_account"
                TermsAndPrivacyScreen(
                    repository = AppContainer.legalConsentRepository,
                    accountId = accountId,
                    requiredAcceptance = dest.requiresAcceptance,
                    onBackOrAccepted = {
                        currentDestination = if (dest.requiresAcceptance) {
                            NavDestination.Main(currentTab)
                        } else NavDestination.Settings
                    }
                )
            }

            is NavDestination.Preferences -> {
                PreferencesScreen(
                    viewModel = preferencesViewModel,
                    canViewTechnicalDiagnostics = com.gymvip.mobile.domain.model.AccountCapabilities(authState.authenticatedProfile?.roles.orEmpty()).canViewTechnicalDiagnostics,
                    onBack = { currentDestination = NavDestination.Settings }
                )
            }

            is NavDestination.Permissions -> {
                AppPermissionsScreen(onBack = { currentDestination = NavDestination.Settings })
            }

            is NavDestination.Main -> {
                if (!authState.isAuthenticated) {
                    LoginScreen(
                        viewModel = authViewModel,
                        onNavigateToActivation = { currentDestination = NavDestination.Activation },
                        onNavigateToRecovery = { currentDestination = NavDestination.PasswordRecovery }
                    )
                    return@GymVipTheme
                }
                val accountId = authState.authenticatedProfile?.accountId ?: "unknown_account"
                val userRoles = authState.authenticatedProfile?.roles.orEmpty()
                val capabilities = com.gymvip.mobile.domain.model.AccountCapabilities(userRoles, authState.authenticatedProfile?.permissions)
                val isClient = capabilities.isClient
                val isStaff = !isClient
                val isExecutive = userRoles.any { it == "ADMIN" || it == "SUPER_ADMIN" || it == "ADMIN_EMPRESA" || it == "GERENTE" || it == "GERENTE_GENERAL" || it == "GERENTE_SEDE" }
                val visibleTabs = capabilities.mainTabs()

                LaunchedEffect(preferencesState.showGuides, authState.isAuthenticated) {
                    if (authState.isAuthenticated) {
                        AppContainer.enterpriseTrainingRepository.syncShowGuidesToServer(preferencesState.showGuides)
                    }
                }

                // ViewModels para la sesión del socio
                val homeViewModel = remember(accountId) {
                    HomeViewModel(
                        memberRepository = AppContainer.memberRepository,
                        getMembershipSummaryUseCase = AppContainer.getMembershipSummaryUseCase,
                        configRepository = AppContainer.configRepository,
                        accountId = accountId,
                        isStaff = isStaff
                    )
                }

                val membershipViewModel = remember(accountId) {
                    MembershipViewModel(
                        getMembershipSummaryUseCase = AppContainer.getMembershipSummaryUseCase,
                        getPaymentHistoryUseCase = AppContainer.getPaymentHistoryUseCase,
                        accountId = accountId,
                        isStaff = isStaff,
                        plansRepository = AppContainer.membershipPlansRepository,
                        getOwnMembershipAccess = AppContainer.getOwnMembershipAccessUseCase
                    )
                }

                val catalogViewModel = remember(accountId) {
                    CatalogViewModel(getCatalogUseCase = AppContainer.getCatalogUseCase)
                }

                val ownLoyaltyViewModel = remember(accountId, isStaff) {
                    if (!isStaff) com.gymvip.mobile.presentation.viewmodel.OwnLoyaltyViewModel(AppContainer.ownLoyaltyUseCases, accountId) else null
                }
                DisposableEffect(ownLoyaltyViewModel) { onDispose { ownLoyaltyViewModel?.onCleared() } }
                val ownBenefitsViewModel = remember(accountId, isStaff) {
                    if (!isStaff) com.gymvip.mobile.presentation.viewmodel.OwnBenefitsViewModel(AppContainer.ownBenefitsUseCases, accountId, onChanged = { ownLoyaltyViewModel?.externalPointsChanged() }) else null
                }
                DisposableEffect(ownBenefitsViewModel) { onDispose { ownBenefitsViewModel?.onCleared() } }

                val benefitAgendaViewModel = remember(accountId, capabilities.canViewBenefitAgenda) {
                    if (capabilities.canViewBenefitAgenda) com.gymvip.mobile.presentation.viewmodel.BenefitAgendaViewModel(AppContainer.getAssignedBenefitAgendaUseCase, accountId) else null
                }
                DisposableEffect(benefitAgendaViewModel) { onDispose { benefitAgendaViewModel?.onCleared() } }
                val favoritesViewModel = remember(accountId) {
                    FavoritesViewModel(
                        manageFavoritesUseCase = AppContainer.manageFavoritesUseCase,
                        syncFavoritesUseCase = AppContainer.syncFavoritesUseCase,
                        accountId = accountId
                    )
                }

                val inboxViewModel = remember(accountId, userRoles, AppContainer.memberApi.snapshotOrigin) {
                    InboxViewModel(
                        getInboxUseCase = AppContainer.getInboxUseCase,
                        unreadCountLoader = AppContainer.memberApi::getInboxUnreadCount,
                        scheduleNoticeLoader = AppContainer.getScheduleNoticeUseCase::notice,
                        accountId = accountId
                    )
                }
                DisposableEffect(inboxViewModel) {
                    onDispose { inboxViewModel.onCleared() }
                }
                val scheduleNoticeViewModel = remember(accountId, userRoles, AppContainer.memberApi.snapshotOrigin) {
                    com.gymvip.mobile.presentation.viewmodel.ScheduleNoticeViewModel(AppContainer.getScheduleNoticeUseCase, accountId)
                }
                DisposableEffect(scheduleNoticeViewModel) { onDispose { scheduleNoticeViewModel.onCleared() } }
                val inboxState by inboxViewModel.uiState.collectAsState()
                LaunchedEffect(requestedInboxItem, accountId) {
                    requestedInboxItem?.let { inboxViewModel.openFromPush(it.itemId, schedule = it.destination == com.gymvip.mobile.notification.PushDestination.SCHEDULE_INBOX); requestedInboxItem = null }
                }
                LaunchedEffect(inboxRevision) {
                    if (inboxRevision > 0) inboxViewModel.refresh()
                }

                val drawerState = rememberDrawerState(DrawerValue.Closed)
                ModalNavigationDrawer(
                    drawerState = drawerState,
                    drawerContent = {
                        VipDrawerContent(
                            memberName = homeViewModel.uiState.collectAsState().value.profile?.firstName
                                ?: authState.authenticatedProfile?.email.orEmpty(),
                            memberEmail = authState.authenticatedProfile?.email.orEmpty(),
                            preferredBranchName = preferredBranchName,
                            isClient = isClient,
                            isStaff = isStaff,
                            canBrowseCatalog = capabilities.canBrowseCatalog,
                            canViewClasses = capabilities.canViewClasses,
                            canViewExerciseLibrary = capabilities.canViewExerciseLibrary,
                            onCompanyRequests = if ("SUPER_ADMIN" in userRoles) {
                                { requestedAffiliationId = null; currentDestination = NavDestination.CompanyRequests }
                            } else null,
                            onCommercialChanges = if (capabilities.canReviewCommercialChanges) {
                                { currentDestination = NavDestination.CommercialChanges }
                            } else null,
                            currentDestination = currentDestination,
                            currentTab = currentTab,
                            onSelectTab = { tab ->
                                if (tab in visibleTabs) {
                                    currentTab = tab
                                    currentDestination = NavDestination.Main(tab)
                                }
                            },
                            onNavigate = { target -> currentDestination = target },
                            onLogout = authViewModel::logout,
                            onCloseDrawer = { coroutineScope.launch { drawerState.close() } }
                        )
                    }
                ) {
                    Scaffold(
                        topBar = {
                            VipTopAppBar(
                                unreadCount = inboxState.authoritativeUnreadCount?.coerceAtMost(Int.MAX_VALUE.toLong())?.toInt(),
                                title = when (currentTab) {
                                    MainTab.HOME -> "GYM VIP"
                                    MainTab.MEMBERSHIP -> "Membresía"
                                    MainTab.TRAINING -> "Entrenamiento"
                                    MainTab.CATALOG -> if (isClient) "Tienda y Planes" else "Consulta de catálogo"
                                    MainTab.INBOX -> "Avisos"
                                    MainTab.PROFILE -> "Mi Perfil"
                                },
                                onOpenDrawer = { coroutineScope.launch { drawerState.open() } },
                                onOpenInbox = if (currentTab != MainTab.INBOX) {
                                    {
                                        currentTab = MainTab.INBOX
                                        currentDestination = NavDestination.Main(MainTab.INBOX)
                                    }
                                } else null,
                                onOpenProfile = if (currentTab != MainTab.PROFILE) {
                                    { currentTab = MainTab.PROFILE; currentDestination = NavDestination.Main(MainTab.PROFILE) }
                                } else null,
                                onOpenSettings = if (currentTab == MainTab.PROFILE) {
                                    { currentDestination = NavDestination.Settings }
                                } else null,
                                onSyncClick = {
                                    if (capabilities.canBrowseCatalog) catalogViewModel.refresh()
                                    if (isClient) favoritesViewModel.syncPending()
                                    membershipViewModel.refresh()
                                    homeViewModel.refreshAll()
                                    inboxViewModel.refresh()
                                    coroutineScope.launch {
                                        if (isClient) {
                                            AppContainer.enterpriseTrainingRepository.syncPendingWorkouts(accountId)
                                            refreshOrders()
                                        }
                                    }
                                }
                            )
                        },
                        bottomBar = {
                            VipNavigationBar(
                                currentTab = currentTab,
                                visibleTabs = visibleTabs.filter { it != MainTab.PROFILE },
                                onTabSelected = { tab ->
                                    if (tab in visibleTabs) {
                                        currentTab = tab
                                        currentDestination = NavDestination.Main(tab)
                                        com.gymvip.mobile.telemetry.VipAnalyticsTracker.logScreenView(tab.name)
                                    }
                                }
                            )
                        }
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        ) {
                            when (currentTab) {
                                MainTab.HOME -> HomeScreen(
                                    viewModel = homeViewModel,
                                    accountId = accountId,
                                    training = AppContainer.enterpriseTrainingRepository,
                                    wellness = AppContainer.saasExperienceApi,
                                    isStaff = isStaff,
                                    userRoles = userRoles,
                                    preferredBranchName = preferredBranchName,
                                    canBrowseCatalog = capabilities.canBrowseCatalog,
                                    canViewStaffTraining = capabilities.canViewClasses || capabilities.canViewExerciseLibrary,
                                    onCommercialChanges = if (capabilities.canReviewCommercialChanges) {
                                        { currentDestination = NavDestination.CommercialChanges }
                                    } else null,
                                    onNavigateTab = { tab ->
                                        currentTab = tab
                                        currentDestination = NavDestination.Main(tab)
                                    },
                                    onNavigateCheckInScanner = { currentDestination = NavDestination.MemberCheckInScanner },
                                    onNavigateGymExplorer = { currentDestination = NavDestination.GymExplorer },
                                    onNavigateClasses = { currentDestination = NavDestination.ClassReservations },
                                    onNavigateProgress = { currentDestination = NavDestination.TrainingProgress }
                                )
                                MainTab.MEMBERSHIP -> if (!isStaff) MembershipScreen(
                                    viewModel = membershipViewModel,
                                    userRoles = userRoles,
                                    loyaltyViewModel = ownLoyaltyViewModel,
                                    benefitsViewModel = ownBenefitsViewModel
                                )
                                MainTab.TRAINING -> if (isStaff) com.gymvip.mobile.features.training.StaffTrainingScreen(
                                    capabilities = capabilities,
                                    benefitAgendaViewModel = benefitAgendaViewModel,
                                    onOpenExercises = { currentDestination = NavDestination.ExerciseCatalog },
                                    onOpenClasses = { currentDestination = NavDestination.ClassReservations }
                                ) else TrainingExperienceScreen(
                                    accountId = accountId,
                                    repository = AppContainer.enterpriseTrainingRepository,
                                    exerciseRepository = AppContainer.exerciseCatalogRepository,
                                    onOpenJournal = { currentDestination = NavDestination.Journal },
                                    onOpenWellnessPlanner = { currentDestination = NavDestination.WellnessPlanner },
                                    onOpenExercises = { currentDestination = NavDestination.ExerciseCatalog },
                                    onOpenProgress = { currentDestination = NavDestination.TrainingProgress },
                                    onOpenClasses = { currentDestination = NavDestination.ClassReservations }
                                )
                                MainTab.CATALOG -> if (capabilities.canBrowseCatalog) CatalogScreen(
                                    catalogViewModel = catalogViewModel,
                                    favoritesViewModel = favoritesViewModel,
                                    receptionWhatsAppNumber = AppContainer.configRepository.receptionWhatsAppNumber,
                                    canPurchase = userRoles.contains("CLIENTE"),
                                    canEditCart = cartBlockReason == null,
                                    cartBlockReason = cartBlockReason,
                                    cartCount = shoppingCart.totalQuantity,
                                    cartError = cartMutationState.notice ?: cartError,
                                    isRefreshingCart = refreshingOrders,
                                    onRetryCart = { coroutineScope.launch { refreshOrders() } },
                                    onOpenCart = { currentDestination = NavDestination.Cart },
                                    onAddToCart = { product ->
                                        mutateCart(CartMutation.Add(product.id))
                                    }
                                )
                                MainTab.INBOX -> InboxScreen(viewModel = inboxViewModel, scheduleViewModel = scheduleNoticeViewModel)
                                MainTab.PROFILE -> profileViewModel?.let {
                                    ProfileScreen(
                                        viewModel = it,
                                        userRoles = userRoles,
                                        onNavigateAdminScanner = { currentDestination = NavDestination.AdminScanner },
                                        onEditProfile = if (isClient) {
                                            { currentDestination = NavDestination.EditProfile }
                                        } else null
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
