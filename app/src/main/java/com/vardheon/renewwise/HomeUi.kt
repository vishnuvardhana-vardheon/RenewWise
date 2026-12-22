package com.vardheon.renewwise

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

internal val headerGradient = Brush.verticalGradient(listOf(Brand.Blue, Brand.BlueDeep))
internal val headerSolid = Brush.verticalGradient(listOf(Brand.Blue, Brand.Blue))
internal val cardShape = RoundedCornerShape(20.dp)

private val MONTH_HEADER: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM uuuu", Locale.ENGLISH)

@Composable
fun HomeScreen(
    vehicles: List<Vehicle>,
    today: LocalDate,
    onOpen: (String) -> Unit,
    onAdd: () -> Unit,
    onSettings: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val shown = remember(vehicles, query) { vehicles.search(query).sortedByUrgency() }
    val upcoming = remember(vehicles) { timeline(vehicles) }
    val counts = remember(vehicles, today) {
        val docs = vehicles.flatMap { it.docs }
        val e = docs.count { it.status(today) == Status.EXPIRED }
        val s = docs.count { it.status(today) == Status.DUE_SOON }
        Triple(e, s, docs.size - e - s)
    }
    val (expired, soon, valid) = counts
    val next = remember(vehicles, today) { nextRenewal(vehicles, today) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAdd,
                containerColor = Brand.Blue,
                contentColor = Color.White,
                icon = { Text("+", fontWeight = FontWeight.Bold, fontSize = 20.sp) },
                text = { Text(tr("Add vehicle"), fontWeight = FontWeight.SemiBold) },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item { HomeHeader(vehicles.size, expired, soon, valid, onSettings) }
            if (vehicles.isNotEmpty()) {
                item {
                    Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = tab == 0, onClick = { tab = 0 }, label = { Text(tr("Vehicles")) })
                        FilterChip(selected = tab == 1, onClick = { tab = 1 }, label = { Text(tr("Timeline")) })
                    }
                }
            }
            if (vehicles.isEmpty()) {
                item { EmptyState(onAdd) }
            } else if (tab == 1) {
                var lastMonth = ""
                upcoming.forEach { up ->
                    val month = if (up.doc.isLifetime) tr("No expiry") else up.doc.expiry.format(MONTH_HEADER)
                    if (month != lastMonth) {
                        lastMonth = month
                        item(key = "m-$month") {
                            Text(
                                month,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 20.dp),
                            )
                        }
                    }
                    item(key = "t-${up.doc.id}") {
                        Box(Modifier.padding(horizontal = 16.dp)) {
                            TimelineRow(up, today, onClick = { onOpen(up.vehicle.id) })
                        }
                    }
                }
            } else {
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
                            placeholder = { Text(tr("Search by name or number")) },
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                            shape = RoundedCornerShape(14.dp),
                        )
                    }
                }
                if (shown.isEmpty()) {
                    item {
                        Text(
                            trf("No vehicle matches \"%s\"", query),
                            modifier = Modifier.padding(horizontal = 20.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(shown, key = { it.id }, contentType = { "vehicle" }) { v ->
                    Box(Modifier.padding(horizontal = 16.dp)) {
                        VehicleCard(v, today, onClick = { onOpen(v.id) })
                    }
                }
            }
        }
    }
}

@Composable
fun HomeHeader(vehicles: Int, expired: Int, soon: Int, valid: Int, onSettings: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
            .background(if (LocalLite.current) headerSolid else headerGradient)
            .statusBarsPadding()
            .padding(start = 20.dp, end = 8.dp, top = 16.dp, bottom = 24.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("RenewWise", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = Color.White)
                Text(
                    when (vehicles) {
                        0 -> tr("Never miss a vehicle renewal again")
                        1 -> tr("1 vehicle tracked")
                        else -> trf("%d vehicles tracked", vehicles)
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White.copy(alpha = 0.85f),
                )
            }
            TextButton(onClick = onSettings) {
                Text(tr("Settings"), color = Color.White, fontWeight = FontWeight.SemiBold)
            }
        }
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(end = 12.dp)) {
            StatTile(tr("Expired"), expired)
            StatTile(tr("Due soon"), soon)
            StatTile(tr("Valid"), valid)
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
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            Box(Modifier.width(6.dp).fillMaxHeight().background(s.color()))
            Column(Modifier.weight(1f).padding(18.dp)) {
                Text(tr("Next renewal"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                Text(
                    "${tr(up.doc.type.label)} · ${up.vehicle.name}",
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
fun TimelineRow(up: Upcoming, today: LocalDate, onClick: () -> Unit) {
    val s = up.doc.status(today)
    val left = up.doc.daysLeft(today)
    ElevatedCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            Box(Modifier.width(6.dp).fillMaxHeight().background(s.color()))
            Row(Modifier.weight(1f).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(tr(up.doc.type.short), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        "${up.vehicle.type.icon} ${up.vehicle.name} · ${up.doc.expiryText()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                StatusPill(
                    when {
                        left < 0 -> tr("Expired")
                        left == 0L -> tr("Today")
                        else -> daysText(left)
                    },
                    s.color(),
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
            tr("Add your first vehicle"),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            tr("Track insurance, PUC, fitness, permit and road tax in one place. RenewWise reminds you before each one expires."),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))
        Button(onClick = onAdd) { Text(tr("Add vehicle")) }
    }
}

@Composable
fun VehicleIcon(type: VehicleType, size: Int = 44) {
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) { Text(type.icon, fontSize = (size * 0.5).sp) }
}

@Composable
fun VehicleCard(v: Vehicle, today: LocalDate, onClick: () -> Unit) {
    val worst = v.worstStatus(today)
    val color = worst.color()
    val valid = v.docs.count { it.status(today) == Status.OK }
    val progress = if (v.docs.isEmpty()) 0f else valid.toFloat() / v.docs.size
    val summary = if (v.docs.isEmpty()) tr("Tap to add renewal dates") else trf("%1\$d of %2\$d documents valid", valid, v.docs.size)

    ElevatedCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = cardShape,
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            Box(Modifier.width(6.dp).fillMaxHeight().background(color))
            Column(Modifier.weight(1f).padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    VehicleIcon(v.type)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(v.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            v.regNumber.ifBlank { tr("No registration number") },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun StatusPill(text: String, color: Color) {
    Surface(shape = RoundedCornerShape(50), color = color.copy(alpha = 0.14f)) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            color = color,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

internal fun Status?.pillText(): String = when (this) {
    Status.EXPIRED -> tr("Expired")
    Status.DUE_SOON -> tr("Due soon")
    Status.OK -> tr("All valid")
    null -> tr("No documents")
}
