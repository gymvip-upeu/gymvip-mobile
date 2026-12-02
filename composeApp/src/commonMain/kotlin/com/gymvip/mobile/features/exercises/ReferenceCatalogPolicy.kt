package com.gymvip.mobile.features.exercises

/** Text is MIT licensed. Reference images and GIF require a separate license. */
internal fun referenceMediaPolicy(item: ExerciseCatalogItem, licensed: Boolean): ExerciseCatalogItem =
    if (item.id.startsWith("reference:") && !licensed) item.copy(imagePath = "", gifPath = "") else item

internal fun licensedReferenceMedia(item: ExerciseCatalogItem, baseUrl: String?): ExerciseCatalogItem {
    val permitted = referenceMediaPolicy(item, !baseUrl.isNullOrBlank())
    if (baseUrl.isNullOrBlank() || !item.id.startsWith("reference:")) return permitted
    fun resolve(path: String) = if (path.isBlank()) "" else baseUrl.trimEnd('/') + "/" + path.trimStart('/')
    return permitted.copy(imagePath = resolve(permitted.imagePath), gifPath = resolve(permitted.gifPath))
}
