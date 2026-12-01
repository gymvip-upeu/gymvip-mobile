package com.gymvip.mobile.features.staff

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.Assignment
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.gymvip.mobile.domain.model.AccountCapabilities
import com.gymvip.mobile.domain.model.accountRoleLabel
import com.gymvip.mobile.presentation.navigation.MainTab
import kotlinx.coroutines.launch
import kotlinx.serialization.json.*

internal class StaffState(val canReload: Boolean = true) {
    var data by mutableStateOf<JsonElement>(JsonNull)
    var loading by mutableStateOf(true)
    var busy by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var success by mutableStateOf<String?>(null)
    var revision by mutableIntStateOf(0)
}
@Composable
internal fun staffState(key: Any?, load: suspend () -> JsonElement): StaffState {
    val state=remember { StaffState() }
    LaunchedEffect(key,state.revision) {
        state.loading=true; state.error=null
        try { state.data=load() } catch(e: Exception) { state.error=staffError(e) }
        finally { state.loading=false }
    }
    return state
}
@Composable
internal fun StaffPage(title: String, subtitle: String, state: StaffState, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(20.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title,style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)
                Text(subtitle,style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if(state.canReload)IconButton(onClick={state.revision++},enabled=!state.loading && !state.busy) { Icon(Icons.Outlined.Refresh,"Actualizar") }
        }
        state.success?.let { message ->
            Surface(color=MaterialTheme.colorScheme.secondaryContainer,shape=MaterialTheme.shapes.medium) {
                Row(Modifier.fillMaxWidth().padding(14.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Outlined.CheckCircle,null,tint=MaterialTheme.colorScheme.primary)
                    Text(message,Modifier.weight(1f))
                }
            }
        }
        state.error?.let { message ->
            Surface(color=MaterialTheme.colorScheme.errorContainer,shape=MaterialTheme.shapes.medium) {
                Column(Modifier.fillMaxWidth().padding(14.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.ErrorOutline,null,tint=MaterialTheme.colorScheme.error)
                        Text("No se pudo completar",fontWeight=FontWeight.SemiBold,color=MaterialTheme.colorScheme.onErrorContainer)
                    }
                    Text(message,color=MaterialTheme.colorScheme.onErrorContainer,style=MaterialTheme.typography.bodySmall)
                    if(state.canReload)TextButton(onClick={state.revision++},enabled=!state.loading && !state.busy) { Text("Reintentar") }
                }
            }
        }
        if(state.loading || state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        content()
        Spacer(Modifier.height(16.dp))
    }
}
@Composable
internal fun StaffPanel(content: @Composable ColumnScope.() -> Unit) {
    Surface(shape=MaterialTheme.shapes.medium,color=MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp),content=content)
    }
}
@Composable
internal fun StaffField(label: String,value: String,onChange: (String)->Unit,numeric: Boolean=false,decimal: Boolean=false,date: Boolean=false,max: Int=150) {
    OutlinedTextField(value,{input ->
        val normalized = when {
            date -> normalizeStaffDateInput(input)
            numeric -> input.filter(Char::isDigit)
            else -> input
        }
        onChange(normalized.take(max))
    },
        label={Text(label)},modifier=Modifier.fillMaxWidth(),singleLine=true,
        keyboardOptions=KeyboardOptions(keyboardType=when {
            numeric || date -> KeyboardType.Number
            decimal -> KeyboardType.Decimal
            label.contains("correo",ignoreCase=true) -> KeyboardType.Email
            label.contains("celular",ignoreCase=true) || label.contains("teléfono",ignoreCase=true) -> KeyboardType.Phone
            else -> KeyboardType.Text
        },autoCorrectEnabled=false))
}

internal fun normalizeStaffCurrencyInput(value: String): String {
    val normalized = value.replace(',', '.').filter { it.isDigit() || it == '.' }
    val separator = normalized.indexOf('.')
    return if (separator < 0) {
        normalized.take(10)
    } else {
        normalized.substring(0, separator).take(10) + "." +
            normalized.substring(separator + 1).filter(Char::isDigit).take(2)
    }
}

internal fun normalizeStaffDateInput(value: String): String {
    val digits = value.filter(Char::isDigit).take(8)
    return when {
        digits.length <= 4 -> digits
        digits.length <= 6 -> "${digits.take(4)}-${digits.drop(4)}"
        else -> "${digits.take(4)}-${digits.substring(4, 6)}-${digits.drop(6)}"
    }
}
@Composable
internal fun StaffChoice(label: String, options: List<Pair<String,String>>,value: String,onChange:(String)->Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick={open=true},modifier=Modifier.fillMaxWidth()) {
            Text("$label: ${options.firstOrNull { it.first==value }?.second ?: "Seleccionar"}",Modifier.weight(1f))
            Icon(Icons.Outlined.ExpandMore,null)
        }
        DropdownMenu(expanded=open,onDismissRequest={open=false}) { options.forEach { (id,name) -> DropdownMenuItem(text={Text(name)},onClick={onChange(id);open=false}) } }
    }
}
@Composable
internal fun StaffSections(options: List<String>, selected: String,onSelect:(String)->Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        options.forEach { label -> FilterChip(selected==label,{onSelect(label)},label={Text(label)}) }
    }
}
@Composable
internal fun StaffEmpty(state: StaffState, text: String) {
    if(!state.loading && state.error==null) Surface(shape=MaterialTheme.shapes.medium,color=MaterialTheme.colorScheme.surfaceVariant) {
        Row(Modifier.fillMaxWidth().padding(16.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Outlined.Info,null,tint=MaterialTheme.colorScheme.primary)
            Text(text,style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
internal fun staffMutation(state: StaffState, scope: kotlinx.coroutines.CoroutineScope, message: String, action: suspend () -> Unit) {
    if(state.busy) return
    state.busy=true;state.error=null;state.success=null
    scope.launch {
        try { action(); state.success=state.success ?: message;state.revision++ }
        catch(e:Exception){state.error=staffError(e)} finally {state.busy=false}
    }
}
@Composable
fun StaffHomeScreen(api: StaffApi, capabilities: AccountCapabilities, roles: List<String>, onSelect:(MainTab)->Unit, onOpenOperations:(String?)->Unit = {}) {
    val state=staffState(Unit){api.get("dashboard/metrics")}
    val manager=capabilities.canManageBranch
    val totalClients=state.data.field("totalClients").ifBlank{"0"}
    val todayAttendance=state.data.field("todayAttendance").ifBlank{"0"}
    val pendingOrders=state.data.field("pendingOrders").toLongOrNull() ?: 0L
    val membershipAlerts=state.data.field("totalAlerts").toLongOrNull() ?: 0L
    val attendance=(state.data as? JsonObject)?.get("recentAttendance7Days")?.rows().orEmpty()
    val metrics=buildList {
        if(capabilities.permits("members.read")) add(StaffHomeMetric("Socios",if(state.loading) "—" else totalClients,"Registrados",Icons.Outlined.Groups))
        if(capabilities.permits("attendance.read") || capabilities.permits("attendance.manage")) add(StaffHomeMetric("Asistencias",if(state.loading) "—" else todayAttendance,"Hoy",Icons.Outlined.QrCodeScanner))
        if(capabilities.permits("orders.dispatch")) add(StaffHomeMetric("Pedidos",if(state.loading) "—" else pendingOrders.toString(),"Por atender",Icons.Outlined.ShoppingCart))
        if(capabilities.permits("memberships.read")) add(StaffHomeMetric("Vigencias",if(state.loading) "—" else membershipAlerts.toString(),"Vencidas o próximas",Icons.Outlined.NotificationsActive))
    }

    StaffPage(
        if(manager) "Control de tu sede" else "Panel de recepción",
        roles.accountRoleLabel()+" · ${if(manager) "Indicadores y gestión" else "Atención diaria de socios"}",
        state
    ) {
        StaffPanel {
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                Surface(shape=MaterialTheme.shapes.medium,color=MaterialTheme.colorScheme.primaryContainer) {
                    Icon(
                        if(manager) Icons.Outlined.Business else Icons.Outlined.Badge,
                        contentDescription=null,
                        modifier=Modifier.padding(12.dp),
                        tint=MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(if(manager) "Resumen de sede" else "Turno de hoy",style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
                    Text(if(manager) "Revisa la actividad y las prioridades de tu equipo." else "Accede rápido a las tareas de atención.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        if(metrics.isNotEmpty()) {
            Text("Indicadores",style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
            metrics.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    row.forEach { metric -> StaffMetricCard(metric.label,metric.value,metric.detail,metric.icon,Modifier.weight(1f)) }
                    if(row.size==1) Spacer(Modifier.weight(1f))
                }
            }
        }

        if(!state.loading && state.error==null) {
            val priorities=buildList {
                if(pendingOrders>0 && capabilities.permits("orders.dispatch")) add("$pendingOrders ${if(pendingOrders==1L) "pedido requiere" else "pedidos requieren"} seguimiento" to MainTab.STAFF_OPERATIONS)
                if(membershipAlerts>0 && capabilities.permits("memberships.read") && capabilities.permits("members.read")) add("$membershipAlerts ${if(membershipAlerts==1L) "vigencia necesita" else "vigencias necesitan"} revisión" to MainTab.STAFF_MEMBERS)
            }
            StaffPanel {
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.NotificationsActive,null,tint=MaterialTheme.colorScheme.primary)
                    Text("Prioridades",style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
                }
                if(priorities.isEmpty()) {
                    Text("No hay pendientes críticos para revisar.",color=MaterialTheme.colorScheme.onSurfaceVariant)
                } else priorities.forEach { (label,tab) ->
                    OutlinedButton(onClick={if(tab==MainTab.STAFF_OPERATIONS) onOpenOperations("Pedidos") else onSelect(tab)},modifier=Modifier.fillMaxWidth()) {
                        Text(label,Modifier.weight(1f))
                        Icon(Icons.AutoMirrored.Outlined.ArrowForward,null)
                    }
                }
            }
        }

        if(attendance.isNotEmpty() && (capabilities.permits("attendance.read") || capabilities.permits("attendance.manage"))) StaffAttendanceSummary(attendance)

        Text(if(manager) "Accesos de gestión" else "Accesos de atención",style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
        if(capabilities.permits("members.read")) OutlinedCard(onClick={onSelect(MainTab.STAFF_MEMBERS)},modifier=Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().padding(16.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Outlined.PersonSearch,null,tint=MaterialTheme.colorScheme.primary)
                Column(Modifier.weight(1f)) {
                    Text(if(manager) "Socios y membresías" else "Buscar o registrar socio",fontWeight=FontWeight.SemiBold)
                    Text(if(manager) "Consulta fichas y vigencias" else "Atiende una consulta o alta",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.AutoMirrored.Outlined.ArrowForward,null)
            }
        }
        OutlinedCard(onClick={onSelect(MainTab.STAFF_OPERATIONS)},modifier=Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().padding(16.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                Icon(Icons.AutoMirrored.Outlined.Assignment,null,tint=MaterialTheme.colorScheme.primary)
                Column(Modifier.weight(1f)) {
                    Text(if(manager) "Operación de sede" else "Asistencia y pedidos",fontWeight=FontWeight.SemiBold)
                    Text("Control de acceso y solicitudes",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.AutoMirrored.Outlined.ArrowForward,null)
            }
        }
        if(manager) OutlinedCard(onClick={onSelect(MainTab.STAFF_MANAGEMENT)},modifier=Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().padding(16.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Outlined.Business,null,tint=MaterialTheme.colorScheme.primary)
                Column(Modifier.weight(1f)) {
                    Text("Personal, inventario y reportes",fontWeight=FontWeight.SemiBold)
                    Text("Herramientas disponibles para tu sede",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.AutoMirrored.Outlined.ArrowForward,null)
            }
        }

        if(capabilities.permits("reports.read")) {
            val finance=(state.data as? JsonObject)?.get("financialSummary")
            if(finance!=null && finance!=JsonNull) StaffPanel {
                Text("Cobros de la sede",style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
                val todayRevenue=finance.field("todayRevenuePen").ifBlank{"0.00"}
                val monthlyRevenue=finance.field("monthlyRevenuePen").ifBlank{"0.00"}
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                    Column { Text("Hoy",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant);Text("S/ $todayRevenue",fontWeight=FontWeight.Bold) }
                    Column(horizontalAlignment=Alignment.End) { Text("Este mes",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant);Text("S/ $monthlyRevenue",fontWeight=FontWeight.Bold) }
                }
            }
        }
        Text("El alcance de cada consulta y operación corresponde a tu sede y a los permisos de tu cuenta.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun StaffMetricCard(label:String,value:String,detail:String,icon:androidx.compose.ui.graphics.vector.ImageVector,modifier:Modifier=Modifier) {
    Surface(modifier=modifier,shape=MaterialTheme.shapes.large,color=MaterialTheme.colorScheme.surfaceVariant) {
        Column(Modifier.fillMaxWidth().padding(14.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
            Icon(icon,contentDescription=null,tint=MaterialTheme.colorScheme.primary)
            Text(value,style=MaterialTheme.typography.headlineMedium,fontWeight=FontWeight.Bold)
            Text(label,style=MaterialTheme.typography.titleSmall,fontWeight=FontWeight.SemiBold)
            Text(detail,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private data class StaffHomeMetric(val label:String,val value:String,val detail:String,val icon:androidx.compose.ui.graphics.vector.ImageVector)

@Composable
private fun StaffAttendanceSummary(days:List<JsonElement>) {
    val maxCount=days.maxOfOrNull{it.field("count").toLongOrNull() ?: 0L}?.coerceAtLeast(1L) ?: 1L
    StaffPanel {
        Text("Asistencia de la semana",style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
        Text("Registros de acceso por día",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.fillMaxWidth().height(126.dp),horizontalArrangement=Arrangement.spacedBy(6.dp),verticalAlignment=Alignment.Bottom) {
            days.forEach { item ->
                val count=item.field("count").toLongOrNull() ?: 0L
                val fraction=(count.toFloat()/maxCount.toFloat()).coerceIn(0.08f,1f)
                Column(Modifier.weight(1f).fillMaxHeight(),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Bottom) {
                    Text(count.toString(),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                    Box(Modifier.fillMaxWidth().height(88.dp),contentAlignment=Alignment.BottomCenter) {
                        Box(Modifier.width(18.dp).height(88.dp*fraction).background(MaterialTheme.colorScheme.primary,MaterialTheme.shapes.small))
                    }
                    Text(item.field("dayName").take(2).uppercase(),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
