package com.gymvip.mobile.features.staff
import android.content.ContentValues
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
@Composable
actual fun rememberReportSaver(): suspend (ByteArray,String) -> String {
    val context=LocalContext.current.applicationContext
    return remember(context) {{bytes,name -> withContext(Dispatchers.IO){
        if(Build.VERSION.SDK_INT>=29) {
            val resolver=context.contentResolver
            val values=ContentValues().apply{put(MediaStore.Downloads.DISPLAY_NAME,name);put(MediaStore.Downloads.MIME_TYPE,if(name.endsWith(".pdf"))"application/pdf" else "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");put(MediaStore.Downloads.RELATIVE_PATH,Environment.DIRECTORY_DOWNLOADS+"/GYMVIP");put(MediaStore.Downloads.IS_PENDING,1)}
            val uri=resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,values) ?: error("No se pudo crear el archivo.")
            try {resolver.openOutputStream(uri)?.use{it.write(bytes)} ?: error("No se pudo guardar el reporte.");resolver.update(uri,ContentValues().apply{put(MediaStore.Downloads.IS_PENDING,0)},null,null)}catch(e:Exception){resolver.delete(uri,null,null);throw e}
            "Reporte guardado en Descargas/GYMVIP"
        }else{
            File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),name).writeBytes(bytes)
            "Reporte guardado en los archivos de GYM VIP"
        }
    }}}
}
