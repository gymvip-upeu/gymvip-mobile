package com.gymvip.mobile.util

actual val isDevelopmentBuild: Boolean = false
actual val isLocalQaBuild: Boolean = false
actual val installedAndroidVersionCode: Int? = null
actual val installedAppVersionName: String? = platform.Foundation.NSBundle.mainBundle.infoDictionary?.get("CFBundleShortVersionString") as? String

actual val configuredBackendUrl: String = DEFAULT_BACKEND_URL
actual val licensedReferenceMediaBaseUrl: String? = null
