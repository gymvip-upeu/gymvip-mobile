package com.gymvip.mobile.util

/**
 * Indicador de entorno de compilación (Desarrollo vs Producción / Release).
 * En compilaciones de producción (Release), bloquea selectores de servidor
 * y restringe conexiones estrictamente a endpoints oficiales HTTPS de GYM VIP.
 */
expect val isDevelopmentBuild: Boolean
expect val isLocalQaBuild: Boolean
expect val installedAndroidVersionCode: Int?
expect val installedAppVersionName: String?

val installedAppVersionLabel: String
    get() = installedAppVersionName?.let { version ->
        installedAndroidVersionCode?.let { "$version ($it)" } ?: version
    } ?: "Versión de escritorio"

/** Trusted endpoint embedded in the platform build. */
expect val configuredBackendUrl: String
/** Null keeps third-party exercise media disabled in the signed build. */
expect val licensedReferenceMediaBaseUrl: String?
const val DEFAULT_BACKEND_URL = "https://gymvip-api-pilot.salmonwave-b60d55e2.westus.azurecontainerapps.io"
