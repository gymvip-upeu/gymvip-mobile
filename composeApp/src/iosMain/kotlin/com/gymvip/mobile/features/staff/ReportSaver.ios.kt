@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
package com.gymvip.mobile.features.staff
import androidx.compose.runtime.Composable
import kotlinx.cinterop.*
import platform.Foundation.*
@Composable
actual fun rememberReportSaver(): suspend (ByteArray,String)->String = {bytes,name ->
    require(bytes.isNotEmpty())
    val folder=NSSearchPathForDirectoriesInDomains(NSDocumentDirectory,NSUserDomainMask,true).first() as String
    val success=bytes.usePinned{NSData.create(bytes=it.addressOf(0),length=bytes.size.toULong()).writeToFile("$folder/$name",true)}
    check(success){"No se pudo guardar el reporte."}
    "Reporte guardado en Documentos de GYM VIP"
}
