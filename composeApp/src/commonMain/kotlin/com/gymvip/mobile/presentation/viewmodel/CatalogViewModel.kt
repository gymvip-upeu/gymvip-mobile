package com.gymvip.mobile.presentation.viewmodel

import com.gymvip.mobile.domain.model.Product
import com.gymvip.mobile.domain.model.ProductCategory
import com.gymvip.mobile.domain.usecase.GetCatalogUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collectLatest
import com.gymvip.mobile.domain.error.AppError
import com.gymvip.mobile.presentation.component.ConnectionNoticeType

data class CatalogUiState(
    val isLoading: Boolean = false,
    val products: List<Product> = emptyList(),
    val selectedCategory: ProductCategory? = null,
    val onlyPromotions: Boolean = false,
    val selectedSubTab: Int = 0, // 0 = productos, 1 = promociones, 2 = favoritos
    val errorMessage: String? = null,
    val noticeType: ConnectionNoticeType = ConnectionNoticeType.NONE
)

class CatalogViewModel(
    private val getCatalogUseCase: GetCatalogUseCase,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
) {
    private val _uiState = MutableStateFlow(CatalogUiState())
    val uiState: StateFlow<CatalogUiState> = _uiState.asStateFlow()

    init {
        scope.launch {
            getCatalogUseCase.observe().collectLatest { products ->
                _uiState.update { it.copy(products = products.distinctBy { product -> product.id }) }
            }
        }
    }

    fun setCategoryFilter(category: ProductCategory?) {
        _uiState.update { it.copy(selectedCategory = category) }
    }

    fun togglePromotionsOnly(onlyPromo: Boolean) {
        _uiState.update { it.copy(onlyPromotions = onlyPromo) }
    }

    fun setSubTab(tab: Int) {
        _uiState.update { it.copy(selectedSubTab = tab.coerceIn(0, 2)) }
    }

    fun refresh() {
        if (_uiState.value.isLoading) return
        _uiState.update { it.copy(isLoading = true, errorMessage = null, noticeType = ConnectionNoticeType.NONE) }
        scope.launch {
            getCatalogUseCase.refresh()
                .onFailure { error ->
                    _uiState.update { state -> state.copy(
                        isLoading = false,
                        products = if (error is AppError.Unauthorized || error is AppError.Forbidden) emptyList() else state.products,
                        errorMessage = if (state.products.isEmpty()) "No hay un catálogo descargado para esta cuenta. Conéctate y vuelve a intentarlo."
                            else "No pudimos actualizar. Puedes consultar el último catálogo descargado; confirma precios y disponibilidad al reconectar.",
                        noticeType = when (error) {
                            is AppError.Unauthorized -> ConnectionNoticeType.SESSION_EXPIRED
                            is AppError.Forbidden -> ConnectionNoticeType.ACCESS_DENIED
                            is AppError.Server -> ConnectionNoticeType.SERVER_ERROR
                            is AppError.Network -> ConnectionNoticeType.OFFLINE_NETWORK
                            else -> ConnectionNoticeType.SERVER_ERROR
                        }
                    ) }
                }
                .onSuccess { products ->
                    _uiState.update { it.copy(isLoading = false, products = products.distinctBy { product -> product.id }, errorMessage = null, noticeType = ConnectionNoticeType.NONE) }
                }
        }
    }

    suspend fun getThumbnail(path: String): ByteArray = getCatalogUseCase.getThumbnail(path)

    fun onCleared() {
        scope.cancel()
    }
}
