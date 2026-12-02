package com.gymvip.mobile.presentation.screen.catalog

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Slider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.input.KeyboardType
import com.gymvip.mobile.domain.model.Product
import com.gymvip.mobile.presentation.screen.faq.receptionWhatsAppUrl
import kotlinx.coroutines.CancellationException
import com.gymvip.mobile.domain.model.ProductCategory
import com.gymvip.mobile.presentation.component.EmptyView
import com.gymvip.mobile.presentation.component.FavoriteItemCard
import com.gymvip.mobile.presentation.component.LoadingView
import com.gymvip.mobile.presentation.component.OfflineBanner
import com.gymvip.mobile.presentation.viewmodel.CatalogViewModel
import com.gymvip.mobile.presentation.viewmodel.FavoritesViewModel
import com.gymvip.mobile.presentation.theme.accentForeground
import com.gymvip.mobile.presentation.theme.vipOutlinedTextFieldColors
import kotlin.math.roundToLong

@Composable
fun CatalogScreen(
    catalogViewModel: CatalogViewModel,
    favoritesViewModel: FavoritesViewModel,
    receptionWhatsAppNumber: String?,
    canPurchase: Boolean = false,
    cartCount: Int = 0,
    cartSyncState: com.gymvip.mobile.data.repository.OfflineCartUiState = com.gymvip.mobile.data.repository.OfflineCartUiState(),
    refreshRevision: Long = 0,
    cartError: String? = null,
    isRefreshingCart: Boolean = false,
    onRetryCart: () -> Unit = {},
    onOpenCart: () -> Unit = {},
    onAddToCart: (Product) -> Unit = {}
) {
    var sectionsExpanded by rememberSaveable { mutableStateOf(false) }
    val catalogState by catalogViewModel.uiState.collectAsState()
    val favoritesState by favoritesViewModel.uiState.collectAsState()
    val connectionOnline by com.gymvip.mobile.data.sync.NetworkConnectionState.online.collectAsState()
    val selectedSubTab = catalogState.selectedSubTab.takeIf { canPurchase || it < 2 } ?: 0
    LaunchedEffect(catalogViewModel, refreshRevision, connectionOnline) { catalogViewModel.refresh() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        OfflineBanner(
            isOffline = catalogState.isOffline && (!canPurchase || !cartSyncState.offline),
            pendingSyncCount = if (canPurchase) favoritesState.pendingCount else 0
        )
        if (canPurchase) CartSyncNotice(cartSyncState, onRetryCart, Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        if (catalogState.usingCache && (!canPurchase || !cartSyncState.offline)) Text(
            "Catálogo guardado en el dispositivo · precios y disponibilidad sujetos a actualización",
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
            Text("Suplementos", style = MaterialTheme.typography.headlineMedium)
            Text(
                "Productos y promociones disponibles en recepción.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TextButton(onClick = { sectionsExpanded = !sectionsExpanded }, modifier = Modifier.weight(1f)) {
                val currentSection = when (selectedSubTab) {
                    1 -> "Promociones"
                    2 -> "Favoritos (" + favoritesState.favorites.size + ")"
                    else -> "Productos"
                }
                Text(if (sectionsExpanded) "Ocultar secciones" else "$currentSection ▾")
            }
            if (canPurchase) {
                OutlinedButton(onClick = onOpenCart) {
                    Icon(Icons.Outlined.ShoppingCart, contentDescription = "Carrito y pedidos")
                    Spacer(Modifier.width(6.dp))
                    Text(cartCount.toString())
                }
            }
        }
        if (cartError != null) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(cartError, color = MaterialTheme.colorScheme.error)
                OutlinedButton(onClick = onRetryCart, enabled = !isRefreshingCart) {
                    Text(if (isRefreshingCart) "Actualizando…" else "Reintentar carrito")
                }
            }
        }

        if (sectionsExpanded) {
            TabRow(
                selectedTabIndex = selectedSubTab,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.accentForeground,
                indicator = { tabPositions ->
                    TabRowDefaults.SecondaryIndicator(
                        modifier = Modifier.tabIndicatorOffset(tabPositions[catalogState.selectedSubTab]),
                        color = MaterialTheme.colorScheme.accentForeground
                    )
                }
            ) {
                Tab(
                    selected = selectedSubTab == 0,
                    onClick = {
                        catalogViewModel.setSubTab(0)
                        sectionsExpanded = false
                        catalogViewModel.togglePromotionsOnly(false)
                    },
                    text = { Text("Productos", style = MaterialTheme.typography.titleSmall) }
                )
                Tab(
                    selected = selectedSubTab == 1,
                    onClick = {
                        catalogViewModel.setSubTab(1)
                        sectionsExpanded = false
                        catalogViewModel.togglePromotionsOnly(true)
                    },
                    text = { Text("Promociones", style = MaterialTheme.typography.titleSmall) }
                )
                if (canPurchase) Tab(
                    selected = selectedSubTab == 2,
                    onClick = { catalogViewModel.setSubTab(2); sectionsExpanded = false },
                    text = {
                        val count = favoritesState.favorites.size
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Outlined.StarBorder, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text("Favoritos ($count)", style = MaterialTheme.typography.titleSmall)
                        }
                    }
                )
            }

        }

        when (selectedSubTab) {
            0 -> CatalogTab(
                state = catalogState,
                promotionsOnlyTab = false,
                onFilterCategory = { catalogViewModel.setCategoryFilter(it) },
                onFilterPromotions = catalogViewModel::togglePromotionsOnly,
                onRefresh = catalogViewModel::refresh,
                loadThumbnail = catalogViewModel::getThumbnail,
                receptionWhatsAppNumber = receptionWhatsAppNumber,
                onAddToFavorites = if (canPurchase) ({ favoritesViewModel.openAddDialog(it) }) else null,
                onAddToCart = if (canPurchase) onAddToCart else null,
                isCartBusy = isRefreshingCart
            )
            1 -> CatalogTab(
                state = catalogState,
                promotionsOnlyTab = true,
                onFilterCategory = { catalogViewModel.setCategoryFilter(it) },
                onFilterPromotions = catalogViewModel::togglePromotionsOnly,
                onRefresh = catalogViewModel::refresh,
                loadThumbnail = catalogViewModel::getThumbnail,
                receptionWhatsAppNumber = receptionWhatsAppNumber,
                onAddToFavorites = if (canPurchase) ({ favoritesViewModel.openAddDialog(it) }) else null,
                onAddToCart = if (canPurchase) onAddToCart else null,
                isCartBusy = isRefreshingCart
            )
            2 -> FavoritesTab(
                state = favoritesState,
                onEditNote = { favoritesViewModel.openEditNoteDialog(it) },
                onDelete = { favoritesViewModel.deleteFavorite(it) },
                onSyncNow = { favoritesViewModel.syncPending() }
            )
        }
    }

    // Diálogo para Agregar Favorito con Nota Personal
    if (canPurchase && favoritesState.isAddingDialogForProduct != null) {
        val product = favoritesState.isAddingDialogForProduct
        AlertDialog(
            onDismissRequest = { favoritesViewModel.dismissDialog() },
            title = {
                Text(
                    text = "Guardar en Mis Favoritos",
                    style = MaterialTheme.typography.titleMedium
                )
            },
            text = {
                Column {
                    Text(
                        text = "Producto: ${product?.name}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.accentForeground
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = favoritesState.noteInput,
                        onValueChange = { favoritesViewModel.updateNoteInput(it) },
                        label = { Text("Nota personal (opcional)") },
                        placeholder = { Text("Ej: Consultar sabor vainilla en recepción") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth(),
                        colors = vipOutlinedTextFieldColors()
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "${favoritesState.noteInput.length} / 250 caracteres",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { favoritesViewModel.saveFavoriteFromDialog() },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Text("Guardar")
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { favoritesViewModel.dismissDialog() },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.accentForeground)
                ) {
                    Text("Cancelar")
                }
            }
        )
    }

    // Diálogo para Editar Nota Personal de Favorito Existente
    if (favoritesState.activeDialogFavorite != null) {
        val fav = favoritesState.activeDialogFavorite
        AlertDialog(
            onDismissRequest = { favoritesViewModel.dismissDialog() },
            title = { Text("Editar Nota Personal") },
            text = {
                Column {
                    Text(
                        text = "Producto: ${fav?.productName}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.accentForeground
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = favoritesState.noteInput,
                        onValueChange = { favoritesViewModel.updateNoteInput(it) },
                        label = { Text("Nota personal") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth(),
                        colors = vipOutlinedTextFieldColors()
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "${favoritesState.noteInput.length} / 250 caracteres",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { favoritesViewModel.saveEditedNote() },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Text("Actualizar Nota")
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { favoritesViewModel.dismissDialog() },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.accentForeground)
                ) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@Composable
private fun CatalogTab(
    state: com.gymvip.mobile.presentation.viewmodel.CatalogUiState,
    promotionsOnlyTab: Boolean,
    onFilterCategory: (ProductCategory?) -> Unit,
    onFilterPromotions: (Boolean) -> Unit,
    onRefresh: () -> Unit,
    loadThumbnail: suspend (String) -> ByteArray,
    receptionWhatsAppNumber: String?,
    onAddToFavorites: ((Product) -> Unit)?,
    onAddToCart: ((Product) -> Unit)?,
    isCartBusy: Boolean = false
) {
    val scrollCategories = rememberScrollState()
    var query by remember { mutableStateOf("") }
    var maxPrice by remember { mutableStateOf("") }
    var supplementCategory by remember { mutableStateOf<String?>(null) }
    var selectedId by remember { mutableStateOf<String?>(null) }
    var finishedOnly by remember { mutableStateOf(false) }
    val categories = state.products.mapNotNull { it.catalogCategory }
        .filter { code -> ProductCategory.entries.none { it.name == code } }.distinct().sorted()
    val limit = maxPrice.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }
    val badLimit = maxPrice.isNotBlank() && limit == null
    val highestAvailablePrice = (state.products.maxOfOrNull { maxOf(it.currentPrice.cents, it.price.cents) } ?: 100L)
        .coerceAtLeast(100L) / 100f
    val sliderPrice = (limit?.toFloat() ?: highestAvailablePrice).coerceIn(0f, highestAvailablePrice)
    val visibleProducts = if (badLimit) emptyList() else state.products.filterCatalog(
        query = query,
        category = state.selectedCategory,
        supplementCategory = supplementCategory,
        onlyPromotions = !finishedOnly && (promotionsOnlyTab || state.onlyPromotions),
        maxPrice = limit,
        finishedOnly = finishedOnly
    )

    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(value = query, onValueChange = { query = it },
            label = { Text("Buscar producto o marca") }, singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp))
        OutlinedTextField(
            value = maxPrice,
            onValueChange = { maxPrice = normalizeCatalogPriceInput(it) },
            label = { Text("Precio máximo (S/)") },
            placeholder = { Text("Sin límite") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            isError = badLimit,
            trailingIcon = if (maxPrice.isNotEmpty()) ({
                TextButton(onClick = { maxPrice = "" }) { Text("Quitar") }
            }) else null,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
        )
        if (badLimit) {
            Text(
                "Escribe un precio válido, por ejemplo 120 o 120.50.",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp)
            )
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 2.dp)) {
            Slider(
                value = sliderPrice,
                onValueChange = { value -> maxPrice = formatCatalogPrice(value) },
                valueRange = 0f..highestAvailablePrice
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("S/ 0.00", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    if (limit == null) "Sin límite" else "Hasta S/ ${formatCatalogPrice(limit.toFloat())}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.accentForeground
                )
                Text("S/ ${formatCatalogPrice(highestAvailablePrice)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(scrollCategories)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (promotionsOnlyTab) {
                FilterChip(
                    selected = !finishedOnly,
                    onClick = { finishedOnly = false; onFilterPromotions(true) },
                    label = { Text("Vigentes") }
                )
            } else {
                FilterChip(
                    selected = !state.onlyPromotions && !finishedOnly,
                    onClick = { finishedOnly = false; onFilterPromotions(false) },
                    label = { Text("Todos") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                    )
                )
                FilterChip(
                    selected = state.onlyPromotions && !finishedOnly,
                    onClick = { finishedOnly = false; onFilterPromotions(true) },
                    label = { Text("Promociones") }
                )
            }
            FilterChip(
                selected = finishedOnly,
                onClick = { finishedOnly = true; onFilterPromotions(false) },
                label = { Text("Finalizadas") }
            )
            FilterChip(
                selected = state.selectedCategory == null && supplementCategory == null,
                onClick = { supplementCategory = null; onFilterCategory(null) },
                label = { Text("Todas las categorías") }
            )
            ProductCategory.entries.filter { category ->
                state.products.any { it.category == category }
            }.forEach { cat ->
                val name = when (cat) {
                    ProductCategory.PLAN_MEMBRESIA -> "Planes"
                    ProductCategory.SUPLEMENTO -> "Suplementos"
                    ProductCategory.BEBIDA -> "Bebidas"
                    ProductCategory.MERCHANDISING -> "Merchandising"
                    ProductCategory.SERVICIO_ESPECIAL -> "Especiales"
                }
                FilterChip(
                    selected = state.selectedCategory == cat && supplementCategory == null,
                    onClick = { supplementCategory = null; onFilterCategory(cat) },
                    label = { Text(name) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                    )
                )
            }
            categories.forEach { category ->
                FilterChip(
                    selected = supplementCategory == category,
                    onClick = { supplementCategory = category; onFilterCategory(null) },
                    label = { Text(category.lowercase().replaceFirstChar { it.uppercase() }) }
                )
            }
        }

        if (state.errorMessage != null && state.products.isEmpty()) {
            Text(state.errorMessage, modifier = Modifier.padding(horizontal = 16.dp))
            OutlinedButton(onClick = onRefresh, modifier = Modifier.padding(horizontal = 16.dp)) {
                Text("Reintentar")
            }
        } else if (state.isLoading && state.products.isEmpty()) {
            LoadingView("Cargando catálogo...")
        } else if (visibleProducts.isEmpty() && !badLimit) {
            EmptyView(
                icon = Icons.Outlined.ShoppingBag,
                title = if (promotionsOnlyTab || state.onlyPromotions || finishedOnly) "Sin promociones" else "Sin productos",
                message = "No se encontraron elementos en esta categoría."
            )
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                visibleProducts.chunked(2).forEach { pair ->
                    item(key = pair.joinToString("-") { it.id }) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            pair.forEach { product ->
                                CatalogShopCard(product, finishedOnly, { selectedId = product.id },
                                    onAddToFavorites, onAddToCart, { CatalogImage(product, loadThumbnail) },
                                    Modifier.weight(1f), compact = true, isCartBusy = isCartBusy)
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
    state.products.firstOrNull { it.id == selectedId }?.let { product ->
        val uriHandler = LocalUriHandler.current
        val whatsApp = receptionWhatsAppUrl(receptionWhatsAppNumber)
        var contactFailed by remember(product.id) { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { selectedId = null },
            title = {
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.Top,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    Text(product.name,Modifier.weight(1f))
                    androidx.compose.material3.Surface(shape=androidx.compose.foundation.shape.CircleShape,color=MaterialTheme.colorScheme.surfaceVariant) {
                        IconButton(onClick={selectedId=null},modifier=Modifier.size(40.dp)) {Icon(Icons.Outlined.Close,"Cerrar detalle del producto")}
                    }
                }
            },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CatalogImage(product, loadThumbnail)
                    product.brand?.let { Text(it) }
                    Text(product.description)
                    listOfNotNull(product.presentation, product.netContent, product.flavor)
                        .filter { it.isNotBlank() }.takeIf { it.isNotEmpty() }
                        ?.let { Text(it.joinToString(" · ")) }
                    product.ingredients?.takeIf { it.isNotBlank() }?.let { Text(it) }
                    product.availability?.let {
                        Text(if (it == "DISPONIBLE") "Disponible" else "Agotado")
                    }
                    Text((if (finishedOnly) product.price else product.currentPrice).amountInSoles)
                    (if (finishedOnly) product.finishedOffer else product.offer)?.let { offer ->
                        Text(offer.name, style = MaterialTheme.typography.titleSmall)
                        Text(offer.description)
                        Text(if (finishedOnly) "Finalizada · Precio anterior ${offer.price.amountInSoles}"
                             else "Ahorras ${(product.price - offer.price).amountInSoles}")
                        Text("Vigencia del ${offer.startDate} al ${offer.endDate}")
                        Text(offer.conditions)
                    }
                    if (contactFailed) Text("No se pudo abrir WhatsApp.")
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (onAddToCart != null && product.category == ProductCategory.SUPLEMENTO && product.availability == "DISPONIBLE" && !finishedOnly) {
                        Button(onClick = { onAddToCart(product); selectedId = null }, enabled = !isCartBusy) {
                            Text(if (isCartBusy) "Actualizando…" else "Añadir al carrito")
                        }
                    }
                    if (whatsApp != null) {
                        OutlinedButton(onClick = {
                            contactFailed = runCatching { uriHandler.openUri(whatsApp) }.isFailure
                        }) { Text("WhatsApp") }
                    }
                }
            }
        )
    }
}

internal fun normalizeCatalogPriceInput(input: String): String {
    val result = StringBuilder()
    var hasDecimal = false
    var integerDigits = 0
    var decimalDigits = 0
    for (char in input.replace(',', '.')) {
        when {
            char in '0'..'9' -> {
                if (!hasDecimal && integerDigits < 8) {
                    result.append(char)
                    integerDigits++
                } else if (hasDecimal && decimalDigits < 2) {
                    result.append(char)
                    decimalDigits++
                }
            }
            char == '.' && !hasDecimal -> {
                if (result.isEmpty()) result.append('0')
                result.append('.')
                hasDecimal = true
            }
        }
    }
    return result.toString()
}

private fun formatCatalogPrice(value: Float): String {
    val cents = (value * 100f).roundToLong().coerceAtLeast(0)
    val whole = cents / 100
    val fraction = (cents % 100).toString().padStart(2, '0')
    return "$whole.$fraction"
}

@Composable
private fun CatalogImage(product: Product, loadThumbnail: suspend (String) -> ByteArray) {
    val connectionOnline by com.gymvip.mobile.data.sync.NetworkConnectionState.online.collectAsState()
    val bitmap by produceState<ImageBitmap?>(initialValue = null, product.imageUrl, product.id, connectionOnline) {
        value = null
        val path = product.imageUrl ?: return@produceState
        try {
            value = decodeCatalogThumbnail(loadThumbnail(path))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // The product details remain available if the thumbnail fails.
        }
    }
    Box(Modifier.fillMaxWidth().height(164.dp).background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center) {
        bitmap?.let {
            androidx.compose.foundation.Image(bitmap = it, contentDescription = product.name,
                modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        } ?: Icon(Icons.Outlined.ShoppingBag, contentDescription = "Imagen no disponible de ${product.name}",
            modifier = Modifier.size(38.dp), tint = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun FavoritesTab(
    state: com.gymvip.mobile.presentation.viewmodel.FavoritesUiState,
    onEditNote: (com.gymvip.mobile.domain.model.Favorite) -> Unit,
    onDelete: (com.gymvip.mobile.domain.model.Favorite) -> Unit,
    onSyncNow: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        if (state.pendingCount > 0) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Pendientes en cola: ${state.pendingCount}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.accentForeground
                    )
                    OutlinedButton(
                        onClick = onSyncNow,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.accentForeground)
                    ) {
                        Text(text = if (state.isSyncing) "Sincronizando..." else "Sincronizar ahora")
                    }
                }
            }
        }

        if (state.favorites.isEmpty()) {
            EmptyView(
                icon = Icons.Outlined.StarBorder,
                title = "Sin favoritos aún",
                message = "Explore el catálogo y guarde productos con notas personales para consultarlos offline."
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(state.favorites, key = { it.id }) { favorite ->
                    FavoriteItemCard(
                        favorite = favorite,
                        onEditNote = onEditNote,
                        onDelete = onDelete
                    )
                }
            }
        }
    }
}
