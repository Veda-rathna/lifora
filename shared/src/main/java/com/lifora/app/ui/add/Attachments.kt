package com.lifora.app.ui.add

import com.lifora.app.platform.DEVICE
import com.lifora.app.platform.showFile
import com.lifora.app.platform.openDir
import com.lifora.app.platform.platformContext
import com.lifora.app.platform.rememberFilePicker
import androidx.compose.runtime.collectAsState
import java.io.File
import java.io.IOException
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.lifora.app.data.ApiError
import com.lifora.app.model.Attachment
import com.lifora.app.ui.components.Field
import com.lifora.app.ui.components.SecondaryButton
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MAX_BYTES = 3 * 1024 * 1024

/** The name without what a file system does not take. */
internal fun safeName(name: String) = name.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_").trimStart('.').takeLast(120).ifBlank { "file" }

private fun fmtSize(n: Long) = if (n < 1024) "$n B" else if (n < 1048576) "${Math.round(n / 1024.0)} KB" else "%.1f MB".format(n / 1048576.0)

/**
 * "Attachments": files kept on this phone and, when it is connected, in Google Drive (data/DriveFiles.kt). Up to 5 per pick, 3 MB each.
 * Removing one only takes it off the form; the form deletes the file once it is saved ([com.lifora.app.ui.shell.AppController.dropFiles]), so Cancel keeps it.
 * A file that is not in Drive yet says "Waiting to upload"; Session.sync sends it once the form is saved.
 */
@Composable
internal fun AttachmentsField(value: List<Attachment>, onChange: (List<Attachment>?) -> Unit, hint: String = "Bills, receipts, warranty cards.") {
    val app = LocalApp.current
    val ctx = platformContext
    var busy by remember { mutableStateOf(false) }
    // the callbacks outlive the pick, so keep the latest list
    var latest by remember { mutableStateOf(value) }
    latest = value
    val pick = rememberFilePicker(several = true) { files ->
        if (files.isEmpty()) return@rememberFilePicker
        busy = true
        app.scope.launch {
            val added = mutableListOf<Attachment>()
            for (f in files.take(5)) try {
                if (f.size > MAX_BYTES) { app.toast("${f.name} is over 3 MB"); continue }
                val bytes = withContext(Dispatchers.IO) { f.bytes() }
                if (bytes.size > MAX_BYTES) { app.toast("${f.name} is over 3 MB"); continue }
                added += withContext(Dispatchers.IO) { app.session.attach(f.name, f.type, bytes) }
            } catch (e: Exception) {
                app.toast("Could not read ${f.name}")
            }
            if (added.isNotEmpty()) onChange(latest + added)
            busy = false
        }
    }
    var opening by remember { mutableStateOf<String?>(null) }
    fun open(a: Attachment) {
        if (opening != null) return
        opening = a.id
        app.scope.launch {
            try {
                val file = app.session.files.open(a, app.session.drive)
                val copy = withContext(Dispatchers.IO) {
                    // a copy under its real name, in a folder of its own, for the app that shows it
                    val dir = File(openDir(ctx), a.id).apply { mkdirs() }
                    file.copyTo(File(dir, safeName(a.name)), overwrite = true)
                }
                if (!showFile(ctx, copy, a.type)) app.toast("No app on this $DEVICE can open ${a.name}")
            } catch (e: ApiError) { app.toast(e.message ?: "Could not open ${a.name}") }
            catch (_: IOException) { app.toast("Could not open ${a.name}") }
            finally { opening = null }
        }
    }
    fun remove(a: Attachment) {
        app.scope.launch {
            if (!app.ask("Remove ${a.name}?", "The file is deleted when you save.", ok = "Remove", danger = true)) return@launch
            onChange(latest.filter { it.id != a.id }.ifEmpty { null })
        }
    }
    val waiting by app.session.files.waiting.collectAsState()
    Field("Attachments") {
        Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            for (a in value) Row(Modifier.fillMaxWidth().heightIn(min = Space.tap), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                Icon(if (a.type.startsWith("image/")) Icons.Outlined.Image else Icons.Outlined.Description, null, Modifier.size(18.dp), tint = Lc.muted)
                Column(Modifier.weight(1f).clickable(role = Role.Button) { open(a) }) {
                    Text(a.name, style = MaterialTheme.typography.bodyMedium, color = Lc.accent)
                    val note = when { opening == a.id -> "Opening\u2026"; app.user.email.isNotEmpty() && a.id in waiting -> "Waiting to upload"; else -> fmtSize(a.size) }
                    Text(note, style = MaterialTheme.typography.bodySmall, color = Lc.muted)
                }
                IconButton({ remove(a) }, Modifier.size(Space.tap)) { Icon(Icons.Outlined.Close, contentDescription = "Remove ${a.name}", tint = Lc.muted) }
            }
            SecondaryButton(if (busy) "Adding\u2026" else "Attach file or photo", pick, enabled = !busy, icon = Icons.Outlined.AttachFile)
            Note("$hint Up to 3 MB each.")
        }
    }
}
