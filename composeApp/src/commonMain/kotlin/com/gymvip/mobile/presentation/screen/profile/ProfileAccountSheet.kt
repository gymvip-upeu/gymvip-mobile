package com.gymvip.mobile.presentation.screen.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.gymvip.mobile.presentation.component.VipTopAppBar
import com.gymvip.mobile.presentation.viewmodel.ProfileViewModel

@Composable
internal fun ProfileAccountSheet(
    viewModel: ProfileViewModel,
    userRoles: List<String>,
    onDismiss: () -> Unit,
    onOpenSettings: () -> Unit,
    onNavigateAdminScanner: () -> Unit,
    onAvatarSeedChanged: (String) -> Unit,
    onEditProfile: (() -> Unit)? = null
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.48f)),
            contentAlignment = Alignment.BottomCenter
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.94f),
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                color = MaterialTheme.colorScheme.background
            ) {
                Scaffold(
                    topBar = {
                        VipTopAppBar(
                            title = "Mi perfil",
                            onClose = onDismiss,
                            onOpenSettings = onOpenSettings
                        )
                    },
                    containerColor = MaterialTheme.colorScheme.background
                ) { contentPadding ->
                    ProfileScreen(
                        viewModel = viewModel,
                        userRoles = userRoles,
                        onNavigateAdminScanner = onNavigateAdminScanner,
                        onEditProfile = onEditProfile,
                        onAvatarSeedChanged = onAvatarSeedChanged,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(contentPadding)
                    )
                }
            }
        }
    }
}
