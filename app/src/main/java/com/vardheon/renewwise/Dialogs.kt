package com.vardheon.renewwise

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.DisposableEffect
import androidx.core.content.FileProvider
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VehicleDialog(
    title: String,
    initialName: String,
    initialReg: String,
    initialType: VehicleType,
    vehicles: List<Vehicle>,
    editingId: String?,
    onDismiss: () -> Unit,
    initialKm: Long? = null,
    onSave: (String, String, VehicleType, Long?) -> Unit,
) {
    var km by remember { mutableStateOf(initialKm?.toString() ?: "") }
    var name by remember { mutableStateOf(initialName) }
    var reg by remember { mutableStateOf(initialReg) }
    var type by remember { mutableStateOf(initialType) }
    // Checked on every keystroke, so the user sees a problem before saving.
    val regCheck = Registration.check(reg)
    val duplicate = Registration.isDuplicate(vehicles, reg, editingId)
    val regProblem = when {
        duplicate -> tr("Another vehicle already uses this number")
        regCheck.ok == false -> regCheck.message
        else -> null
    }
    val regValid = regProblem == null
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VehicleType.entries.forEach { t ->
                        FilterChip(selected = type == t, onClick = { type = t }, label = { Text("${t.icon} ${tr(t.label)}") })
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(tr("Nickname (e.g. Swift)")) },
                    singleLine = true,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = reg,
                    onValueChange = { reg = it.uppercase() },
                    label = { Text(tr("Registration number")) },
                    singleLine = true,
                    isError = !regValid,
                    supportingText = {
                        Text(
                            regProblem ?: regCheck.message,
                            color = when {
                                !regValid -> MaterialTheme.colorScheme.error
                                regCheck.ok == true -> MaterialTheme.colorScheme.secondary
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    },
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = km,
                    onValueChange = { v -> km = v.filter { it.isDigit() }.take(7) },
                    label = { Text(tr("Odometer now, km (optional)")) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && regValid,
                onClick = { if (name.isNotBlank()) onSave(name.trim(), Registration.normalize(reg), type, km.toLongOrNull()) },
            ) { Text(tr("Save")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel")) } },
    )
}

/** What the document dialog hands back. [remindDays] is null when the usual schedule for the type is kept. */
data class DocInput(
    val type: DocType,
    val number: String,
    val expiry: LocalDate,
    val cost: Long?,
    val remindDays: List<Long>?,
    val dueKm: Long?,
)

/**
 * Add, edit or renew a document. [showFields] shows the type, number, reminder and lifetime inputs; renewing only asks
 * for the new expiry (and, with [askCost], what was paid). The expiry starts as a suggestion from [startFrom] and the
 * type's usual validity; quick buttons set it for common periods, and "Scan" reads it from a photo of the certificate.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DocDialog(
    title: String,
    allowedTypes: List<DocType>,
    initialType: DocType,
    initialNumber: String = "",
    initialExpiry: LocalDate? = null,
    initialRemind: List<Long>? = null,
    initialDueKm: Long? = null,
    showFields: Boolean,
    askCost: Boolean = false,
    startFrom: LocalDate,
    onDismiss: () -> Unit,
    onSave: (DocInput) -> Unit,
) {
    val context = LocalContext.current
    val lite = LocalLite.current
    var type by remember { mutableStateOf(initialType) }
    var number by remember { mutableStateOf(initialNumber) }
    val startedLifetime = initialExpiry != null && initialExpiry.year >= LIFETIME_DATE.year
    var lifetime by remember { mutableStateOf(startedLifetime) }
    var expiry by remember {
        mutableStateOf(
            if (initialExpiry != null && !startedLifetime) initialExpiry else expiryAfter(startFrom, initialType.defaultMonths),
        )
    }
    var touched by remember { mutableStateOf(initialExpiry != null) }
    var cost by remember { mutableStateOf("") }
    var dueKm by remember { mutableStateOf(initialDueKm?.toString() ?: "") }
    var remind by remember { mutableStateOf(initialRemind?.toSet()) }
    var showPicker by remember { mutableStateOf(false) }
    var scanning by remember { mutableStateOf(false) }
    var scanNote by remember { mutableStateOf<String?>(null) }
    var scanOthers by remember { mutableStateOf<List<LocalDate>>(emptyList()) }

    fun handleScan(uri: Uri?) {
        if (uri == null) return
        scanning = true
        scanNote = null
        Ocr.read(context, uri, lite) { text ->
            scanning = false
            val result = if (text == null) ScanResult(null, emptyList()) else DateScan.parse(text, LocalDate.now())
            val best = result.best
            if (best == null) {
                scanNote = tr("Could not find a date in that picture. Try a clearer, well-lit photo, or pick the date yourself.")
                scanOthers = emptyList()
            } else {
                expiry = best
                touched = true
                lifetime = false
                scanOthers = result.others
                scanNote = tr("Read from your picture. Check it matches the document before saving.")
            }
        }
    }
    val photoFile = remember { java.io.File(context.cacheDir, "scans").apply { mkdirs() }.let { java.io.File(it, "scan.jpg") } }
    val photoUri = remember { FileProvider.getUriForFile(context, "${context.packageName}.files", photoFile) }
    val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) handleScan(photoUri)
    }
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> handleScan(uri) }
    var scanMenu by remember { mutableStateOf(false) }
    // The picture used for scanning is deleted as soon as the dialog closes.
    DisposableEffect(Unit) { onDispose { photoFile.delete() } }

    val effectiveRemind = remind ?: type.leadDays
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (showFields) {
                    allowedTypes.forEach { t ->
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                type = t
                                if (!touched) expiry = expiryAfter(startFrom, t.defaultMonths)
                            }.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = type == t, onClick = null)
                            Spacer(Modifier.width(8.dp))
                            Text(tr(t.label))
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = number,
                        onValueChange = { number = it },
                        label = { Text(tr("Policy or certificate number (optional)")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(tr("Never expires (lifetime)"), Modifier.weight(1f))
                        Switch(checked = lifetime, onCheckedChange = { lifetime = it; touched = true })
                    }
                }
                if (!lifetime) {
                    Spacer(Modifier.height(10.dp))
                    Text(tr("Expiry date"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(onClick = { showPicker = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(expiry.format(PRETTY_DATE))
                    }
                    Box {
                        TextButton(onClick = { scanMenu = true }, enabled = !scanning) {
                            Text(if (scanning) tr("Reading…") else tr("Scan certificate to fill the date"))
                        }
                        DropdownMenu(expanded = scanMenu, onDismissRequest = { scanMenu = false }) {
                            DropdownMenuItem(text = { Text(tr("Take a photo")) }, onClick = { scanMenu = false; takePhoto.launch(photoUri) })
                            DropdownMenuItem(
                                text = { Text(tr("Choose a photo or PDF")) },
                                onClick = { scanMenu = false; pickFile.launch(arrayOf("image/*", "application/pdf")) },
                            )
                        }
                    }
                    scanNote?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (scanOthers.isNotEmpty()) {
                        Text(tr("Other dates in the picture:"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            scanOthers.forEach { d ->
                                FilterChip(selected = expiry == d, onClick = { expiry = d; touched = true }, label = { Text(d.format(PRETTY_DATE)) })
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        trf("Quick pick: valid for, counted from %s", startFrom.format(PRETTY_DATE)),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        VALIDITY_CHOICES.forEach { m ->
                            FilterChip(
                                selected = expiry == expiryAfter(startFrom, m),
                                onClick = { expiry = expiryAfter(startFrom, m); touched = true },
                                label = { Text(validityLabel(m)) },
                            )
                        }
                    }
                    // Live verdict on the date: expired, valid for N days, or a likely typo.
                    val verdict = checkExpiry(expiry, LocalDate.now())
                    val expired = expiry.isBefore(LocalDate.now())
                    Spacer(Modifier.height(6.dp))
                    Text(
                        verdict.message,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = when {
                            verdict.ok == true -> MaterialTheme.colorScheme.secondary
                            expired || verdict.ok == false -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                    Text(
                        tr("Suggested from the usual validity. Change it to the date printed on your document."),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (showFields) {
                        Spacer(Modifier.height(14.dp))
                        Text(tr("Remind me before expiry"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            REMIND_CHOICES.forEach { d ->
                                FilterChip(
                                    selected = d in effectiveRemind,
                                    onClick = { remind = if (d in effectiveRemind) effectiveRemind - d else effectiveRemind + d },
                                    label = { Text(daysText(d)) },
                                )
                            }
                        }
                        Text(
                            tr("You are always reminded on the day itself."),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (showFields && (type == DocType.SERVICE || type == DocType.TYRES)) {
                    Spacer(Modifier.height(14.dp))
                    OutlinedTextField(
                        value = dueKm,
                        onValueChange = { v -> dueKm = v.filter { it.isDigit() }.take(7) },
                        label = { Text(tr("Due at odometer km (optional)")) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (askCost) {
                    Spacer(Modifier.height(14.dp))
                    OutlinedTextField(
                        value = cost,
                        onValueChange = { v -> cost = v.filter { it.isDigit() }.take(9) },
                        label = { Text(tr("Amount paid in ₹ (optional)")) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(
                    DocInput(
                        type = type,
                        number = number.trim(),
                        expiry = if (lifetime) LIFETIME_DATE else expiry,
                        cost = cost.toLongOrNull(),
                        remindDays = remind?.filter { it > 0 }?.sortedDescending(),
                        dueKm = dueKm.toLongOrNull(),
                    ),
                )
            }) { Text(tr("Save")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel")) } },
    )
    if (showPicker) {
        ExpiryPicker(
            initial = expiry,
            onDismiss = { showPicker = false },
            onPick = {
                expiry = it
                touched = true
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
            TextButton(onClick = { state.selectedDateMillis?.let { onPick(it.toLocalDate()) } }) { Text(tr("OK")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel")) } },
    ) {
        DatePicker(state = state)
    }
}

// The date picker works in UTC midnights, so convert with UTC to keep the chosen day.
private fun LocalDate.toUtcMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
private fun Long.toLocalDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()

@Composable
fun ReminderHourPicker(selected: Int, onPick: (Int) -> Unit) {
    Column {
        Text(tr("Reminders are checked once a day around this time. Android may run it a little later."))
        Spacer(Modifier.height(8.dp))
        REMINDER_HOURS.forEach { h ->
            Row(Modifier.fillMaxWidth().clickable { onPick(h) }, verticalAlignment = Alignment.CenterVertically) {
                RadioButton(selected = h == selected, onClick = null)
                Spacer(Modifier.width(10.dp))
                Text(hourLabel(h), modifier = Modifier.padding(vertical = 10.dp))
            }
        }
    }
}

@Composable
private fun SettingRow(title: String, subtitle: String? = null, onClick: (() -> Unit)? = null, trailing: @Composable (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Medium)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        trailing?.invoke()
    }
}

@Composable
fun SettingsDialog(
    reminderHour: Int,
    appLockOn: Boolean,
    appLockAvailable: Boolean,
    liteMode: Int,
    liteActive: Boolean,
    onReminderTime: () -> Unit,
    onTestReminder: () -> Unit,
    onHealth: () -> Unit,
    onAppLock: (Boolean) -> Unit,
    onBackup: () -> Unit,
    onImportShared: () -> Unit,
    onLiteMode: (Int) -> Unit,
    onTrust: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Settings"), fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                SettingRow(tr("Reminder time"), hourLabel(reminderHour), onClick = onReminderTime)
                HorizontalDivider()
                SettingRow(tr("Reminders not arriving?"), tr("Check notifications and battery settings"), onClick = onHealth)
                HorizontalDivider()
                SettingRow(tr("Send a test reminder"), tr("See how a reminder looks right now"), onClick = onTestReminder)
                HorizontalDivider()
                SettingRow(
                    tr("App lock"),
                    if (appLockAvailable) tr("Ask for your phone's screen lock when opening the app")
                    else tr("Set a screen lock on your phone to use this"),
                    trailing = { Switch(checked = appLockOn && appLockAvailable, onCheckedChange = onAppLock, enabled = appLockAvailable) },
                )
                HorizontalDivider()
                SettingRow(tr("Backup and restore"), tr("Save your vehicles to a file"), onClick = onBackup)
                HorizontalDivider()
                SettingRow(tr("Import a shared vehicle"), tr("Open a vehicle file sent by family"), onClick = onImportShared)
                HorizontalDivider()
                SettingRow(
                    tr("Lite mode"),
                    when (liteMode) {
                        1 -> tr("On: flat look and smaller scans, easier on this phone")
                        2 -> tr("Off: full look")
                        else -> if (liteActive) tr("Automatic: on for this phone") else tr("Automatic: off for this phone")
                    },
                    onClick = { onLiteMode((liteMode + 1) % 3) },
                )
                HorizontalDivider()
                SettingRow(
                    tr("Language"),
                    if (Build.VERSION.SDK_INT >= 33) tr("English, हिन्दी, ಕನ್ನಡ, తెలుగు, தமிழ்") else tr("Follows your phone's language"),
                    onClick = if (Build.VERSION.SDK_INT >= 33) ({
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_APP_LOCALE_SETTINGS, Uri.parse("package:${context.packageName}"))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        }
                    }) else null,
                )
                HorizontalDivider()
                SettingRow(tr("Privacy and trust"), tr("See exactly what this app can and cannot do"), onClick = onTrust)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr("Close")) } },
    )
}
