package com.gymvip.mobile.presentation.screen.profile

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import com.gymvip.mobile.presentation.screen.settings.SettingsPage
import com.gymvip.mobile.presentation.theme.vipOutlinedTextFieldColors
import com.gymvip.mobile.presentation.viewmodel.ProfileViewModel
import com.gymvip.mobile.domain.model.isValidContactPhone
import com.gymvip.mobile.domain.model.isValidPersonName
import com.gymvip.mobile.domain.model.sanitizeContactPhone
import com.gymvip.mobile.domain.model.sanitizePersonName

@Composable
internal fun EditProfileScreen(viewModel: ProfileViewModel, onBack: () -> Unit) {
    val state by viewModel.uiState.collectAsState()
    SettingsPage(title = "Editar perfil", onBack = onBack) {
        val profile = state.profile
        if (profile == null) {
            Text(
                if (state.isLoading) "Cargando perfil…" else "No pudimos cargar tu perfil.",
                color = MaterialTheme.colorScheme.onBackground
            )
            if (!state.isLoading) Button(onClick = viewModel::refresh) { Text("Reintentar") }
        } else {
            var firstName by rememberSaveable(profile.accountId) { mutableStateOf(sanitizePersonName(profile.firstName)) }
            var lastName by rememberSaveable(profile.accountId) { mutableStateOf(sanitizePersonName(profile.lastName)) }
            var phone by rememberSaveable(profile.accountId) { mutableStateOf(sanitizeContactPhone(profile.phone.orEmpty())) }
            Text(
                "Los cambios se guardarán en tu ficha del gimnasio.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium
            )
            OutlinedTextField(
                value = firstName,
                onValueChange = { firstName = sanitizePersonName(it) },
                label = { Text("Nombres") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                colors = vipOutlinedTextFieldColors()
            )
            OutlinedTextField(
                value = lastName,
                onValueChange = { lastName = sanitizePersonName(it) },
                label = { Text("Apellidos") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                colors = vipOutlinedTextFieldColors()
            )
            OutlinedTextField(
                value = phone,
                onValueChange = { phone = sanitizeContactPhone(it) },
                label = { Text("Teléfono de contacto") },
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                singleLine = true,
                colors = vipOutlinedTextFieldColors()
            )
            if (firstName.isNotBlank() && !isValidPersonName(firstName)) {
                Text("Escribe un nombre válido con letras y separadores habituales.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            if (lastName.isNotBlank() && !isValidPersonName(lastName)) {
                Text("Escribe apellidos válidos con letras y separadores habituales.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            if (!isValidContactPhone(phone)) {
                Text("El teléfono admite 7 a 15 números; puedes incluir +, espacios o guiones.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            state.errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(
                onClick = {
                    viewModel.saveProfile(firstName, lastName, phone, onBack)
                },
                enabled = isValidPersonName(firstName) && isValidPersonName(lastName) &&
                    isValidContactPhone(phone) && !state.isSaving,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (state.isSaving) "Guardando…" else "Guardar cambios")
            }
        }
    }
}
