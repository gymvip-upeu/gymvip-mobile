package com.gymvip.mobile.presentation.screen.catalog

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.gymvip.mobile.data.repository.OfflineCartUiState

@Composable
internal fun CartSyncNotice(state: OfflineCartUiState, onSync: () -> Unit, modifier: Modifier = Modifier) {
    if (!state.offline && !state.syncing && state.pendingCount == 0 && state.error == null) return
    val title = when {
        state.offline -> "Carrito sin conexión"
        state.syncing -> "Sincronizando carrito…"
        state.error != null -> "Revisa el carrito"
        else -> "Cambios guardados en el dispositivo"
    }
    val message = when {
        state.offline -> if (state.pendingCount > 0) "${state.pendingCount} cambios pendientes. Se sincronizarán al reconectar."
            else "Tu selección está guardada en este dispositivo. Puedes seguir agregando productos."
        state.error != null -> state.error
        state.pendingCount > 0 -> "${state.pendingCount} cambios pendientes de confirmación del servidor."
        else -> "Consultando cantidades y precios actuales."
    }
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(if (state.offline) Icons.Outlined.CloudOff else Icons.Outlined.Sync, null, Modifier.size(20.dp))
                Text(title, style = MaterialTheme.typography.titleSmall)
            }
            Text(message, style = MaterialTheme.typography.bodySmall)
            Text("Los precios son estimados hasta sincronizar. El carrito local no reserva stock.", style = MaterialTheme.typography.labelSmall)
            if (!state.offline && !state.syncing) TextButton(onClick = onSync) { Text("Sincronizar ahora") }
        }
    }
}
