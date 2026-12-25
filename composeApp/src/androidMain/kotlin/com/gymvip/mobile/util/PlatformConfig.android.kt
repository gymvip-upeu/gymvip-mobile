package com.gymvip.mobile.util

import com.gymvip.mobile.BuildConfig

actual val isDevelopmentBuild: Boolean = BuildConfig.DEBUG
actual val isLocalQaBuild: Boolean = BuildConfig.LOCAL_QA_BUILD
actual val installedAndroidVersionCode: Int? = BuildConfig.VERSION_CODE
actual val installedAppVersionName: String? = BuildConfig.VERSION_NAME

actual val configuredBackendUrl: String = BuildConfig.DEFAULT_SERVER_URL
actual val licensedReferenceMediaBaseUrl: String? = BuildConfig.REFERENCE_MEDIA_BASE_URL.takeIf { BuildConfig.REFERENCE_MEDIA_ENABLED && it.isNotBlank() }
