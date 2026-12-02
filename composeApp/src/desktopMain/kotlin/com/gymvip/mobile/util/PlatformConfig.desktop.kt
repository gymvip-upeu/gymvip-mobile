package com.gymvip.mobile.util

actual val isDevelopmentBuild: Boolean = true
actual val installedAndroidVersionCode: Int? = null
actual val installedAppVersionName: String? = System.getProperty("gymvip.app.version") ?: System.getProperty("jpackage.app-version")

actual val configuredBackendUrl: String = "https://gymvip-api-pilot.salmonwave-b60d55e2.westus.azurecontainerapps.io"
