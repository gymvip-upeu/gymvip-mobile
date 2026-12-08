package com.gymvip.mobile.features.training

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.gymvip.mobile.domain.model.AccountCapabilities

/** Complementary consultation for staff; never invokes member session or progress APIs. */
@Composable
fun StaffTrainingScreen(
    capabilities: AccountCapabilities,
    onOpenExercises: () -> Unit,
    onOpenClasses: () -> Unit,
    benefitAgendaViewModel: com.gymvip.mobile.presentation.viewmodel.BenefitAgendaViewModel? = null
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Entrenamiento de la sede", style = MaterialTheme.typography.headlineSmall)
        Text("Consulta el material de entrenamiento y la programación disponible para tu cuenta.",
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (capabilities.canViewClasses) {
            OutlinedButton(onClick = onOpenClasses, modifier = Modifier.fillMaxWidth()) { Text("Consultar clases y cupos") }
        }
        if (capabilities.canViewBenefitAgenda && benefitAgendaViewModel != null) {
            com.gymvip.mobile.presentation.screen.membership.AssignedBenefitAgendaPanel(benefitAgendaViewModel)
        }
        if (capabilities.canViewExerciseLibrary) {
            OutlinedButton(onClick = onOpenExercises, modifier = Modifier.fillMaxWidth()) { Text("Consultar ejercicios y técnica") }
        }
    }
}
