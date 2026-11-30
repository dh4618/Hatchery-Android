package io.github.dh4618.hatchery.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.dh4618.hatchery.core.Backup
import io.github.dh4618.hatchery.model.BackupSheet
import io.github.dh4618.hatchery.model.LocalWorld

/** Export and restore. A backup is one JSON file — the same file the iOS app writes, so a
 *  backup moves between the two. Exporting offers it as text to copy and as a file to save;
 *  restoring takes either. */
@Composable
fun BackupScreen(kind: BackupSheet) {
    val model = LocalModel.current
    val lang = LocalLang.current
    val export = kind == BackupSheet.EXPORT
    SheetScreen(
        title = lang.t(if (export) "backup.exportTitle" else "backup.restoreTitle"),
        onClose = { model.backup = null },
        closeLabel = lang.t(if (export) "common.done" else "common.cancel"),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (export) ExportPane() else RestorePane()
        }
    }
}

@Composable
private fun ExportPane() {
    val model = LocalModel.current
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    val context = LocalContext.current
    val text = remember { model.backupText() }
    var copied by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf<Boolean?>(null) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null || text == null) return@rememberLauncherForActivityResult
        saved = runCatching {
            context.contentResolver.openOutputStream(uri)?.use { it.write(text.encodeToByteArray()) } ?: error("no stream")
        }.isSuccess
    }
    Hint(lang.t("backup.exportHint"))
    val shape = RoundedCornerShape(12.dp)
    Box(Modifier.fillMaxWidth().heightIn(max = 260.dp).clip(shape).background(p.bgColor).border(1.dp, p.lineColor, shape)) {
        SelectionContainer(Modifier.verticalScroll(rememberScrollState()).padding(10.dp)) {
            Text(text ?: lang.t("backup.exportFailed"), style = p.mono(12))
        }
    }
    if (text != null) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            QuietButton(
                lang.t(if (copied) "backup.copied" else "backup.copyText"),
                {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText(lang.t("app.name"), text))
                    copied = true
                },
                Modifier.weight(1f), icon = Icons.Outlined.ContentCopy,
            )
            FilledButton({ save.launch("hatchery-backup-${world.today}.json") }, Modifier.weight(1f)) {
                androidx.compose.material3.Icon(Icons.Outlined.SaveAlt, null, tint = p.onAccentColor, modifier = Modifier.padding(end = 2.dp))
                FilledText(lang.t("backup.downloadFile"))
            }
        }
        if (saved == false) Text(lang.t("backup.exportFailed"), style = p.ui(12).copy(color = p.dangerColor))
    }
}

@Composable
private fun RestorePane() {
    val model = LocalModel.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    val context = LocalContext.current
    val text = rememberTextFieldState()
    var status by remember { mutableStateOf<String?>(null) }
    var pending by remember { mutableStateOf<Backup?>(null) }
    val read = { raw: String ->
        val backup = Backup.read(raw)
        if (backup == null) {
            status = lang.t("backup.invalidJson")
        } else {
            status = null
            pending = backup
        }
    }
    val choose = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val raw = runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } }.getOrNull()
        if (raw == null) {
            status = lang.t("backup.invalidJson")
        } else {
            text.setTextAndPlaceCursorAtEnd(raw)
            read(raw)
        }
    }
    Hint(lang.t("backup.restoreHint"))
    InputBox(text, lang.t("backup.pastePlaceholder"), singleLine = false, minHeight = 170, mono = true)
    status?.let { Text(it, style = p.ui(12).copy(color = p.dangerColor)) }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        QuietButton(lang.t("backup.chooseFile"), { choose.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }, Modifier.weight(1f), icon = Icons.Outlined.FolderOpen)
        FilledButton(lang.t("common.restore"), { read(text.text.toString()) }, Modifier.weight(1f), enabled = text.text.isNotBlank())
    }
    pending?.let { backup ->
        AlertDialog(
            onDismissRequest = { pending = null },
            containerColor = p.surfaceColor,
            text = { Text(lang.t("backup.restoreConfirm"), style = p.ui(15)) },
            confirmButton = {
                TextButton(onClick = {
                    pending = null
                    if (model.restore(backup)) model.backup = null else status = lang.t("backup.restoreFailed")
                }) { Text(lang.t("common.restore"), style = p.ui(14, FontWeight.SemiBold).copy(color = p.dangerColor)) }
            },
            dismissButton = {
                TextButton(onClick = { pending = null }) { Text(lang.t("common.cancel"), style = p.ui(14).copy(color = p.mutedColor)) }
            },
        )
    }
}
