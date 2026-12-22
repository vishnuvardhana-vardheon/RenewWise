package com.vardheon.renewwise

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate

@Composable
fun VehicleScreen(
    vehicle: Vehicle,
    today: LocalDate,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onShare: () -> Unit,
    onShareFile: () -> Unit,
    onOpenLink: (RenewLink) -> Unit,
    onAddDoc: () -> Unit,
    onEditDoc: (String) -> Unit,
    onRenewDoc: (String) -> Unit,
    onCalendar: (String) -> Unit,
    onAttach: (String) -> Unit,
    onOpenFile: (String) -> Unit,
    onRemoveFile: (String, String) -> Unit,
    onDeleteDoc: (String) -> Unit,
    onDeleteVehicle: () -> Unit,
) {
    var confirmDelete by remember { mutableStateOf(false) }
    var shareChoice by remember { mutableStateOf(false) }
    val worst = vehicle.worstStatus(today)
    val spentTotal = vehicle.spentTotal()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAddDoc,
                containerColor = Brand.Blue,
                contentColor = Color.White,
                icon = { Text("+", fontWeight = FontWeight.Bold, fontSize = 20.sp) },
                text = { Text(tr("Add document"), fontWeight = FontWeight.SemiBold) },
            )
        },
    ) { padding ->
        val sortedDocs = remember(vehicle.docs) { vehicle.docs.sortedBy { it.expiry } }
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { VehicleHeader(vehicle, worst, onBack, onEdit, onShare = { shareChoice = true }) }
            if (spentTotal > 0) {
                item {
                    Text(
                        trf("Spent on renewals: %1\$s this year · %2\$s in total", rupees(vehicle.spentIn(today.year)), rupees(spentTotal)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                }
            }
            if (vehicle.docs.isEmpty()) {
                item {
                    Text(
                        tr("No documents yet. Tap “Add document” to track your first renewal date."),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                    )
                }
            }
            items(sortedDocs, key = { it.id }, contentType = { "doc" }) { d ->
                Box(Modifier.padding(horizontal = 16.dp)) {
                    DocCard(
                        d = d,
                        vehicle = vehicle,
                        today = today,
                        onLink = onOpenLink,
                        onEdit = { onEditDoc(d.id) },
                        onRenew = { onRenewDoc(d.id) },
                        onCalendar = { onCalendar(d.id) },
                        onAttach = { onAttach(d.id) },
                        onOpenFile = onOpenFile,
                        onRemoveFile = { name -> onRemoveFile(d.id, name) },
                        onDelete = { onDeleteDoc(d.id) },
                    )
                }
            }
            item {
                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                    TextButton(onClick = { confirmDelete = true }) {
                        Text(tr("Delete vehicle"), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
    if (shareChoice) {
        AlertDialog(
            onDismissRequest = { shareChoice = false },
            title = { Text(tr("Share vehicle summary")) },
            text = { Text(tr("Send a readable summary as text, or the vehicle itself as a file the other phone can import.")) },
            confirmButton = { TextButton(onClick = { shareChoice = false; onShareFile() }) { Text(tr("Send to another phone")) } },
            dismissButton = { TextButton(onClick = { shareChoice = false; onShare() }) { Text(tr("Share as text")) } },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(trf("Delete %s?", vehicle.name)) },
            text = { Text(tr("This removes the vehicle and all its documents from this phone.")) },
            confirmButton = { TextButton(onClick = onDeleteVehicle) { Text(tr("Delete")) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(tr("Cancel")) } },
        )
    }
}

@Composable
fun VehicleHeader(vehicle: Vehicle, worst: Status?, onBack: () -> Unit, onEdit: () -> Unit, onShare: () -> Unit) {
    val context = LocalContext.current
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
            .background(if (LocalLite.current) headerSolid else headerGradient)
            .statusBarsPadding()
            .padding(start = 8.dp, end = 8.dp, bottom = 24.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("← ${tr("Back")}", color = Color.White) }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onShare) { Text(tr("Share"), color = Color.White, fontWeight = FontWeight.SemiBold) }
            TextButton(onClick = onEdit) { Text(tr("Edit"), color = Color.White, fontWeight = FontWeight.SemiBold) }
        }
        Column(Modifier.padding(start = 12.dp, end = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                VehicleIcon(vehicle.type, size = 52)
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(vehicle.name, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = Color.White)
                    Text(
                        vehicle.regNumber.ifBlank { tr("No registration number") },
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White.copy(alpha = 0.85f),
                    )
                }
            }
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
                    Text("${tr("Check on Parivahan")} ↗", color = Color.White, style = MaterialTheme.typography.labelLarge)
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

/** Ring showing how much validity is left, with the day count in the middle. */
@Composable
fun DaysRing(fraction: Float, color: Color, big: String, small: String) {
    val track = color.copy(alpha = 0.18f)
    Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round)
            val inset = stroke.width / 2
            val arcSize = Size(size.width - stroke.width, size.height - stroke.width)
            drawArc(track, 0f, 360f, false, Offset(inset, inset), arcSize, style = stroke)
            if (fraction > 0f) drawArc(color, -90f, 360f * fraction, false, Offset(inset, inset), arcSize, style = stroke)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(big, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = color)
            Text(small, fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DocCard(
    d: Doc,
    vehicle: Vehicle,
    today: LocalDate,
    onLink: (RenewLink) -> Unit,
    onEdit: () -> Unit,
    onRenew: () -> Unit,
    onCalendar: () -> Unit,
    onAttach: () -> Unit,
    onOpenFile: (String) -> Unit,
    onRemoveFile: (String) -> Unit,
    onDelete: () -> Unit,
) {
    val s = d.status(today)
    val color = s.color()
    val left = d.daysLeft(today)
    var showHistory by rememberSaveable { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf(false) }
    var fileToRemove by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current

    // Swipe right to renew, left to remove. The card always snaps back; renewing and removing ask first.
    val swipe = rememberSwipeToDismissBoxState(confirmValueChange = { target ->
        when (target) {
            SwipeToDismissBoxValue.StartToEnd -> onRenew()
            SwipeToDismissBoxValue.EndToStart -> confirmRemove = true
            else -> {}
        }
        false
    })
    SwipeToDismissBox(
        state = swipe,
        backgroundContent = {
            val toRight = swipe.dismissDirection == SwipeToDismissBoxValue.StartToEnd
            Box(
                Modifier.fillMaxSize().clip(cardShape)
                    .background(if (toRight) Brand.Blue else MaterialTheme.colorScheme.error.copy(alpha = 0.85f))
                    .padding(horizontal = 24.dp),
                contentAlignment = if (toRight) Alignment.CenterStart else Alignment.CenterEnd,
            ) {
                Text(if (toRight) tr("Renew") else tr("Remove"), color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
    ) {
        ElevatedCard(
            modifier = Modifier.fillMaxWidth(),
            shape = cardShape,
            colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.elevatedCardElevation(defaultElevation = if (LocalLite.current) 0.dp else 2.dp),
        ) {
            Row(Modifier.height(IntrinsicSize.Min)) {
                Box(Modifier.width(6.dp).fillMaxHeight().background(color))
                Column(Modifier.weight(1f).padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(tr(d.type.label), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(4.dp))
                            StatusPill(
                                when (s) {
                                    Status.EXPIRED -> tr("Expired")
                                    Status.DUE_SOON -> tr("Due soon")
                                    Status.OK -> tr("Valid")
                                },
                                color,
                            )
                        }
                        DaysRing(
                            fraction = d.remainingFraction(today),
                            color = color,
                            big = when {
                                d.isLifetime -> "∞"
                                left < 0 -> "!"
                                left > 999 -> "999+"
                                else -> "$left"
                            },
                            small = if (d.isLifetime) "" else if (left < 0) tr("expired") else if (left == 1L) tr("day") else tr("days"),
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
                        "${tr("Expiry date:")} ${d.expiryText()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    d.kmToGo(vehicle)?.let { km ->
                        Text(
                            if (km >= 0) trf("Due at %1\$s km · %2\$s km to go", d.dueKm.toString(), km.toString())
                            else trf("Due at %1\$s km · passed by %2\$s km", d.dueKm.toString(), (-km).toString()),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (km < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (d.number.isNotBlank()) {
                        Text("${tr("No.")} ${d.number}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (d.attachments.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            d.attachments.forEachIndexed { i, name ->
                                val present = remember(name) { Attachments.exists(context, name) }
                                val kind = if (name.endsWith(".pdf")) "PDF" else tr("Photo")
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    AssistChip(
                                        onClick = { if (present) onOpenFile(name) else fileToRemove = name },
                                        label = { Text(if (present) "$kind ${i + 1}" else "$kind ${i + 1} (${tr("missing")})") },
                                    )
                                    TextButton(onClick = { fileToRemove = name }, contentPadding = PaddingValues(horizontal = 6.dp)) {
                                        Text("✕", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                    if (d.history.isNotEmpty()) {
                        TextButton(onClick = { showHistory = !showHistory }, contentPadding = PaddingValues(0.dp)) {
                            Text(
                                if (showHistory) tr("Hide history") else trf("History (%d)", d.history.size),
                                color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                        if (showHistory) {
                            d.history.asReversed().forEach { r ->
                                val cost = r.cost?.let { " · ${rupees(it)}" } ?: ""
                                Text(
                                    trf("Ended %1\$s · renewed %2\$s", r.expiry.format(PRETTY_DATE), r.renewedOn.format(PRETTY_DATE)) + cost,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) {
                            renewLink(vehicle, d)?.let { link ->
                                TextButton(onClick = { onLink(link) }, contentPadding = PaddingValues(horizontal = 0.dp)) {
                                    Text(tr(link.label) + " ↗", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                        var menu by remember { mutableStateOf(false) }
                        Box {
                            TextButton(onClick = { menu = true }, contentPadding = PaddingValues(horizontal = 12.dp)) {
                                Text("⋮", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(
                                    text = { Text(tr("Renew"), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold) },
                                    onClick = { menu = false; onRenew() },
                                )
                                DropdownMenuItem(text = { Text(tr("Edit")) }, onClick = { menu = false; onEdit() })
                                DropdownMenuItem(text = { Text(tr("Attach")) }, onClick = { menu = false; onAttach() })
                                if (!d.isLifetime) DropdownMenuItem(text = { Text(tr("Calendar")) }, onClick = { menu = false; onCalendar() })
                                DropdownMenuItem(text = { Text(tr("Remove")) }, onClick = { menu = false; confirmRemove = true })
                            }
                        }
                    }
                }
            }
        }
    }
    if (confirmRemove) {
        AlertDialog(
            onDismissRequest = { confirmRemove = false },
            title = { Text(trf("Remove %s?", tr(d.type.label))) },
            text = { Text(tr("This removes this document, its files and its renewal history from this phone.")) },
            confirmButton = { TextButton(onClick = { confirmRemove = false; onDelete() }) { Text(tr("Remove")) } },
            dismissButton = { TextButton(onClick = { confirmRemove = false }) { Text(tr("Cancel")) } },
        )
    }
    fileToRemove?.let { name ->
        AlertDialog(
            onDismissRequest = { fileToRemove = null },
            title = { Text(tr("Remove this file?")) },
            text = { Text(tr("It is deleted from this phone. The document itself stays.")) },
            confirmButton = { TextButton(onClick = { fileToRemove = null; onRemoveFile(name) }) { Text(tr("Remove")) } },
            dismissButton = { TextButton(onClick = { fileToRemove = null }) { Text(tr("Cancel")) } },
        )
    }
}

@Composable
private fun DocAction(label: String, color: Color, bold: Boolean = false, onClick: () -> Unit) {
    TextButton(onClick = onClick, contentPadding = PaddingValues(horizontal = 8.dp)) {
        Text(label, color = color, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal, style = MaterialTheme.typography.labelLarge)
    }
}
