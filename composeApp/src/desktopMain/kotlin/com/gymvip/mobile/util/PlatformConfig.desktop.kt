package com.gymvip.mobile.util

actual val isDevelopmentBuild: Boolean = true
actual val isLocalQaBuild: Boolean = false
actual val installedAndroidVersionCode: Int? = null
actual val installedAppVersionName: String? = System.getProperty("gymvip.app.version") ?: System.getProperty("jpackage.app-version")

actual val configuredBackendUrl: String = System.getProperty("gymvip.backend.url") ?: DEFAULT_BACKEND_URL
actual val licensedReferenceMediaBaseUrl: String? = null
