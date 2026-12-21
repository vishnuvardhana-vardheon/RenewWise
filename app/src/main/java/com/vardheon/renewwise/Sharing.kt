package com.vardheon.renewwise

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File
import java.util.UUID

/** A vehicle as it is passed to another phone: documents and dates only. Photos and PDFs stay on this phone. */
fun Vehicle.forSharing(): Vehicle = copy(docs = docs.map { it.copy(attachments = emptyList()) })

fun encodeShare(vehicle: Vehicle): String = Store.encodeBackup(listOf(vehicle.forSharing()))

data class ImportResult(val vehicles: List<Vehicle>, val added: Int, val skipped: Int)

/**
 * Adds received vehicles to [existing]. Everything gets fresh ids so nothing can clash or overwrite.
 * A vehicle whose registration number is already on the phone is skipped, so importing twice does not duplicate it.
 */
fun mergeImported(existing: List<Vehicle>, incoming: List<Vehicle>, newId: () -> String = { UUID.randomUUID().toString() }): ImportResult {
    val have = existing.map { Registration.normalize(it.regNumber) }.filter { it.isNotEmpty() }.toMutableSet()
    val result = existing.toMutableList()
    var added = 0
    var skipped = 0
    incoming.forEach { v ->
        val reg = Registration.normalize(v.regNumber)
        if (reg.isNotEmpty() && reg in have) { skipped++; return@forEach }
        if (reg.isNotEmpty()) have += reg
        result += v.copy(id = newId(), docs = v.docs.map { it.copy(id = newId(), attachments = emptyList()) })
        added++
    }
    return ImportResult(result, added, skipped)
}

/** Writes the vehicle to a small file in the cache and opens the share sheet, so it can go by WhatsApp, Bluetooth, etc. */
fun shareVehicleFile(context: Context, vehicle: Vehicle) {
    val dir = File(context.cacheDir, "shared").apply { mkdirs() }
    dir.listFiles()?.forEach { it.delete() }
    val safe = vehicle.name.filter { it.isLetterOrDigit() }.ifEmpty { "vehicle" }
    val file = File(dir, "$safe.renewwise.json").apply { writeText(encodeShare(vehicle)) }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val send = Intent(Intent.ACTION_SEND).setType("application/json")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(send, tr("Send vehicle to another phone")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
