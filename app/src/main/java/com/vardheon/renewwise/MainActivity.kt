package com.vardheon.renewwise

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.util.UUID

class MainActivity : ComponentActivity() {
    private lateinit var store: Store
    private var unlocked by mutableStateOf(true)
    private var lastStop = 0L
    private var pendingRenew by mutableStateOf<Pair<String, String>?>(null)
    private var liteMode by androidx.compose.runtime.mutableIntStateOf(0)

    private fun lockWanted() = store.loadAppLock() && AppLock.available(this)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Let the blue header run under the status bar; the header already pads itself by the status bar height.
        enableEdgeToEdge()
        store = Store(this)
        Reminders.schedule(this)
        unlocked = !lockWanted()
        liteMode = store.loadLiteMode()
        readIntent(intent)
        setContent {
            val lite = remember(liteMode) { DeviceProfile.lite(this, liteMode) }
            androidx.compose.runtime.CompositionLocalProvider(LocalLite provides lite) {
                RenewWiseTheme {
                    if (!unlocked) {
                        LockScreen(onUnlocked = { unlocked = true })
                    } else {
                        AppRoot(
                            store, pendingRenew, onRenewHandled = { pendingRenew = null },
                            liteMode = liteMode, liteActive = lite,
                            onLiteMode = { liteMode = it; store.saveLiteMode(it) },
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readIntent(intent)
    }

    /** A reminder's "Renew" button opens the app with the vehicle and document to renew. */
    private fun readIntent(intent: Intent?) {
        val v = intent?.getStringExtra(EXTRA_VEHICLE_ID)
        val d = intent?.getStringExtra(EXTRA_DOC_ID)
        if (v != null && d != null) pendingRenew = v to d
        intent?.removeExtra(EXTRA_VEHICLE_ID)
        intent?.removeExtra(EXTRA_DOC_ID)
    }

    override fun onStop() {
        super.onStop()
        lastStop = SystemClock.elapsedRealtime()
    }

    override fun onStart() {
        super.onStart()
        if (lastStop != 0L && lockWanted() && SystemClock.elapsedRealtime() - lastStop > AppLock.RELOCK_AFTER_MS) {
            unlocked = false
        }
    }
}

@Composable
fun LockScreen(onUnlocked: () -> Unit) {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) onUnlocked()
    }
    fun ask() {
        val intent = AppLock.unlockIntent(context)
        if (intent == null) onUnlocked() else launcher.launch(intent)
    }
    LaunchedEffect(Unit) { ask() }
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(tr("RenewWise is locked"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(
            tr("Unlock with your phone's screen lock to see your vehicles."),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))
        Button(onClick = { ask() }) { Text(tr("Unlock")) }
    }
}

@Composable
fun AppRoot(
    store: Store,
    pendingRenew: Pair<String, String>?,
    onRenewHandled: () -> Unit,
    liteMode: Int,
    liteActive: Boolean,
    onLiteMode: (Int) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var vehicles by remember { mutableStateOf(store.loadVehicles()) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var onboarded by remember { mutableStateOf(store.onboardingDone() || vehicles.isNotEmpty()) }
    var showAddVehicle by remember { mutableStateOf(false) }
    var editingVehicle by remember { mutableStateOf(false) }
    var showAddDoc by remember { mutableStateOf(false) }
    var editingDocId by remember { mutableStateOf<String?>(null) }
    var renewingDocId by remember { mutableStateOf<String?>(null) }
    var showSettings by remember { mutableStateOf(false) }
    var showBackup by remember { mutableStateOf(false) }
    var showHealth by remember { mutableStateOf(false) }
    var showTrust by remember { mutableStateOf(false) }
    var showReminderTime by remember { mutableStateOf(false) }
    var reminderHour by remember { mutableStateOf(store.loadReminderHour()) }
    var appLock by remember { mutableStateOf(store.loadAppLock()) }
    var pendingImport by remember { mutableStateOf<List<Vehicle>?>(null) }
    var attachTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
    val today = LocalDate.now()

    fun save(list: List<Vehicle>) {
        vehicles = list
        store.saveVehiclesAsync(list) { NextRenewalWidget.refresh(context) }
    }

    fun updateDoc(vehicleId: String, docId: String, change: (Doc) -> Doc) {
        save(vehicles.map { v ->
            if (v.id == vehicleId) v.copy(docs = v.docs.map { d -> if (d.id == docId) change(d) else d }) else v
        })
    }

    // Opened from a reminder's "Renew" button.
    LaunchedEffect(pendingRenew) {
        val (vid, did) = pendingRenew ?: return@LaunchedEffect
        if (vehicles.any { v -> v.id == vid && v.docs.any { it.id == did } }) {
            selectedId = vid
            renewingDocId = did
        }
        onRenewHandled()
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            val written = runCatching {
                context.contentResolver.openOutputStream(uri)?.use {
                    it.write(Store.encodeBackup(vehicles).toByteArray(Charsets.UTF_8))
                    true
                } ?: false
            }.getOrDefault(false)
            toast(context, if (written) tr("Backup saved") else tr("Could not save the backup"))
        }
    }
    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            val written = runCatching {
                context.contentResolver.openOutputStream(uri)?.use {
                    it.write(renewalReportCsv(vehicles, today).toByteArray(Charsets.UTF_8))
                    true
                } ?: false
            }.getOrDefault(false)
            toast(context, if (written) tr("Report saved") else tr("Could not save the report"))
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val parsed = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { Store.decodeBackup(it.readText()) }
            }.getOrNull()
            if (parsed == null) toast(context, tr("That file is not a RenewWise backup")) else pendingImport = parsed
        }
    }
    val sharedLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val parsed = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { Store.decodeBackup(it.readText()) }
            }.getOrNull()
            if (parsed == null) {
                toast(context, tr("That file is not a RenewWise vehicle"))
            } else {
                val r = mergeImported(vehicles, parsed)
                save(r.vehicles)
                toast(context, trf("Added %1\$d, skipped %2\$d already on this phone", r.added, r.skipped))
            }
        }
    }
    val attachLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val target = attachTarget
        attachTarget = null
        if (uri != null && target != null) {
            scope.launch {
                val name = withContext(Dispatchers.IO) { Attachments.import(context, uri) }
                if (name == null) {
                    toast(context, tr("Could not add that file. Use a photo or PDF under 15 MB."))
                } else {
                    updateDoc(target.first, target.second) { it.copy(attachments = it.attachments + name) }
                    toast(context, tr("File added"))
                }
            }
        }
    }

    // Android 13+ needs permission to show reminder notifications.
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(onboarded) {
        if (onboarded && Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    if (!onboarded) {
        Onboarding(onDone = {
            store.saveOnboardingDone()
            onboarded = true
        })
        return
    }

    val selected = vehicles.firstOrNull { it.id == selectedId }
    if (selected == null) {
        HomeScreen(
            vehicles = vehicles,
            today = today,
            onOpen = { selectedId = it },
            onAdd = { showAddVehicle = true },
            onSettings = { showSettings = true },
        )
    } else {
        VehicleScreen(
            vehicle = selected,
            today = today,
            onBack = { selectedId = null },
            onEdit = { editingVehicle = true },
            onShare = { shareVehicle(context, selected, today) },
            onShareFile = { shareVehicleFile(context, selected) },
            onOpenLink = { link -> if (!openLink(context, link)) toast(context, tr("No app found to open this")) },
            onAddDoc = { showAddDoc = true },
            onEditDoc = { editingDocId = it },
            onRenewDoc = { renewingDocId = it },
            onCalendar = { docId ->
                val doc = selected.docs.firstOrNull { it.id == docId }
                if (doc != null && !addExpiryToCalendar(context, selected, doc)) toast(context, tr("No calendar app found"))
            },
            onAttach = { docId ->
                attachTarget = selected.id to docId
                attachLauncher.launch(Attachments.MIME_TYPES)
            },
            onOpenFile = { name ->
                if (!Attachments.open(context, name)) toast(context, tr("Cannot open this file on this phone"))
            },
            onRemoveFile = { docId, name ->
                updateDoc(selected.id, docId) { it.copy(attachments = it.attachments - name) }
                Attachments.delete(context, listOf(name))
            },
            onDeleteDoc = { docId ->
                val gone = selected.docs.firstOrNull { it.id == docId }?.attachments.orEmpty()
                save(vehicles.map { v ->
                    if (v.id == selected.id) v.copy(docs = v.docs.filter { it.id != docId }) else v
                })
                Attachments.delete(context, gone)
            },
            onDeleteVehicle = {
                save(vehicles.filter { it.id != selected.id })
                Attachments.prune(context, vehicles)
                selectedId = null
            },
        )
    }

    if (showAddVehicle) {
        VehicleDialog(
            title = tr("Add vehicle"),
            initialName = "",
            initialReg = "",
            initialType = VehicleType.CAR,
            vehicles = vehicles,
            editingId = null,
            onDismiss = { showAddVehicle = false },
            onSave = { name, reg, type, km ->
                val v = Vehicle(UUID.randomUUID().toString(), name, reg, emptyList(), type, km)
                save(vehicles + v)
                showAddVehicle = false
                // Go straight to adding its first document.
                selectedId = v.id
                showAddDoc = true
            },
        )
    }
    if (editingVehicle && selected != null) {
        VehicleDialog(
            title = tr("Edit vehicle"),
            initialName = selected.name,
            initialReg = selected.regNumber,
            initialType = selected.type,
            initialKm = selected.odometerKm,
            vehicles = vehicles,
            editingId = selected.id,
            onDismiss = { editingVehicle = false },
            onSave = { name, reg, type, km ->
                save(vehicles.map { if (it.id == selected.id) it.copy(name = name, regNumber = reg, type = type, odometerKm = km) else it })
                editingVehicle = false
            },
        )
    }
    if (showAddDoc && selected != null) {
        val types = selected.type.docTypes
        DocDialog(
            title = tr("Add document"),
            allowedTypes = types,
            initialType = types.first(),
            showFields = true,
            startFrom = today,
            onDismiss = { showAddDoc = false },
            onSave = { i ->
                save(vehicles.map { v ->
                    if (v.id == selected.id) {
                        v.copy(docs = v.docs + Doc(UUID.randomUUID().toString(), i.type, i.expiry, i.number, remindDays = i.remindDays, dueKm = i.dueKm))
                    } else v
                })
                showAddDoc = false
            },
        )
    }
    val editDoc = selected?.docs?.firstOrNull { it.id == editingDocId }
    if (selected != null && editDoc != null) {
        DocDialog(
            title = tr("Edit document"),
            allowedTypes = (selected.type.docTypes + editDoc.type).distinct(),
            initialType = editDoc.type,
            initialNumber = editDoc.number,
            initialExpiry = editDoc.expiry,
            initialRemind = editDoc.remindDays,
            initialDueKm = editDoc.dueKm,
            showFields = true,
            startFrom = today,
            onDismiss = { editingDocId = null },
            onSave = { i ->
                updateDoc(selected.id, editDoc.id) {
                    it.copy(type = i.type, number = i.number, expiry = i.expiry, remindDays = i.remindDays, dueKm = i.dueKm)
                }
                editingDocId = null
            },
        )
    }
    val renewDoc = selected?.docs?.firstOrNull { it.id == renewingDocId }
    if (selected != null && renewDoc != null) {
        // The new period starts the day after the old one ends, or today if that has already passed.
        val start = maxOf(renewDoc.expiry.plusDays(1), today)
        DocDialog(
            title = trf("Renew %s", tr(renewDoc.type.short)),
            allowedTypes = listOf(renewDoc.type),
            initialType = renewDoc.type,
            initialExpiry = expiryAfter(start, renewDoc.type.defaultMonths),
            showFields = false,
            askCost = true,
            startFrom = start,
            onDismiss = { renewingDocId = null },
            onSave = { i ->
                updateDoc(selected.id, renewDoc.id) { it.renewed(i.expiry, today, i.cost) }
                renewingDocId = null
            },
        )
    }

    if (showSettings) {
        SettingsDialog(
            reminderHour = reminderHour,
            appLockOn = appLock,
            appLockAvailable = AppLock.available(context),
            liteMode = liteMode,
            liteActive = liteActive,
            onHealth = { showSettings = false; showHealth = true },
            onImportShared = { showSettings = false; sharedLauncher.launch(arrayOf("*/*")) },
            onLiteMode = onLiteMode,
            onTrust = { showSettings = false; showTrust = true },
            onReminderTime = { showSettings = false; showReminderTime = true },
            onTestReminder = {
                if (!Reminders.sendTest(context)) toast(context, tr("Allow notifications for RenewWise in your phone's settings first"))
            },
            onAppLock = { on ->
                appLock = on
                store.saveAppLock(on)
            },
            onBackup = { showSettings = false; showBackup = true },
            onDismiss = { showSettings = false },
        )
    }
    if (showHealth) {
        ReminderHealthDialog(
            store = store,
            onTest = { if (!Reminders.sendTest(context)) toast(context, tr("Allow notifications for RenewWise in your phone's settings first")) },
            onDismiss = { showHealth = false },
        )
    }
    if (showTrust) {
        TrustDialog(
            vehicles = vehicles,
            onErase = {
                store.eraseAll()
                Attachments.deleteAll(context)
                vehicles = emptyList()
                selectedId = null
                appLock = false
                onboarded = false
                reminderHour = store.loadReminderHour()
                NextRenewalWidget.refresh(context)
                toast(context, tr("All data deleted"))
            },
            onDismiss = { showTrust = false },
        )
    }
    if (showReminderTime) {
        AlertDialog(
            onDismissRequest = { showReminderTime = false },
            title = { Text(tr("Reminder time"), fontWeight = FontWeight.Bold) },
            text = {
                ReminderHourPicker(selected = reminderHour) { h ->
                    reminderHour = h
                    store.saveReminderHour(h)
                    Reminders.schedule(context, h)
                    showReminderTime = false
                    toast(context, trf("Reminders at %s", hourLabel(h)))
                }
            },
            confirmButton = { TextButton(onClick = { showReminderTime = false }) { Text(tr("Close")) } },
        )
    }
    if (showBackup) {
        AlertDialog(
            onDismissRequest = { showBackup = false },
            title = { Text(tr("Backup"), fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    tr("Your data stays on this phone. Save a backup file to keep it safe or move it to a new phone. ") +
                        tr("The file holds your vehicles, dates and costs. Photos and PDFs you attached stay on this phone and are not in the file. ") +
                        tr("Restoring a backup replaces the vehicles on this phone.") + " " + tr("The CSV report lists every document and renewal cost, for a spreadsheet."),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showBackup = false
                    exportLauncher.launch("renewwise-backup-${today}.json")
                }) { Text(tr("Save backup")) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        showBackup = false
                        csvLauncher.launch("renewwise-report-${today}.csv")
                    }) { Text(tr("Report (CSV)")) }
                    TextButton(onClick = {
                        showBackup = false
                        importLauncher.launch(arrayOf("*/*"))
                    }) { Text(tr("Restore")) }
                }
            },
        )
    }
    pendingImport?.let { incoming ->
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            title = { Text(tr("Restore this backup?"), fontWeight = FontWeight.Bold) },
            text = {
                Text(trf("This replaces the vehicles on this phone with the %d in the backup. This cannot be undone.", incoming.size))
            },
            confirmButton = {
                TextButton(onClick = {
                    save(incoming)
                    Attachments.prune(context, incoming)
                    selectedId = null
                    pendingImport = null
                    toast(context, tr("Backup restored"))
                }) { Text(tr("Replace")) }
            },
            dismissButton = { TextButton(onClick = { pendingImport = null }) { Text(tr("Cancel")) } },
        )
    }
}

internal fun toast(context: Context, message: String) {
    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
}
