package com.vardheon.renewwise

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import java.io.File
import java.util.UUID

/**
 * Photos and PDFs of documents, kept in the app's private folder. They never leave the phone unless the user
 * opens one in another app or shares it. Backup files (JSON) contain only the file names, not the files.
 */
object Attachments {
    const val MAX_BYTES = 15L * 1024 * 1024
    val MIME_TYPES = arrayOf("image/*", "application/pdf")

    private fun dir(context: Context) = File(context.filesDir, "attachments").apply { mkdirs() }

    /** Copies the picked file into the private folder. Returns its new name, or null if it is not an image or PDF, or too big. */
    fun import(context: Context, uri: Uri): String? {
        val type = context.contentResolver.getType(uri) ?: return null
        val ext = extensionFor(type) ?: return null
        val name = UUID.randomUUID().toString() + "." + ext
        val target = File(dir(context), name)
        return try {
            var copied = 0L
            context.contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { out ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        copied += n
                        if (copied > MAX_BYTES) throw java.io.IOException("too big")
                        out.write(buf, 0, n)
                    }
                }
            } ?: return null
            name
        } catch (e: Exception) {
            target.delete()
            null
        }
    }

    fun extensionFor(mime: String): String? = when {
        mime == "application/pdf" -> "pdf"
        mime == "image/png" -> "png"
        mime == "image/webp" -> "webp"
        mime.startsWith("image/") -> "jpg"
        else -> null
    }

    fun mimeFor(name: String): String =
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.', "")) ?: "*/*"

    fun exists(context: Context, name: String): Boolean = safe(context, name)?.exists() == true

    /** Opens the file in the user's viewer app. False when the file is missing or nothing can show it. */
    fun open(context: Context, name: String): Boolean {
        val f = safe(context, name)?.takeIf { it.exists() } ?: return false
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", f)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, mimeFor(name))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            false
        }
    }

    fun delete(context: Context, names: Collection<String>) {
        names.forEach { safe(context, it)?.delete() }
    }

    /** Removes files no document refers to any more (after a restore or a delete). */
    fun prune(context: Context, vehicles: List<Vehicle>) {
        val keep = vehicles.flatMap { v -> v.docs.flatMap { it.attachments } }.toSet()
        dir(context).listFiles()?.filter { it.name !in keep }?.forEach { it.delete() }
    }

    /** How many files are kept and how many bytes they take. */
    fun stats(context: Context): Pair<Int, Long> {
        val files = dir(context).listFiles().orEmpty()
        return files.size to files.sumOf { it.length() }
    }

    /** Deletes every attachment. Used by "Delete all my data". */
    fun deleteAll(context: Context) {
        dir(context).listFiles()?.forEach { it.delete() }
    }

    // A name from a backup file is untrusted: never let it point outside the attachments folder.
    private fun safe(context: Context, name: String): File? =
        if (name.isEmpty() || name.contains('/') || name.contains('\\') || name.startsWith(".")) null else File(dir(context), name)
}
