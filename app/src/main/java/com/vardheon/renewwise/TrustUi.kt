package com.vardheon.renewwise

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import java.text.DateFormat
import java.util.Date

private val RESTRICTIVE_MAKERS = listOf("xiaomi", "redmi", "poco", "oppo", "realme", "vivo", "oneplus", "huawei", "honor", "samsung", "iqoo", "tecno", "infinix")

/** Permissions the installed app actually asks for, read from the system, not from a claim in the code. */
fun requestedPermissions(context: Context): List<String> = try {
    @Suppress("DEPRECATION")
    context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions?.toList().orEmpty()
} catch (e: Exception) {
    emptyList()
}

fun hasInternetPermission(context: Context) = Manifest.permission.INTERNET in requestedPermissions(context)

private fun friendly(permission: String): String = when (permission) {
    Manifest.permission.POST_NOTIFICATIONS -> tr("Show reminders (notifications)")
    Manifest.permission.WAKE_LOCK -> tr("Wake the phone briefly for the daily check")
    Manifest.permission.RECEIVE_BOOT_COMPLETED -> tr("Restart reminders after the phone restarts")
    Manifest.permission.FOREGROUND_SERVICE -> tr("Run the daily check reliably")
    else -> permission.substringAfterLast('.')
}

private fun versionName(context: Context): String = try {
    context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""
} catch (e: Exception) {
    ""
}

@Composable
private fun Line(ok: Boolean?, text: String) {
    val mark = when (ok) { true -> "✓ "; false -> "✗ "; null -> "• " }
    val color = when (ok) {
        true -> MaterialTheme.colorScheme.secondary
        false -> MaterialTheme.colorScheme.error
        null -> MaterialTheme.colorScheme.onSurface
    }
    Text(mark + text, color = color, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.fillMaxWidth())
    Spacer(Modifier.height(6.dp))
}

/** Shows whether reminders can actually reach the user, with a shortcut to fix each problem. */
@Composable
fun ReminderHealthDialog(store: Store, onTest: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val notifOn = NotificationManagerCompat.from(context).areNotificationsEnabled()
    val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    val unrestricted = pm.isIgnoringBatteryOptimizations(context.packageName)
    val last = store.loadLastCheck()
    val maker = Build.MANUFACTURER.lowercase()
    fun open(intent: Intent) { runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Reminders not arriving?"), fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Line(notifOn, if (notifOn) tr("Notifications are allowed") else tr("Notifications are blocked for RenewWise"))
                if (!notifOn) {
                    OutlinedButton(onClick = {
                        open(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                    }) { Text(tr("Open notification settings")) }
                    Spacer(Modifier.height(8.dp))
                }
                Line(unrestricted, if (unrestricted) tr("Battery use is unrestricted") else tr("Battery saver may delay reminders"))
                if (!unrestricted) {
                    OutlinedButton(onClick = { open(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }) {
                        Text(tr("Open battery settings"))
                    }
                    Spacer(Modifier.height(8.dp))
                }
                Line(
                    last > 0,
                    if (last > 0) trf("Last daily check: %s", DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(last)))
                    else tr("The daily check has not run yet. It runs once a day at your reminder time."),
                )
                if (RESTRICTIVE_MAKERS.any { maker.contains(it) }) {
                    Line(null, tr("Some phone brands stop background apps. In App info, allow Autostart and set battery to Unrestricted."))
                    OutlinedButton(onClick = {
                        open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
                    }) { Text(tr("Open app info")) }
                    Spacer(Modifier.height(8.dp))
                }
                OutlinedButton(onClick = onTest) { Text(tr("Send a test reminder")) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr("Close")) } },
    )
}

/**
 * A plain account of what the app does with data, with the facts read live from the phone:
 * the permissions Android lists for it, and what it stores. Includes erasing everything.
 */
@Composable
fun TrustDialog(vehicles: List<Vehicle>, onErase: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val perms = requestedPermissions(context).filterNot { it.endsWith("DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION") }
    val internet = Manifest.permission.INTERNET in perms
    val (files, bytes) = Attachments.stats(context)
    var confirmErase = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Privacy and trust"), fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Line(!internet, if (!internet) tr("No internet permission. This app cannot send your data anywhere.") else tr("This build can use the internet."))
                Line(true, tr("No account, no sign-in, no ads, no tracking."))
                Line(true, tr("Scanning reads the picture on your phone and deletes it afterwards."))
                Line(true, tr("Photos and PDFs are kept in the app's private folder and left out of cloud backup."))
                Spacer(Modifier.height(6.dp))
                Text(tr("Permissions Android lists for this app"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                if (perms.isEmpty()) Line(null, tr("None")) else perms.forEach { Line(null, friendly(it)) }
                Spacer(Modifier.height(6.dp))
                Text(tr("Kept on this phone"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Line(null, trf("%1\$d vehicles, %2\$d documents, %3\$d files (%4\$s)", vehicles.size, vehicles.sumOf { it.docs.size }, files, sizeText(bytes)))
                Line(null, trf("Version %s", versionName(context)))
                Spacer(Modifier.height(6.dp))
                OutlinedButton(onClick = {
                    val id = context.packageName
                    val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$id"))
                    val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$id"))
                    runCatching { context.startActivity(market.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        .onFailure { runCatching { context.startActivity(web.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
                }) { Text(tr("Rate RenewWise on Play Store")) }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = { confirmErase.value = true }) {
                    Text(tr("Delete all my data"), color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr("Close")) } },
    )
    if (confirmErase.value) {
        AlertDialog(
            onDismissRequest = { confirmErase.value = false },
            title = { Text(tr("Delete all my data?"), fontWeight = FontWeight.Bold) },
            text = { Text(tr("This erases every vehicle, document, photo and setting from this phone. It cannot be undone. Save a backup first if you may need it.")) },
            confirmButton = { TextButton(onClick = { confirmErase.value = false; onErase(); onDismiss() }) { Text(tr("Delete everything")) } },
            dismissButton = { TextButton(onClick = { confirmErase.value = false }) { Text(tr("Cancel")) } },
        )
    }
}

fun sizeText(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "${bytes / 1024} KB"
    else -> String.format(java.util.Locale.ENGLISH, "%.1f MB", bytes / 1024.0 / 1024.0)
}
