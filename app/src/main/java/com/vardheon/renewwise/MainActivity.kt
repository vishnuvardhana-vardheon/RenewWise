package com.vardheon.renewwise

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.UUID

private val dateFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("dd-MM-uuuu")
private val headerGradient = Brush.verticalGradient(listOf(Brand.Blue, Brand.BlueDeep))
private val cardShape = RoundedCornerShape(20.dp)

class MainActivity : ComponentActivity() {
    private lateinit var store: Store

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)
        Reminders.schedule(this)
        setContent {
            RenewWiseTheme {
                AppRoot(store)
            }
        }
    }
}

@Composable
fun AppRoot(store: Store) {
    val context = LocalContext.current
    var vehicles by remember { mutableStateOf(store.loadVehicles()) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var showAddVehicle by remember { mutableStateOf(false) }
    var showAddDoc by remember { mutableStateOf(false) }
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
            onOpen = { selectedId = it },
            onAdd = { showAddVehicle = true },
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
}

// ---------- Home ----------

@Composable
fun HomeScreen(
    vehicles: List<Vehicle>,
    today: LocalDate,
    onOpen: (String) -> Unit,
    onAdd: () -> Unit,
) {
    val allDocs = vehicles.flatMap { it.docs }
    val expired = allDocs.count { it.status(today) == Status.EXPIRED }
    val soon = allDocs.count { it.status(today) == Status.DUE_SOON }
    val valid = allDocs.size - expired - soon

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
                HomeHeader(vehicles.size, expired, soon, valid)
            }
            if (vehicles.isEmpty()) {
                item { EmptyState(onAdd) }
            }
            items(vehicles, key = { it.id }) { v ->
                Box(Modifier.padding(horizontal = 16.dp)) {
                    VehicleCard(v, today, onClick = { onOpen(v.id) })
                }
            }
        }
    }
}

@Composable
fun HomeHeader(vehicles: Int, expired: Int, soon: Int, valid: Int) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
            .background(headerGradient)
            .statusBarsPadding()
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 24.dp),
    ) {
        Text("RenewWise", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = Color.White)
        Text(
            if (vehicles == 0) "Never miss a vehicle renewal again" else "$vehicles vehicle${if (vehicles == 1) "" else "s"} tracked",
            style = MaterialTheme.typography.bodyLarge,
            color = Color.White.copy(alpha = 0.85f),
        )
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
            "Track insurance, PUC, fitness, permit and road tax in one place. RenewWise reminds you 30, 7 and 1 day before each one expires.",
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
    onAddDoc: () -> Unit,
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
            item { VehicleHeader(vehicle, worst, onBack) }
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
                    DocCard(d, today, onDelete = { onDeleteDoc(d.id) })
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
fun VehicleHeader(vehicle: Vehicle, worst: Status?, onBack: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
            .background(headerGradient)
            .statusBarsPadding()
            .padding(start = 8.dp, end = 20.dp, bottom = 24.dp),
    ) {
        TextButton(onClick = onBack) { Text("← Back", color = Color.White) }
        Column(Modifier.padding(start = 12.dp)) {
            Text(vehicle.name, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = Color.White)
            Text(
                vehicle.regNumber.ifBlank { "No registration number" },
                style = MaterialTheme.typography.bodyLarge,
                color = Color.White.copy(alpha = 0.85f),
            )
            Spacer(Modifier.height(14.dp))
            Surface(shape = RoundedCornerShape(50), color = Color.White) {
                Text(
                    worst.pillText(),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    color = worst.color(),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
fun DocCard(d: Doc, today: LocalDate, onDelete: () -> Unit) {
    val s = d.status(today)
    val color = s.color()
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
                TextButton(onClick = onDelete, contentPadding = PaddingValues(0.dp)) {
                    Text("Remove", color = Brand.Muted, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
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
fun AddVehicleDialog(onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var reg by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add vehicle", fontWeight = FontWeight.Bold) },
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
        title = { Text("Add document", fontWeight = FontWeight.Bold) },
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
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = dateText,
                    onValueChange = { dateText = it; error = null },
                    label = { Text("Expiry date") },
                    placeholder = { Text("DD-MM-YYYY") },
                    isError = error != null,
                    supportingText = { Text(error ?: "For example 31-03-2027") },
                    singleLine = true,
                )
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
