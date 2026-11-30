package com.gymvip.mobile.util

actual val isDevelopmentBuild: Boolean = true
actual val installedAndroidVersionCode: Int? = null
actual val installedAppVersionName: String? = System.getProperty("gymvip.app.version") ?: System.getProperty("jpackage.app-version")
