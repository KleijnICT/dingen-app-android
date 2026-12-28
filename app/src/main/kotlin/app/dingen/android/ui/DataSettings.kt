package app.dingen.android.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import app.dingen.android.R
import app.dingen.android.data.Repository
import app.dingen.android.ui.theme.DingenTheme
import app.dingen.android.ui.theme.Space
import app.dingen.android.ui.theme.Type
import app.dingen.core.obj
import app.dingen.core.Backup
import app.dingen.core.parseJsonOrNull
import androidx.compose.material3.TextButton
import app.dingen.core.sync.ApiResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.time.LocalDate

/**
 * Data (api.md 5.9, 5.10): export everything the user owns to a JSON file,
 * and import such a file (merge, or only into an empty account). Importing
 * from TickTick, Todoist or CSV is the command-line tool `dingen-import`,
 * not part of the app (api.md 5.11).
 */
@Composable
fun DataSettings(repository: Repository) {
    if (repository.standalone) StandaloneData(repository) else ServerData(repository)
}

/**
 * Data without a server (standalone.md §4, texts of 12.2): the app writes
 * the export file from its replica and reads a file into it itself.
 */
@Composable
private fun StandaloneData(repository: Repository) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var exported by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<Pair<android.net.Uri, String>?>(null) }
    val colors = DingenTheme.colors
    val notJson = stringResource(R.string.data_import_not_json)
    val oldFormat = stringResource(R.string.data_import_old_format)

    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            withContext(Dispatchers.IO) {
                val file = repository.exportFile()
                if (file != null) context.contentResolver.openOutputStream(uri)?.use { it.write(file.toString().toByteArray()) }
            }
            exported = true
            busy = false
        }
    }
    val choose = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val name = context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        } ?: uri.lastPathSegment ?: ""
        pending = uri to name
    }
    pending?.let { (uri, name) ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { pending = null },
            text = { Text(stringResource(R.string.data_import_confirm, name)) },
            confirmButton = {
                TextButton(onClick = {
                    pending = null
                    busy = true
                    message = null
                    scope.launch {
                        val text = withContext(Dispatchers.IO) { runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } }.getOrNull() }
                        val json = text?.let { parseJsonOrNull(it) }
                        val result = if (json == null) null else repository.importLocal(json)
                        failed = result !is Backup.ImportResult.Ok
                        message = when (result) {
                            is Backup.ImportResult.Ok -> context.getString(R.string.data_import_done, result.total.created, result.total.updated, result.total.unchanged)
                            is Backup.ImportResult.Refused -> context.getString(
                                R.string.data_import_failed,
                                if (result.oldFormat) oldFormat else context.getString(R.string.data_import_invalid, result.issues.take(3).joinToString("; ")),
                            )
                            null -> context.getString(R.string.data_import_failed, notJson)
                        }
                        busy = false
                    }
                }, modifier = Modifier.testTag("data-import-confirm")) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { pending = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        PageTitle(stringResource(R.string.settings_data))
        SectionHeading(stringResource(R.string.data_export_title))
        Text(stringResource(R.string.standalone_export_intro), style = Type.sm, color = colors.muted, modifier = Modifier.padding(horizontal = Space.rowX))
        Button(enabled = !busy, onClick = { export.launch(Backup.fileName(LocalDate.now().toString())) }, modifier = Modifier.padding(horizontal = Space.rowX, vertical = Space.s2).testTag("data-export")) {
            Text(stringResource(R.string.data_export_button))
        }
        if (exported) Text(stringResource(R.string.data_exported), style = Type.sm, color = colors.ok, modifier = Modifier.padding(horizontal = Space.rowX))

        SectionHeading(stringResource(R.string.data_import_title))
        Text(stringResource(R.string.data_import_intro), style = Type.sm, color = colors.muted, modifier = Modifier.padding(horizontal = Space.rowX))
        Button(enabled = !busy, onClick = { choose.launch(arrayOf("application/json", "text/plain", "*/*")) }, modifier = Modifier.padding(horizontal = Space.rowX, vertical = Space.s2).testTag("data-import")) {
            Text(stringResource(R.string.data_import_button))
        }
        message?.let {
            Text(it, style = Type.sm, color = if (failed) colors.red else colors.fg, modifier = Modifier.padding(horizontal = Space.rowX, vertical = Space.s2).testTag("data-imported"))
        }
    }
}

@Composable
private fun ServerData(repository: Repository) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<JsonObject?>(null) }
    var exported by remember { mutableStateOf(false) }
    var merge by remember { mutableStateOf(true) }
    val colors = DingenTheme.colors

    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        error = null
        scope.launch {
            val answer = repository.call("GET", "/api/export")
            if (answer is ApiResult.Ok) {
                withContext(Dispatchers.IO) { context.contentResolver.openOutputStream(uri)?.use { it.write(answer.value.toString().toByteArray()) } }
                exported = true
            } else {
                error = errorCode(answer)
            }
            busy = false
        }
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        error = null
        result = null
        scope.launch {
            val text = withContext(Dispatchers.IO) { context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } }
            val json = text?.let { parseJsonOrNull(it) as? JsonObject }
            if (json == null) {
                error = "invalid_export"
            } else {
                val answer = repository.call("POST", "/api/import?mode=" + if (merge) "merge" else "reject", json)
                if (answer is ApiResult.Ok) {
                    result = answer.value
                    // The imported changes come with the next pull.
                    repository.syncNow()
                } else {
                    error = errorCode(answer)
                }
            }
            busy = false
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        PageTitle(stringResource(R.string.settings_data))
        SectionHeading(stringResource(R.string.data_export_title))
        Text(stringResource(R.string.data_export_intro), style = Type.sm, color = colors.muted, modifier = Modifier.padding(horizontal = Space.rowX))
        Button(enabled = !busy, onClick = { export.launch(Backup.fileName(LocalDate.now().toString())) }, modifier = Modifier.padding(horizontal = Space.rowX, vertical = Space.s2).testTag("data-export")) {
            Text(stringResource(R.string.data_export_button))
        }
        if (exported) Text(stringResource(R.string.data_exported), style = Type.sm, color = colors.ok, modifier = Modifier.padding(horizontal = Space.rowX))

        SectionHeading(stringResource(R.string.data_import_title))
        Text(stringResource(R.string.data_import_intro), style = Type.sm, color = colors.muted, modifier = Modifier.padding(horizontal = Space.rowX))
        Row(Modifier.padding(horizontal = Space.rowX, vertical = Space.s2)) {
            FilterChip(selected = merge, onClick = { merge = true }, label = { Text(stringResource(R.string.data_mode_merge)) })
            FilterChip(selected = !merge, onClick = { merge = false }, label = { Text(stringResource(R.string.data_mode_reject)) }, modifier = Modifier.padding(start = Space.s2))
        }
        Button(enabled = !busy, onClick = { import.launch(arrayOf("application/json", "text/plain", "*/*")) }, modifier = Modifier.padding(horizontal = Space.rowX).testTag("data-import")) {
            Text(stringResource(R.string.data_import_button))
        }
        error?.let {
            Text(
                when (it) {
                    "invalid_export" -> stringResource(R.string.data_error_invalid)
                    "account_not_empty" -> stringResource(R.string.data_error_not_empty)
                    "too_large" -> stringResource(R.string.data_error_too_large)
                    "space_access" -> stringResource(R.string.data_error_space)
                    else -> apiErrorText(it)
                },
                style = Type.sm,
                color = colors.red,
                modifier = Modifier.padding(horizontal = Space.rowX, vertical = Space.s2),
            )
        }
        result?.obj("total")?.let { total ->
            fun n(key: String) = (total[key] as? JsonPrimitive)?.content?.toIntOrNull() ?: 0
            Text(
                stringResource(R.string.data_imported, n("created"), n("updated"), n("unchanged"), n("skipped")),
                style = Type.sm,
                color = colors.fg,
                modifier = Modifier.padding(horizontal = Space.rowX, vertical = Space.s2).testTag("data-imported"),
            )
        }
        SectionHeading(stringResource(R.string.data_importers_title))
        Text(stringResource(R.string.data_importers_text), style = Type.sm, color = colors.muted, modifier = Modifier.padding(horizontal = Space.rowX).padding(bottom = Space.s6))
    }
}
