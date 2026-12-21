package com.vardheon.renewwise

import android.content.Intent
import android.net.Uri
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
    onSave: (String, String, VehicleType) -> Unit,
) {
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
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && regValid,
                onClick = { if (name.isNotBlank()) onSave(name.trim(), Registration.normalize(reg), type) },
            ) { Text(tr("Save")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel")) } },
    )
}

/**
 * Add, edit or renew a document. [showFields] shows the type and number inputs; renewing only asks for the new expiry
 * (and, with [askCost], what was paid). The expiry starts as a suggestion from [startFrom] and the type's usual validity;
 * the quick buttons set it for common validity periods. The user can always pick the exact date printed on the document.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DocDialog(
    title: String,
    allowedTypes: List<DocType>,
    initialType: DocType,
    initialNumber: String = "",
    initialExpiry: LocalDate? = null,
    showFields: Boolean,
    askCost: Boolean = false,
    startFrom: LocalDate,
    onDismiss: () -> Unit,
    onSave: (DocType, String, LocalDate, Long?) -> Unit,
) {
    var type by remember { mutableStateOf(initialType) }
    var number by remember { mutableStateOf(initialNumber) }
    var expiry by remember { mutableStateOf(initialExpiry ?: expiryAfter(startFrom, initialType.defaultMonths)) }
    var touched by remember { mutableStateOf(initialExpiry != null) }
    var cost by remember { mutableStateOf("") }
    var showPicker by remember { mutableStateOf(false) }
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
                    Spacer(Modifier.height(14.dp))
                }
                Text(tr("Expiry date"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                OutlinedButton(onClick = { showPicker = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(expiry.format(PRETTY_DATE))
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
                        expired -> MaterialTheme.colorScheme.error
                        verdict.ok == false -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
                Text(
                    tr("Suggested from the usual validity. Change it to the date printed on your document."),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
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
            TextButton(onClick = { onSave(type, number.trim(), expiry, cost.toLongOrNull()) }) { Text(tr("Save")) }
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
    onReminderTime: () -> Unit,
    onTestReminder: () -> Unit,
    onAppLock: (Boolean) -> Unit,
    onBackup: () -> Unit,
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
                SettingRow(tr("Private by design"), tr("No account, no internet access. Your data stays on this phone."))
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr("Close")) } },
    )
}
