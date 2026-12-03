package com.gymvip.mobile

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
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
import com.gymvip.mobile.features.exercises.ExerciseCreditsScreen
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
import com.gymvip.mobile.data.repository.CartRemote
import com.gymvip.mobile.data.repository.OfflineCartUiState
import com.gymvip.mobile.data.sync.NetworkConnectionState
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
import com.gymvip.mobile.presentation.screen.profile.ProfileAccountSheet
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

        LaunchedEffect(authState.isAuthenticated, authState.authenticatedProfile?.accountId) {
            if (authState.isAuthenticated && authState.authenticatedProfile?.roles?.contains("CLIENTE") == true) {
                syncPushRegistration()
            }
        }

        var currentDestination by remember { mutableStateOf<NavDestination>(NavDestination.Splash) }
        var currentTab by remember { mutableStateOf(MainTab.HOME) }

        val profileAccountId = authState.authenticatedProfile?.accountId?.takeIf { it.isNotBlank() }
        var showProfileSheet by remember(profileAccountId) { mutableStateOf(false) }
        var profileAvatarSeed by remember(profileAccountId) {
            mutableStateOf(profileAccountId.orEmpty().ifBlank { "atleta_vip" })
        }
        LaunchedEffect(profileAccountId) {
            profileAccountId?.let { profileAvatarSeed = AppContainer.configRepository.getAvatarSeed(it) }
        }
        val pendingPush by com.gymvip.mobile.notification.PushNavigation.pending.collectAsState()
        val inboxRevision by com.gymvip.mobile.notification.PushNavigation.inboxRevision.collectAsState()
        var requestedInboxItem by remember(profileAccountId) { mutableStateOf<String?>(null) }
        val orderScope = profileAccountId?.let { OrderCheckoutScope.fromBackend(it, com.gymvip.mobile.data.remote.api.GymVipHttpClient.baseUrl) }
        val networkOnline by NetworkConnectionState.online.collectAsState()
        val offlineCart = AppContainer.offlineCartRepository
        val offlineCartState by remember(orderScope) {
            orderScope?.let { offlineCart.observe(it) }
                ?: kotlinx.coroutines.flow.MutableStateFlow(OfflineCartUiState())
        }.collectAsState()
        val shoppingCart = offlineCartState.cart
        var catalogRevision by remember(orderScope) { mutableStateOf(0L) }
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
        suspend fun <T> orderCall(block: suspend (SupplementOrderApi) -> Result<T>): Result<T> {
            val scope = orderScope ?: throw kotlinx.coroutines.CancellationException("Session changed")
            return orderSessionGuard.call(scope) { token -> block(orderApi.forSession(scope.accountId, token)) }
        }
        val cartRemote = remember(orderScope) {
            object : CartRemote {
                override suspend fun fetch() = orderCall { it.cart() }
                override suspend fun setQuantity(productId: String, quantity: Int) = orderCall { it.setQuantity(productId, quantity) }
            }
        }
        suspend fun syncCart(retryRejected: Boolean = false) {
            val scope = orderScope ?: return
            if (networkOnline == false) { offlineCart.markOffline(scope); return }
            offlineCart.synchronize(scope, cartRemote, retryRejected)
            if (offlineCart.observe(scope).value.canCheckout) catalogRevision++
        }
        suspend fun refreshOrders() {
            if (refreshingOrders) return
            refreshingOrders = true
            cartError = null
            try {
                val scope = orderScope ?: throw kotlinx.coroutines.CancellationException("Session changed")
                if (!checkoutStorageReady) {
                    checkoutAttempt = pendingCheckouts.load(scope)
                    checkoutStorageReady = true
                }
                syncCart()
                if (networkOnline == false || offlineCart.observe(scope).value.offline) return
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
                    val digitalId = checkoutAttempt?.orderId ?: orders.firstOrNull {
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
        LaunchedEffect(orderScope, authState.isAuthenticated, networkOnline) {
            if (authState.isAuthenticated && authState.authenticatedProfile?.roles?.contains("CLIENTE") == true) {
                refreshOrders()
                while (networkOnline != false) {
                    kotlinx.coroutines.delay(10_000)
                    val state = orderScope?.let { offlineCart.observe(it).value }
                    if (state != null && state.pendingCount > 0 && state.error == null && !orderBusy && checkoutAttempt == null) syncCart()
                }
            }
        }
        LaunchedEffect(orderScope, offlineCartState.localRevision, networkOnline) {
            if (authState.isAuthenticated && authState.authenticatedProfile?.roles?.contains("CLIENTE") == true &&
                offlineCartState.pendingCount > 0 && networkOnline != false && checkoutAttempt == null) {
                kotlinx.coroutines.delay(300)
                if (!orderBusy) syncCart()
            }
        }
        val profileViewModel = if (authState.isAuthenticated && profileAccountId != null) {
            remember(profileAccountId) {
                ProfileViewModel(
                    memberRepository = AppContainer.memberRepository,
                    accountId = profileAccountId,
                    isStaff = !com.gymvip.mobile.domain.model.AccountCapabilities(
                        authState.authenticatedProfile?.roles.orEmpty(),
                        authState.authenticatedProfile?.permissions
                    ).isClient,
                    initialProfile = authState.authenticatedProfile
                )
            }
        } else null
        DisposableEffect(profileViewModel) {
            onDispose { profileViewModel?.onCleared() }
        }

        val parentDestination = when (val destination = currentDestination) {
            NavDestination.Settings -> NavDestination.Main(currentTab)
            NavDestination.Faq -> NavDestination.Settings
            NavDestination.Services, NavDestination.MemberCheckInScanner,
            NavDestination.ClassReservations -> NavDestination.Main(MainTab.HOME)
            NavDestination.GymExplorer -> if (authState.isAuthenticated) NavDestination.Main(MainTab.HOME) else NavDestination.Login
            NavDestination.BranchPicker -> NavDestination.Main(MainTab.HOME)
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

        val coroutineScope = rememberCoroutineScope()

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

                // Los consentimientos de member-app corresponden exclusivamente al socio.
                // El personal usa su identidad laboral y permisos devueltos por auth/me.
                if (authState.authenticatedProfile?.roles?.contains("CLIENTE") != true) {
                    currentDestination = NavDestination.Main(MainTab.HOME)
                    return@LaunchedEffect
                }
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
                currentDestination !is NavDestination.GymExplorer
            ) {
                currentTab = MainTab.HOME
                val onboardingSeen = AppContainer.configRepository.getBooleanPreference("onboarding_completed", false)
                currentDestination = if (onboardingSeen) NavDestination.Login else NavDestination.Onboarding
            }
        }

        LaunchedEffect(pendingPush, profileAccountId, authState.isAuthenticated, currentDestination) {
            val target = pendingPush ?: return@LaunchedEffect
            if (!authState.isAuthenticated) return@LaunchedEffect
            if (target.accountId != profileAccountId || authState.authenticatedProfile?.roles?.contains("CLIENTE") != true) {
                com.gymvip.mobile.notification.PushNavigation.clear()
                return@LaunchedEffect
            }
            val destination = currentDestination
            if (destination is NavDestination.Splash || destination is NavDestination.Login ||
                destination is NavDestination.PostLoginPermissions ||
                (destination is NavDestination.TermsAndPrivacy && destination.requiresAcceptance)) return@LaunchedEffect
            if (target.destination == com.gymvip.mobile.notification.PushDestination.ORDERS) {
                currentDestination = NavDestination.Cart
                com.gymvip.mobile.notification.PushNavigation.clear()
                refreshOrders()
                return@LaunchedEffect
            }
            requestedInboxItem = target.itemId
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
                        activeOrder = orders.firstOrNull { it.orderStatus !in setOf(OrderStatus.ENTREGADO, OrderStatus.CANCELADO, OrderStatus.RECHAZADO, OrderStatus.EXPIRADO, OrderStatus.DEVUELTO) },
                        orders = orders,
                        digitalPaymentLink = paymentLink,
                        culqiEnabled = paymentConfig.culqiEnabled,
                        mercadoPagoSandboxEnabled = paymentConfig.mercadoPagoSandboxEnabled,
                        busy = orderBusy || !checkoutStorageReady,
                        syncState = offlineCartState.copy(offline = networkOnline == false || offlineCartState.offline),
                        canCheckout = networkOnline != false && offlineCartState.canCheckout && !refreshingOrders,
                        onSyncCart = { coroutineScope.launch { syncCart(retryRejected = true) } },
                        checkoutRetryPending = checkoutAttempt != null,
                        checkoutReconciliationOnly = checkoutAttempt?.reconciliationOnly == true,
                        cancellationStatuses = cancelStatuses,
                        receipt = paymentReceipt,
                        receiptLoading = receiptLoading,
                        receiptError = receiptError,
                        errorMessage = cartError,
                        onQuantityChange = { productId, quantity ->
                            if (checkoutStorageReady && !orderBusy && checkoutAttempt == null) {
                                runCatching { orderScope?.let { offlineCart.setQuantity(it, productId, quantity) } }
                                    .onFailure { cartError = "No pudimos guardar la cantidad en el dispositivo." }
                            }
                        },
                        onClearCart = {
                            if (checkoutStorageReady && !orderBusy && checkoutAttempt == null) {
                                runCatching { orderScope?.let { offlineCart.clear(it) } }
                                    .onFailure { cartError = "No pudimos guardar los cambios del carrito." }
                            }
                        },
                        onCheckoutOrder = { method, notes ->
                            if (checkoutStorageReady && !orderBusy && !refreshingOrders && networkOnline != false && offlineCartState.canCheckout) {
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
                        onCancelOrder = { reason ->
                            val active = orders.firstOrNull { it.orderStatus == OrderStatus.PENDIENTE_PAGO }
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

            is NavDestination.BranchPicker -> {
                com.gymvip.mobile.features.gyms.BranchPickerScreen(
                    accountId = profileAccountId.orEmpty(),
                    assignedBranchId = authState.authenticatedProfile?.branchId,
                    repository = AppContainer.branchSelectionRepository,
                    onSelected = { currentDestination = NavDestination.Main(MainTab.HOME) },
                    onBack = { currentDestination = NavDestination.Main(MainTab.HOME) }
                )
            }
            is NavDestination.GymExplorer -> {
                val accountId = authState.authenticatedProfile?.accountId ?: authState.directoryAccountId ?: "public"
                GymsExplorerScreen(
                    accountId = accountId,
                    preferredBranchName = preferencesState.preferredBranchName,
                    repository = AppContainer.enterpriseTrainingRepository,
                    saasApi = AppContainer.saasExperienceApi,
                    canReview = authState.authenticatedProfile?.roles?.contains("CLIENTE") == true,
                    canPurchaseMembership = authState.directoryOnly && authState.directoryAccountId != null,
                    onMembershipActivated = { authViewModel.checkSession() },
                    onBranchSelected = {
                        currentDestination = if (authState.isAuthenticated) NavDestination.Main(currentTab) else NavDestination.Login
                    },
                    onBack = {
                        if (authState.directoryOnly) authViewModel.logout()
                        currentDestination = if (authState.isAuthenticated) NavDestination.Main(currentTab) else NavDestination.Login
                    }
                )
            }

            is NavDestination.WellnessPlanner -> {
                com.gymvip.mobile.features.saas.WellnessPlannerScreen(
                    saasApi = AppContainer.saasExperienceApi,
                    accountId = profileAccountId.orEmpty(),
                    weekStore = remember { com.gymvip.mobile.features.saas.WellnessWeekStore(AppContainer.database) },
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
                    onBack = { currentDestination = NavDestination.Main(currentTab) },
                    onEditProfile = { currentDestination = NavDestination.EditProfile },
                    canEditProfile = authState.authenticatedProfile?.roles?.contains("CLIENTE") == true,
                    onAccountSecurity = { currentDestination = NavDestination.AccountSecurity },
                    onPermissions = { currentDestination = NavDestination.Permissions },
                    onAppearance = { currentDestination = NavDestination.Preferences },
                    onFaq = { currentDestination = NavDestination.Faq },
                    onTermsAndPrivacy = { currentDestination = NavDestination.TermsAndPrivacy() },
                    onExerciseCredits = { currentDestination = NavDestination.ExerciseCredits },
                    onLogout = authViewModel::logout,
                    onCommercialChanges = if (com.gymvip.mobile.domain.model.AccountCapabilities(
                            authState.authenticatedProfile?.roles.orEmpty(),
                            authState.authenticatedProfile?.permissions
                        ).canReviewCommercialChanges) {
                        { currentDestination = NavDestination.CommercialChanges }
                    } else null
                )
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

            is NavDestination.ExerciseCredits -> {
                ExerciseCreditsScreen(onBack = { currentDestination = NavDestination.Settings })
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
                var requestedStaffOperationsSection by remember(accountId) { mutableStateOf<String?>(null) }
                val isClient = capabilities.isClient
                val isStaff = !isClient
                val isExecutive = userRoles.any { it == "ADMIN" || it == "SUPER_ADMIN" || it == "ADMIN_EMPRESA" || it == "GERENTE" || it == "GERENTE_GENERAL" || it == "GERENTE_SEDE" }
                // El perfil se abre desde el avatar del encabezado, no ocupa una pestaña inferior.
                val visibleTabs = capabilities.mainTabs().filterNot { it == MainTab.PROFILE }
                val selectTab: (MainTab) -> Unit = { tab ->
                    if (tab == MainTab.PROFILE) {
                        showProfileSheet = true
                        com.gymvip.mobile.telemetry.VipAnalyticsTracker.logScreenView(tab.name)
                    } else if (tab in visibleTabs || tab == MainTab.INBOX || tab == MainTab.TRAINING && (capabilities.canViewClasses || capabilities.canViewExerciseLibrary)) {
                        currentTab = tab
                        currentDestination = NavDestination.Main(tab)
                        com.gymvip.mobile.telemetry.VipAnalyticsTracker.logScreenView(tab.name)
                    }
                }
                val openStaffOperations: (String?) -> Unit = { section ->
                    requestedStaffOperationsSection = section
                    selectTab(MainTab.STAFF_OPERATIONS)
                }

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
                        plansRepository = AppContainer.membershipPlansRepository
                    )
                }

                val catalogViewModel = remember(accountId) {
                    CatalogViewModel(getCatalogUseCase = AppContainer.getCatalogUseCase)
                }

                val favoritesViewModel = remember(accountId) {
                    FavoritesViewModel(
                        manageFavoritesUseCase = AppContainer.manageFavoritesUseCase,
                        syncFavoritesUseCase = AppContainer.syncFavoritesUseCase,
                        accountId = accountId
                    )
                }

                val inboxViewModel = remember(accountId) {
                    InboxViewModel(
                        getInboxUseCase = AppContainer.getInboxUseCase,
                        unreadCountLoader = AppContainer.memberApi::getInboxUnreadCount,
                        accountId = accountId
                    )
                }
                DisposableEffect(inboxViewModel) {
                    onDispose { inboxViewModel.onCleared() }
                }
                val inboxState by inboxViewModel.uiState.collectAsState()
                LaunchedEffect(requestedInboxItem, accountId) {
                    requestedInboxItem?.let { inboxViewModel.openFromPush(it); requestedInboxItem = null }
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
                            preferredBranchName = preferencesState.preferredBranchName,
                            isClient = isClient,
                            isStaff = isStaff,
                            staffTabs = visibleTabs.filter { it in listOf(MainTab.STAFF_MEMBERS,MainTab.STAFF_OPERATIONS,MainTab.STAFF_MANAGEMENT) },
                            canBrowseCatalog = capabilities.canBrowseCatalog,
                            canViewClasses = capabilities.canViewClasses,
                            canViewExerciseLibrary = capabilities.canViewExerciseLibrary,
                            onCommercialChanges = if (capabilities.canReviewCommercialChanges) {
                                { currentDestination = NavDestination.CommercialChanges }
                            } else null,
                            currentDestination = currentDestination,
                            currentTab = currentTab,
                            onSelectTab = selectTab,
                            onNavigate = { target -> currentDestination = target },
                            onLogout = authViewModel::logout,
                            onCloseDrawer = { coroutineScope.launch { drawerState.close() } },
                            onSyncData = {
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
                    }
                ) {
                    Scaffold(
                        topBar = {
                            VipTopAppBar(
                                unreadCount = inboxState.authoritativeUnreadCount?.coerceAtMost(Int.MAX_VALUE.toLong())?.toInt()
                                    ?: if (inboxState.loadFailed) null else inboxState.unreadCount,
                                title = when (currentTab) {
                                    MainTab.HOME -> "GYM VIP"
                                    MainTab.MEMBERSHIP -> "Membresía"
                                    MainTab.TRAINING -> "Entrenamiento"
                                    MainTab.CATALOG -> if (isClient) "Catálogo" else "Consulta de catálogo"
                                    MainTab.INBOX -> "Avisos"
                                    MainTab.PROFILE -> "Mi Perfil"
                                    MainTab.STAFF_MEMBERS -> "Socios de la sede"
                                    MainTab.STAFF_OPERATIONS -> "Operación de sede"
                                    MainTab.STAFF_MANAGEMENT -> "Gestión de sede"
                                },
                                onOpenDrawer = { coroutineScope.launch { drawerState.open() } },
                                onOpenInbox = {
                                    currentTab = MainTab.INBOX
                                    currentDestination = NavDestination.Main(MainTab.INBOX)
                                },
                                profileAvatarSeed = profileAvatarSeed,
                                onOpenProfile = { showProfileSheet = true },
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
                                visibleTabs = visibleTabs,
                                onTabSelected = selectTab
                            )
                        }
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        ) {
                            when (currentTab) {
                                MainTab.STAFF_MEMBERS -> if (capabilities.permits("members.read")) androidx.compose.runtime.key(accountId) {
                                    com.gymvip.mobile.features.staff.StaffMembersScreen(AppContainer.staffApi, capabilities)
                                }
                                MainTab.STAFF_OPERATIONS -> if (capabilities.isBranchOperator) androidx.compose.runtime.key(accountId) {
                                    com.gymvip.mobile.features.staff.StaffOperationsScreen(
                                        AppContainer.staffApi,
                                        capabilities,
                                        initialSection = requestedStaffOperationsSection,
                                        onInitialSectionConsumed = { requestedStaffOperationsSection = null }
                                    )
                                }
                                MainTab.STAFF_MANAGEMENT -> if (capabilities.canManageBranch) androidx.compose.runtime.key(accountId) {
                                    com.gymvip.mobile.features.staff.StaffManagementScreen(AppContainer.staffApi, capabilities, authState.authenticatedProfile?.branchId.orEmpty())
                                }
                                MainTab.HOME -> if (capabilities.isBranchOperator) androidx.compose.runtime.key(accountId) {
                                    com.gymvip.mobile.features.staff.StaffHomeScreen(AppContainer.staffApi, capabilities, userRoles, selectTab, openStaffOperations)
                                } else HomeScreen(
                                    viewModel = homeViewModel,
                                    accountId = accountId,
                                    training = AppContainer.enterpriseTrainingRepository,
                                    wellness = AppContainer.saasExperienceApi,
                                    isStaff = isStaff,
                                    userRoles = userRoles,
                                    preferredBranchName = preferencesState.preferredBranchName,
                                    canBrowseCatalog = capabilities.canBrowseCatalog,
                                    canViewStaffTraining = capabilities.canViewClasses || capabilities.canViewExerciseLibrary,
                                    onCommercialChanges = if (capabilities.canReviewCommercialChanges) {
                                        { currentDestination = NavDestination.CommercialChanges }
                                    } else null,
                                    onNavigateTab = selectTab,
                                    onNavigateCheckInScanner = { currentDestination = NavDestination.MemberCheckInScanner },
                                    onNavigateGymExplorer = { currentDestination = NavDestination.BranchPicker },
                                    onNavigateClasses = { currentDestination = NavDestination.ClassReservations },
                                    onNavigateProgress = { currentDestination = NavDestination.TrainingProgress }
                                )
                                MainTab.MEMBERSHIP -> if (!isStaff) MembershipScreen(
                                    viewModel = membershipViewModel,
                                    userRoles = userRoles
                                )
                                MainTab.TRAINING -> if (isStaff) com.gymvip.mobile.features.training.StaffTrainingScreen(
                                    capabilities = capabilities,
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
                                    canPurchase = isClient,
                                    cartCount = shoppingCart.totalQuantity,
                                    cartSyncState = offlineCartState.copy(offline = networkOnline == false || offlineCartState.offline),
                                    refreshRevision = catalogRevision,
                                    cartError = cartError,
                                    isRefreshingCart = orderBusy,
                                    onRetryCart = { coroutineScope.launch { syncCart(retryRejected = true) } },
                                    onOpenCart = { currentDestination = NavDestination.Cart },
                                    onAddToCart = { product ->
                                        if (checkoutStorageReady && !orderBusy && checkoutAttempt == null) {
                                            runCatching { orderScope?.let { offlineCart.add(it, product) }; cartError = null }
                                                .onFailure { cartError = it.message ?: "No pudimos guardar el producto en este dispositivo." }
                                        } else if (checkoutAttempt != null) {
                                            cartError = "Tienes un pedido pendiente de confirmar. Abre el carrito para consultar su estado."
                                        }
                                    }
                                )
                                MainTab.INBOX -> InboxScreen(viewModel = inboxViewModel)
                                MainTab.PROFILE -> profileViewModel?.let {
                                    ProfileScreen(
                                        viewModel = it,
                                        userRoles = userRoles,
                                        onNavigateAdminScanner = { currentDestination = NavDestination.AdminScanner },
                                        onEditProfile = if (isClient) {
                                            { currentDestination = NavDestination.EditProfile }
                                        } else null,
                                        onAvatarSeedChanged = { profileAvatarSeed = it }
                                    )
                                }
                            }
                        }
                    }
                    if (showProfileSheet) {
                        profileViewModel?.let { viewModel ->
                            ProfileAccountSheet(
                                viewModel = viewModel,
                                userRoles = userRoles,
                                onDismiss = { showProfileSheet = false },
                                onOpenSettings = {
                                    showProfileSheet = false
                                    currentDestination = NavDestination.Settings
                                },
                                onNavigateAdminScanner = {
                                    showProfileSheet = false
                                    currentDestination = NavDestination.AdminScanner
                                },
                                onAvatarSeedChanged = { profileAvatarSeed = it },
                                onEditProfile = if (isClient) {
                                    {
                                        showProfileSheet = false
                                        currentDestination = NavDestination.EditProfile
                                    }
                                } else null
                            )
                        }
                    }
                }
            }
        }
    }
}
