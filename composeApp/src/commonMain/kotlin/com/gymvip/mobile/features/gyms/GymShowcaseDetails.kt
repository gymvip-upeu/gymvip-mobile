package com.gymvip.mobile.features.gyms

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.gymvip.mobile.features.saas.PublicGymShowcaseDto
import com.gymvip.mobile.features.training.PublishedImage
import com.gymvip.mobile.features.training.isExerciseMediaUrl
import kotlinx.serialization.json.*

internal data class PublishedGymService(val title: String, val description: String, val imageUrl: String?, val videoUrl: String?)

internal fun publishedGymServices(raw: String?): List<PublishedGymService> = runCatching {
    (Json.parseToJsonElement(raw.orEmpty()) as? JsonArray).orEmpty().take(30).mapNotNull { entry ->
        val row = entry as? JsonObject ?: return@mapNotNull null
        fun field(key: String) = (row[key] as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank)
        val title = field("title") ?: return@mapNotNull null
        PublishedGymService(title, field("description").orEmpty(), field("imageUrl"), field("videoUrl"))
    }
}.getOrDefault(emptyList())

internal fun publishedGymStrings(raw: String?): List<String> = runCatching {
    (Json.parseToJsonElement(raw.orEmpty()) as? JsonArray).orEmpty().take(40)
        .mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank) }
}.getOrDefault(emptyList())

@Composable
internal fun GymShowcaseDetails(gym: PublicGymShowcaseDto) {
    val links = LocalUriHandler.current
    var videoError by remember(gym.id) { mutableStateOf(false) }
    val services = remember(gym.servicesJson) { publishedGymServices(gym.servicesJson) }
    val amenities = remember(gym.amenitiesJson) { publishedGymStrings(gym.amenitiesJson) }
    val gallery = remember(gym.galleryUrlsJson) { publishedGymStrings(gym.galleryUrlsJson) }
    gym.aboutText?.takeIf(String::isNotBlank)?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
    if (amenities.isNotEmpty()) Text("Instalaciones: ${amenities.joinToString(", ")}", style = MaterialTheme.typography.bodySmall)
    services.forEach { service ->
        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(service.title, style = MaterialTheme.typography.titleSmall)
            PublishedImage(service.title, service.imageUrl)
            if (service.description.isNotBlank()) Text(service.description, style = MaterialTheme.typography.bodySmall)
            service.videoUrl?.takeIf(::isExerciseMediaUrl)?.let { video ->
                OutlinedButton(onClick = { videoError = runCatching { links.openUri(video) }.isFailure }) { Text("Ver video de ${service.title}") }
            }
        }
    }
    gallery.forEach { url -> PublishedImage("Galería de ${gym.name}", url) }
    if (videoError) Text("No se pudo abrir el video. Intenta nuevamente.", color = MaterialTheme.colorScheme.error)
}
