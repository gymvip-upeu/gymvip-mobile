package com.gymvip.mobile.features.gyms

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
internal fun CompanyUbigeoFields(district: String, onDistrictChange: (String) -> Unit, enabled: Boolean) {
    val catalog by produceState<List<UbigeoDepartment>?>(null) { value = loadCompanyUbigeo() }
    val options = catalog.orEmpty()
    var selection by remember { mutableStateOf(UbigeoSelection()) }
    var useManualDistrict by remember { mutableStateOf(false) }
    var manualDistrict by remember { mutableStateOf("") }
    if (options.isEmpty() || useManualDistrict) {
        OutlinedTextField(
            value = district,
            onValueChange = {
                manualDistrict = it.take(200)
                useManualDistrict = true
                onDistrictChange(manualDistrict)
            },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Distrito *") },
            enabled = enabled,
            singleLine = true
        )
        when {
            catalog == null -> Text("Cargando catálogo de ubicación…", style = MaterialTheme.typography.bodySmall)
            options.isEmpty() -> Text("Puedes escribir el distrito.", style = MaterialTheme.typography.bodySmall)
            else -> TextButton(onClick = {
                useManualDistrict = false
                onDistrictChange(selection.district(options)?.name.orEmpty())
            }, enabled = enabled) { Text("Elegir del catálogo INEI") }
        }
        return
    }

    val department = selection.department(options)
    val province = selection.province(options)
    val selectedDistrict = selection.district(options)
    UbigeoPicker("Departamento", department, options, enabled) {
        selection = selection.selectDepartment(it.code)
        onDistrictChange(selection.district(options)?.name.orEmpty())
    }
    UbigeoPicker("Provincia", province, department?.provinces.orEmpty(), enabled) {
        selection = selection.selectProvince(it.code)
        onDistrictChange(selection.district(options)?.name.orEmpty())
    }
    UbigeoPicker("Distrito *", selectedDistrict, province?.districts.orEmpty(), enabled) {
        selection = selection.selectDistrict(it.code)
        onDistrictChange(it.name)
    }
    Text("Catálogo de ubicación del INEI", style = MaterialTheme.typography.bodySmall)
    TextButton(onClick = {
        useManualDistrict = true
        onDistrictChange(manualDistrict.ifBlank { district })
    }, enabled = enabled) { Text("Escribir distrito manualmente") }
}

@Composable
private fun UbigeoPicker(
    label: String,
    selected: UbigeoOption?,
    options: List<UbigeoOption>,
    enabled: Boolean,
    onSelect: (UbigeoOption) -> Unit
) {
    var open by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { open = true }, enabled = enabled && options.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
        Text(selected?.let { "$label · ${it.name}" } ?: label)
    }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(label) },
            text = {
                var query by remember { mutableStateOf("") }
                val matches = options.filter { it.name.contains(query.trim(), ignoreCase = true) }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(query, { query = it }, label = { Text("Buscar") }, singleLine = true)
                    if (matches.isEmpty()) Text("No encontramos coincidencias.")
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 280.dp)) {
                        items(matches, key = { it.code }) { option ->
                            TextButton(onClick = {
                                onSelect(option)
                                open = false
                            }, modifier = Modifier.fillMaxWidth()) { Text(option.name) }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { open = false }) { Text("Cerrar") } }
        )
    }
}
