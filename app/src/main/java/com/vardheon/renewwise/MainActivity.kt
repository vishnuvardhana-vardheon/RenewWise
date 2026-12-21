package com.vardheon.renewwise

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.UUID

private val headerGradient = Brush.verticalGradient(listOf(Brand.Blue, Brand.BlueDeep))
private val cardShape = RoundedCornerShape(20.dp)

class MainActivity : ComponentActivity() {
    private lateinit var store: Store

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Let the blue header run under the status bar; the header already pads itself by the status bar height.
        enableEdgeToEdge()
        store = Store(this)
        Reminders.schedule(this)
        setContent {
            RenewWiseTheme {
                AppRoot(store)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppRoot(store: Store) {
    val context = LocalContext.current
    var vehicles by remember { mutableStateOf(store.loadVehicles()) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var showAddVehicle by remember { mutableStateOf(false) }
    var editingVehicle by remember { mutableStateOf(false) }
    var showAddDoc by remember { mutableStateOf(false) }
    var editingDocId by remember { mutableStateOf<String?>(null) }
    var renewingDocId by remember { mutableStateOf<String?>(null) }
    var showBackup by remember { mutableStateOf(false) }
    var showReminderTime by remember { mutableStateOf(false) }
    var reminderHour by remember { mutableStateOf(store.loadReminderHour()) }
    var pendingImport by remember { mutableStateOf<List<Vehicle>?>(null) }
    val today = LocalDate.now()

    fun save(list: List<Vehicle>) {
        vehicles = list
        store.saveVehicles(list)
    }

    fun updateDoc(vehicleId: String, docId: String, change: (Doc) -> Doc) {
        save(vehicles.map { v ->
            if (v.id == vehicleId) v.copy(docs = v.docs.map { d -> if (d.id == docId) change(d) else d }) else v
        })
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            val written = runCatching {
                context.contentResolver.openOutputStream(uri)?.use {
                    it.write(Store.encodeBackup(vehicles).toByteArray(Charsets.UTF_8))
                    true
                } ?: false
            }.getOrDefault(false)
            toast(context, if (written) "Backup saved" else "Could not save the backup")
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val parsed = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { Store.decodeBackup(it.readText()) }
            }.getOrNull()
            if (parsed == null) toast(context, "That file is not a RenewWise backup") else pendingImport = parsed
        }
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
            onOpen = { selectedId = it },
            onAdd = { showAddVehicle = true },
            onBackup = { showBackup = true },
            reminderHour = reminderHour,
            onReminderTime = { showReminderTime = true },
        )
    } else {
        VehicleScreen(
            vehicle = selected,
            today = today,
            onBack = { selectedId = null },
            onEdit = { editingVehicle = true },
            onAddDoc = { showAddDoc = true },
            onEditDoc = { editingDocId = it },
            onRenewDoc = { renewingDocId = it },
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
        VehicleDialog(
            title = "Add vehicle",
            initialName = "",
            initialReg = "",
            vehicles = vehicles,
            editingId = null,
            onDismiss = { showAddVehicle = false },
            onSave = { name, reg ->
                save(vehicles + Vehicle(UUID.randomUUID().toString(), name, reg, emptyList()))
                showAddVehicle = false
            },
        )
    }
    if (editingVehicle && selected != null) {
        VehicleDialog(
            title = "Edit vehicle",
            initialName = selected.name,
            initialReg = selected.regNumber,
            vehicles = vehicles,
            editingId = selected.id,
            onDismiss = { editingVehicle = false },
            onSave = { name, reg ->
                save(vehicles.map { if (it.id == selected.id) it.copy(name = name, regNumber = reg) else it })
                editingVehicle = false
            },
        )
    }
    if (showAddDoc && selected != null) {
        DocDialog(
            title = "Add document",
            showFields = true,
            onDismiss = { showAddDoc = false },
            onSave = { type, number, expiry ->
                save(vehicles.map { v ->
                    if (v.id == selected.id) v.copy(docs = v.docs + Doc(UUID.randomUUID().toString(), type, expiry, number)) else v
                })
                showAddDoc = false
            },
        )
    }
    val editDoc = selected?.docs?.firstOrNull { it.id == editingDocId }
    if (selected != null && editDoc != null) {
        DocDialog(
            title = "Edit document",
            initialType = editDoc.type,
            initialNumber = editDoc.number,
            initialExpiry = editDoc.expiry,
            showFields = true,
            onDismiss = { editingDocId = null },
            onSave = { type, number, expiry ->
                updateDoc(selected.id, editDoc.id) { it.copy(type = type, number = number, expiry = expiry) }
                editingDocId = null
            },
        )
    }
    val renewDoc = selected?.docs?.firstOrNull { it.id == renewingDocId }
    if (selected != null && renewDoc != null) {
        // Suggest one year on from the later of today and the current expiry.
        val suggested = maxOf(renewDoc.expiry, today).plusYears(1)
        DocDialog(
            title = "Renew ${renewDoc.type.short}",
            initialExpiry = suggested,
            showFields = false,
            onDismiss = { renewingDocId = null },
            onSave = { _, _, expiry ->
                updateDoc(selected.id, renewDoc.id) { it.renewed(expiry, today) }
                renewingDocId = null
            },
        )
    }

    if (showReminderTime) {
        AlertDialog(
            onDismissRequest = { showReminderTime = false },
            title = { Text("Reminder time", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text("Reminders are checked once a day around this time. Android may run it a little later.")
                    Spacer(Modifier.height(8.dp))
                    REMINDER_HOURS.forEach { h ->
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                reminderHour = h
                                store.saveReminderHour(h)
                                Reminders.schedule(context, h)
                                showReminderTime = false
                                toast(context, "Reminders at ${hourLabel(h)}")
                            },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = h == reminderHour, onClick = null)
                            Spacer(Modifier.width(10.dp))
                            Text(hourLabel(h), modifier = Modifier.padding(vertical = 10.dp))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showReminderTime = false }) { Text("Close") } },
        )
    }
    if (showBackup) {
        AlertDialog(
            onDismissRequest = { showBackup = false },
            title = { Text("Backup", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Your data stays on this phone. Save a backup file to keep it safe or move it to a new phone. " +
                        "Restoring a backup replaces the vehicles on this phone.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showBackup = false
                    exportLauncher.launch("renewwise-backup-${today}.json")
                }) { Text("Save backup") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showBackup = false
                    importLauncher.launch(arrayOf("*/*"))
                }) { Text("Restore") }
            },
        )
    }
    pendingImport?.let { incoming ->
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            title = { Text("Restore this backup?", fontWeight = FontWeight.Bold) },
            text = {
                Text("This replaces the vehicles on this phone with the ${incoming.size} in the backup. This cannot be undone.")
            },
            confirmButton = {
                TextButton(onClick = {
                    save(incoming)
                    selectedId = null
                    pendingImport = null
                    toast(context, "Backup restored")
                }) { Text("Replace") }
            },
            dismissButton = { TextButton(onClick = { pendingImport = null }) { Text("Cancel") } },
        )
    }
}

private fun toast(context: Context, message: String) {
    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
}

// ---------- Home ----------

@Composable
fun HomeScreen(
    vehicles: List<Vehicle>,
    today: LocalDate,
    onOpen: (String) -> Unit,
    onAdd: () -> Unit,
    onBackup: () -> Unit,
    reminderHour: Int,
    onReminderTime: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val shown = remember(vehicles, query) { vehicles.search(query).sortedByUrgency() }
    val allDocs = vehicles.flatMap { it.docs }
    val expired = allDocs.count { it.status(today) == Status.EXPIRED }
    val soon = allDocs.count { it.status(today) == Status.DUE_SOON }
    val valid = allDocs.size - expired - soon
    val next = nextRenewal(vehicles, today)

    Scaffold(
        containerColor = Brand.Surface,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAdd,
                containerColor = Brand.Blue,
                contentColor = Color.White,
                icon = { Text("+", fontWeight = FontWeight.Bold, fontSize = 20.sp) },
                text = { Text("Add vehicle", fontWeight = FontWeight.SemiBold) },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                HomeHeader(vehicles.size, expired, soon, valid, onBackup, reminderHour, onReminderTime)
            }
            if (next != null) {
                item {
                    Box(Modifier.padding(horizontal = 16.dp)) {
                        NextRenewalCard(next, today, onClick = { onOpen(next.vehicle.id) })
                    }
                }
            }
            if (vehicles.size >= 3) {
                item {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        placeholder = { Text("Search by name or number") },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        shape = RoundedCornerShape(14.dp),
                    )
                }
            }
            if (vehicles.isEmpty()) {
                item { EmptyState(onAdd) }
            } else if (shown.isEmpty()) {
                item {
                    Text("No vehicle matches \"$query\"", modifier = Modifier.padding(horizontal = 20.dp), color = Color.Gray)
                }
            }
            items(shown, key = { it.id }) { v ->
                Box(Modifier.padding(horizontal = 16.dp)) {
                    VehicleCard(v, today, onClick = { onOpen(v.id) })
                }
            }
        }
    }
}

@Composable
fun HomeHeader(vehicles: Int, expired: Int, soon: Int, valid: Int, onBackup: () -> Unit, reminderHour: Int, onReminderTime: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
            .background(headerGradient)
            .statusBarsPadding()
            .padding(start = 20.dp, end = 8.dp, top = 16.dp, bottom = 24.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("RenewWise", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = Color.White)
                Text(
                    if (vehicles == 0) "Never miss a vehicle renewal again" else "$vehicles vehicle${if (vehicles == 1) "" else "s"} tracked",
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White.copy(alpha = 0.85f),
                )
            }
            TextButton(onClick = onBackup) {
                Text("Backup", color = Color.White, fontWeight = FontWeight.SemiBold)
            }
        }
        TextButton(onClick = onReminderTime, contentPadding = PaddingValues(0.dp)) {
            Text("Reminders at ${hourLabel(reminderHour)}  ›", color = Color.White.copy(alpha = 0.85f))
        }
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile("Expired", expired)
            StatTile("Due soon", soon)
            StatTile("Valid", valid)
        }
    }
}

@Composable
fun RowScope.StatTile(label: String, count: Int) {
    Column(
        Modifier
            .weight(1f)
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.16f))
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Text("$count", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Color.White)
        Text(label, style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.9f))
    }
}

@Composable
fun NextRenewalCard(up: Upcoming, today: LocalDate, onClick: () -> Unit) {
    val s = up.doc.status(today)
    ElevatedCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = cardShape,
        colors = CardDefaults.elevatedCardColors(containerColor = Color.White),
    ) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            Box(Modifier.width(6.dp).fillMaxHeight().background(s.color()))
            Column(Modifier.weight(1f).padding(18.dp)) {
                Text("Next renewal", style = MaterialTheme.typography.labelMedium, color = Brand.Muted)
                Spacer(Modifier.height(4.dp))
                Text(
                    "${up.doc.type.label} · ${up.vehicle.name}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    up.doc.statusSentence(today).replaceFirstChar { it.uppercase() },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = s.color(),
                )
            }
        }
    }
}

@Composable
fun EmptyState(onAdd: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(132.dp).clip(CircleShape).background(Brand.Blue),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_launcher_foreground),
                contentDescription = null,
                modifier = Modifier.size(112.dp),
            )
        }
        Spacer(Modifier.height(22.dp))
        Text(
            "Add your first vehicle",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Track insurance, PUC, fitness, permit and road tax in one place. RenewWise reminds you before each one expires.",
            style = MaterialTheme.typography.bodyMedium,
            color = Brand.Muted,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))
        Button(onClick = onAdd) { Text("Add vehicle") }
    }
}

@Composable
fun VehicleCard(v: Vehicle, today: LocalDate, onClick: () -> Unit) {
    val worst = v.worstStatus(today)
    val color = worst.color()
    val valid = v.docs.count { it.status(today) == Status.OK }
    val progress = if (v.docs.isEmpty()) 0f else valid.toFloat() / v.docs.size
    val summary = if (v.docs.isEmpty()) "Tap to add renewal dates" else "$valid of ${v.docs.size} documents valid"

    ElevatedCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = cardShape,
        colors = CardDefaults.elevatedCardColors(containerColor = Color.White),
    ) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            Box(Modifier.width(6.dp).fillMaxHeight().background(color))
            Column(Modifier.weight(1f).padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(v.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            v.regNumber.ifBlank { "No registration number" },
                            style = MaterialTheme.typography.bodySmall,
                            color = Brand.Muted,
                        )
                    }
                    StatusPill(worst.pillText(), color)
                }
                Spacer(Modifier.height(14.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                    color = color,
                    trackColor = color.copy(alpha = 0.15f),
                )
                Spacer(Modifier.height(8.dp))
                Text(summary, style = MaterialTheme.typography.bodySmall, color = Brand.Muted)
            }
        }
    }
}

// ---------- Vehicle ----------

@Composable
fun VehicleScreen(
    vehicle: Vehicle,
    today: LocalDate,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onAddDoc: () -> Unit,
    onEditDoc: (String) -> Unit,
    onRenewDoc: (String) -> Unit,
    onDeleteDoc: (String) -> Unit,
    onDeleteVehicle: () -> Unit,
) {
    var confirmDelete by remember { mutableStateOf(false) }
    val worst = vehicle.worstStatus(today)

    Scaffold(
        containerColor = Brand.Surface,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAddDoc,
                containerColor = Brand.Blue,
                contentColor = Color.White,
                icon = { Text("+", fontWeight = FontWeight.Bold, fontSize = 20.sp) },
                text = { Text("Add document", fontWeight = FontWeight.SemiBold) },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { VehicleHeader(vehicle, worst, onBack, onEdit) }
            if (vehicle.docs.isEmpty()) {
                item {
                    Text(
                        "No documents yet. Tap “Add document” to track your first renewal date.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Brand.Muted,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                    )
                }
            }
            items(vehicle.docs.sortedBy { it.expiry }, key = { it.id }) { d ->
                Box(Modifier.padding(horizontal = 16.dp)) {
                    DocCard(
                        d = d,
                        today = today,
                        onEdit = { onEditDoc(d.id) },
                        onRenew = { onRenewDoc(d.id) },
                        onDelete = { onDeleteDoc(d.id) },
                    )
                }
            }
            item {
                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                    TextButton(onClick = { confirmDelete = true }) {
                        Text("Delete vehicle", color = MaterialTheme.colorScheme.error)
                    }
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
fun VehicleHeader(vehicle: Vehicle, worst: Status?, onBack: () -> Unit, onEdit: () -> Unit) {
    val context = LocalContext.current
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
            .background(headerGradient)
            .statusBarsPadding()
            .padding(start = 8.dp, end = 8.dp, bottom = 24.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("← Back", color = Color.White) }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onEdit) { Text("Edit", color = Color.White, fontWeight = FontWeight.SemiBold) }
        }
        Column(Modifier.padding(start = 12.dp, end = 12.dp)) {
            Text(vehicle.name, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = Color.White)
            Text(
                vehicle.regNumber.ifBlank { "No registration number" },
                style = MaterialTheme.typography.bodyLarge,
                color = Color.White.copy(alpha = 0.85f),
            )
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = RoundedCornerShape(50), color = Color.White) {
                    Text(
                        worst.pillText(),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        color = worst.color(),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                TextButton(onClick = { openParivahan(context) }) {
                    Text("Check on Parivahan ↗", color = Color.White, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

/**
 * Opens the official Parivahan site in the browser. RenewWise sends nothing: the user looks the vehicle up there.
 * Parivahan has no public API that a phone app can use directly, so live government checks are not done in-app.
 */
private fun openParivahan(context: Context) {
    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://parivahan.gov.in")))
}

@Composable
fun DocCard(d: Doc, today: LocalDate, onEdit: () -> Unit, onRenew: () -> Unit, onDelete: () -> Unit) {
    val s = d.status(today)
    val color = s.color()
    var showHistory by rememberSaveable { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf(false) }
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = cardShape,
        colors = CardDefaults.elevatedCardColors(containerColor = Color.White),
    ) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            Box(Modifier.width(6.dp).fillMaxHeight().background(color))
            Column(Modifier.weight(1f).padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        d.type.label,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    StatusPill(
                        when (s) {
                            Status.EXPIRED -> "Expired"
                            Status.DUE_SOON -> "Due soon"
                            Status.OK -> "Valid"
                        },
                        color,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    d.statusSentence(today).replaceFirstChar { it.uppercase() },
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = color,
                )
                Text(
                    "Expiry date: ${d.expiry.format(PRETTY_DATE)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Brand.Muted,
                )
                if (d.number.isNotBlank()) {
                    Text("No. ${d.number}", style = MaterialTheme.typography.bodySmall, color = Brand.Muted)
                }
                if (d.history.isNotEmpty()) {
                    TextButton(onClick = { showHistory = !showHistory }, contentPadding = PaddingValues(0.dp)) {
                        Text(
                            if (showHistory) "Hide history" else "History (${d.history.size})",
                            color = Brand.Blue,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                    if (showHistory) {
                        d.history.asReversed().forEach { r ->
                            Text(
                                "Ended ${r.expiry.format(PRETTY_DATE)} · renewed ${r.renewedOn.format(PRETTY_DATE)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Brand.Muted,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = onRenew, contentPadding = PaddingValues(horizontal = 8.dp)) {
                        Text("Renew", color = Brand.Blue, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge)
                    }
                    TextButton(onClick = onEdit, contentPadding = PaddingValues(horizontal = 8.dp)) {
                        Text("Edit", color = Brand.Muted, style = MaterialTheme.typography.labelLarge)
                    }
                    TextButton(onClick = { confirmRemove = true }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                        Text("Remove", color = Brand.Muted, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
    if (confirmRemove) {
        AlertDialog(
            onDismissRequest = { confirmRemove = false },
            title = { Text("Remove ${d.type.label}?") },
            text = { Text("This removes this document and its renewal history from this phone.") },
            confirmButton = { TextButton(onClick = { confirmRemove = false; onDelete() }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { confirmRemove = false }) { Text("Cancel") } },
        )
    }
}

@Composable
fun StatusPill(text: String, color: Color) {
    Surface(shape = RoundedCornerShape(50), color = color.copy(alpha = 0.12f)) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            color = color,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

private fun Status?.pillText(): String = when (this) {
    Status.EXPIRED -> "Expired"
    Status.DUE_SOON -> "Due soon"
    Status.OK -> "All valid"
    null -> "No documents"
}

// ---------- Dialogs ----------

@Composable
fun VehicleDialog(
    title: String,
    initialName: String,
    initialReg: String,
    vehicles: List<Vehicle>,
    editingId: String?,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    var reg by remember { mutableStateOf(initialReg) }
    // Checked on every keystroke, so the user sees a problem before saving.
    val regCheck = Registration.check(reg)
    val duplicate = Registration.isDuplicate(vehicles, reg, editingId)
    val regProblem = when {
        duplicate -> "Another vehicle already uses this number"
        regCheck.ok == false -> regCheck.message
        else -> null
    }
    val regValid = regProblem == null
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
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
                    isError = !regValid,
                    supportingText = {
                        Text(
                            regProblem ?: regCheck.message,
                            color = when {
                                !regValid -> MaterialTheme.colorScheme.error
                                regCheck.ok == true -> Brand.Valid
                                else -> Brand.Muted
                            },
                        )
                    },
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && regValid,
                onClick = { if (name.isNotBlank()) onSave(name.trim(), Registration.normalize(reg)) },
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/**
 * Add, edit or renew a document. [showFields] shows the type and number inputs; renewing only asks for the new expiry.
 */
@Composable
fun DocDialog(
    title: String,
    initialType: DocType = DocType.INSURANCE,
    initialNumber: String = "",
    initialExpiry: LocalDate? = null,
    showFields: Boolean,
    onDismiss: () -> Unit,
    onSave: (DocType, String, LocalDate) -> Unit,
) {
    var type by remember { mutableStateOf(initialType) }
    var number by remember { mutableStateOf(initialNumber) }
    var expiry by remember { mutableStateOf(initialExpiry) }
    var showPicker by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (showFields) {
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
                        value = number,
                        onValueChange = { number = it },
                        label = { Text("Policy or certificate number (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(14.dp))
                }
                Text("Expiry date", style = MaterialTheme.typography.labelMedium, color = Brand.Muted)
                Spacer(Modifier.height(6.dp))
                OutlinedButton(onClick = { showPicker = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(expiry?.format(PRETTY_DATE) ?: "Choose date")
                }
                // Live verdict on the date as it is chosen: expired, valid for N days, or a likely typo.
                val chosen = expiry
                val verdict = checkExpiry(chosen, LocalDate.now())
                val expired = chosen != null && chosen.isBefore(LocalDate.now())
                Spacer(Modifier.height(6.dp))
                Text(
                    verdict.message,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = when {
                        verdict.ok == true -> Brand.Valid
                        expired -> Brand.Expired
                        verdict.ok == false -> MaterialTheme.colorScheme.error
                        else -> Brand.Muted
                    },
                )
            }
        },
        confirmButton = {
            TextButton(enabled = expiry != null, onClick = { expiry?.let { onSave(type, number.trim(), it) } }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
    if (showPicker) {
        ExpiryPicker(
            initial = expiry,
            onDismiss = { showPicker = false },
            onPick = {
                expiry = it
                showPicker = false
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpiryPicker(initial: LocalDate?, onDismiss: () -> Unit, onPick: (LocalDate) -> Unit) {
    val state = rememberDatePickerState(initialSelectedDateMillis = (initial ?: LocalDate.now()).toUtcMillis())
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { state.selectedDateMillis?.let { onPick(it.toLocalDate()) } }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) {
        DatePicker(state = state)
    }
}

// The date picker works in UTC midnights, so convert with UTC to keep the chosen day.
private fun LocalDate.toUtcMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
private fun Long.toLocalDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()
