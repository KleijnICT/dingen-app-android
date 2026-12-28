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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.NotInterested
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.WbTwilight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import app.dingen.android.R
import app.dingen.android.data.Snapshot
import app.dingen.android.ui.theme.DingenTheme
import app.dingen.android.ui.theme.Space
import app.dingen.android.ui.theme.Type
import app.dingen.core.Dates
import app.dingen.core.Dayparts
import app.dingen.core.Durations
import app.dingen.core.MoveTarget
import app.dingen.core.RepeatRule
import app.dingen.core.When
import app.dingen.core.jsonObjectOf
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

// --- Building blocks -----------------------------------------------------------

/** A bottom sheet with a title, as the web app's phone layout uses for its menus. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheet(title: String?, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = DingenTheme.colors.surface,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(bottom = Space.s4),
        ) {
            if (title != null) {
                Text(title, style = Type.section, color = DingenTheme.colors.muted, modifier = Modifier.padding(horizontal = Space.s5, vertical = Space.s2))
            }
            content()
        }
    }
}

/** One choice in a sheet: an icon, a label and a check when it is the current one. */
@Composable
fun SheetRow(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    tint: Color = DingenTheme.colors.muted,
    selected: Boolean = false,
    detail: String? = null,
    indent: Int = 0,
    destructive: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
) {
    val colors = DingenTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(start = Space.s5 + (indent * 20).dp, end = Space.s5),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when {
            leading != null -> {
                Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) { leading() }
                Spacer(Modifier.width(Space.rowGap))
            }
            icon != null -> {
                Icon(icon, contentDescription = null, tint = if (destructive) colors.red else tint, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(Space.rowGap))
            }
        }
        Text(
            label,
            style = Type.md,
            color = if (destructive) colors.red else colors.fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (detail != null) Text(detail, style = Type.sm, color = colors.muted)
        if (selected) Icon(Icons.Outlined.Check, contentDescription = null, tint = colors.accent, modifier = Modifier.padding(start = Space.s2).size(20.dp))
    }
}

@Composable
fun ConfirmDialog(title: String, text: String?, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = text?.let { { Text(it) } },
        confirmButton = {
            TextButton(onClick = {
                onDismiss()
                onConfirm()
            }, modifier = Modifier.testTag("confirm")) { Text(confirm, color = DingenTheme.colors.red) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** A dialog with one text field, for names. */
@Composable
fun TextDialog(title: String, initial: String, label: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf(initial) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(label) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = {
                    onDismiss()
                    onSave(text.trim())
                }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus).testTag("text-dialog-field"),
            )
        },
        confirmButton = {
            TextButton(onClick = {
                onDismiss()
                onSave(text.trim())
            }, modifier = Modifier.testTag("text-dialog-save")) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

private fun epochMillis(date: String): Long =
    LocalDate.parse(date).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private fun dateOf(millis: Long): String = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().toString()

/**
 * The date picker; [onPick] gets an ISO date.
 *
 * Material's DatePicker is at least 360 dp wide with 40 dp day cells, and
 * its DatePickerDialog forces that width. On a phone 320 dp wide (the Jelly
 * Star) the dialog ran 20 dp off each side: the first column of days and the
 * OK button were cut off, and the height did not fit either. So the picker
 * sits in a dialog of our own, laid out at its own size and scaled down to
 * fit ([fitScale]); taps are scaled with it, so a day is where it shows.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateDialog(initial: String?, today: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val state = rememberDatePickerState(initialSelectedDateMillis = epochMillis(initial ?: today))
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
    ) {
        androidx.compose.material3.Surface(
            shape = androidx.compose.material3.DatePickerDefaults.shape,
            color = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = androidx.compose.material3.DatePickerDefaults.TonalElevation,
            modifier = Modifier.padding(Space.s3).shrinkToFit(PICKER_WIDTH, PICKER_HEIGHT).testTag("date-dialog"),
        ) {
            Column {
                DatePicker(state = state)
                Row(Modifier.align(Alignment.End).padding(start = Space.s3, end = Space.s3, bottom = Space.s2)) {
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
                    TextButton(onClick = {
                        onDismiss()
                        state.selectedDateMillis?.let { onPick(dateOf(it)) }
                    }, modifier = Modifier.testTag("date-ok")) { Text(stringResource(R.string.ok)) }
                }
            }
        }
    }
}

/** The size Material lays its date picker dialog out at. */
private val PICKER_WIDTH = 360.dp
private val PICKER_HEIGHT = 568.dp

/** How much content of [width] x [height] is scaled down to fit [maxWidth] x [maxHeight]: never up. */
internal fun fitScale(width: Int, height: Int, maxWidth: Int, maxHeight: Int): Float {
    if (width <= 0 || height <= 0) return 1f
    val byWidth = if (maxWidth == androidx.compose.ui.unit.Constraints.Infinity) 1f else maxWidth.toFloat() / width
    val byHeight = if (maxHeight == androidx.compose.ui.unit.Constraints.Infinity) 1f else maxHeight.toFloat() / height
    return minOf(1f, byWidth, byHeight)
}

/**
 * Lays the content out at most [width] x [height] (its own size, not the
 * screen's) and scales it down when that is more than there is room for.
 */
private fun Modifier.shrinkToFit(width: androidx.compose.ui.unit.Dp, height: androidx.compose.ui.unit.Dp): Modifier =
    this.layout { measurable, constraints ->
        val placeable = measurable.measure(androidx.compose.ui.unit.Constraints(maxWidth = width.roundToPx(), maxHeight = height.roundToPx()))
        val scale = fitScale(placeable.width, placeable.height, constraints.maxWidth, constraints.maxHeight)
        val w = (placeable.width * scale).roundToInt()
        val h = (placeable.height * scale).roundToInt()
        layout(w, h) {
            // Scaled about its centre, so shift it to fill the smaller box.
            placeable.placeWithLayer((w - placeable.width) / 2, (h - placeable.height) / 2) {
                scaleX = scale
                scaleY = scale
            }
        }
    }

/** The platform time picker; [onPick] gets `HH:mm`. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeDialog(initial: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val hour = initial.substringBefore(':').toIntOrNull() ?: 9
    val minute = initial.substringAfter(':').toIntOrNull() ?: 0
    val state = rememberTimePickerState(initialHour = hour, initialMinute = minute, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { TimePicker(state = state) },
        confirmButton = {
            TextButton(onClick = {
                onDismiss()
                onPick("%02d:%02d".format(state.hour, state.minute))
            }, modifier = Modifier.testTag("time-ok")) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

// --- When ---------------------------------------------------------------------------

/** "Next week": the shared rule of conformance/today.json. */
fun nextWeek(today: String): String = app.dingen.core.TodayRules.nextWeek(today)

fun whenDate(date: String): JsonObject = jsonObjectOf("kind" to JsonPrimitive("date"), "date" to JsonPrimitive(date))
fun whenKind(kind: String): JsonObject = jsonObjectOf("kind" to JsonPrimitive(kind))

/**
 * When: Inbox, Today, This Evening, Tomorrow, Next week, Anytime, Someday or
 * a date. Today and This Evening stand next to each other; under a later
 * date one switch plans the task for that evening. [onPick] gets the when,
 * the daypart (`evening` or null) and whether the choice closes the sheet (a
 * later date keeps it open, so Evening can follow).
 */
@Composable
fun WhenSheet(
    current: When,
    daypart: String?,
    today: String,
    forProject: Boolean,
    onPick: (whenValue: JsonObject, daypart: String?, close: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = DingenTheme.colors
    var pickingDate by remember { mutableStateOf(false) }
    val date = (current as? When.OnDate)?.date
    val choices = WhenChoices.of(current, daypart, today, forProject)
    fun pick(c: WhenChoices.Choice) = onPick(c.date?.let { whenDate(it) } ?: whenKind(c.kind!!), c.daypart, c.close)

    @Composable
    fun row(c: WhenChoices.Choice, modifier: Modifier = Modifier) {
        when (c.key) {
            WhenChoices.Key.INBOX -> SheetRow(stringResource(R.string.list_inbox), { pick(c) }, modifier, icon = Icons.Outlined.Inbox, tint = colors.inbox, selected = c.active)
            WhenChoices.Key.TODAY -> SheetRow(stringResource(R.string.date_today), { pick(c) }, modifier.testTag("when-today"), icon = Icons.Outlined.Star, tint = colors.today, selected = c.active)
            WhenChoices.Key.EVENING -> SheetRow(stringResource(R.string.when_evening), { pick(c) }, modifier.testTag("when-evening"), icon = Icons.Outlined.DarkMode, tint = colors.evening, selected = c.active)
            WhenChoices.Key.TOMORROW -> SheetRow(stringResource(R.string.date_tomorrow), { pick(c) }, modifier.testTag("when-tomorrow"), icon = Icons.Outlined.WbTwilight, tint = colors.upcoming, selected = c.active)
            WhenChoices.Key.NEXT_WEEK -> SheetRow(stringResource(R.string.when_next_week), { pick(c) }, modifier, icon = Icons.AutoMirrored.Outlined.ArrowForward, tint = colors.upcoming, selected = c.active)
            WhenChoices.Key.ANYTIME -> SheetRow(stringResource(R.string.list_anytime), { pick(c) }, modifier, icon = Icons.Outlined.Layers, tint = colors.accent, selected = c.active)
            WhenChoices.Key.SOMEDAY -> SheetRow(stringResource(R.string.list_someday), { pick(c) }, modifier, icon = Icons.Outlined.Inventory2, tint = colors.someday, selected = c.active)
        }
    }

    Sheet(stringResource(R.string.field_when), onDismiss) {
        val evening = choices.firstOrNull { it.key == WhenChoices.Key.EVENING }
        for (c in choices) {
            when {
                c.key == WhenChoices.Key.EVENING -> Unit
                // Today and This Evening: two choices for the same day, side by side.
                c.key == WhenChoices.Key.TODAY && evening != null -> Row(Modifier.fillMaxWidth()) {
                    row(c, Modifier.weight(1f))
                    row(evening, Modifier.weight(1f))
                }
                else -> row(c)
            }
        }
        val tomorrow = Dates.addDays(today, 1)
        val monday = nextWeek(today)
        SheetRow(
            stringResource(R.string.when_pick_date),
            { pickingDate = true },
            icon = Icons.Outlined.CalendarMonth,
            detail = date?.takeIf { it > today && it != tomorrow && it != monday }?.let { formatDate(it, today) },
            modifier = Modifier.testTag("when-pick-date"),
        )
        if (date != null && WhenChoices.showsEveningSwitch(current, today, forProject)) {
            // Under a later date: plan the task for the evening of that day.
            val on = Dayparts.eveningOnly(daypart) != null
            FilterChip(
                selected = on,
                onClick = { onPick(whenDate(date), if (on) null else Dayparts.EVENING, true) },
                label = { Text(stringResource(R.string.daypart_evening)) },
                leadingIcon = { Icon(Icons.Outlined.DarkMode, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.padding(horizontal = Space.s5, vertical = Space.s2).testTag("daypart-evening"),
            )
        }
    }
    if (pickingDate) {
        DateDialog(date, today, onPick = {
            val c = WhenChoices.picked(it, daypart, today, forProject)
            onPick(whenDate(it), c.daypart, c.close)
        }, onDismiss = { pickingDate = false })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DurationSheet(current: Int?, onPick: (Int?) -> Unit, onDismiss: () -> Unit) {
    var draft by rememberSaveable { mutableStateOf(current?.takeIf { it !in Durations.CHOICES }?.toString() ?: "") }
    val parsed = Durations.parse(draft)
    Sheet(stringResource(R.string.field_duration), onDismiss) {
        FlowRow(Modifier.padding(horizontal = Space.s5), horizontalArrangement = Arrangement.spacedBy(Space.s2)) {
            for (choice in Durations.CHOICES) {
                FilterChip(selected = current == choice, onClick = {
                    onPick(choice)
                    onDismiss()
                }, label = { Text(formatDuration(choice)) })
            }
        }
        OutlinedTextField(
            value = draft,
            onValueChange = { draft = it },
            label = { Text(stringResource(R.string.duration_custom)) },
            placeholder = { Text("45m, 1h30") },
            singleLine = true,
            isError = draft.isNotBlank() && parsed == null,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = {
                if (parsed != null) {
                    onPick(parsed)
                    onDismiss()
                }
            }),
            modifier = Modifier.fillMaxWidth().padding(horizontal = Space.s5, vertical = Space.s3).testTag("duration-field"),
        )
        if (current != null) {
            SheetRow(stringResource(R.string.duration_clear), {
                onPick(null)
                onDismiss()
            }, icon = Icons.Outlined.NotInterested)
        }
    }
}

// --- Reminder ---------------------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReminderSheet(daysBefore: Int?, time: String?, suggested: String, onPick: (Int?, String?) -> Unit, onDismiss: () -> Unit) {
    var days by rememberSaveable { mutableStateOf(daysBefore ?: 0) }
    var picking by remember { mutableStateOf(false) }
    Sheet(stringResource(R.string.field_reminder), onDismiss) {
        Text(stringResource(R.string.reminder_days_label), style = Type.sm, color = DingenTheme.colors.muted, modifier = Modifier.padding(horizontal = Space.s5))
        FlowRow(Modifier.padding(horizontal = Space.s5, vertical = Space.s2), horizontalArrangement = Arrangement.spacedBy(Space.s2)) {
            for (n in listOf(0, 1, 2, 3, 7)) {
                FilterChip(selected = days == n, onClick = {
                    days = n
                    // With a time already set, the new day applies at once.
                    if (time != null) onPick(n, time)
                }, label = {
                    Text(if (n == 0) stringResource(R.string.reminder_on_the_day) else androidx.compose.ui.res.pluralStringResource(R.plurals.reminder_days, n, n))
                })
            }
        }
        SheetRow(stringResource(R.string.reminder_pick_time), { picking = true }, detail = time, modifier = Modifier.testTag("reminder-time"))
        if (daysBefore != null) {
            SheetRow(stringResource(R.string.reminder_clear), {
                onPick(null, null)
                onDismiss()
            }, icon = Icons.Outlined.NotInterested)
        }
    }
    if (picking) {
        TimeDialog(time ?: suggested, onPick = {
            onPick(days, it)
            onDismiss()
        }, onDismiss = { picking = false })
    }
}

// --- Repeat -------------------------------------------------------------------------------

/** The repeat rule editor: every n units, weekdays, basis, start, until and deadline days. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RepeatSheet(rule: RepeatRule?, today: String, onSave: (JsonObject) -> Unit, onStop: (() -> Unit)?, onDismiss: () -> Unit) {
    val colors = DingenTheme.colors
    var every by rememberSaveable { mutableStateOf((rule?.every ?: 1).toString()) }
    var unit by rememberSaveable { mutableStateOf(rule?.unit?.name ?: RepeatRule.Unit.WEEK.name) }
    var weekdays by rememberSaveable { mutableStateOf(rule?.weekdays?.toList() ?: emptyList()) }
    var completion by rememberSaveable { mutableStateOf(rule?.basis == RepeatRule.Basis.COMPLETION) }
    var start by rememberSaveable { mutableStateOf(rule?.start ?: today) }
    var until by rememberSaveable { mutableStateOf(rule?.until) }
    var deadlineDays by rememberSaveable { mutableStateOf(rule?.deadlineDays?.toString() ?: "") }
    var picking by remember { mutableStateOf<String?>(null) }
    val everyValue = every.toIntOrNull()?.takeIf { it in 1..999 }
    val deadlineValue = deadlineDays.takeIf { it.isNotBlank() }?.toIntOrNull()
    val valid = everyValue != null && (deadlineDays.isBlank() || (deadlineValue != null && deadlineValue in 0..3650)) &&
        (until == null || until!! >= start)

    Sheet(stringResource(R.string.field_repeat), onDismiss) {
        Row(Modifier.padding(horizontal = Space.s5), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.repeat_every), style = Type.md, color = colors.fg)
            Spacer(Modifier.width(Space.s2))
            OutlinedTextField(
                value = every,
                onValueChange = { every = it.filter(Char::isDigit).take(3) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                modifier = Modifier.width(80.dp).testTag("repeat-every"),
            )
        }
        FlowRow(Modifier.padding(horizontal = Space.s5, vertical = Space.s2), horizontalArrangement = Arrangement.spacedBy(Space.s2)) {
            for (u in RepeatRule.Unit.entries) {
                val n = everyValue ?: 1
                val label = when (u) {
                    RepeatRule.Unit.DAY -> androidx.compose.ui.res.pluralStringResource(R.plurals.unit_days, n)
                    RepeatRule.Unit.WEEK -> androidx.compose.ui.res.pluralStringResource(R.plurals.unit_weeks, n)
                    RepeatRule.Unit.MONTH -> androidx.compose.ui.res.pluralStringResource(R.plurals.unit_months, n)
                    RepeatRule.Unit.YEAR -> androidx.compose.ui.res.pluralStringResource(R.plurals.unit_years, n)
                }
                FilterChip(selected = unit == u.name, onClick = { unit = u.name }, label = { Text(label) }, modifier = Modifier.testTag("repeat-unit-" + u.name.lowercase()))
            }
        }
        if (unit == RepeatRule.Unit.WEEK.name) {
            // Monday first; 0 is Sunday.
            val locale = currentLocale()
            FlowRow(Modifier.padding(horizontal = Space.s5), horizontalArrangement = Arrangement.spacedBy(Space.s1)) {
                for (day in listOf(1, 2, 3, 4, 5, 6, 0)) {
                    val name = java.time.DayOfWeek.of(if (day == 0) 7 else day).getDisplayName(java.time.format.TextStyle.SHORT, locale)
                    FilterChip(selected = day in weekdays, onClick = {
                        weekdays = if (day in weekdays) weekdays - day else (weekdays + day).sorted()
                    }, label = { Text(name) })
                }
            }
        }
        Row(Modifier.fillMaxWidth().clickable { completion = false }.padding(horizontal = Space.s4), verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = !completion, onClick = { completion = false })
            Text(stringResource(R.string.repeat_on_schedule), style = Type.md, color = colors.fg)
        }
        Row(Modifier.fillMaxWidth().clickable { completion = true }.padding(horizontal = Space.s4), verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = completion, onClick = { completion = true })
            Text(stringResource(R.string.repeat_after_completion_choice), style = Type.md, color = colors.fg)
        }
        SheetRow(stringResource(R.string.repeat_start), { picking = "start" }, detail = formatDate(start, today))
        SheetRow(stringResource(R.string.repeat_until_label), { picking = "until" }, detail = until?.let { formatDate(it, today) } ?: stringResource(R.string.repeat_no_end))
        if (until != null) SheetRow(stringResource(R.string.repeat_clear_until), { until = null }, icon = Icons.Outlined.NotInterested)
        OutlinedTextField(
            value = deadlineDays,
            onValueChange = { deadlineDays = it.filter(Char::isDigit).take(4) },
            label = { Text(stringResource(R.string.repeat_deadline_days)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
            modifier = Modifier.fillMaxWidth().padding(horizontal = Space.s5, vertical = Space.s2),
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = Space.s4), horizontalArrangement = Arrangement.End) {
            if (onStop != null) {
                TextButton(onClick = {
                    onDismiss()
                    onStop()
                }) { Text(stringResource(R.string.repeat_stop), color = colors.red) }
                Spacer(Modifier.weight(1f))
            }
            TextButton(enabled = valid, onClick = {
                val json = linkedMapOf<String, kotlinx.serialization.json.JsonElement>(
                    "every" to JsonPrimitive(everyValue!!),
                    "unit" to JsonPrimitive(unit.lowercase()),
                    "basis" to JsonPrimitive(if (completion) "completion" else "schedule"),
                    "start" to JsonPrimitive(start),
                )
                // Every key is present: the server checks the rule as a closed object.
                json["weekdays"] = JsonArray(if (unit == RepeatRule.Unit.WEEK.name) weekdays.map { JsonPrimitive(it) } else emptyList())
                json["until"] = until?.let { JsonPrimitive(it) } ?: JsonNull
                json["deadlineDays"] = deadlineValue?.let { JsonPrimitive(it) } ?: JsonNull
                onDismiss()
                onSave(JsonObject(json))
            }, modifier = Modifier.testTag("repeat-save")) { Text(stringResource(R.string.save)) }
        }
    }
    when (picking) {
        "start" -> DateDialog(start, today, onPick = { start = it }, onDismiss = { picking = null })
        "until" -> DateDialog(until ?: start, today, onPick = { until = it }, onDismiss = { picking = null })
    }
}

// --- Move ---------------------------------------------------------------------------------

/** Where a task can go: out of every project and area, an area, a project, or a heading in it. */
@Composable
fun MoveSheet(snapshot: Snapshot, currentProject: String?, currentHeading: String?, currentArea: String?, onPick: (MoveTarget) -> Unit, onDismiss: () -> Unit) {
    val colors = DingenTheme.colors
    val containers = snapshot.containers
    fun pick(target: MoveTarget) {
        onDismiss()
        onPick(target)
    }
    Sheet(stringResource(R.string.move_title), onDismiss) {
        SheetRow(stringResource(R.string.move_none), { pick(MoveTarget.None) }, icon = Icons.Outlined.NotInterested, selected = currentProject == null && currentArea == null)
        @Composable
        fun projectRows(projectId: String, title: String, color: Color, indent: Int) {
            SheetRow(title, { pick(MoveTarget.ToProject(projectId, null)) }, indent = indent, selected = currentProject == projectId && currentHeading == null,
                leading = { ProgressRing(containers.progressByProject[projectId] ?: 0.0, color, size = 16.dp) })
            for (heading in containers.headingsByProject[projectId] ?: emptyList()) {
                SheetRow(heading.title.ifBlank { stringResource(R.string.untitled) }, { pick(MoveTarget.ToProject(projectId, heading.id)) },
                    indent = indent + 1, selected = currentHeading == heading.id)
            }
        }
        for (project in containers.looseProjects) projectRows(project.id, project.title.ifBlank { stringResource(R.string.untitled) }, colors.accent, 0)
        for (area in containers.areas) {
            val color = colors.area[area.color] ?: colors.muted
            SheetRow(area.title.ifBlank { stringResource(R.string.untitled) }, { pick(MoveTarget.ToArea(area.id)) },
                selected = currentProject == null && currentArea == area.id, leading = { AreaMark(area, color, 18.dp) })
            for (project in containers.projectsByArea[area.id] ?: emptyList()) {
                projectRows(project.id, project.title.ifBlank { stringResource(R.string.untitled) }, color, 1)
            }
        }
    }
}

/** Where a project can go: an area, or no area. */
@Composable
fun ProjectAreaSheet(snapshot: Snapshot, current: String?, onPick: (String?) -> Unit, onDismiss: () -> Unit) {
    val colors = DingenTheme.colors
    Sheet(stringResource(R.string.project_move), onDismiss) {
        SheetRow(stringResource(R.string.project_no_area), {
            onDismiss()
            onPick(null)
        }, icon = Icons.Outlined.NotInterested, selected = current == null)
        for (area in snapshot.containers.areas) {
            SheetRow(area.title.ifBlank { stringResource(R.string.untitled) }, {
                onDismiss()
                onPick(area.id)
            }, selected = current == area.id, leading = { AreaMark(area, colors.area[area.color] ?: colors.muted, 18.dp) })
        }
    }
}

// --- Tags ---------------------------------------------------------------------------------

/**
 * Tags of one or more tasks: tick an existing tag, or type a new one. A
 * tag counts as set when every task has it.
 */
@Composable
fun TagsSheet(snapshot: Snapshot, taskIds: List<String>, onToggle: (String, Boolean) -> Unit, onAdd: (String) -> Unit, onDismiss: () -> Unit) {
    val account = snapshot.account
    val tasks = taskIds.mapNotNull { account.tasksById[it] }
    val tags = app.dingen.core.OrderKeys.sorted(account.tags.filter { !it.deleted }, { it.order }, { it.id })
    var draft by rememberSaveable { mutableStateOf("") }
    Sheet(stringResource(R.string.field_tags), onDismiss) {
        OutlinedTextField(
            value = draft,
            onValueChange = { draft = it },
            label = { Text(stringResource(R.string.tags_add)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = {
                if (draft.isNotBlank()) onAdd(draft)
                draft = ""
            }),
            modifier = Modifier.fillMaxWidth().padding(horizontal = Space.s5, vertical = Space.s2).testTag("tag-field"),
        )
        if (tags.isEmpty()) {
            Text(stringResource(R.string.tags_none), style = Type.sm, color = DingenTheme.colors.muted, modifier = Modifier.padding(horizontal = Space.s5, vertical = Space.s2))
        }
        for (tag in tags) {
            val on = tasks.isNotEmpty() && tasks.all { tag.id in it.tagIds }
            Row(
                Modifier.fillMaxWidth().clickable(role = Role.Checkbox) { onToggle(tag.id, !on) }.padding(horizontal = Space.s4),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = on, onCheckedChange = { onToggle(tag.id, it) })
                Text(tag.title, style = Type.md, color = DingenTheme.colors.fg)
            }
        }
    }
}

// --- Quick capture -------------------------------------------------------------------------

/**
 * A new task: the title, and Enter saves it and starts the next one; Enter
 * on an empty title closes (the web app's quick capture).
 */
@Composable
fun QuickCaptureSheet(placeName: String, onAdd: (String) -> Unit, onOpenLast: (() -> Unit)?, onDismiss: () -> Unit) {
    var title by rememberSaveable { mutableStateOf("") }
    var added by rememberSaveable { mutableStateOf(0) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Sheet(stringResource(R.string.new_task_in, placeName), onDismiss) {
        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            placeholder = { Text(stringResource(R.string.new_task)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = {
                if (title.isBlank()) {
                    onDismiss()
                } else {
                    onAdd(title.trim())
                    added++
                    title = ""
                }
            }),
            modifier = Modifier.fillMaxWidth().padding(horizontal = Space.s5, vertical = Space.s2).focusRequester(focus).testTag("capture-field"),
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = Space.s4), verticalAlignment = Alignment.CenterVertically) {
            if (added > 0) {
                Text(androidx.compose.ui.res.pluralStringResource(R.plurals.tasks_added, added, added), style = Type.sm, color = DingenTheme.colors.muted, modifier = Modifier.padding(start = Space.s1))
            } else {
                // So the long press on + can be found (entities.md §6.3 on Android, SPEC-GAPS.md).
                Text(stringResource(R.string.new_task_long_press_hint), style = Type.sm, color = DingenTheme.colors.muted, modifier = Modifier.padding(start = Space.s1).weight(1f, fill = false).testTag("capture-hint"))
            }
            Spacer(Modifier.weight(1f))
            if (onOpenLast != null && added > 0) TextButton(onClick = onOpenLast) { Text(stringResource(R.string.open_last)) }
            TextButton(onClick = {
                if (title.isNotBlank()) {
                    onAdd(title.trim())
                    added++
                    title = ""
                } else {
                    onDismiss()
                }
            }, modifier = Modifier.testTag("capture-add")) { Text(stringResource(if (title.isBlank()) R.string.done else R.string.add)) }
        }
    }
}

// --- Area appearance ------------------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AreaAppearanceSheet(icon: String?, color: String?, title: String, onPick: (icon: String?, color: String?) -> Unit, onDismiss: () -> Unit) {
    val colors = DingenTheme.colors
    val tint = colors.area[color] ?: colors.muted
    Sheet(stringResource(R.string.area_appearance), onDismiss) {
        FlowRow(Modifier.padding(horizontal = Space.s5, vertical = Space.s2), horizontalArrangement = Arrangement.spacedBy(Space.s2), verticalArrangement = Arrangement.spacedBy(Space.s2)) {
            for (id in listOf<String?>(null) + AREA_COLOR_IDS) {
                val swatch = colors.area[id] ?: colors.muted
                val name = id ?: stringResource(R.string.area_default)
                Box(
                    Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        // The default look is an empty ring, so it differs from gray.
                        .background(if (id == null) Color.Transparent else swatch)
                        .border(if (color == id) 3.dp else if (id == null) 2.dp else 0.dp, if (color == id) colors.fg else colors.muted, CircleShape)
                        .clickable { onPick(icon, id) }
                        .semantics { contentDescription = name },
                )
            }
        }
        FlowRow(Modifier.padding(horizontal = Space.s5, vertical = Space.s2), horizontalArrangement = Arrangement.spacedBy(Space.s1), verticalArrangement = Arrangement.spacedBy(Space.s1)) {
            for (id in listOf<String?>(null) + AREA_ICON_IDS) {
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (icon == id) colors.tint else Color.Transparent)
                        .clickable { onPick(id, color) }
                        .semantics { contentDescription = id ?: "" },
                    contentAlignment = Alignment.Center,
                ) {
                    val vector = areaIcon(id)
                    if (vector != null) {
                        Icon(vector, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
                    } else {
                        Text(title.trim().take(1).uppercase().ifEmpty { "•" }, style = Type.lg, color = tint)
                    }
                }
            }
        }
    }
}

/** A switch row, for settings. */
@Composable
fun SwitchRow(label: String, detail: String?, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clickable(role = Role.Switch) { onChange(!checked) }.padding(horizontal = Space.rowX, vertical = Space.s3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = Type.md, color = DingenTheme.colors.fg)
            if (detail != null) Text(detail, style = Type.sm, color = DingenTheme.colors.muted)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

/** The JSON null for an optional field. */
val Null = JsonNull
