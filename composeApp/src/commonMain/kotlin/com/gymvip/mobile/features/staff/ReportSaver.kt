package com.gymvip.mobile.features.staff
import androidx.compose.runtime.Composable
@Composable
expect fun rememberReportSaver(): suspend (ByteArray,String) -> String
