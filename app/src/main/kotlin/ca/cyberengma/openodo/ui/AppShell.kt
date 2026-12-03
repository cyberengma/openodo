// SPDX-License-Identifier: GPL-3.0-only
@file:OptIn(
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
)

package ca.cyberengma.openodo.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import ca.cyberengma.openodo.R
import ca.cyberengma.openodo.core.fuel.FuelStats
import ca.cyberengma.openodo.core.fuel.FuelStatsResult
import ca.cyberengma.openodo.core.fuel.Economy
import ca.cyberengma.openodo.core.fuel.PriceStats
import ca.cyberengma.openodo.core.fuel.FuelEconomyConversion
import ca.cyberengma.openodo.core.fuel.FuelEconomyUnit
import ca.cyberengma.openodo.core.model.*
import ca.cyberengma.openodo.core.money.Money
import ca.cyberengma.openodo.core.money.CurrencyMinorDigits
import ca.cyberengma.openodo.core.portability.ImportResult
import ca.cyberengma.openodo.core.reminders.DueCalculator
import ca.cyberengma.openodo.core.reminders.ReminderState
import ca.cyberengma.openodo.core.reminders.ReminderStatus
import ca.cyberengma.openodo.core.units.*
import ca.cyberengma.openodo.core.validation.ValidationResult
import ca.cyberengma.openodo.core.validation.Validators
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import java.util.Locale

private enum class Destination(val route: String, @StringRes val label: Int, val icon: ImageVector) {
    VEHICLES("vehicles", R.string.nav_vehicles, Icons.Outlined.DirectionsCar),
    DASHBOARD("dashboard", R.string.nav_dashboard, Icons.Outlined.Speed),
    RECORDS("records", R.string.nav_records, Icons.Outlined.ReceiptLong),
    REMINDERS("reminders", R.string.nav_reminders, Icons.Outlined.Notifications),
    SETTINGS("settings", R.string.nav_settings, Icons.Outlined.Settings),
    STATS("statistics", R.string.nav_statistics, Icons.Outlined.BarChart),
    DATA("portability", R.string.nav_data, Icons.Outlined.Storage),
    TYPES("record-types", R.string.nav_record_types, Icons.Outlined.Category),
}

internal fun initialAppRoute(hasVehicles: Boolean): String =
    if (hasVehicles) Destination.DASHBOARD.route else Destination.VEHICLES.route

@Composable
fun OpenOdoApp(viewModel: AppViewModel) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    if (!state.isLoaded) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    val navController = rememberNavController()
    val startRoute = initialAppRoute(state.vehicles.isNotEmpty())
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: startRoute
    var lastBack by remember { mutableStateOf(0L) }
    var previousEmpty by remember { mutableStateOf(state.vehicles.isEmpty()) }

    LaunchedEffect(state.vehicles.isEmpty()) {
        if (previousEmpty && state.vehicles.isNotEmpty() && currentRoute == Destination.VEHICLES.route) {
            navController.navigate(Destination.DASHBOARD.route) {
                popUpTo(Destination.VEHICLES.route) { inclusive = true }
            }
        }
        previousEmpty = state.vehicles.isEmpty()
    }

    BackHandler(enabled = currentRoute == Destination.DASHBOARD.route || (currentRoute == Destination.VEHICLES.route && state.vehicles.isEmpty())) {
        val now = System.currentTimeMillis()
        if (now - lastBack < 2000) (context as? Activity)?.finish()
        else { lastBack = now; Toast.makeText(context, context.getString(R.string.msg_press_back_exit), Toast.LENGTH_SHORT).show() }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            val primary = listOf(Destination.DASHBOARD, Destination.RECORDS, Destination.STATS, Destination.REMINDERS, Destination.SETTINGS)
            if (primary.any { it.route == currentRoute }) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    primary.forEach { item ->
                        NavigationBarItem(
                            selected = currentRoute == item.route,
                            onClick = {
                                if (item == Destination.DASHBOARD) navController.popBackStack(Destination.DASHBOARD.route, inclusive = false)
                                else navController.navigate(item.route) { launchSingleTop = true }
                            },
                            icon = { Icon(item.icon, contentDescription = null) },
                            label = { Text(stringResource(item.label)) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(navController, startDestination = startRoute, modifier = Modifier.padding(padding)) {
            composable(Destination.VEHICLES.route) { VehiclesScreen(state, viewModel, Modifier) }
            composable(Destination.DASHBOARD.route) {
                DashboardScreen(state, viewModel, Modifier, { navController.navigate("fuel/new") }, { navController.navigate("expense/new") }, { navController.navigate("reminder/new") }, { id -> navController.navigate("reminder/edit/$id") })
            }
            composable(Destination.RECORDS.route) { RecordsScreen(state, viewModel, Modifier, null) {} }
            composable(Destination.REMINDERS.route) { RemindersScreen(state, viewModel, Modifier, false) {} }
            composable(Destination.SETTINGS.route) { SettingsScreen(state, viewModel, Modifier, { navController.navigate(Destination.VEHICLES.route) }, { navController.navigate(Destination.DATA.route) }, { navController.navigate(Destination.TYPES.route) }, { navController.navigate("converter") }) }
            composable(Destination.STATS.route) { StatisticsScreen(state, viewModel, Modifier) }
            composable(Destination.DATA.route) { PortabilityScreen(viewModel, Modifier) }
            composable(Destination.TYPES.route) { RecordTypesScreen(viewModel, Modifier) }
            composable("converter") { ConverterScreen(Modifier) }
            composable("fuel/new") {
                state.vehicles.firstOrNull { it.id == state.activeVehicleId }?.let { vehicle ->
                    FuelForm(vehicle, viewModel, { viewModel.saveFuel(it); navController.popBackStack() }, { navController.popBackStack() }, Modifier)
                }
            }
            composable("expense/new") {
                state.vehicles.firstOrNull { it.id == state.activeVehicleId }?.let { vehicle ->
                    ExpenseForm(vehicle, viewModel, { viewModel.saveExpense(it); navController.popBackStack() }, { navController.popBackStack() }, Modifier)
                }
            }
            composable("reminder/new") {
                state.vehicles.firstOrNull { it.id == state.activeVehicleId }?.let { vehicle ->
                    ReminderForm(vehicle, viewModel, { viewModel.saveReminder(it); navController.popBackStack() }, { navController.popBackStack() }, Modifier)
                }
            }
            composable("reminder/edit/{id}") { backStackEntry ->
                val id = backStackEntry.arguments?.getString("id")?.toLongOrNull()
                state.vehicles.firstOrNull { it.id == state.activeVehicleId }?.let { vehicle ->
                    val reminder = viewModel.reminders(vehicle.id).collectAsState(initial = emptyList()).value.firstOrNull { it.id == id }
                    if (reminder != null) {
                        ReminderForm(vehicle, viewModel, { viewModel.saveReminder(it); navController.popBackStack() }, { navController.popBackStack() }, Modifier, reminder)
                    }
                }
            }
        }
    }
}

// ---------- Shared components ----------

@Composable
private fun ScreenHeader(
    title: String,
    modifier: Modifier = Modifier,
    eyebrow: String = "OpenOdo",
    actions: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    Column(modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    eyebrow.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                )
                Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            }
            actions()
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        content()
    }
}

@Composable
private fun StatusPill(text: String, background: Color, foreground: Color) {
    Surface(color = background, shape = RoundedCornerShape(50)) {
        Text(
            text,
            Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            color = foreground,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun ConfigPill(text: String) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = RoundedCornerShape(8.dp),
    ) {
        Text(text, Modifier.padding(horizontal = 8.dp, vertical = 4.dp), style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun EmptyState(title: String, message: String, action: String? = null, onAction: (() -> Unit)? = null) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (action != null && onAction != null) {
                Button(onClick = onAction) { Text(action) }
            }
        }
    }
}

@Composable
private fun MetricCard(label: String, value: String) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                label.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ChartCard(title: String, message: String) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SettingsRow(title: String, detail: String, onClick: (() -> Unit)? = null) {
    Card(
        onClick = { onClick?.invoke() },
        modifier = Modifier.fillMaxWidth(),
        enabled = onClick != null,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold)
                Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (onClick != null) Icon(Icons.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        }
    }
}

// ---------- Vehicles ----------

@Composable
private fun FormTopBar(title: String, onClose: () -> Unit, onSave: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.cd_close)) }
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        Button(onClick = onSave) { Text(stringResource(R.string.action_save)) }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
}

@Composable
private fun rememberDiscardRequest(dirty: Boolean, discard: () -> Unit): () -> Unit {
    var confirm by remember { mutableStateOf(false) }
    val request: () -> Unit = { if (dirty) confirm = true else discard() }
    BackHandler { request() }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(stringResource(R.string.dlg_discard_title)) },
            text = { Text(stringResource(R.string.dlg_discard_text)) },
            confirmButton = { TextButton(onClick = { confirm = false; discard() }) { Text(stringResource(R.string.action_discard), color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.action_keep_editing)) } },
        )
    }
    return request
}

@Composable
private fun SectionCard(content: @Composable ColumnScope.() -> Unit) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

@Composable
private fun VehiclesScreen(state: ShellState, viewModel: AppViewModel, modifier: Modifier) {
    var form by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Vehicle?>(null) }
    var deleteCandidate by remember { mutableStateOf<Vehicle?>(null) }
    if (form || editing != null) {
        VehicleForm({ viewModel.save(it); form = false; editing = null }, { form = false; editing = null }, modifier, editing)
        return
    }
    ScreenHeader(stringResource(R.string.title_vehicles), modifier, actions = {
        TextButton(onClick = { form = true }) { Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.cd_add_vehicle)); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.action_add)) }
    }) {
        LazyColumn(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (state.vehicles.isEmpty()) {
                item { EmptyState(stringResource(R.string.empty_garage_title), stringResource(R.string.empty_garage_text), stringResource(R.string.action_add_vehicle)) { form = true } }
            }
            items(state.vehicles, key = { "active-${it.id}" }) { v ->
                VehicleCard(v, state.activeVehicleId == v.id, { viewModel.select(v.id) }, { editing = v }, { deleteCandidate = v })
            }
            if (state.archivedVehicles.isNotEmpty()) {
                item { Text(stringResource(R.string.label_archived), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
                items(state.archivedVehicles, key = { "archived-${it.id}" }) { VehicleCard(it, false, {}, { editing = it }, { deleteCandidate = it }) }
            }
        }
    }
    deleteCandidate?.let { vehicle ->
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            title = { Text(stringResource(R.string.dlg_delete_vehicle_title, vehicle.name)) },
            text = { Text(stringResource(R.string.dlg_delete_vehicle_text)) },
            confirmButton = { TextButton(onClick = { viewModel.deleteVehicle(vehicle); deleteCandidate = null }) { Text(stringResource(R.string.action_delete_permanently), color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { deleteCandidate = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@Composable
private fun VehicleCard(v: Vehicle, active: Boolean, onClick: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    Card(
        onClick = onClick,
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(if (active) 2.dp else 1.dp, if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(v.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (active) StatusPill(stringResource(R.string.label_active), MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Text("${v.make} ${v.model} • ${v.year}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ConfigPill(distanceLabel(v.distanceUnit))
                ConfigPill(volumeLabel(v.volumeUnit))
                ConfigPill(energyLabel(v.energyUnit))
                ConfigPill(v.currency)
            }
            Row {
                TextButton(onClick = onEdit) { Icon(Icons.Outlined.Edit, contentDescription = stringResource(R.string.cd_edit), Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.action_edit)) }
                TextButton(onClick = onDelete) { Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.cd_delete), Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) }
            }
        }
    }
}

@Composable
private fun VehicleForm(save: (Vehicle) -> Unit, cancel: () -> Unit, modifier: Modifier, initial: Vehicle? = null) {
    var name by remember(initial) { mutableStateOf(initial?.name ?: "") }
    var make by remember(initial) { mutableStateOf(initial?.make ?: "") }
    var model by remember(initial) { mutableStateOf(initial?.model ?: "") }
    var year by remember(initial) { mutableStateOf(initial?.year?.toString() ?: "") }
    var currency by remember(initial) { mutableStateOf(initial?.currency ?: "USD") }
    var distance by remember(initial) { mutableStateOf(initial?.distanceUnit ?: DistanceUnit.KILOMETRES) }
    var volume by remember(initial) { mutableStateOf(initial?.volumeUnit ?: VolumeUnit.LITRES) }
    var energy by remember(initial) { mutableStateOf(initial?.energyUnit ?: EnergyUnit.KILOWATT_HOURS) }
    var fuelType by remember(initial) { mutableStateOf(initial?.fuelType ?: FuelType.FUEL) }
    val dirty = name != (initial?.name ?: "") || make != (initial?.make ?: "") || model != (initial?.model ?: "") || year != (initial?.year?.toString() ?: "") || currency != (initial?.currency ?: "USD") || distance != (initial?.distanceUnit ?: DistanceUnit.KILOMETRES) || volume != (initial?.volumeUnit ?: VolumeUnit.LITRES) || energy != (initial?.energyUnit ?: EnergyUnit.KILOWATT_HOURS) || fuelType != (initial?.fuelType ?: FuelType.FUEL)
    val requestCancel = rememberDiscardRequest(dirty, cancel)

    ScreenHeader(stringResource(if (initial == null) R.string.title_add_vehicle else R.string.title_edit_vehicle), modifier) {
        LazyColumn(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item { TextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.label_vehicle_name)) }, singleLine = true) }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TextField(make, { make = it }, Modifier.weight(1f), label = { Text(stringResource(R.string.label_make)) }, singleLine = true)
                    TextField(model, { model = it }, Modifier.weight(1f), label = { Text(stringResource(R.string.label_model)) }, singleLine = true)
                }
            }
            item {
                TextField(year, { year = it.filter(Char::isDigit).take(4) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.label_year)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
            }
            item { Text(stringResource(R.string.label_fuel_type), style = MaterialTheme.typography.titleSmall) }
            item { FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { FuelType.entries.forEach { FilterChip(fuelType == it, { fuelType = it }, label = { Text(fuelTypeLabel(it)) }) } } }
            item { Text(stringResource(R.string.label_distance_unit), style = MaterialTheme.typography.titleSmall) }
            item { FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { DistanceUnit.entries.forEach { FilterChip(distance == it, { distance = it }, label = { Text(distanceLabel(it)) }) } } }
            if (fuelType != FuelType.ELECTRIC) {
                item { Text(stringResource(R.string.label_volume_unit), style = MaterialTheme.typography.titleSmall) }
                item { FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { VolumeUnit.entries.forEach { FilterChip(volume == it, { volume = it }, label = { Text(volumeLabel(it)) }) } } }
            }
            if (fuelType != FuelType.FUEL) {
                item { Text(stringResource(R.string.label_energy_unit), style = MaterialTheme.typography.titleSmall) }
                item { FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { EnergyUnit.entries.forEach { FilterChip(energy == it, { energy = it }, label = { Text(energyLabel(it)) }) } } }
            }
            item { CurrencyField(currency) { currency = it } }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = requestCancel, Modifier.weight(1f)) { Text(stringResource(R.string.action_cancel)) }
                    Button(
                        onClick = {
                            save(Vehicle(
                                id = initial?.id ?: 0, name = name, make = make, model = model,
                                year = year.toIntOrNull() ?: 2024, vin = initial?.vin, photoFileName = initial?.photoFileName,
                                distanceUnit = distance, volumeUnit = volume, energyUnit = energy,
                                currency = currency.ifBlank { "USD" }, fuelType = fuelType,
                                manualOdometer = initial?.manualOdometer,
                                manualOdometerAt = initial?.manualOdometerAt, isArchived = initial?.isArchived ?: false,
                                notes = initial?.notes, createdAt = initial?.createdAt ?: 0, updatedAt = System.currentTimeMillis(),
                            ))
                        },
                        Modifier.weight(1f),
                        enabled = name.isNotBlank(),
                    ) { Text(stringResource(R.string.action_save)) }
                }
            }
        }
    }
}

// ---------- Dashboard ----------

@Composable
private fun DashboardScreen(
    state: ShellState,
    viewModel: AppViewModel,
    modifier: Modifier,
    onFuel: () -> Unit,
    onExpense: () -> Unit,
    onReminder: () -> Unit,
    onEditReminder: (Long) -> Unit,
) {
    val v = state.vehicles.firstOrNull { it.id == state.activeVehicleId }
    val context = LocalContext.current
    ScreenHeader(v?.name ?: stringResource(R.string.nav_dashboard), modifier, eyebrow = stringResource(R.string.nav_dashboard)) {
        if (v == null) {
            Column(Modifier.padding(20.dp)) { EmptyState(stringResource(R.string.dash_setup_title), stringResource(R.string.dash_setup_text), stringResource(R.string.dash_go_vehicles)) {} }
            return@ScreenHeader
        }
        val fuels = viewModel.fuelEntries(v.id).collectAsState(initial = emptyList()).value
        val expenses = viewModel.expenseRecords(v.id).collectAsState(initial = emptyList()).value
        val reminders = viewModel.reminders(v.id).collectAsState(initial = emptyList()).value
        val typeNames = viewModel.recordTypes().collectAsState(initial = emptyList()).value.associate { it.id to context.recordTypeName(it) }
        val currentOdometer = currentOdometer(v, fuels, expenses)
        LazyColumn(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            item { HeroCard(v, currentOdometer) }
            item { QuickActions(onFuel, onExpense, onReminder) }
            item { Text(stringResource(R.string.dash_active_reminders), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
            if (reminders.isEmpty()) item { EmptyState(stringResource(R.string.dash_no_reminders), stringResource(R.string.dash_no_reminders_text), stringResource(R.string.action_add_reminder), onReminder) }
            items(reminders.take(3), key = { "reminder-${it.id}" }) { ReminderCard(it, DueCalculator.evaluate(it, currentOdometer, LocalDate.now()), typeNames[it.typeId] ?: stringResource(R.string.record_type_fallback), v, currentOdometer, viewModel, { onEditReminder(it.id) }) }
            item { Text(stringResource(R.string.dash_recent_fuel), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
            if (fuels.isEmpty()) item { EmptyState(stringResource(R.string.dash_no_fuel), stringResource(R.string.dash_no_fuel_text), stringResource(R.string.action_add_fuel), onFuel) }
            items(fuels.take(3), key = { "fuel-${it.id}" }) { fuel -> RecentFuelRow(fuel, v) }
        }
    }
}

@Composable
private fun HeroCard(v: Vehicle, currentOdometer: Metres?) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary)) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.hero_current_reading), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f), fontWeight = FontWeight.Bold)
            Text(currentOdometer?.let { VehicleValueFormatter.formatDistance(it, v.distanceUnit, Locale.getDefault()) } ?: "—", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold)
            Text(distanceLabel(v.distanceUnit), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f))
        }
    }
}

private fun currentOdometer(vehicle: Vehicle, fuels: List<FuelEntry>, expenses: List<ExpenseRecord>): Metres? {
    val readings = (fuels.map { RecordedOdometer(it.date, it.odometer) } + expenses.map { RecordedOdometer(it.date, it.odometer) })
        .filter { it.odometer.value >= 0 }
    return when (val result = CurrentOdometer.of(vehicle, readings)) {
        is CurrentOdometerResult.Value -> result.odometer
        CurrentOdometerResult.Empty -> null
    }
}

@Composable
private fun QuickActions(onFuel: () -> Unit, onExpense: () -> Unit, onReminder: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ActionTile(Icons.Filled.LocalGasStation, stringResource(R.string.quick_fuel), onFuel, Modifier.weight(1f))
        ActionTile(Icons.Filled.Build, stringResource(R.string.quick_expense), onExpense, Modifier.weight(1f))
        ActionTile(Icons.Filled.Alarm, stringResource(R.string.quick_reminder), onReminder, Modifier.weight(1f))
    }
}

@Composable
private fun ActionTile(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier) {
    Card(
        onClick = onClick,
        modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.primary)
            Text(label, style = MaterialTheme.typography.labelMedium)
        }
    }
}

// ---------- Records ----------

private sealed interface HistoryEntry {
    val date: LocalDate
    data class Fuel(val entry: FuelEntry) : HistoryEntry { override val date get() = entry.date }
    data class Expense(val record: ExpenseRecord) : HistoryEntry { override val date get() = record.date }
}

private enum class HistoryFilter(@StringRes val label: Int) {
    ALL(R.string.filter_all), FUEL(R.string.filter_fuel), SERVICE(R.string.category_service), REPAIR(R.string.category_repair), UPGRADE(R.string.category_upgrade), OTHER(R.string.category_other);

    fun categoryOrNull(): RecordCategory? = when (this) {
        SERVICE -> RecordCategory.SERVICE
        REPAIR -> RecordCategory.REPAIR
        UPGRADE -> RecordCategory.UPGRADE
        OTHER -> RecordCategory.OTHER
        else -> null
    }
}

@Composable
private fun RecordsScreen(state: ShellState, vm: AppViewModel, modifier: Modifier, action: String?, clear: () -> Unit) {
    val v = state.vehicles.firstOrNull { it.id == state.activeVehicleId }
    var addFuel by remember { mutableStateOf(action == "fuel") }
    var addExpense by remember { mutableStateOf(action == "expense") }
    var editingFuel by remember { mutableStateOf<FuelEntry?>(null) }
    var editingExpense by remember { mutableStateOf<ExpenseRecord?>(null) }
    var deletingFuel by remember { mutableStateOf<FuelEntry?>(null) }
    var deletingExpense by remember { mutableStateOf<ExpenseRecord?>(null) }
    var addMenu by remember { mutableStateOf(false) }
    var selectedKey by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(action) {
        when (action) {
            "fuel" -> { addFuel = true; clear() }
            "expense" -> { addExpense = true; clear() }
        }
    }

    if (v != null && (addFuel || editingFuel != null)) {
        FuelForm(v, vm, { vm.saveFuel(it); addFuel = false; editingFuel = null }, { addFuel = false; editingFuel = null }, modifier, editingFuel)
        return
    }
    if (v != null && (addExpense || editingExpense != null)) {
        ExpenseForm(v, vm, { vm.saveExpense(it); addExpense = false; editingExpense = null }, { addExpense = false; editingExpense = null }, modifier, editingExpense)
        return
    }
    val fuels = v?.let { vm.fuelEntries(it.id).collectAsState(initial = emptyList()).value } ?: emptyList()
    val expenses = v?.let { vm.expenseRecords(it.id).collectAsState(initial = emptyList()).value } ?: emptyList()
    val typeById = vm.recordTypes().collectAsState(initial = emptyList()).value.associateBy { it.id }
    var filter by remember { mutableStateOf(HistoryFilter.ALL) }

    val entries = remember(fuels, expenses, typeById, filter) {
        buildList {
            if (filter == HistoryFilter.ALL || filter == HistoryFilter.FUEL) fuels.forEach { add(HistoryEntry.Fuel(it)) }
            expenses.forEach { record ->
                if (filter == HistoryFilter.ALL || filter.categoryOrNull() == record.category) add(HistoryEntry.Expense(record))
            }
        }.sortedByDescending { it.date }
    }

    val months = entries.groupBy { YearMonth.from(it.date) }
    val models = buildList {
        months.keys.sortedDescending().forEach { month ->
            val list = months.getValue(month).sortedByDescending { it.date }
            list.forEachIndexed { index, entry ->
                add(TimelineModel(entry, month.toString().takeIf { index == 0 }, index == list.lastIndex))
            }
        }
    }

    ScreenHeader(stringResource(R.string.title_history), modifier, actions = {
        Box {
            IconButton(onClick = { addMenu = true }) { Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.cd_add_record)) }
            DropdownMenu(expanded = addMenu, onDismissRequest = { addMenu = false }) {
                DropdownMenuItem(text = { Text(stringResource(R.string.action_add_fuel)) }, onClick = { addMenu = false; addFuel = true })
                DropdownMenuItem(text = { Text(stringResource(R.string.action_add_expense)) }, onClick = { addMenu = false; addExpense = true })
            }
        }
    }) {
        Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                HistoryFilter.entries.forEach { f ->
                    FilterChip(filter == f, { filter = f }, label = { Text(stringResource(f.label)) })
                }
            }
            if (models.isEmpty()) {
                EmptyState(stringResource(R.string.empty_no_records), stringResource(R.string.empty_no_records_text), stringResource(R.string.action_add_fuel)) { addFuel = true }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                    items(models, key = { it.entry.key() }) { model ->
                        if (model.monthHeader != null) {
                            Text(model.monthHeader, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(8.dp))
                        }
                        when (val entry = model.entry) {
                            is HistoryEntry.Fuel -> FuelHistoryItem(entry.entry, v, selectedKey == entry.key(), { selectedKey = if (selectedKey == entry.key()) null else entry.key() }, { editingFuel = entry.entry }, { deletingFuel = entry.entry }, model.isLast)
                            is HistoryEntry.Expense -> ExpenseHistoryItem(entry.record, typeById, v, selectedKey == entry.key(), { selectedKey = if (selectedKey == entry.key()) null else entry.key() }, { editingExpense = entry.record }, { deletingExpense = entry.record }, model.isLast)
                        }
                    }
                }
            }
        }
    }

    deletingFuel?.let { entry ->
        AlertDialog(
            onDismissRequest = { deletingFuel = null },
            title = { Text(stringResource(R.string.dlg_delete_fuel_title)) },
            text = { Text(stringResource(R.string.dlg_delete_fuel_text, fuelLabelText(entry.fuelLabel), entry.date.toString())) },
            confirmButton = { TextButton(onClick = { vm.deleteFuel(entry); deletingFuel = null }) { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { deletingFuel = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
    deletingExpense?.let { record ->
        AlertDialog(
            onDismissRequest = { deletingExpense = null },
            title = { Text(stringResource(R.string.dlg_delete_expense_title)) },
            text = { Text(stringResource(R.string.dlg_delete_expense_text)) },
            confirmButton = { TextButton(onClick = { vm.deleteExpense(record); deletingExpense = null }) { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { deletingExpense = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

private data class TimelineModel(val entry: HistoryEntry, val monthHeader: String?, val isLast: Boolean)

private fun HistoryEntry.key(): String = when (this) {
    is HistoryEntry.Fuel -> "f${entry.id}"
    is HistoryEntry.Expense -> "e${record.id}"
}

private fun viewReceipt(context: android.content.Context, receipt: String) {
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(Uri.parse(receipt), "*/*")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
        )
    }.onFailure {
        Toast.makeText(context, context.getString(R.string.msg_no_receipt_app), Toast.LENGTH_SHORT).show()
    }
}

@Composable
private fun TimelineRow(icon: ImageVector, tint: Color, isLast: Boolean, onClick: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Column(Modifier.width(36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                Box(Modifier.size(30.dp), contentAlignment = Alignment.Center) { Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp)) }
            }
            if (!isLast) Box(Modifier.width(2.dp).weight(1f).fillMaxHeight().background(MaterialTheme.colorScheme.outlineVariant))
        }
        Card(
            onClick = onClick,
            modifier = Modifier.weight(1f).padding(start = 10.dp, bottom = 10.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
        }
    }
}

@Composable
private fun FuelHistoryItem(f: FuelEntry, v: Vehicle?, expanded: Boolean, onToggle: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit, isLast: Boolean) {
    val context = LocalContext.current
    val locale = Locale.getDefault()
    val title = f.stationName ?: fuelLabelText(f.fuelLabel.ifBlank { if (f.kind == FuelKind.ELECTRIC) "Charging" else "Fuel" })
    val odometer = v?.let { VehicleValueFormatter.formatDistance(f.odometer, it.distanceUnit, locale) } ?: f.odometer.value.toString()
    val symbol = v?.let { distanceSymbol(it.distanceUnit) } ?: "m"
    val icon = if (f.kind == FuelKind.ELECTRIC) Icons.Outlined.Bolt else Icons.Outlined.LocalGasStation
    TimelineRow(icon = icon, tint = MaterialTheme.colorScheme.primary, isLast = isLast, onClick = onToggle) {
        Text(title, fontWeight = FontWeight.SemiBold)
        Text("$odometer $symbol • ${f.date}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (expanded) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            val volume = f.volume
            if (volume != null) Text(stringResource(R.string.item_volume, v?.let { VehicleValueFormatter.formatVolume(volume, it.volumeUnit, locale) } ?: volume.value.toString(), v?.let { volumeSymbol(it.volumeUnit) } ?: ""), style = MaterialTheme.typography.bodySmall)
            val energy = f.energy
            if (energy != null) Text(stringResource(R.string.item_energy, v?.let { VehicleValueFormatter.formatEnergy(energy, it.energyUnit, locale) } ?: energy.value.toString(), v?.let { energySymbol(it.energyUnit) } ?: ""), style = MaterialTheme.typography.bodySmall)
            f.unitPrice?.let { Text(stringResource(R.string.item_unit_price, VehicleValueFormatter.formatUnitPrice(it, locale)), style = MaterialTheme.typography.bodySmall) }
            Text(stringResource(R.string.item_cost, f.totalCost.currency, VehicleValueFormatter.formatMoney(f.totalCost, locale)), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ConfigPill(fuelLabelText(f.fuelLabel.ifBlank { if (f.kind == FuelKind.ELECTRIC) "Charging" else "Fuel" }))
                if (f.fullTank) ConfigPill(if (f.kind == FuelKind.ELECTRIC) stringResource(R.string.full_charge) else stringResource(R.string.full_tank))
                if (f.missedPreviousFillUp) ConfigPill(stringResource(R.string.missed_fill))
            }
            f.notes?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                f.receiptFileName?.let { receipt -> TextButton(onClick = { viewReceipt(context, receipt) }) { Icon(Icons.Outlined.Receipt, contentDescription = null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.label_receipt)) } }
                TextButton(onClick = onEdit) { Icon(Icons.Outlined.Edit, contentDescription = stringResource(R.string.cd_edit), Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.action_edit)) }
                TextButton(onClick = onDelete) { Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.cd_delete), Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) }
            }
        }
    }
}

@Composable
private fun ExpenseHistoryItem(r: ExpenseRecord, typeById: Map<Long, RecordType>, v: Vehicle?, expanded: Boolean, onToggle: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit, isLast: Boolean) {
    val context = LocalContext.current
    val locale = Locale.getDefault()
    val names = r.lineItems.map { typeById[it.typeId]?.let { type -> context.recordTypeName(type) } ?: context.getString(R.string.record_type_fallback) }
    val title = if (names.isEmpty()) categoryLabel(r.category) else names.joinToString(", ")
    val odometer = v?.let { VehicleValueFormatter.formatDistance(r.odometer, it.distanceUnit, locale) } ?: r.odometer.value.toString()
    val symbol = v?.let { distanceSymbol(it.distanceUnit) } ?: "m"
    val category = r.category
    TimelineRow(icon = categoryIcon(category), tint = MaterialTheme.colorScheme.primary, isLast = isLast, onClick = onToggle) {
        Text(title, fontWeight = FontWeight.SemiBold)
        Text("$odometer $symbol • ${r.date}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (expanded) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            r.lineItems.forEach { li ->
                Text(stringResource(R.string.item_line_cost, typeById[li.typeId]?.let { context.recordTypeName(it) } ?: context.getString(R.string.record_type_fallback), li.cost.currency, VehicleValueFormatter.formatMoney(li.cost, locale)), style = MaterialTheme.typography.bodySmall)
            }
            Text(stringResource(R.string.item_total, r.totalCost.currency, VehicleValueFormatter.formatMoney(r.totalCost, locale)), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ConfigPill(categoryLabel(category))
                ConfigPill(if (r.performedBy == PerformedBy.SHOP) stringResource(R.string.item_shop) else stringResource(R.string.item_self))
            }
            r.shopName?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            r.warrantyUntil?.let { Text(stringResource(R.string.item_warranty_until, it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            r.notes?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                r.receiptFileName?.let { receipt -> TextButton(onClick = { viewReceipt(context, receipt) }) { Icon(Icons.Outlined.Receipt, contentDescription = null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.label_receipt)) } }
                TextButton(onClick = onEdit) { Icon(Icons.Outlined.Edit, contentDescription = stringResource(R.string.cd_edit), Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.action_edit)) }
                TextButton(onClick = onDelete) { Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.cd_delete), Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) }
            }
        }
    }
}

@Composable
private fun RecentFuelRow(f: FuelEntry, v: Vehicle) {
    val locale = Locale.getDefault()
    val title = f.stationName ?: fuelLabelText(f.fuelLabel.ifBlank { if (f.kind == FuelKind.ELECTRIC) "Charging" else "Fuel" })
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(imageVector = if (f.kind == FuelKind.ELECTRIC) Icons.Outlined.Bolt else Icons.Outlined.LocalGasStation, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold)
                Text("${VehicleValueFormatter.formatDistance(f.odometer, v.distanceUnit, locale)} ${distanceSymbol(v.distanceUnit)} • ${f.date}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("${f.totalCost.currency} ${VehicleValueFormatter.formatMoney(f.totalCost, locale)}", fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun DateField(
    value: LocalDate?,
    label: String,
    onSelect: (LocalDate?) -> Unit,
    modifier: Modifier = Modifier,
    allowClear: Boolean = false,
) {
    var showPicker by remember { mutableStateOf(false) }
    Box(modifier) {
        TextField(
            value = value?.toString().orEmpty(),
            onValueChange = {},
            modifier = Modifier.fillMaxWidth(),
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { Icon(Icons.Outlined.CalendarMonth, contentDescription = null) },
            singleLine = true,
        )
        Box(Modifier.matchParentSize().clickable { showPicker = true })
    }
    if (showPicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = value?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            onSelect(Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate())
                        }
                        showPicker = false
                    },
                    enabled = pickerState.selectedDateMillis != null,
                ) { Text(stringResource(R.string.action_ok)) }
            },
            dismissButton = {
                Row {
                    if (allowClear && value != null) TextButton(onClick = { onSelect(null); showPicker = false }) { Text(stringResource(R.string.action_clear)) }
                    TextButton(onClick = { showPicker = false }) { Text(stringResource(R.string.action_cancel)) }
                }
            },
        ) { DatePicker(state = pickerState) }
    }
}

@Composable
private fun SuggestionField(
    value: String,
    label: String,
    suggestions: List<String>,
    placeholder: String,
    onSelect: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box {
            TextField(
                value = value,
                onValueChange = {},
                modifier = Modifier.fillMaxWidth(),
                readOnly = true,
                label = { Text(label) },
                placeholder = { Text(placeholder) },
                trailingIcon = { Icon(Icons.Filled.ArrowDropDown, contentDescription = null) },
                singleLine = true,
            )
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                suggestions.forEach { option ->
                    DropdownMenuItem(text = { Text(option) }, onClick = { onSelect(option); expanded = false })
                }
                if (value.isNotBlank()) DropdownMenuItem(text = { Text(stringResource(R.string.clear_selection)) }, onClick = { onSelect(""); expanded = false })
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.quick_add)) },
                    leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    onClick = { draft = ""; adding = true; expanded = false },
                )
            }
            Box(Modifier.matchParentSize().clickable { expanded = true })
        }
        if (adding) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                TextField(draft, { draft = it }, Modifier.weight(1f), label = { Text(stringResource(R.string.label_new_item, label)) }, singleLine = true)
                TextButton(
                    onClick = { onSelect(draft.trim()); adding = false },
                    enabled = draft.isNotBlank(),
                ) { Text(stringResource(R.string.action_add)) }
                TextButton(onClick = { adding = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        }
    }
}

@Composable
private fun FuelForm(v: Vehicle, vm: AppViewModel, save: (FuelEntry) -> Unit, cancel: () -> Unit, modifier: Modifier, initial: FuelEntry? = null) {
    val context = LocalContext.current
    val locale = Locale.getDefault()
    val existingFuels = vm.fuelEntries(v.id).collectAsState(initial = emptyList()).value
    val stationSuggestions = remember(existingFuels) { existingFuels.mapNotNull { it.stationName?.trim() }.filter { it.isNotEmpty() }.distinct().sortedBy { it.lowercase() } }
    val labelSuggestions = remember(existingFuels) { existingFuels.map { it.fuelLabel.trim() }.filter { it.isNotEmpty() }.distinct().sortedBy { it.lowercase() } }
    var kind by remember(initial) { mutableStateOf(initial?.kind ?: if (v.fuelType == FuelType.ELECTRIC) FuelKind.ELECTRIC else FuelKind.LIQUID) }
    var date by remember(initial) { mutableStateOf(initial?.date ?: LocalDate.now()) }
    var amount by remember(initial, v.volumeUnit, v.energyUnit) { mutableStateOf(if (initial?.kind == FuelKind.ELECTRIC) initial.energy?.let { VehicleValueFormatter.formatEnergy(it, v.energyUnit, locale) } ?: "" else initial?.volume?.let { VehicleValueFormatter.formatVolume(it, v.volumeUnit, locale) } ?: "") }
    var unitPrice by remember(initial) { mutableStateOf(initial?.unitPrice?.let { VehicleValueFormatter.formatUnitPrice(it, locale) } ?: "") }
    var cost by remember(initial) { mutableStateOf(initial?.totalCost?.let { VehicleValueFormatter.formatMoney(it, locale) } ?: "") }
    var priceIsSource by remember { mutableStateOf(true) }
    var odo by remember(initial, v.distanceUnit) { mutableStateOf(initial?.odometer?.let { VehicleValueFormatter.formatDistance(it, v.distanceUnit, locale) } ?: "") }
    var label by remember(initial) { mutableStateOf(initial?.fuelLabel ?: "") }
    var station by remember(initial) { mutableStateOf(initial?.stationName ?: "") }
    var notes by remember(initial) { mutableStateOf(initial?.notes ?: "") }
    var full by remember(initial) { mutableStateOf(initial?.fullTank ?: true) }
    var missed by remember(initial) { mutableStateOf(initial?.missedPreviousFillUp ?: false) }
    var receipt by remember(initial) { mutableStateOf(initial?.receiptFileName) }
    var error by remember { mutableStateOf<String?>(null) }
    val initialAmount = if (initial?.kind == FuelKind.ELECTRIC) initial.energy?.let { VehicleValueFormatter.formatEnergy(it, v.energyUnit, locale) } ?: "" else initial?.volume?.let { VehicleValueFormatter.formatVolume(it, v.volumeUnit, locale) } ?: ""
    val dirty = kind != (initial?.kind ?: FuelKind.LIQUID) || date != (initial?.date ?: LocalDate.now()) || amount != initialAmount || unitPrice != (initial?.unitPrice?.let { VehicleValueFormatter.formatUnitPrice(it, locale) } ?: "") || cost != (initial?.totalCost?.let { VehicleValueFormatter.formatMoney(it, locale) } ?: "") || odo != (initial?.odometer?.let { VehicleValueFormatter.formatDistance(it, v.distanceUnit, locale) } ?: "") || label != (initial?.fuelLabel ?: "") || station != (initial?.stationName ?: "") || notes != (initial?.notes ?: "") || full != (initial?.fullTank ?: true) || missed != (initial?.missedPreviousFillUp ?: false) || receipt != initial?.receiptFileName
    fun recomputeDerived() {
        val amountDecimal = VehicleValueFormatter.parseDecimal(amount, locale) ?: return
        if (priceIsSource) {
            val priceDecimal = unitPrice.takeIf { it.isNotBlank() }?.let { VehicleValueFormatter.parseDecimal(it, locale) } ?: return
            if (priceDecimal.signum() == 0) return
            val digits = CurrencyMinorDigits.of(v.currency)
            cost = VehicleValueFormatter.formatDecimal(amountDecimal.multiply(priceDecimal), locale, digits, digits)
        } else {
            val totalDecimal = cost.takeIf { it.isNotBlank() }?.let { VehicleValueFormatter.parseDecimal(it, locale) } ?: return
            if (amountDecimal.signum() == 0) return
            unitPrice = VehicleValueFormatter.formatDecimal(totalDecimal.divide(amountDecimal, 12, java.math.RoundingMode.HALF_EVEN), locale, 3)
        }
    }
    val requestCancel = rememberDiscardRequest(dirty, cancel)
    val receiptPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            receipt = uri.toString()
        }
    }
    val doSave: () -> Unit = {
        val parsedOdometer = VehicleValueFormatter.parseDistance(odo, v.distanceUnit, locale)
        val parsedMoney = VehicleValueFormatter.parseMoney(cost, v.currency, locale)
        val parsedVolume = if (kind == FuelKind.LIQUID) VehicleValueFormatter.parseVolume(amount, v.volumeUnit, locale) else null
        val parsedEnergy = if (kind == FuelKind.ELECTRIC) VehicleValueFormatter.parseEnergy(amount, v.energyUnit, locale) else null
        val candidate = if (parsedOdometer != null && parsedMoney != null && (parsedVolume != null || parsedEnergy != null)) FuelEntry(id = initial?.id ?: 0, vehicleId = v.id, date = date, odometer = parsedOdometer, kind = kind, volume = parsedVolume, energy = parsedEnergy, unitPrice = unitPrice.takeIf { it.isNotBlank() }?.let { VehicleValueFormatter.parseUnitPrice(it, v.currency, locale) }, totalCost = parsedMoney, fuelLabel = label.ifBlank { if (kind == FuelKind.LIQUID) "Fuel" else "Charging" }, fullTank = full, missedPreviousFillUp = missed, stationName = station.ifBlank { null }, receiptFileName = receipt, notes = notes.ifBlank { null }, createdAt = initial?.createdAt ?: System.currentTimeMillis(), updatedAt = System.currentTimeMillis()) else null
        when (val validation = candidate?.let { Validators.fuelEntry(it, Clock.systemDefaultZone()) }) {
            null -> error = context.getString(R.string.err_fuel_invalid)
            is ValidationResult.Error -> error = context.validationMessage(validation)
            else -> save(candidate)
        }
    }

    Column(modifier.fillMaxSize()) {
        FormTopBar(stringResource(if (initial == null) R.string.title_add_fuel else R.string.title_edit_fuel), onClose = requestCancel, onSave = doSave)
        LazyColumn(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (v.fuelType == FuelType.HYBRID) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(kind == FuelKind.LIQUID, { kind = FuelKind.LIQUID }, label = { Text(stringResource(R.string.label_liquid_fuel)) }, leadingIcon = { Icon(Icons.Outlined.LocalGasStation, null, Modifier.size(16.dp)) }, modifier = Modifier.weight(1f))
                        FilterChip(kind == FuelKind.ELECTRIC, { kind = FuelKind.ELECTRIC }, label = { Text(stringResource(R.string.label_electric_charging)) }, leadingIcon = { Icon(Icons.Outlined.Bolt, null, Modifier.size(16.dp)) }, modifier = Modifier.weight(1f))
                    }
                }
            }
            item {
                SectionCard {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        DateField(date, stringResource(R.string.label_date), { selected -> if (selected != null) date = selected }, Modifier.weight(1f))
                    }
                    TextField(odo, { odo = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.label_odometer, distanceSymbol(v.distanceUnit))) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                }
            }
            item {
                SectionCard {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TextField(amount, { amount = it; recomputeDerived() }, Modifier.weight(1f), label = { Text(if (kind == FuelKind.LIQUID) stringResource(R.string.label_volume, volumeSymbol(v.volumeUnit)) else stringResource(R.string.label_energy, energySymbol(v.energyUnit))) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                        TextField(unitPrice, { unitPrice = it; priceIsSource = true; recomputeDerived() }, Modifier.weight(1f), label = { Text(stringResource(R.string.label_unit_price)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                    }
                    TextField(cost, { cost = it; priceIsSource = false; recomputeDerived() }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.label_total_cost, v.currency)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                    Text(stringResource(R.string.hint_fuel_split), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(full, { full = it }); Text(if (kind == FuelKind.LIQUID) stringResource(R.string.full_tank) else stringResource(R.string.full_charge)) }
                        Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(missed, { missed = it }); Text(stringResource(R.string.missed_fill_up)) }
                    }
                }
            }
            item {
                SectionCard {
                    SuggestionField(station, stringResource(R.string.label_gas_station), stationSuggestions, stringResource(R.string.placeholder_station)) { station = it }
                    SuggestionField(label, stringResource(R.string.label_fuel_grade), labelSuggestions, stringResource(R.string.placeholder_grade)) { label = it }
                    TextField(notes, { notes = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.label_notes_optional)) }, minLines = 2)
                    TextButton(onClick = { receiptPicker.launch(arrayOf("image/*", "application/pdf")) }) {
                        Icon(if (receipt == null) Icons.Outlined.AttachFile else Icons.Filled.CheckCircle, contentDescription = null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (receipt == null) stringResource(R.string.action_attach_receipt) else stringResource(R.string.state_receipt_attached))
                    }
                }
            }
            error?.let { item { Text(it, color = MaterialTheme.colorScheme.error) } }
        }
    }
}

@Composable
private fun ExpenseForm(v: Vehicle, vm: AppViewModel, save: (ExpenseRecord) -> Unit, cancel: () -> Unit, modifier: Modifier, initial: ExpenseRecord? = null) {
    val context = LocalContext.current
    val locale = Locale.getDefault()
    var date by remember(initial) { mutableStateOf(initial?.date ?: LocalDate.now()) }
    var description by remember(initial) { mutableStateOf(initial?.description ?: "") }
    var odo by remember(initial, v.distanceUnit) { mutableStateOf(initial?.odometer?.let { VehicleValueFormatter.formatDistance(it, v.distanceUnit, locale) } ?: "") }
    val types = vm.recordTypes().collectAsState(initial = emptyList()).value
    var category by remember(initial) { mutableStateOf(initial?.category ?: RecordCategory.SERVICE) }
    var lineCosts by remember(initial) { mutableStateOf<Map<Long, String>>(initial?.lineItems?.associate { it.typeId to VehicleValueFormatter.formatMoney(it.cost, locale) } ?: emptyMap()) }
    var performedBy by remember(initial) { mutableStateOf(initial?.performedBy ?: PerformedBy.SELF) }
    var shop by remember(initial) { mutableStateOf(initial?.shopName ?: "") }
    var warranty by remember(initial) { mutableStateOf(initial?.warrantyUntil) }
    var receipt by remember(initial) { mutableStateOf(initial?.receiptFileName) }
    var notes by remember(initial) { mutableStateOf(initial?.notes ?: "") }
    var error by remember { mutableStateOf<String?>(null) }
    val categoryTypes = types.filter { it.category == category }
    val dirty = date != (initial?.date ?: LocalDate.now()) || description != (initial?.description ?: "") || odo != (initial?.odometer?.let { VehicleValueFormatter.formatDistance(it, v.distanceUnit, locale) } ?: "") || category != (initial?.category ?: RecordCategory.SERVICE) || lineCosts != (initial?.lineItems?.associate { it.typeId to VehicleValueFormatter.formatMoney(it.cost, locale) } ?: emptyMap<Long, String>()) || performedBy != (initial?.performedBy ?: PerformedBy.SELF) || shop != (initial?.shopName ?: "") || warranty != initial?.warrantyUntil || receipt != initial?.receiptFileName || notes != (initial?.notes ?: "")
    val requestCancel = rememberDiscardRequest(dirty, cancel)
    val receiptPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            receipt = uri.toString()
        }
    }
    val doSave: () -> Unit = {
        val parsedOdometer = VehicleValueFormatter.parseDistance(odo, v.distanceUnit, locale)
        val lineItems = lineCosts.mapNotNull { (typeId, costText) ->
            VehicleValueFormatter.parseMoney(costText, v.currency, locale)?.let { ExpenseLineItem(typeId, it) }
        }
        val candidate = if (lineItems.isNotEmpty() && parsedOdometer != null) ExpenseRecord(id = initial?.id ?: 0, vehicleId = v.id, category = category, date = date, odometer = parsedOdometer, description = description.ifBlank { null }, performedBy = performedBy, shopName = shop.ifBlank { null }, warrantyUntil = warranty, receiptFileName = receipt, notes = notes.ifBlank { null }, lineItems = lineItems, createdAt = initial?.createdAt ?: System.currentTimeMillis(), updatedAt = System.currentTimeMillis()) else null
        when (val validation = candidate?.let(Validators::expenseRecord)) {
            null -> error = context.getString(R.string.err_expense_invalid)
            is ValidationResult.Error -> error = context.validationMessage(validation)
            else -> save(candidate)
        }
    }

    Column(modifier.fillMaxSize()) {
        FormTopBar(stringResource(if (initial == null) R.string.title_add_expense else R.string.title_edit_expense), onClose = requestCancel, onSave = doSave)
        LazyColumn(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item { Text(stringResource(R.string.label_category), style = MaterialTheme.typography.titleSmall) }
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    RecordCategory.entries.forEach { c ->
                        FilterChip(category == c, { category = c; lineCosts = emptyMap() }, leadingIcon = { Icon(categoryIcon(c), null, Modifier.size(16.dp)) }, label = { Text(categoryLabel(c)) })
                    }
                }
            }
            item { Text(stringResource(R.string.label_services), style = MaterialTheme.typography.titleSmall) }
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    categoryTypes.forEach { t ->
                        val selected = t.id in lineCosts
                        FilterChip(
                            selected = selected,
                            onClick = {
                                lineCosts = if (selected) lineCosts - t.id else lineCosts + (t.id to "")
                            },
                            label = { Text(context.recordTypeName(t)) },
                        )
                    }
                }
            }
            if (lineCosts.isNotEmpty()) {
                item { Text(stringResource(R.string.label_cost_per_service), style = MaterialTheme.typography.titleSmall) }
                items(lineCosts.keys.toList(), key = { "line-$it" }) { typeId ->
                    val name = types.firstOrNull { it.id == typeId }?.let { context.recordTypeName(it) } ?: context.getString(R.string.record_type_fallback)
                    TextField(
                        value = lineCosts[typeId] ?: "",
                        onValueChange = { text -> lineCosts = lineCosts + (typeId to text) },
                        Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.label_with_currency, name, v.currency)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                    )
                }
            }
            item { DateField(date, stringResource(R.string.label_date), { selected -> if (selected != null) date = selected }) }
            item { TextField(description, { description = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.label_description_optional)) }, minLines = 2) }
            item { TextField(odo, { odo = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.label_odometer, distanceSymbol(v.distanceUnit))) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true) }
            item { Text(stringResource(R.string.label_performed_by), style = MaterialTheme.typography.titleSmall) }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(performedBy == PerformedBy.SELF, { performedBy = PerformedBy.SELF }, label = { Text(stringResource(R.string.item_self)) })
                    FilterChip(performedBy == PerformedBy.SHOP, { performedBy = PerformedBy.SHOP }, label = { Text(stringResource(R.string.item_shop)) })
                }
            }
            if (performedBy == PerformedBy.SHOP) item { TextField(shop, { shop = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.label_shop_name)) }, singleLine = true) }
            item { DateField(warranty, stringResource(R.string.label_warranty_optional), { warranty = it }, allowClear = true) }
            item { TextField(notes, { notes = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.label_notes_optional)) }, minLines = 2) }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { receiptPicker.launch(arrayOf("image/*", "application/pdf")) }) {
                        Icon(if (receipt == null) Icons.Outlined.AttachFile else Icons.Filled.CheckCircle, contentDescription = null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (receipt == null) stringResource(R.string.action_attach_receipt) else stringResource(R.string.action_replace_receipt))
                    }
                    if (receipt != null) TextButton(onClick = { receipt = null }) { Text(stringResource(R.string.action_remove)) }
                }
            }
            error?.let { item { Text(it, color = MaterialTheme.colorScheme.error) } }
        }
    }
}

@Composable
private fun RecordTypeDropdown(types: List<RecordType>, selected: Long, onSelect: (Long) -> Unit) {
    val context = LocalContext.current
    var expanded by remember { mutableStateOf(false) }
    val selectedName = types.firstOrNull { it.id == selected }?.let { context.recordTypeName(it) } ?: stringResource(R.string.record_type_select)
    Box {
        TextField(
            value = selectedName,
            onValueChange = {},
            Modifier.fillMaxWidth(),
            readOnly = true,
            label = { Text(stringResource(R.string.label_record_type)) },
            trailingIcon = { Icon(Icons.Filled.ArrowDropDown, contentDescription = null) },
            singleLine = true,
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            types.forEach { t -> DropdownMenuItem(text = { Text(context.recordTypeName(t)) }, onClick = { onSelect(t.id); expanded = false }) }
        }
        // Invisible clickable overlay to open the menu
        Box(Modifier.matchParentSize().clickable { expanded = true })
    }
}

// ---------- Reminders ----------

@Composable
private fun RemindersScreen(state: ShellState, vm: AppViewModel, modifier: Modifier, open: Boolean, clear: () -> Unit) {
    val v = state.vehicles.firstOrNull { it.id == state.activeVehicleId }
    var form by remember { mutableStateOf(open) }
    var editing by remember { mutableStateOf<Reminder?>(null) }
    val context = LocalContext.current
    var notificationsGranted by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED,
        )
    }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notificationsGranted = granted
    }
    LaunchedEffect(open) { if (open) { form = true; clear() } }
    if (v != null && (form || editing != null)) {
        ReminderForm(v, vm, { vm.saveReminder(it); form = false; editing = null }, { form = false; editing = null }, modifier, editing)
        return
    }
    val rs = if (v == null) emptyList<Reminder>() else vm.reminders(v.id).collectAsState(initial = emptyList()).value
    val fuels = if (v == null) emptyList() else vm.fuelEntries(v.id).collectAsState(initial = emptyList()).value
    val expenses = if (v == null) emptyList() else vm.expenseRecords(v.id).collectAsState(initial = emptyList()).value
    val currentOdometer = v?.let { currentOdometer(it, fuels, expenses) }
    val typeNames = vm.recordTypes().collectAsState(initial = emptyList()).value.associate { it.id to context.recordTypeName(it) }
    var filter by remember { mutableStateOf<ReminderState?>(null) }
    val statuses = rs.map { it to DueCalculator.evaluate(it, currentOdometer, LocalDate.now()) }
    val filtered = if (filter == null) statuses else statuses.filter { it.second.state == filter }
    ScreenHeader(stringResource(R.string.title_reminders), modifier, actions = {
        TextButton(onClick = { form = true }) { Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.cd_add_reminder)); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.action_add)) }
    }) {
        LazyColumn(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notificationsGranted) {
                item {
                    Card(
                        Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    ) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(stringResource(R.string.reminder_enable_notifications), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                            TextButton(onClick = { notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS) }) { Text(stringResource(R.string.action_enable)) }
                        }
                    }
                }
            }
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(filter == null, { filter = null }, label = { Text(stringResource(R.string.filter_with_count, stringResource(R.string.filter_all), rs.size)) })
                    listOf(ReminderState.OVERDUE, ReminderState.DUE_SOON, ReminderState.OK, ReminderState.INACTIVE).forEach { st ->
                        FilterChip(filter == st, { filter = st }, label = { Text(stringResource(R.string.filter_with_count, reminderStateLabel(st), statuses.count { it.second.state == st })) })
                    }
                }
            }
            item { Text(stringResource(R.string.hint_whichever_first), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            if (filtered.isEmpty()) item { EmptyState(stringResource(R.string.empty_no_reminders), stringResource(R.string.empty_no_reminders_text), stringResource(R.string.action_add_reminder)) { form = true } }
            if (v != null) items(filtered, key = { it.first.id }) { (r, s) -> ReminderCard(r, s, typeNames[r.typeId] ?: stringResource(R.string.record_type_fallback), v, currentOdometer, vm, { editing = r }) }
        }
    }
}

@Composable
private fun ReminderForm(v: Vehicle, vm: AppViewModel, save: (Reminder) -> Unit, cancel: () -> Unit, modifier: Modifier, initial: Reminder? = null) {
    val context = LocalContext.current
    val locale = Locale.getDefault()
    val types = vm.recordTypes().collectAsState(initial = emptyList()).value.filter { it.category == RecordCategory.SERVICE }
    var type by remember(initial?.id) { mutableStateOf(initial?.typeId ?: 0) }
    var typeInitialized by remember(initial?.id) { mutableStateOf(false) }
    var months by remember(initial) { mutableStateOf(initial?.intervalMonths?.toString() ?: "") }
    var distance by remember(initial, v.distanceUnit) { mutableStateOf(initial?.intervalDistance?.let { VehicleValueFormatter.formatDistance(it, v.distanceUnit, locale) } ?: "") }
    var active by remember(initial) { mutableStateOf(initial?.active ?: true) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(types, initial?.id) {
        if (!typeInitialized && types.isNotEmpty()) {
            type = initial?.typeId?.takeIf { id -> types.any { it.id == id } } ?: types.first().id
            typeInitialized = true
        }
    }
    val dirty = type != (initial?.typeId ?: 0) || months != (initial?.intervalMonths?.toString() ?: "") || distance != (initial?.intervalDistance?.let { VehicleValueFormatter.formatDistance(it, v.distanceUnit, locale) } ?: "") || active != (initial?.active ?: true)
    val requestCancel = rememberDiscardRequest(dirty, cancel)

    ScreenHeader(stringResource(if (initial == null) R.string.title_add_reminder else R.string.title_edit_reminder), modifier) {
        LazyColumn(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item { Text(stringResource(R.string.label_service_type), style = MaterialTheme.typography.titleSmall) }
            item { RecordTypeDropdown(types, type) { type = it } }
            item { TextField(months, { months = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.label_interval_months)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true) }
            item { TextField(distance, { distance = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.label_interval_distance, distanceSymbol(v.distanceUnit))) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true) }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = active, onCheckedChange = { active = it })
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.label_active_reminder))
                }
            }
            error?.let { item { Text(it, color = MaterialTheme.colorScheme.error) } }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = requestCancel, Modifier.weight(1f)) { Text(stringResource(R.string.action_cancel)) }
                    Button(onClick = {
                        val m = months.toIntOrNull()
                        val d = distance.takeIf { it.isNotBlank() }?.let { VehicleValueFormatter.parseDistance(it, v.distanceUnit, locale) }
                        val candidate = Reminder(id = initial?.id ?: 0, vehicleId = v.id, typeId = type, intervalDistance = d, intervalMonths = m, anchorDate = initial?.anchorDate, anchorOdometer = initial?.anchorOdometer, active = active)
                        when (val validation = Validators.reminder(candidate)) {
                            is ValidationResult.Error -> error = context.validationMessage(validation)
                            else -> if (type == 0L) error = context.getString(R.string.err_choose_service_type) else save(candidate)
                        }
                    }, Modifier.weight(1f)) { Text(stringResource(R.string.action_save)) }
                }
            }
        }
    }
}

@Composable
private fun ReminderCard(r: Reminder, s: ReminderStatus, name: String, v: Vehicle, currentOdometer: Metres?, vm: AppViewModel, onEdit: () -> Unit) {
    val overdue = s.state == ReminderState.OVERDUE
    val dueSoon = s.state == ReminderState.DUE_SOON
    val accent = when { overdue -> MaterialTheme.colorScheme.error; dueSoon -> MaterialTheme.colorScheme.tertiary; else -> MaterialTheme.colorScheme.primary }
    val locale = Locale.getDefault()
    val intervalParts = buildList {
        r.intervalDistance?.let { add("${VehicleValueFormatter.formatDistance(it, v.distanceUnit, locale)} ${distanceSymbol(v.distanceUnit)}") }
        r.intervalMonths?.let { add(stringResource(R.string.interval_months_short, it)) }
    }
    val intervalText = if (intervalParts.isEmpty()) stringResource(R.string.interval_none) else stringResource(R.string.interval_every, intervalParts.joinToString(" ${stringResource(R.string.word_or)} "))
    val remainingDays = s.remainingDays
    val remainingDistance = s.remainingDistance
    val nextDueDate = s.nextDueDate
    val nextDueOdometer = s.nextDueOdometer
    val intervalDistance = r.intervalDistance
    val remaining = when {
        remainingDays != null && remainingDays < 0 -> pluralStringResource(R.plurals.days_past_due, (-remainingDays).toInt(), (-remainingDays).toInt())
        remainingDistance != null && remainingDistance.value < 0 -> stringResource(R.string.distance_past_due, VehicleValueFormatter.formatDistance(Metres(-remainingDistance.value), v.distanceUnit, locale), distanceSymbol(v.distanceUnit))
        remainingDays != null -> pluralStringResource(R.plurals.days_left, remainingDays.toInt(), remainingDays.toInt())
        remainingDistance != null -> stringResource(R.string.distance_left, VehicleValueFormatter.formatDistance(remainingDistance, v.distanceUnit, locale), distanceSymbol(v.distanceUnit))
        else -> null
    }
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(if (overdue) 2.dp else 1.dp, if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                StatusPill(reminderStateLabel(s.state), if (overdue) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer, if (overdue) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Text(intervalText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (nextDueDate != null) Text(stringResource(R.string.reminder_due_date, nextDueDate), style = MaterialTheme.typography.bodySmall, color = accent)
            if (nextDueOdometer != null) Text(stringResource(R.string.reminder_due_at, VehicleValueFormatter.formatDistance(nextDueOdometer, v.distanceUnit, locale), distanceSymbol(v.distanceUnit)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            remaining?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = accent, fontWeight = FontWeight.SemiBold) }
            if (dueSoon && remainingDistance != null && intervalDistance != null) {
                val progress = (remainingDistance.value.toFloat() / intervalDistance.value.toFloat()).coerceIn(0f, 1f)
                LinearProgressIndicator(progress = { progress }, Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.tertiary, trackColor = MaterialTheme.colorScheme.surfaceVariant)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onEdit) { Icon(Icons.Outlined.Edit, contentDescription = stringResource(R.string.cd_edit), Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.action_edit)) }
                TextButton(onClick = { vm.saveReminder(r.copy(anchorDate = LocalDate.now(), anchorOdometer = currentOdometer)) }, enabled = currentOdometer != null) { Icon(Icons.Outlined.Refresh, contentDescription = null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.action_reset)) }
                IconButton(onClick = { vm.saveReminder(r.copy(active = !r.active)) }) { Icon(Icons.Outlined.PowerSettingsNew, contentDescription = if (r.active) stringResource(R.string.cd_deactivate) else stringResource(R.string.cd_activate), tint = if (r.active) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary) }
            }
        }
    }
}

// ---------- Settings / Stats / Portability ----------

@Composable
private fun SettingsScreen(state: ShellState, vm: AppViewModel, modifier: Modifier, onVehicles: () -> Unit, onData: () -> Unit, onTypes: () -> Unit, onConverter: () -> Unit) {
    val themeMode by vm.themeMode.collectAsState()
    ScreenHeader(stringResource(R.string.title_settings), modifier) {
        LazyColumn(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { SettingsRow(stringResource(R.string.settings_active_vehicle), state.vehicles.firstOrNull { it.id == state.activeVehicleId }?.currency ?: stringResource(R.string.no_vehicle)) }
            item { SettingsRow(stringResource(R.string.settings_vehicles), stringResource(R.string.settings_vehicles_detail), onVehicles) }
            item { SettingsRow(stringResource(R.string.settings_converter), stringResource(R.string.settings_converter_detail), onConverter) }
            item {
                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(stringResource(R.string.settings_appearance), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(stringResource(R.string.settings_appearance_detail), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ThemeMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = themeMode == mode,
                                    onClick = { vm.setThemeMode(mode) },
                                    label = { Text(themeModeLabel(mode)) },
                                )
                            }
                        }
                    }
                }
            }
            item { SettingsRow(stringResource(R.string.settings_record_types), stringResource(R.string.settings_record_types_detail), onTypes) }
            item { SettingsRow(stringResource(R.string.settings_backup), stringResource(R.string.settings_backup_detail), onData) }
            item { SettingsRow(stringResource(R.string.settings_privacy), stringResource(R.string.settings_privacy_detail)) }
        }
    }
}

@Composable
private fun RecordTypesScreen(vm: AppViewModel, modifier: Modifier) {
    val context = LocalContext.current
    val types = vm.recordTypes().collectAsState(initial = emptyList()).value
    var adding by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(RecordCategory.SERVICE) }
    ScreenHeader(stringResource(R.string.title_record_types), modifier, actions = {
        TextButton(onClick = { adding = true }) { Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.cd_add_type)); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.action_add)) }
    }) {
        LazyColumn(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (adding) {
                item {
                    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            TextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.label_type_name)) }, singleLine = true)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                RecordCategory.entries.forEach { c -> FilterChip(category == c, { category = c }, leadingIcon = { Icon(categoryIcon(c), null, Modifier.size(16.dp)) }, label = { Text(categoryLabel(c)) }) }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(onClick = { adding = false; name = "" }, Modifier.weight(1f)) { Text(stringResource(R.string.action_cancel)) }
                                Button(onClick = { if (name.isNotBlank()) { vm.saveRecordType(RecordType(category = category, name = name.trim(), isDefault = false)); adding = false; name = "" } }, Modifier.weight(1f), enabled = name.isNotBlank()) { Text(stringResource(R.string.action_save)) }
                            }
                        }
                    }
                }
            }
            RecordCategory.entries.forEach { c ->
                val inCategory = types.filter { it.category == c }
                if (inCategory.isNotEmpty()) {
                    item { Text(categoryLabel(c), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
                    items(inCategory, key = { it.id }) { t -> Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) { Text(context.recordTypeName(t), Modifier.padding(14.dp)) } }
                }
            }
        }
    }
}

@Composable
private fun StatisticsScreen(state: ShellState, vm: AppViewModel, modifier: Modifier) {
    val context = LocalContext.current
    val v = state.vehicles.firstOrNull { it.id == state.activeVehicleId }
    val entries = if (v == null) emptyList() else vm.fuelEntries(v.id).collectAsState(initial = emptyList()).value
    val expenses = if (v == null) emptyList() else vm.expenseRecords(v.id).collectAsState(initial = emptyList()).value
    var period by remember { mutableIntStateOf(1) }
    val months = listOf(3, 6, 12, 24)
    val monthCount = months[period]
    val firstMonth = YearMonth.now().minusMonths(monthCount.toLong() - 1)
    val daysInPeriod = ChronoUnit.DAYS.between(firstMonth.atDay(1), YearMonth.now().atEndOfMonth()) + 1
    val filteredEntries = entries.filter { YearMonth.from(it.date) >= firstMonth }
    val filteredExpenses = expenses.filter { YearMonth.from(it.date) >= firstMonth }
    val result = FuelStats.of(filteredEntries, Clock.systemUTC(), firstMonth, YearMonth.now())
    val stats = result as? FuelStatsResult.Stats

    val currency = v?.currency ?: "USD"
    val fuelCostMinor = stats?.totalCost?.minor ?: 0L
    val expenseLineItems = filteredExpenses.flatMap { it.lineItems }
    val expenseCostMinor = expenseLineItems.sumOf { it.cost.minor }

    val odoReadings = (filteredEntries.map { it.odometer.value } + filteredExpenses.map { it.odometer.value })
    val kmDriven = if (odoReadings.size >= 2) (odoReadings.maxOrNull()!! - odoReadings.minOrNull()!!) / 1000.0 else 0.0

    val totalCostMinor = fuelCostMinor + expenseCostMinor
    fun byDay(minor: Long): String = if (daysInPeriod > 0) context.getString(R.string.per_day_format, "${currency} ${formatMoney((minor / daysInPeriod).toLong().coerceAtLeast(0), currency)}") else "—"
    fun byKm(minor: Long): String = if (kmDriven > 0) context.getString(R.string.per_km_format, "${currency} ${formatMoney((minor / kmDriven).toLong().coerceAtLeast(0), currency)}") else "—"

    val expenseByCategory = filteredExpenses.groupBy { it.category }
        .mapValues { (_, recs) -> recs.flatMap { it.lineItems }.sumOf { it.cost.minor } }

    ScreenHeader(if (v == null) stringResource(R.string.title_statistics) else stringResource(R.string.title_vehicle_statistics, v.name), modifier) {
        LazyColumn(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(R.string.stats_period_3m, R.string.stats_period_6m, R.string.stats_period_1y, R.string.stats_period_2y).forEachIndexed { i, label -> FilterChip(period == i, { period = i }, label = { Text(stringResource(label)) }) }
                }
            }

            item { SectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.stats_total_cost), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("${currency} ${formatMoney(totalCostMinor, currency)}", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.stats_fuel_plus_expenses), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(stringResource(R.string.stats_by_day, byDay(totalCostMinor)), style = MaterialTheme.typography.bodySmall)
                    Text(stringResource(R.string.stats_by_km, byKm(totalCostMinor)), style = MaterialTheme.typography.bodySmall)
                }
            } }

            item { SectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.stats_refueling), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.stats_cost, "${currency} ${formatMoney(fuelCostMinor, currency)}"), style = MaterialTheme.typography.bodyMedium)
                    Text(stringResource(R.string.stats_by_day_by_km, byDay(fuelCostMinor), byKm(fuelCostMinor)), style = MaterialTheme.typography.bodySmall)
                    stats?.totalVolume?.let { Text(stringResource(R.string.stats_volume, VehicleValueFormatter.formatDecimal(java.math.BigDecimal.valueOf(it.value.toDouble() / 1000.0), Locale.getDefault(), 3)), style = MaterialTheme.typography.bodyMedium) }
                    if (!filteredEntries.isEmpty()) {
                        val avgFill = (filteredEntries.sumOf { it.volume?.value ?: 0L }.toDouble() / 1000.0) / filteredEntries.size
                        Text(stringResource(R.string.stats_avg_fill, "%.2f".format(avgFill)), style = MaterialTheme.typography.bodySmall)
                    }
                    stats?.averageMlPer100Km?.let { Text(stringResource(R.string.stats_efficiency, VehicleValueFormatter.formatDecimal(Economy.kmPerLitre(it, 2), Locale.getDefault(), 2, 2)), style = MaterialTheme.typography.bodyMedium) }
                }
            } }

            item { SectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.stats_expenses), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.stats_cost, "${currency} ${formatMoney(expenseCostMinor, currency)}"), style = MaterialTheme.typography.bodyMedium)
                    Text(stringResource(R.string.stats_by_day_by_km, byDay(expenseCostMinor), byKm(expenseCostMinor)), style = MaterialTheme.typography.bodySmall)
                    HorizontalDivider(Modifier.padding(vertical = 4.dp))
                    listOf(RecordCategory.SERVICE, RecordCategory.REPAIR, RecordCategory.UPGRADE, RecordCategory.OTHER).forEach { cat ->
                        val minor = expenseByCategory[cat] ?: 0L
                        if (minor > 0L) {
                            Text(categoryLabel(cat), style = MaterialTheme.typography.titleSmall)
                            Text(stringResource(R.string.stats_breakdown_line, "${currency} ${formatMoney(minor, currency)}", byDay(minor), byKm(minor)), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            } }
        }
    }
}

@Composable
private fun PortabilityScreen(vm: AppViewModel, modifier: Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by vm.state.collectAsState()
    val activeCurrency = state.vehicles.firstOrNull { it.id == state.activeVehicleId }?.currency ?: "USD"
    val noOperation = stringResource(R.string.msg_no_operation)
    var message by remember { mutableStateOf(noOperation) }
    var preview by remember { mutableStateOf<ImportResult?>(null) }
    var currency by remember { mutableStateOf(activeCurrency) }

    val json = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch { context.contentResolver.openOutputStream(uri)?.use { it.write(vm.backupJson().toByteArray()) }; message = context.getString(R.string.msg_json_backup_created) }
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.readText()
            message = if (text == null) context.getString(R.string.msg_could_not_read_backup) else if (vm.restoreJson(text).isSuccess) context.getString(R.string.msg_backup_restored) else context.getString(R.string.msg_backup_restore_failed)
        }
    }
    val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) scope.launch { context.contentResolver.openOutputStream(uri)?.use { it.write(vm.exportFuelCsv().toByteArray()) }; message = context.getString(R.string.msg_fuel_csv_exported) }
    }
    val expensesCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) scope.launch { context.contentResolver.openOutputStream(uri)?.use { it.write(vm.exportExpenseCsv().toByteArray()) }; message = context.getString(R.string.msg_expense_csv_exported) }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.readText()
            if (text == null) message = context.getString(R.string.msg_could_not_read_file)
            else {
                val raw = if (text.contains("#Refueling")) vm.importDrivvo(text) else vm.importFuelio(text)
                currency = activeCurrency
                preview = raw.copy(domain = raw.domain.withCurrency(activeCurrency))
                message = context.getString(R.string.msg_review_import)
            }
        }
    }

    ScreenHeader(stringResource(R.string.title_portability), modifier, eyebrow = stringResource(R.string.eyebrow_offline_data)) {
        LazyColumn(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { Text(stringResource(R.string.portability_intro), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            item { Button(onClick = { json.launch("openodo-backup.json") }, Modifier.fillMaxWidth()) { Icon(Icons.Outlined.Save, contentDescription = null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.action_create_json_backup)) } }
            item { OutlinedButton(onClick = { restore.launch(arrayOf("application/json", "text/json")) }, Modifier.fillMaxWidth()) { Icon(Icons.Outlined.Upload, contentDescription = null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.action_restore_json_backup)) } }
            item { OutlinedButton(onClick = { csv.launch("openodo-fuel.csv") }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.action_export_fuel_csv)) } }
            item { OutlinedButton(onClick = { expensesCsv.launch("openodo-expenses.csv") }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.action_export_expense_csv)) } }
            item { OutlinedButton(onClick = { importer.launch(arrayOf("text/csv", "text/plain", "text/comma-separated-values")) }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.action_import_csv)) } }
            preview?.let { p ->
                item {
                    val warnings = p.report.count { it.level.toString().contains("WARN") }
                    val skipped = p.report.count { it.level.toString().contains("SKIP") }
                    ChartCard(
                        stringResource(R.string.import_preview_title),
                        stringResource(
                            R.string.import_summary,
                            pluralStringResource(R.plurals.import_fuel_count, p.domain.fuelEntries.size, p.domain.fuelEntries.size),
                            pluralStringResource(R.plurals.import_expense_count, p.domain.expenseRecords.size, p.domain.expenseRecords.size),
                            pluralStringResource(R.plurals.import_warning_count, warnings, warnings),
                            pluralStringResource(R.plurals.import_skipped_count, skipped, skipped),
                        ),
                    )
                }
                item {
                    CurrencyField(currency) { normalized ->
                        currency = normalized
                        preview = p.copy(domain = p.domain.withCurrency(normalized))
                    }
                }
                if (p.domain.recordTypes.isNotEmpty()) {
                    item {
                        Text(stringResource(R.string.import_type_wiring_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(stringResource(R.string.import_type_wiring_text), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    items(p.domain.recordTypes, key = { "import-type-${it.id}" }) { type ->
                        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(context.recordTypeName(type), fontWeight = FontWeight.SemiBold)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    RecordCategory.entries.forEach { category ->
                                        FilterChip(
                                            selected = type.category == category,
                                            onClick = {
                                                preview = p.copy(
                                                    domain = p.domain.copy(
                                                        recordTypes = p.domain.recordTypes.map { candidate ->
                                                            if (candidate.id == type.id) candidate.copy(category = category) else candidate
                                                        },
                                                    ),
                                                )
                                            },
                                            label = { Text(categoryLabel(category)) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                if (p.report.isNotEmpty()) item { ChartCard(stringResource(R.string.report_details_title), p.report.take(8).joinToString("\n") { context.getString(R.string.report_row, it.row, it.code) }) }
                item { Button(onClick = { vm.applyImport(p); preview = null; message = context.getString(R.string.msg_import_applied) }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.action_apply_import)) } }
            }
            item { Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
        }
    }
}

@Composable
private fun distanceLabel(u: DistanceUnit): String = stringResource(
    when (u) {
        DistanceUnit.METRES -> R.string.unit_metres
        DistanceUnit.KILOMETRES -> R.string.unit_kilometres
        DistanceUnit.MILES -> R.string.unit_miles
    },
)

@Composable
private fun fuelTypeLabel(t: FuelType): String = stringResource(
    when (t) {
        FuelType.FUEL -> R.string.fuel_type_fuel
        FuelType.ELECTRIC -> R.string.fuel_type_electric
        FuelType.HYBRID -> R.string.fuel_type_hybrid
    },
)

// ---------- Converter ----------

private val COMMON_CURRENCIES = listOf(
    "PLN", "EUR", "USD", "GBP", "CHF", "CZK", "SEK", "NOK", "DKK", "HUF", "UAH", "CAD", "AUD", "JPY",
)

/** Editable ISO code with a dropdown of common currencies, including PLN. */
@Composable
private fun CurrencyField(currency: String, modifier: Modifier = Modifier, onCurrency: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        TextField(
            currency,
            { onCurrency(it.uppercase().take(3)) },
            Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.label_currency_iso)) },
            singleLine = true,
            trailingIcon = {
                IconButton(onClick = { expanded = true }) {
                    Icon(Icons.Filled.ArrowDropDown, contentDescription = stringResource(R.string.cd_choose_currency))
                }
            },
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            COMMON_CURRENCIES.forEach { code ->
                DropdownMenuItem(text = { Text(code) }, onClick = { onCurrency(code); expanded = false })
            }
        }
    }
}

@Composable
private fun ConverterScreen(modifier: Modifier) {
    val locale = Locale.getDefault()
    ScreenHeader(stringResource(R.string.title_converter), modifier) {
        LazyColumn(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { EconomyConverter(locale) }
            item { VolumeConverter(locale) }
            item { DistanceConverter(locale) }
        }
    }
}

@Composable
private fun ConverterValue(value: String, onValue: (String) -> Unit) {
    TextField(
        value,
        onValue,
        Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.conv_input)) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
    )
}

@Composable
private fun ConverterResult(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ConverterInvalid() {
    Text(
        stringResource(R.string.conv_invalid),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
    )
}

@Composable
private fun EconomyConverter(locale: Locale) {
    var input by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf(FuelEconomyUnit.LITRES_PER_100_KM) }
    SectionCard {
        Text(stringResource(R.string.conv_economy), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FuelEconomyUnit.entries.forEach { option ->
                FilterChip(unit == option, { unit = option }, label = { Text(economyUnitLabel(option)) })
            }
        }
        ConverterValue(input) { input = it }
        val parsed = VehicleValueFormatter.parseDecimal(input, locale)
        if (input.isNotBlank() && (parsed == null || parsed.signum() <= 0)) {
            ConverterInvalid()
        } else if (parsed != null) {
            FuelEconomyUnit.entries.forEach { target ->
                val converted = FuelEconomyConversion.convert(parsed, unit, target, 3)
                if (converted != null) {
                    ConverterResult(economyUnitLabel(target), VehicleValueFormatter.formatDecimal(converted, locale, 3))
                }
            }
        }
    }
}

@Composable
private fun VolumeConverter(locale: Locale) {
    var input by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf(VolumeUnit.LITRES) }
    SectionCard {
        Text(stringResource(R.string.conv_volume), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            VolumeUnit.entries.forEach { option ->
                FilterChip(unit == option, { unit = option }, label = { Text(volumeLabel(option)) })
            }
        }
        ConverterValue(input) { input = it }
        val parsed = VehicleValueFormatter.parseDecimal(input, locale)
        if (input.isNotBlank() && (parsed == null || parsed.signum() <= 0)) {
            ConverterInvalid()
        } else if (parsed != null) {
            val millilitres = Millilitres.of(parsed, unit)
            VolumeUnit.entries.forEach { target ->
                ConverterResult(volumeLabel(target), VehicleValueFormatter.formatDecimal(millilitres.to(target), locale, 3))
            }
        }
    }
}

@Composable
private fun DistanceConverter(locale: Locale) {
    var input by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf(DistanceUnit.KILOMETRES) }
    SectionCard {
        Text(stringResource(R.string.conv_distance), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            DistanceUnit.entries.forEach { option ->
                FilterChip(unit == option, { unit = option }, label = { Text(distanceLabel(option)) })
            }
        }
        ConverterValue(input) { input = it }
        val parsed = VehicleValueFormatter.parseDecimal(input, locale)
        if (input.isNotBlank() && (parsed == null || parsed.signum() <= 0)) {
            ConverterInvalid()
        } else if (parsed != null) {
            val metres = when (unit) {
                DistanceUnit.METRES -> Metres(parsed.setScale(0, java.math.RoundingMode.HALF_EVEN).toLong())
                DistanceUnit.KILOMETRES -> Metres.kilometres(parsed)
                DistanceUnit.MILES -> Metres.miles(parsed)
            }
            DistanceUnit.entries.forEach { target ->
                ConverterResult(distanceLabel(target), VehicleValueFormatter.formatDecimal(metres.to(target), locale, 3))
            }
        }
    }
}

@Composable
private fun economyUnitLabel(unit: FuelEconomyUnit): String = stringResource(
    when (unit) {
        FuelEconomyUnit.LITRES_PER_100_KM -> R.string.unit_l_per_100km
        FuelEconomyUnit.KM_PER_LITRE -> R.string.unit_km_per_l
        FuelEconomyUnit.MPG_US -> R.string.unit_mpg_us
        FuelEconomyUnit.MPG_UK -> R.string.unit_mpg_uk
    },
)

private fun distanceSymbol(u: DistanceUnit) = when (u) {
    DistanceUnit.METRES -> "m"
    DistanceUnit.KILOMETRES -> "km"
    DistanceUnit.MILES -> "mi"
}

private fun volumeSymbol(u: VolumeUnit) = when (u) {
    VolumeUnit.MILLILITRES -> "mL"
    VolumeUnit.LITRES -> "L"
    VolumeUnit.US_GALLONS -> "gal"
    VolumeUnit.UK_GALLONS -> "gal"
}

private fun energySymbol(u: EnergyUnit) = when (u) {
    EnergyUnit.WATT_HOURS -> "Wh"
    EnergyUnit.KILOWATT_HOURS -> "kWh"
}

@Composable
private fun volumeLabel(u: VolumeUnit): String = stringResource(
    when (u) {
        VolumeUnit.MILLILITRES -> R.string.unit_millilitres
        VolumeUnit.LITRES -> R.string.unit_litres
        VolumeUnit.US_GALLONS -> R.string.unit_us_gallons
        VolumeUnit.UK_GALLONS -> R.string.unit_uk_gallons
    },
)

@Composable
private fun energyLabel(u: EnergyUnit): String = stringResource(
    when (u) {
        EnergyUnit.WATT_HOURS -> R.string.unit_watt_hours
        EnergyUnit.KILOWATT_HOURS -> R.string.unit_kilowatt_hours
    },
)

@Composable
private fun categoryLabel(c: RecordCategory): String = stringResource(
    when (c) {
        RecordCategory.SERVICE -> R.string.category_service
        RecordCategory.REPAIR -> R.string.category_repair
        RecordCategory.UPGRADE -> R.string.category_upgrade
        RecordCategory.OTHER -> R.string.category_other
    },
)

@Composable
private fun reminderStateLabel(state: ReminderState): String = stringResource(
    when (state) {
        ReminderState.OK -> R.string.status_ok
        ReminderState.DUE_SOON -> R.string.status_due_soon
        ReminderState.OVERDUE -> R.string.status_overdue
        ReminderState.INACTIVE -> R.string.status_inactive
        ReminderState.UNANCHORED -> R.string.status_unanchored
    },
)

@Composable
private fun themeModeLabel(mode: ThemeMode): String = stringResource(
    when (mode) {
        ThemeMode.SYSTEM -> R.string.theme_system
        ThemeMode.LIGHT -> R.string.theme_light
        ThemeMode.DARK -> R.string.theme_dark
    },
)

/** Default fuel labels ("Fuel" / "Charging") are stored under English keys; only the display changes. */
@Composable
private fun fuelLabelText(label: String): String = when (label) {
    "Fuel" -> stringResource(R.string.fuel_default_label)
    "Charging" -> stringResource(R.string.charging_default_label)
    else -> label
}

private fun categoryIcon(c: RecordCategory): ImageVector = when (c) {
    RecordCategory.SERVICE -> Icons.Outlined.Build
    RecordCategory.REPAIR -> Icons.Outlined.Handyman
    RecordCategory.UPGRADE -> Icons.Outlined.AutoAwesome
    RecordCategory.OTHER -> Icons.Outlined.MoreHoriz
}

private fun formatMoney(minor: Long, currency: String): String {
    val digits = CurrencyMinorDigits.of(currency)
    val value = java.math.BigDecimal(minor).movePointLeft(digits).setScale(digits)
    return VehicleValueFormatter.formatDecimal(value, Locale.getDefault(), digits, digits)
}
