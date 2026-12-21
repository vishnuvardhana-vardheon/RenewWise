package com.vardheon.renewwise

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private data class Page(val emoji: String, val title: String, val body: String)

private val pages
    get() = listOf(
        Page("\uD83D\uDE97", tr("Every renewal in one place"), tr("Insurance, PUC, fitness, permit and road tax for all your vehicles, with the dates that matter.")),
        Page("\uD83D\uDD14", tr("Reminders before it is too late"), tr("RenewWise reminds you days ahead and again on the expiry day. You choose the time of day.")),
        Page("\uD83D\uDD12", tr("Private by design"), tr("No account and no internet access. Your vehicles, dates and document photos never leave this phone.")),
    )

/** Three short screens shown once, on first launch. */
@Composable
fun Onboarding(onDone: () -> Unit) {
    var index by rememberSaveable { mutableIntStateOf(0) }
    val list = pages
    val page = list[index]
    val last = index == list.lastIndex
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().navigationBarsPadding().padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onDone) { Text(tr("Skip")) }
        }
        Spacer(Modifier.weight(1f))
        Box(Modifier.size(140.dp).clip(CircleShape).background(Brand.Blue), contentAlignment = Alignment.Center) {
            Text(page.emoji, fontSize = 64.sp)
        }
        Spacer(Modifier.height(32.dp))
        Text(page.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(12.dp))
        Text(page.body, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            list.indices.forEach { i ->
                Box(
                    Modifier.size(if (i == index) 10.dp else 8.dp).clip(CircleShape)
                        .background(if (i == index) Brand.Blue else Color.Gray.copy(alpha = 0.4f)),
                )
            }
        }
        Spacer(Modifier.height(20.dp))
        Button(onClick = { if (last) onDone() else index++ }, modifier = Modifier.fillMaxWidth()) {
            Text(if (last) tr("Get started") else tr("Next"))
        }
    }
}
