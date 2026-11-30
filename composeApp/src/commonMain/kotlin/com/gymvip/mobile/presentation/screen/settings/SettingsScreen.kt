package com.gymvip.mobile.presentation.screen.settings

import com.gymvip.mobile.features.saas.NotificationPreferencesDto
import com.gymvip.mobile.util.installedAndroidVersionCode

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalUriHandler
import com.gymvip.mobile.di.AppContainer
import kotlinx.coroutines.launch

@Composable
internal fun SettingsPage(
    title: String,
    onBack: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().background(colors.background).safeDrawingPadding()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Volver", tint = colors.onBackground)
            }
            Text(title, style = MaterialTheme.typography.titleLarge, color = colors.onBackground)
        }
        HorizontalDivider(color = colors.outlineVariant)
        Column(
            modifier = Modifier.fillMaxWidth().weight(1f)
                .verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            content = content
        )
    }
}

@Composable
internal fun SettingsScreen(
    onBack: () -> Unit,
    onEditProfile: () -> Unit,
    canEditProfile: Boolean = true,
    onAccountSecurity: () -> Unit,
    onPermissions: () -> Unit,
    onAppearance: () -> Unit,
    onFaq: () -> Unit,
    onTermsAndPrivacy: () -> Unit,
    onLogout: () -> Unit,
    onCommercialChanges: (() -> Unit)? = null,
    onExerciseCredits: (() -> Unit)? = null
) {
    val links = LocalUriHandler.current
    var supportError by remember { mutableStateOf<String?>(null) }
    SettingsPage(title = "Ajustes", onBack = onBack) {
        SettingsSection("Perfil y cuenta") {
            if (canEditProfile) {
                SettingsRow("Editar perfil", Icons.Outlined.Badge, onEditProfile)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            SettingsRow("Cuenta y seguridad", Icons.Outlined.ManageAccounts, onAccountSecurity)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SettingsRow("Permisos de la aplicación", Icons.Outlined.Security, onPermissions)
        }
        SettingsSection("Preferencias") {
            SettingsRow("Apariencia, accesibilidad y guías", Icons.Outlined.Palette, onAppearance)
        }
        onExerciseCredits?.let { open ->
            SettingsSection("Entrenamiento") {
                SettingsRow("Créditos del catálogo de ejercicios", Icons.Outlined.FitnessCenter, open)
            }
        }
        val scope = rememberCoroutineScope()
        var resetHelpFeedback by remember { mutableStateOf<String?>(null) }
        SettingsSection("Ayuda y tutoriales") {
            SettingsRow("Preguntas frecuentes", Icons.AutoMirrored.Outlined.HelpOutline, onFaq)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            if (!canEditProfile) {
                SettingsRow("Ayuda con el sistema", Icons.AutoMirrored.Outlined.HelpOutline) {
                    runCatching { links.openUri("https://gymvip-frontend.vercel.app/soporte") }
                        .onFailure { supportError = "No se pudo abrir el portal de soporte. Reintenta." }
                }
                Text(
                    "Abre el portal para consultar o reportar problemas de la plataforma.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
                supportError?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp)) }
            }
            SettingsRow("Restablecer guías y ayudas contextuales", Icons.AutoMirrored.Outlined.HelpOutline) {
                scope.launch {
                    listOf(
                        "login_help",
                        "activation_help",
                        "membership_help",
                        "home_checkin_help",
                        "catalog_help",
                        "inbox_help",
                        "onboarding_completed",
                        "permissions_explainer_completed"
                    ).forEach { key ->
                        AppContainer.configRepository.setBooleanPreference(key, false)
                    }
                    resetHelpFeedback = "Guías y ayudas restablecidas. Se volverán a mostrar al ingresar a cada sección."
                }
            }
            if (resetHelpFeedback != null) {
                Text(
                    text = resetHelpFeedback.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        }
        SettingsSection("Legal") {
            SettingsRow("Términos y privacidad", Icons.Outlined.Description, onTermsAndPrivacy)
            onCommercialChanges?.let { open ->
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SettingsRow("Condiciones de mi empresa", Icons.Outlined.Description, open)
            }
        }
        var channelPreferences by remember { mutableStateOf<NotificationPreferencesDto?>(null) }
        var savingChannels by remember { mutableStateOf(false) }
        var channelError by remember { mutableStateOf<String?>(null) }
        var releaseStatusText by remember { mutableStateOf<String?>(null) }
        LaunchedEffect(Unit) {
            if (canEditProfile) {
                AppContainer.saasExperienceApi.getNotificationPreferences().onSuccess {
                    channelPreferences = it
                }
            }
            installedAndroidVersionCode?.let { versionCode ->
                AppContainer.saasExperienceApi.getLatestAppRelease(versionCode).onSuccess { release ->
                    releaseStatusText = when {
                        !release.hasVerifiedMetadata -> "Sin actualizaciones publicadas."
                        release.updateAvailable -> "Actualización v${release.versionName} disponible."
                        else -> "Tu versión está al día."
                    }
                }.onFailure { releaseStatusText = "No se pudo consultar la versión." }
            }
        }
        val saveChannels: (NotificationPreferencesDto) -> Unit = { preferences ->
            savingChannels = true
            channelError = null
            scope.launch {
                AppContainer.saasExperienceApi.updateNotificationPreferences(preferences)
                    .onSuccess { channelPreferences = it }
                    .onFailure { channelError = "No se pudieron guardar las preferencias." }
                savingChannels = false
            }
        }
        SettingsSection("Notificaciones y versión") {
            Text("GYM VIP · ${com.gymvip.mobile.util.installedAppVersionLabel}",
                style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(16.dp))
            if (canEditProfile) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Push promociones (opcional)", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = channelPreferences?.channelPushPromotions == true,
                        enabled = channelPreferences != null && !savingChannels,
                        onCheckedChange = { checked ->
                            channelPreferences?.copy(channelPushPromotions = checked)?.let(saveChannels)
                        }
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Email promociones (opcional)", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = channelPreferences?.channelEmailPromotions == true,
                        enabled = channelPreferences != null && !savingChannels,
                        onCheckedChange = { checked ->
                            channelPreferences?.copy(channelEmailPromotions = checked)?.let(saveChannels)
                        }
                    )
                }
            }
            channelError?.let { message ->
                Text(message, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp))
            }
            releaseStatusText?.let { msg ->
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
            }
        }
        OutlinedButton(
            onClick = onLogout,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 48.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
        ) {
            Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null)
            Text("Cerrar sesión", modifier = Modifier.padding(start = 8.dp))
        }
    }
}

@Composable
internal fun SettingsSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onBackground)
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface
        ) {
            Column(content = content)
        }
    }
}

@Composable
internal fun SettingsRow(title: String, icon: ImageVector, onClick: () -> Unit) {
    Surface(onClick = onClick, color = MaterialTheme.colorScheme.surface) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(icon, contentDescription = null)
            Text(title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null)
        }
    }
}
