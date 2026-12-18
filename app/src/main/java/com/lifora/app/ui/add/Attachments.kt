package com.lifora.app.ui.add

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.lifora.app.core.LiforaJson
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

private fun fmtSize(n: Long) = if (n < 1024) "$n B" else if (n < 1048576) "${Math.round(n / 1024.0)} KB" else "%.1f MB".format(n / 1048576.0)

/**
 * "Attachments" (TaskExtras.tsx Attachments): files kept on the server. Up to 5 per pick, 3 MB each.
 * Offline (or a lost connection while uploading): the file is copied into the app's outbox and shows "Waiting to upload";
 * it uploads when the connection returns (data/Outbox.kt, drained from ShellHooks).
 */
@Composable
internal fun AttachmentsField(value: List<Attachment>, onChange: (List<Attachment>?) -> Unit) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    var busy by remember { mutableStateOf(false) }
    // the callbacks outlive the pick, so keep the latest list
    var latest by remember { mutableStateOf(value) }
    latest = value
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris: List<Uri> ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        busy = true
        app.scope.launch {
            val added = mutableListOf<Attachment>()
            for (u in uris.take(5)) {
                var name = "file"
                try {
                    val (n, size) = withContext(Dispatchers.IO) {
                        ctx.contentResolver.query(u, null, null, null, null)?.use { c ->
                            if (c.moveToFirst()) {
                                val ni = c.getColumnIndex(OpenableColumns.DISPLAY_NAME); val si = c.getColumnIndex(OpenableColumns.SIZE)
                                (if (ni >= 0) c.getString(ni) else "file") to (if (si >= 0) c.getLong(si) else 0L)
                            } else null
                        } ?: ("file" to 0L)
                    }
                    name = n
                    if (size > 3 * 1024 * 1024) { app.toast("$name is over 3 MB"); continue }
                    val bytes = withContext(Dispatchers.IO) { ctx.contentResolver.openInputStream(u)?.use { it.readBytes() } ?: ByteArray(0) }
                    if (bytes.size > 3 * 1024 * 1024) { app.toast("$name is over 3 MB"); continue }
                    val type = ctx.contentResolver.getType(u) ?: "application/octet-stream"
                    val queue = { added += app.outbox.queue(app.user.id, name, type, bytes) }
                    if (!app.net.online.value) queue()
                    else try {
                        val res = app.api.uploadFile(name, type, Base64.encodeToString(bytes, Base64.NO_WRAP))
                        added += LiforaJson.decodeFromJsonElement(Attachment.serializer(), res)
                    } catch (e: ApiError) { if (e.status == 0) queue() else throw e }
                } catch (e: ApiError) {
                    app.toast(if (e.status == 0) "Could not upload $name" else e.message ?: "Could not upload $name")
                } catch (e: Exception) {
                    app.toast(e.message?.takeIf { it.isNotEmpty() } ?: "Could not upload $name")
                }
            }
            if (added.isNotEmpty()) onChange(latest + added)
            busy = false
        }
    }
    fun remove(a: Attachment) {
        app.scope.launch {
            val ok = app.ask(
                "Remove ${a.name}?", if (a.pending == true) "The file is removed from this phone before it is uploaded." else "The file is deleted from your account.",
                ok = "Remove", danger = true,
            )
            if (!ok) return@launch
            if (a.pending == true) app.outbox.remove(a.id).also { app.outbox.refreshCount(app.user.id) }
            else try { app.api.deleteFile(a.id) } catch (_: Exception) {}
            onChange(latest.filter { it.id != a.id }.ifEmpty { null })
        }
    }
    Field("Attachments") {
        Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            for (a in value) Row(Modifier.fillMaxWidth().heightIn(min = Space.tap), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                Icon(if (a.type.startsWith("image/")) Icons.Outlined.Image else Icons.Outlined.Description, null, Modifier.size(18.dp), tint = Lc.muted)
                Column(Modifier.weight(1f).clickable(enabled = a.pending != true, role = Role.Button) {
                    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(app.api.fileUrl(a.id))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }) {
                    Text(a.name, style = MaterialTheme.typography.bodyMedium, color = if (a.pending == true) Lc.muted else Lc.accent)
                    Text(if (a.pending == true) "Waiting to upload" else fmtSize(a.size), style = MaterialTheme.typography.bodySmall, color = Lc.muted)
                }
                IconButton({ remove(a) }, Modifier.size(Space.tap)) { Icon(Icons.Outlined.Close, contentDescription = "Remove ${a.name}", tint = Lc.muted) }
            }
            SecondaryButton(if (busy) "Uploading\u2026" else "Attach file or photo", { picker.launch("*/*") }, enabled = !busy, icon = Icons.Outlined.AttachFile)
            Note("Bills, receipts, warranty cards. Up to 3 MB each.")
        }
    }
}
