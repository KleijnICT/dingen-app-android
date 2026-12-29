package app.dingen.android.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FactCheck
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.dingen.android.R
import app.dingen.android.data.Snapshot
import app.dingen.android.ui.theme.DingenTheme
import app.dingen.android.ui.theme.Space
import app.dingen.android.ui.theme.Type
import app.dingen.core.EntityTypes
import app.dingen.core.Review
import app.dingen.core.ReviewEvery
import app.dingen.core.jsonObjectOf
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import java.time.Instant
import java.time.temporal.ChronoUnit

/** The due items of the review, in menu order (conformance/review.json). */
fun reviewQueue(snapshot: Snapshot): List<Review.Entry> =
    Review.queue(snapshot.account.areas, snapshot.account.projects, snapshot.today)

/** "last reviewed 3 weeks ago", "last reviewed today" or "never reviewed". */
@Composable
fun reviewAgeText(reviewedAt: String?, today: String): String {
    val age = Review.age(reviewedAt, today) ?: return stringResource(R.string.review_never)
    if (age.unit == "day" && age.n == 0L) return stringResource(R.string.review_last_today)
    val n = age.n.toInt()
    val ago = when (age.unit) {
        "day" -> pluralStringResource(R.plurals.ago_days, n, n)
        "week" -> pluralStringResource(R.plurals.ago_weeks, n, n)
        "month" -> pluralStringResource(R.plurals.ago_months, n, n)
        else -> pluralStringResource(R.plurals.ago_years, n, n)
    }
    return stringResource(R.string.review_last, ago)
}

/**
 * The review on a phone, as the web app's narrow layout: the list of due
 * areas and projects; one opens on its own page with "Mark reviewed".
 */
@Composable
fun ReviewPage(snapshot: Snapshot, onOpen: (String) -> Unit) {
    val queue = reviewQueue(snapshot)
    val account = snapshot.account
    val colors = DingenTheme.colors
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            PageTitle(
                stringResource(R.string.review_title),
                // The mark of its row in the drawer (entities.md §10.2).
                icon = { Icon(Icons.Outlined.FactCheck, contentDescription = null, tint = DingenTheme.colors.muted, modifier = Modifier.size(titleMarkSize())) },
            )
        }
        if (queue.isEmpty()) {
            item { EmptyState(stringResource(R.string.review_empty), stringResource(R.string.review_empty_hint)) }
        } else {
            item { SectionHeading(stringResource(R.string.review_queue)) }
        }
        items(queue.size, key = { queue[it].id }) { index ->
            val entry = queue[index]
            val project = account.projectsById[entry.id]
            val area = account.areasById[entry.id]
            val title = (if (entry.kind == Review.Kind.PROJECT) project?.title else area?.title)?.ifBlank { null } ?: stringResource(R.string.untitled)
            val reviewedAt = if (entry.kind == Review.Kind.PROJECT) project?.reviewedAt else area?.reviewedAt
            val open = Review.openCount(entry.kind, entry.id, account.tasks)
            // A project sits under its area, as in the menu, when that area is due too.
            val nested = entry.kind == Review.Kind.PROJECT && queue.any { it.kind == Review.Kind.AREA && it.id == project?.areaId }
            Row(
                Modifier.fillMaxWidth().clickable { onOpen(entry.id) }.heightIn(min = 56.dp)
                    .padding(start = Space.rowX + (if (nested) 20.dp else 0.dp), end = Space.rowX, top = Space.s2, bottom = Space.s2).testTag("review-item"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (area != null) {
                    AreaMark(area, colors.area[area.color] ?: colors.muted, 20.dp)
                } else if (project != null) {
                    val projectArea = project.areaId?.let { account.areasById[it] }
                    ProgressRing(snapshot.containers.progressByProject[project.id] ?: 0.0, colors.area[projectArea?.color] ?: colors.accent)
                }
                Spacer(Modifier.width(Space.rowGap))
                Column(Modifier.weight(1f)) {
                    Text(title, style = Type.md, color = colors.fg, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        reviewAgeText(reviewedAt, snapshot.today) + " · " + stringResource(R.string.review_open, open),
                        style = Type.xs,
                        color = colors.muted,
                    )
                }
            }
        }
    }
}

/** The bar above an item opened from the review: Mark reviewed, which then opens the next one. */
@Composable
fun ReviewBar(snapshot: Snapshot, kind: Review.Kind, id: String, editor: Editor, onNext: (String?) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = Space.rowX, vertical = Space.s2), verticalAlignment = Alignment.CenterVertically) {
        val reviewedAt = if (kind == Review.Kind.PROJECT) snapshot.account.projectsById[id]?.reviewedAt else snapshot.account.areasById[id]?.reviewedAt
        Text(reviewAgeText(reviewedAt, snapshot.today), style = Type.sm, color = DingenTheme.colors.muted, modifier = Modifier.weight(1f))
        Button(onClick = {
            val next = Review.selectAfter(reviewQueue(snapshot).map { it.id }, id)?.takeIf { it != id }
            val now = Instant.now().truncatedTo(ChronoUnit.MILLIS).toString()
            editor.change(if (kind == Review.Kind.PROJECT) EntityTypes.PROJECT else EntityTypes.AREA, id, "reviewedAt" to JsonPrimitive(now))
            onNext(next)
        }, modifier = Modifier.testTag("mark-reviewed")) {
            Icon(Icons.Outlined.Check, contentDescription = null)
            Spacer(Modifier.width(Space.s1))
            Text(stringResource(R.string.review_mark))
        }
    }
}

/** "Review every n days/weeks/months/years", the next review date, and back to every week. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReviewEverySheet(entityType: String, id: String, reviewedAt: String?, every: ReviewEvery?, today: String, editor: Editor, onDismiss: () -> Unit) {
    var n by rememberSaveable { mutableStateOf((every?.n ?: 1).toString()) }
    var unit by rememberSaveable { mutableStateOf(every?.unit ?: "week") }
    fun save(count: Int, u: String) {
        // Every week is the default and is written as null, as in the web app.
        val value = if (count == 1 && u == "week") JsonNull else jsonObjectOf("n" to JsonPrimitive(count), "unit" to JsonPrimitive(u))
        editor.change(entityType, id, "reviewEvery" to value)
    }
    Sheet(stringResource(R.string.review_every), onDismiss) {
        OutlinedTextField(
            value = n,
            onValueChange = { text ->
                n = text.filter(Char::isDigit).take(3)
                n.toIntOrNull()?.takeIf { it in 1..999 }?.let { save(it, unit) }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.padding(horizontal = Space.s5).width(96.dp).testTag("review-every-n"),
        )
        FlowRow(Modifier.padding(horizontal = Space.s5, vertical = Space.s2), horizontalArrangement = Arrangement.spacedBy(Space.s2)) {
            val count = n.toIntOrNull() ?: 1
            for ((u, plural) in listOf("day" to R.plurals.unit_days, "week" to R.plurals.unit_weeks, "month" to R.plurals.unit_months, "year" to R.plurals.unit_years)) {
                FilterChip(selected = unit == u, onClick = {
                    unit = u
                    save(count.coerceIn(1, 999), u)
                }, label = { Text(pluralStringResource(plural, count)) })
            }
        }
        val current = ReviewEvery((n.toIntOrNull() ?: 1).coerceIn(1, 999), unit)
        Text(
            stringResource(R.string.review_every_next, formatDate(Review.nextReviewOn(reviewedAt, current, today), today)),
            style = Type.sm,
            color = DingenTheme.colors.muted,
            modifier = Modifier.padding(horizontal = Space.s5),
        )
        if (every != null) {
            TextButton(onClick = {
                save(1, "week")
                n = "1"
                unit = "week"
            }, modifier = Modifier.padding(horizontal = Space.s3)) { Text(stringResource(R.string.review_every_default)) }
        }
    }
}
