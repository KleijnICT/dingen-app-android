package app.dingen.android.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.dingen.android.DingenApplication
import app.dingen.android.R
import app.dingen.android.data.CalendarError
import app.dingen.android.data.CalendarInfo
import app.dingen.android.data.Snapshot
import app.dingen.android.ui.theme.DingenTheme
import app.dingen.android.ui.theme.Space
import app.dingen.android.ui.theme.Type
import app.dingen.core.jsonObjectOf
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive

/** The text for an error code of the calendar endpoints. */
@Composable
fun calendarErrorText(code: String): String = stringResource(
    when (code) {
        "invalid_url" -> R.string.calendar_error_invalid_url
        "feed_unreachable" -> R.string.calendar_error_unreachable
        "feed_invalid" -> R.string.calendar_error_invalid
        "feed_too_large" -> R.string.calendar_error_too_large
        "invalid_body" -> R.string.calendar_error_body
        "network" -> R.string.error_unreachable
        else -> R.string.error_unexpected
    },
)

/** Colour swatches, the neutral one first. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorPicker(color: String?, onPick: (String?) -> Unit) {
    val colors = DingenTheme.colors
    FlowRow(Modifier.padding(horizontal = Space.s5, vertical = Space.s2), horizontalArrangement = Arrangement.spacedBy(Space.s2), verticalArrangement = Arrangement.spacedBy(Space.s2)) {
        for (id in listOf<String?>(null) + AREA_COLOR_IDS) {
            val name = id ?: stringResource(R.string.area_default)
            Box(
                Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    // The default look is an empty ring, so it differs from gray.
                    .background(if (id == null) androidx.compose.ui.graphics.Color.Transparent else colors.area[id] ?: colors.muted)
                    .border(if (color == id) 3.dp else if (id == null) 2.dp else 0.dp, if (color == id) colors.fg else colors.muted, CircleShape)
                    .clickable { onPick(id) }
                    .semantics { contentDescription = name },
            )
        }
    }
}

/**
 * Calendars (api.md 2.2): the feeds whose appointments show in Today and
 * Upcoming. Add with a name and the secret iCal address, then rename,
 * recolour, tie to an area or remove. The address is never shown again,
 * only its host.
 */
@Composable
fun CalendarSettings(snapshot: Snapshot) {
    val calendars = (LocalContext.current.applicationContext as DingenApplication).calendars
    val scope = rememberCoroutineScope()
    var list by remember { mutableStateOf<List<CalendarInfo>?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<CalendarInfo?>(null) }
    var removing by remember { mutableStateOf<CalendarInfo?>(null) }
    var name by rememberSaveable { mutableStateOf("") }
    var url by rememberSaveable { mutableStateOf("") }
    var color by rememberSaveable { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var addError by remember { mutableStateOf<String?>(null) }
    val colors = DingenTheme.colors

    suspend fun reload() {
        calendars.list().onSuccess {
            list = it
            loadError = null
        }.onFailure { loadError = (it as? CalendarError)?.code ?: "unexpected" }
    }
    LaunchedEffect(Unit) { reload() }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        PageTitle(stringResource(R.string.settings_calendars))
        Text(stringResource(R.string.calendar_intro), style = Type.sm, color = colors.muted, modifier = Modifier.padding(horizontal = Space.rowX))
        loadError?.let { Text(calendarErrorText(it), style = Type.sm, color = colors.red, modifier = Modifier.padding(horizontal = Space.rowX, vertical = Space.s2)) }
        val current = list
        if (current != null && current.isEmpty()) {
            Text(stringResource(R.string.calendar_none), style = Type.md, color = colors.muted, modifier = Modifier.padding(horizontal = Space.rowX, vertical = Space.s3))
        }
        for (calendar in current.orEmpty()) {
            Row(
                Modifier.fillMaxWidth().clickable { editing = calendar }.heightIn(min = 56.dp).padding(horizontal = Space.rowX).testTag("calendar-row"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(12.dp).clip(CircleShape).background(colors.area[calendar.color] ?: colors.muted))
                Spacer(Modifier.width(Space.rowGap))
                Column(Modifier.weight(1f)) {
                    Text(calendar.name, style = Type.md, color = colors.fg)
                    val area = calendar.areaId?.let { snapshot.account.areasById[it]?.title }
                    Text(listOfNotNull(calendar.host, area).joinToString(" · "), style = Type.xs, color = colors.muted)
                }
            }
        }

        SectionHeading(stringResource(R.string.calendar_add))
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(100) },
            label = { Text(stringResource(R.string.calendar_name_placeholder)) },
            singleLine = true,
            enabled = !busy,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth().padding(horizontal = Space.rowX).testTag("calendar-name"),
        )
        OutlinedTextField(
            value = url,
            onValueChange = { url = it.trim() },
            label = { Text(stringResource(R.string.calendar_url_placeholder)) },
            singleLine = true,
            enabled = !busy,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            modifier = Modifier.fillMaxWidth().padding(horizontal = Space.rowX, vertical = Space.s2).testTag("calendar-url"),
        )
        ColorPicker(color) { color = it }
        addError?.let { Text(calendarErrorText(it), style = Type.sm, color = colors.red, modifier = Modifier.padding(horizontal = Space.rowX)) }
        Button(
            enabled = !busy && name.isNotBlank() && url.isNotBlank(),
            onClick = {
                busy = true
                addError = null
                scope.launch {
                    calendars.add(name.trim(), url, color, null)
                        .onSuccess {
                            name = ""
                            url = ""
                            color = null
                            reload()
                        }
                        .onFailure { addError = (it as? CalendarError)?.code ?: "unexpected" }
                    busy = false
                }
            },
            modifier = Modifier.padding(horizontal = Space.rowX, vertical = Space.s3).testTag("calendar-add"),
        ) { Text(stringResource(if (busy) R.string.calendar_checking else R.string.calendar_add)) }
        Text(stringResource(R.string.calendar_help), style = Type.xs, color = colors.muted, modifier = Modifier.padding(horizontal = Space.rowX).padding(bottom = Space.s6))
    }

    editing?.let { calendar ->
        CalendarSheet(calendar, snapshot, onChange = { fields ->
            scope.launch {
                calendars.change(calendar.id, fields).onFailure { loadError = (it as? CalendarError)?.code }
                reload()
                editing = list?.firstOrNull { it.id == calendar.id }
            }
        }, onRemove = {
            editing = null
            removing = calendar
        }, onDismiss = { editing = null })
    }
    removing?.let { calendar ->
        ConfirmDialog(stringResource(R.string.calendar_remove_question, calendar.name), null, stringResource(R.string.calendar_remove), onConfirm = {
            scope.launch {
                calendars.remove(calendar.id).onFailure { loadError = (it as? CalendarError)?.code }
                reload()
            }
        }, onDismiss = { removing = null })
    }
}

@Composable
private fun CalendarSheet(calendar: CalendarInfo, snapshot: Snapshot, onChange: (kotlinx.serialization.json.JsonObject) -> Unit, onRemove: () -> Unit, onDismiss: () -> Unit) {
    var name by remember(calendar.id) { mutableStateOf(calendar.name) }
    Sheet(calendar.name, onDismiss) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(100) },
            label = { Text(stringResource(R.string.calendar_rename)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = Space.s5),
        )
        TextButton(
            enabled = name.isNotBlank() && name.trim() != calendar.name,
            onClick = { onChange(jsonObjectOf("name" to JsonPrimitive(name.trim()))) },
            modifier = Modifier.padding(horizontal = Space.s3),
        ) { Text(stringResource(R.string.save)) }
        ColorPicker(calendar.color) { onChange(jsonObjectOf("color" to (it?.let { c -> JsonPrimitive(c) } ?: JsonNull))) }
        Text(stringResource(R.string.calendar_area), style = Type.section, color = DingenTheme.colors.muted, modifier = Modifier.padding(horizontal = Space.s5, vertical = Space.s2))
        SheetRow(stringResource(R.string.calendar_area_none), { onChange(jsonObjectOf("areaId" to JsonNull)) }, selected = calendar.areaId == null)
        for (area in snapshot.containers.areas) {
            SheetRow(area.title.ifBlank { stringResource(R.string.untitled) }, { onChange(jsonObjectOf("areaId" to JsonPrimitive(area.id))) }, selected = calendar.areaId == area.id,
                leading = { AreaMark(area, DingenTheme.colors.area[area.color] ?: DingenTheme.colors.muted, 18.dp) })
        }
        Text(stringResource(R.string.calendar_area_hint), style = Type.xs, color = DingenTheme.colors.muted, modifier = Modifier.padding(horizontal = Space.s5))
        SheetRow(stringResource(R.string.calendar_remove), onRemove, destructive = true)
    }
}
