package com.gymvip.mobile.presentation.screen.membership

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.*
import androidx.compose.ui.unit.dp
import com.gymvip.mobile.domain.error.AppError
import com.gymvip.mobile.domain.model.PendingLoyaltyChange
import com.gymvip.mobile.domain.usecase.OwnLoyaltyUseCases
import com.gymvip.mobile.presentation.loyalty.*
import com.gymvip.mobile.presentation.theme.GymVipTheme
import com.gymvip.mobile.presentation.viewmodel.OwnLoyaltyViewModel
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.*

@OptIn(ExperimentalTestApi::class)
class OwnLoyaltyPanelTest {
    private fun render(width: Int = 390, repository: LoyaltyFixture,
                       block: DesktopComposeUiTest.(OwnLoyaltyViewModel) -> Unit) {
        val vm = OwnLoyaltyViewModel(OwnLoyaltyUseCases(repository), LOYALTY_ACCOUNT)
        try {
            runDesktopComposeUiTest(width = width, height = 844) {
                setContent {
                    GymVipTheme(themePreference = "DARK_GOLD", showGuides = false) {
                        Surface { Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) { OwnLoyaltyPanel(vm) } }
                    }
                }
                waitUntil(10_000) { !vm.uiState.value.loading && (vm.uiState.value.data != null || vm.uiState.value.error != null) }
                block(vm)
            }
        } finally { vm.onCleared() }
    }
    private fun DesktopComposeUiTest.capture(name: String) {
        waitForIdle()
        val pixels = onAllNodes(isRoot()).onLast().captureToImage().toPixelMap()
        val image = BufferedImage(pixels.width, pixels.height, BufferedImage.TYPE_INT_ARGB)
        for (y in 0 until pixels.height) for (x in 0 until pixels.width) image.setRGB(x, y, pixels[x, y].toArgb())
        val target = File("build/qa-loyalty/$name.png"); target.parentFile.mkdirs()
        ImageIO.write(image, "png", target)
    }
    private fun cachedAt(width: Int) = render(width, LoyaltyFixture(loyaltySnapshot().copy(isCached = true))) {
        onNodeWithText("Mi fidelización").assertIsDisplayed()
        onNodeWithText("Instantánea guardada sin conexión.", substring = true).assertExists()
        capture("cached-$width-top")
        onNodeWithText("Conocer e inscribirme voluntariamente").performScrollTo().assertIsDisplayed().assertIsNotEnabled()
        onNodeWithText("Revisar y aceptar novedades en la app").performScrollTo().assertIsDisplayed().assertIsNotEnabled()
        capture("cached-$width-actions")
    }
    @Test fun cachedPanelAt390RemainsReadableWithoutWriteActions() = cachedAt(390)
    @Test fun cachedPanelAt1440RemainsReadableWithoutWriteActions() = cachedAt(1440)

    @Test fun enrollmentDialogRequiresConsentAndRecoversOnlyTheSameAttempt() {
        val repository = LoyaltyFixture().apply { uncertain = true }
        render(repository = repository) { vm ->
            onNodeWithText("Conocer e inscribirme voluntariamente").performScrollTo().performClick()
            onNodeWithText("Confirmar cambio").assertIsDisplayed().assertIsNotEnabled()
            onNodeWithText("Volver").performClick()
            assertTrue(repository.commands.isEmpty())
            onNodeWithText("Conocer e inscribirme voluntariamente").performScrollTo().performClick()
            onNodeWithText("Leí y confirmo este cambio voluntario").performScrollTo().performClick()
            capture("enrollment-dialog-390")
            onNodeWithText("Confirmar cambio").assertIsDisplayed().assertIsEnabled().performClick()
            waitUntil(10_000) { vm.uiState.value.pending != null && !vm.uiState.value.writing }
            assertEquals(listOf("ENROLL"), repository.commands)
            onNodeWithText("Intento pendiente: inscripción en puntos.", substring = true).performScrollTo().assertIsDisplayed()
            onNodeWithText("Recuperar mismo intento").performScrollTo().performClick()
            waitUntil(10_000) { !vm.uiState.value.writing && repository.commands.size == 2 }
            assertEquals(listOf("ENROLL", "RECOVER"), repository.commands)
        }
    }
    @Test fun campaignDialogKeepsItsSeparateConsentAndPendingLabel() {
        val repository = LoyaltyFixture().apply { uncertain = true }
        render(repository = repository) { vm ->
            onNodeWithText("Revisar y aceptar novedades en la app").performScrollTo().performClick()
            onNodeWithText("Aceptar novedades de esta sede").assertIsDisplayed()
            onNodeWithText("Confirmar cambio").assertIsNotEnabled()
            onNodeWithText("Volver").performClick(); assertTrue(repository.commands.isEmpty())
            onNodeWithText("Revisar y aceptar novedades en la app").performScrollTo().performClick()
            onNodeWithText("Leí y confirmo este cambio voluntario").performScrollTo().performClick()
            capture("campaign-dialog-390")
            onNodeWithText("Confirmar cambio").assertIsDisplayed().performClick()
            waitUntil(10_000) { vm.uiState.value.pending != null && !vm.uiState.value.writing }
            onNodeWithText("Intento pendiente: aceptar novedades en la app.", substring = true).performScrollTo().assertIsDisplayed()
            assertEquals(listOf("CAMPAIGNS"), repository.commands)
            onNodeWithText("Recuperar mismo intento").performScrollTo().performClick()
            waitUntil(10_000) { !vm.uiState.value.writing && repository.commands.size == 2 }
            assertEquals(listOf("CAMPAIGNS", "RECOVER"), repository.commands)
        }
    }
    @Test fun pendingLookupFailurePreservesDataAndDisablesBothButtons() {
        val repository = LoyaltyFixture().apply { pendingFailure = AppError.Sync("No se pudo consultar el intento") }
        render(repository = repository) {
            onNodeWithText("No se pudo consultar el intento", substring = true).assertIsDisplayed()
            onNodeWithText("Saldo: 250 puntos", substring = true).performScrollTo().assertIsDisplayed()
            onNodeWithText("Conocer e inscribirme voluntariamente").performScrollTo().assertIsNotEnabled()
            onNodeWithText("Revisar y aceptar novedades en la app").performScrollTo().assertIsNotEnabled()
            assertTrue(repository.commands.isEmpty())
        }
    }
    @Test fun snapshotFailureStillShowsAndRecoversThePendingAttempt() {
        val repository = LoyaltyFixture().apply {
            loadFailure = AppError.Sync("No se pudo consultar el programa")
            pendingValue = PendingLoyaltyChange(true, "2026-12-09T16:00:00Z", "CAMPAIGNS")
        }
        render(repository = repository) { vm ->
            onNodeWithText("Intento pendiente: aceptar novedades en la app.", substring = true).assertIsDisplayed()
            onNodeWithText("Recuperar mismo intento").assertIsDisplayed().performClick()
            waitUntil(10_000) { !vm.uiState.value.writing && repository.commands.size == 1 }
            assertEquals(listOf("RECOVER"), repository.commands)
            onNodeWithText("No se pudo consultar el programa", substring = true).assertExists()
        }
    }
}
