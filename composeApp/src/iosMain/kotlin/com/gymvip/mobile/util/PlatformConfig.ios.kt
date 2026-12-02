package com.gymvip.mobile.util

actual val isDevelopmentBuild: Boolean = false
actual val installedAndroidVersionCode: Int? = null
actual val installedAppVersionName: String? = platform.Foundation.NSBundle.mainBundle.infoDictionary?.get("CFBundleShortVersionString") as? String

actual val configuredBackendUrl: String = "https://gymvip-api-pilot.salmonwave-b60d55e2.westus.azurecontainerapps.io"
