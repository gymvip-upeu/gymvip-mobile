package com.gymvip.mobile.features.staff
import androidx.compose.runtime.Composable
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
@Composable
actual fun rememberReportSaver(): suspend (ByteArray,String)->String = {bytes,name ->
    withContext(Dispatchers.IO){val folder=File(System.getProperty("user.home"),"Downloads/GYMVIP");folder.mkdirs();File(folder,name).writeBytes(bytes);"Reporte guardado en Descargas/GYMVIP"}
}
