package com.vardheon.renewwise

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.UUID

private val dateFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("dd-MM-uuuu")

class MainActivity : ComponentActivity() {
    private lateinit var store: Store
    private lateinit var billing: ProBilling
    private val isPro = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)
        isPro.value = store.isPro
        billing = ProBilling(this, store) { isPro.value = it }
        billing.connect()
        Reminders.schedule(this)
        setContent {
            MaterialTheme {
                AppRoot(store, billing, isPro.value)
            }
        }
    }
}

@Composable
fun AppRoot(store: Store, billing: ProBilling, pro: Boolean) {
    val context = LocalContext.current
    var vehicles by remember { mutableStateOf(store.loadVehicles()) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var showAddVehicle by remember { mutableStateOf(false) }
    var showAddDoc by remember { mutableStateOf(false) }
    var showPaywall by remember { mutableStateOf(false) }
    val today = LocalDate.now()

    fun save(list: List<Vehicle>) {
        vehicles = list
        store.saveVehicles(list)
    }

    // Android 13+ needs permission to show reminder notifications.
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val selected = vehicles.firstOrNull { it.id == selectedId }
    if (selected == null) {
        HomeScreen(
            vehicles = vehicles,
            today = today,
            pro = pro,
            onOpen = { selectedId = it },
            onAdd = {
                if (!pro && vehicles.size >= FREE_VEHICLE_LIMIT) showPaywall = true else showAddVehicle = true
            },
        )
    } else {
        VehicleScreen(
            vehicle = selected,
            today = today,
            onBack = { selectedId = null },
            onAddDoc = { showAddDoc = true },
            onDeleteDoc = { docId ->
                save(vehicles.map { v ->
                    if (v.id == selected.id) v.copy(docs = v.docs.filter { it.id != docId }) else v
                })
            },
            onDeleteVehicle = {
                save(vehicles.filter { it.id != selected.id })
                selectedId = null
            },
        )
    }

    if (showAddVehicle) {
        AddVehicleDialog(
            onDismiss = { showAddVehicle = false },
            onSave = { name, reg ->
                save(vehicles + Vehicle(UUID.randomUUID().toString(), name, reg, emptyList()))
                showAddVehicle = false
            },
        )
    }
    if (showAddDoc && selected != null) {
        AddDocDialog(
            onDismiss = { showAddDoc = false },
            onSave = { type, expiry ->
                save(vehicles.map { v ->
                    if (v.id == selected.id) v.copy(docs = v.docs + Doc(UUID.randomUUID().toString(), type, expiry)) else v
                })
                showAddDoc = false
            },
        )
    }
    if (showPaywall) {
        PaywallDialog(
            price = billing.priceText,
            onDismiss = { showPaywall = false },
            onSubscribe = {
                (context as? Activity)?.let { billing.buy(it) }
                showPaywall = false
            },
        )
    }
}

@Composable
fun HomeScreen(
    vehicles: List<Vehicle>,
    today: LocalDate,
    pro: Boolean,
    onOpen: (String) -> Unit,
    onAdd: () -> Unit,
) {
    Scaffold(
        floatingActionButton = {
            FloatingActionButton(onClick = onAdd) { Text("+ Vehicle") }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text("RenewWise", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text(
                    if (pro) "Pro: unlimited vehicles" else "Free plan: up to $FREE_VEHICLE_LIMIT vehicles",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(8.dp))
            }
            if (vehicles.isEmpty()) {
                item {
                    Text("Add a vehicle to track insurance, PUC and other renewal dates in one place.")
                }
            }
            items(vehicles, key = { it.id }) { v ->
                VehicleCard(v, today, onClick = { onOpen(v.id) })
            }
        }
    }
}

@Composable
fun VehicleCard(v: Vehicle, today: LocalDate, onClick: () -> Unit) {
    val worst = v.worstStatus(today)
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Column(Modifier.padding(16.dp)) {
            Text(v.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(v.regNumber, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(6.dp))
            val message = when (worst) {
                null -> "No documents yet"
                Status.EXPIRED -> "A document has expired"
                Status.DUE_SOON -> "A renewal is due soon"
                Status.OK -> "All documents are valid"
            }
            Text(message, color = statusColor(worst))
        }
    }
}

@Composable
fun VehicleScreen(
    vehicle: Vehicle,
    today: LocalDate,
    onBack: () -> Unit,
    onAddDoc: () -> Unit,
    onDeleteDoc: (String) -> Unit,
    onDeleteVehicle: () -> Unit,
) {
    var confirmDelete by remember { mutableStateOf(false) }
    Scaffold(
        floatingActionButton = {
            FloatingActionButton(onClick = onAddDoc) { Text("+ Document") }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                TextButton(onClick = onBack) { Text("< Back") }
                Text(vehicle.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(vehicle.regNumber, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
            }
            if (vehicle.docs.isEmpty()) {
                item { Text("No documents yet. Tap + Document to add one.") }
            }
            items(vehicle.docs.sortedBy { it.expiry }, key = { it.id }) { d ->
                DocRow(d, today, onDelete = { onDeleteDoc(d.id) })
            }
            item {
                Spacer(Modifier.height(24.dp))
                TextButton(onClick = { confirmDelete = true }) {
                    Text("Delete vehicle", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${vehicle.name}?") },
            text = { Text("This removes the vehicle and all its documents from this phone.") },
            confirmButton = { TextButton(onClick = onDeleteVehicle) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@Composable
fun DocRow(d: Doc, today: LocalDate, onDelete: () -> Unit) {
    val s = d.status(today)
    val left = d.daysLeft(today)
    val text = when (s) {
        Status.EXPIRED -> "Expired ${-left} day(s) ago"
        Status.DUE_SOON -> if (left == 0L) "Expires today" else "Due in $left day(s)"
        Status.OK -> "Valid till ${d.expiry.format(dateFormat)}"
    }
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(d.type.label, fontWeight = FontWeight.Bold)
                Text(text, color = statusColor(s))
                Text("Expiry: ${d.expiry.format(dateFormat)}", style = MaterialTheme.typography.bodySmall)
            }
            TextButton(onClick = onDelete) { Text("Delete") }
        }
    }
}

@Composable
fun statusColor(s: Status?): Color = when (s) {
    Status.EXPIRED -> MaterialTheme.colorScheme.error
    Status.DUE_SOON -> MaterialTheme.colorScheme.tertiary
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}

@Composable
fun AddVehicleDialog(onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var reg by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add vehicle") },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nickname (e.g. Swift)") },
                    singleLine = true,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = reg,
                    onValueChange = { reg = it.uppercase() },
                    label = { Text("Registration number") },
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { if (name.isNotBlank()) onSave(name.trim(), reg.trim()) }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun AddDocDialog(onDismiss: () -> Unit, onSave: (DocType, LocalDate) -> Unit) {
    var type by remember { mutableStateOf(DocType.INSURANCE) }
    var dateText by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add document") },
        text = {
            Column {
                DocType.entries.forEach { t ->
                    Row(
                        Modifier.fillMaxWidth().clickable { type = t }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = type == t, onClick = { type = t })
                        Text(t.label)
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = dateText,
                    onValueChange = { dateText = it; error = null },
                    label = { Text("Expiry date (DD-MM-YYYY)") },
                    singleLine = true,
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val parsed = runCatching { LocalDate.parse(dateText.trim(), dateFormat) }.getOrNull()
                if (parsed == null) error = "Use DD-MM-YYYY, for example 31-03-2027" else onSave(type, parsed)
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun PaywallDialog(price: String?, onDismiss: () -> Unit, onSubscribe: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Go unlimited") },
        text = {
            Text(
                "The free plan tracks $FREE_VEHICLE_LIMIT vehicles. Pro tracks unlimited vehicles" +
                    (price?.let { " for $it" } ?: "") + ". You can cancel anytime in Google Play."
            )
        },
        confirmButton = { TextButton(onClick = onSubscribe) { Text("Subscribe") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Not now") } },
    )
}
