package com.gymvip.mobile.presentation.screen.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material3.Card
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gymvip.mobile.presentation.component.ContextualHelpCard
import com.gymvip.mobile.presentation.component.MembershipStatusCard
import com.gymvip.mobile.presentation.component.OfflineBanner
import com.gymvip.mobile.presentation.component.navigationIcon
import com.gymvip.mobile.presentation.navigation.MainTab
import com.gymvip.mobile.presentation.theme.GoldPrimary
import com.gymvip.mobile.presentation.theme.LocalGymVipSystemTheme
import com.gymvip.mobile.presentation.viewmodel.HomeViewModel
import gymvip_mobile.composeapp.generated.resources.Res
import gymvip_mobile.composeapp.generated.resources.club_training
import org.jetbrains.compose.resources.painterResource
import com.gymvip.mobile.presentation.theme.accentForeground

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    accountId: String,
    training: com.gymvip.mobile.features.training.EnterpriseTrainingRepository,
    wellness: com.gymvip.mobile.features.saas.SaasExperienceApi,
    isStaff: Boolean = false,
    userRoles: List<String> = emptyList(),
    preferredBranchName: String = "VIP Center Fit — Sede Central",
    canBrowseCatalog: Boolean = com.gymvip.mobile.domain.model.AccountCapabilities(userRoles).canBrowseCatalog,
    canViewStaffTraining: Boolean = false,
    onCommercialChanges: (() -> Unit)? = null,
    onNavigateTab: (MainTab) -> Unit,
    onNavigateCheckInScanner: () -> Unit = {},
    onNavigateGymExplorer: () -> Unit = {},
    onNavigateClasses: () -> Unit = {},
    onNavigateProgress: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsState()
    val scrollState = rememberScrollState()

    if (isStaff) {
        Column(
            modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
                .verticalScroll(scrollState).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("Mi espacio de trabajo", style = MaterialTheme.typography.headlineMedium)
            Text("Consulta la información disponible para tu función en el gimnasio.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            onCommercialChanges?.let { open ->
                com.gymvip.mobile.features.saas.CommercialChangesNotice(wellness, accountId, open)
            }
            if (canBrowseCatalog) {
                QuickActionCard(
                    icon = MainTab.CATALOG.navigationIcon,
                    title = "Consultar catálogo",
                    subtitle = "Consulta los productos disponibles",
                    onClick = { onNavigateTab(MainTab.CATALOG) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (canViewStaffTraining) {
                QuickActionCard(
                    icon = MainTab.TRAINING.navigationIcon,
                    title = "Entrenamiento de la sede",
                    subtitle = "Consulta clases y material de entrenamiento",
                    onClick = { onNavigateTab(MainTab.TRAINING) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            QuickActionCard(
                    icon = MainTab.INBOX.navigationIcon,
                    title = "Avisos de tu cuenta",
                    subtitle = "Consulta avisos y respuestas para tu cuenta",
                    onClick = { onNavigateTab(MainTab.INBOX) },
                    modifier = Modifier.fillMaxWidth()
                )
            QuickActionCard(
                icon = MainTab.PROFILE.navigationIcon,
                title = "Cuenta y seguridad",
                subtitle = "Configura este dispositivo y tus sesiones",
                onClick = { onNavigateTab(MainTab.PROFILE) },
                modifier = Modifier.fillMaxWidth()
            )
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        OfflineBanner(
            isOffline = state.isOffline,
            noticeType = state.noticeType,
            customMessage = state.errorMessage
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(16.dp)
        ) {
            val memberName = state.profile?.firstName ?: "Socio"
            if (LocalGymVipSystemTheme.current) {
                HomeWelcomeCard(
                    memberName = memberName,
                    onMembershipClick = { onNavigateTab(MainTab.MEMBERSHIP) }
                )
            } else {
                Text(
                    text = "¡Hola, $memberName!",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
            Spacer(modifier = Modifier.height(10.dp))

            Card(
                modifier = Modifier.fillMaxWidth().clickable { onNavigateGymExplorer() },
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.LocationOn, contentDescription = null, tint = GoldPrimary, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Sede preferida", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(preferredBranchName, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                    }
                    Text("Cambiar", style = MaterialTheme.typography.labelMedium, color = GoldPrimary, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(modifier = Modifier.height(12.dp))

            ContextualHelpCard(
                screenKey = "home_checkin_help",
                title = "Asistencia y Acceso Rápido",
                description = "Para ingresar a la sala, use 'Escanear Asistencia' y apunte al código QR dinámico mostrado en el mostrador de recepción."
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Banner informativo (Firebase Remote Config acotado con fallback local)
            if (!state.remoteNoticeBanner.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Outlined.Campaign,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.accentForeground,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = state.remoteNoticeBanner ?: "",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
            }

            // Tarjeta principal de membresía activa (con regla estricta de 30 días)
            Text(
                text = "Estado de mi membresía",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(8.dp))
            if (isStaff) {
                Text("Membresía de socio no disponible para esta cuenta de gestión.", style = MaterialTheme.typography.bodyMedium)
            } else {
                MembershipStatusCard(membership = state.membership)
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Acceso rápido a escaneo de asistencia en mostrador (Flujo QR Invertido)
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onNavigateCheckInScanner() },
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(16.dp),
                border = CardDefaults.outlinedCardBorder().copy(brush = SolidColor(GoldPrimary.copy(alpha = 0.85f)))
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(GoldPrimary.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.QrCodeScanner,
                            contentDescription = "Escanear Asistencia",
                            tint = GoldPrimary,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Escanear Asistencia",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Apunta al código QR de la pantalla de recepción",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                        contentDescription = null,
                        tint = GoldPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            MemberOverview(
                accountId = accountId,
                training = training,
                wellness = wellness,
                onTraining = { onNavigateTab(MainTab.TRAINING) },
                onClasses = onNavigateClasses,
                onProgress = onNavigateProgress
            )
        }
    }
}

@Composable
private fun HomeWelcomeCard(
    memberName: String,
    onMembershipClick: () -> Unit
) {
    val charcoal = MaterialTheme.colorScheme.surfaceContainerLowest
    Box(
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(charcoal)
            .heightIn(min = 186.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Image(
            painter = painterResource(Res.drawable.club_training),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alignment = Alignment.CenterEnd,
            modifier = Modifier.matchParentSize()
        )
        Box(
            modifier = Modifier.matchParentSize().background(
                Brush.horizontalGradient(
                    0f to charcoal.copy(alpha = 0.98f),
                    0.54f to charcoal.copy(alpha = 0.82f),
                    1f to charcoal.copy(alpha = 0.10f)
                )
            )
        )
        Column(
            modifier = Modifier.fillMaxWidth(0.64f).padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            Text(
                text = "¡Hola, $memberName!",
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White
            )
            Spacer(modifier = Modifier.height(12.dp))
            Button(onClick = onMembershipClick) {
                Text("Mi membresía")
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun QuickActionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(if (LocalGymVipSystemTheme.current) 20.dp else 12.dp)
    Card(
        modifier = modifier
            .clip(shape)
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = shape
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Surface(
                modifier = Modifier.size(36.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = MaterialTheme.shapes.small
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        icon,
                        contentDescription = null,
                        modifier = Modifier.size(21.dp),
                        tint = MaterialTheme.colorScheme.accentForeground
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(text = title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Text(text = subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
