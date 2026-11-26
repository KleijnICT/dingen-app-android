package app.dingen.android.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import app.dingen.android.R
import app.dingen.android.data.Snapshot
import app.dingen.android.ui.theme.Space
import app.dingen.core.Durations
import app.dingen.core.OrderKeys

/** A chip that opens a menu of choices; selected while a choice other than "all" is active. */
@Composable
private fun ChoiceChip(label: String, active: Boolean, tag: String, choices: List<Pair<String, () -> Unit>>) {
    var open by remember { mutableStateOf(false) }
    Box {
        FilterChip(
            selected = active,
            onClick = { open = true },
            label = { Text(label) },
            trailingIcon = { Icon(Icons.Outlined.ArrowDropDown, contentDescription = null) },
            modifier = Modifier.testTag(tag),
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for ((text, action) in choices) {
                DropdownMenuItem(text = { Text(text) }, onClick = {
                    open = false
                    action()
                })
            }
        }
    }
}

/**
 * The quiet filters under a page title, as in the web app's page header:
 * a tag (the tags of the page's open tasks), the duration (Today and
 * Anytime, per device), the area and the view (Today, per device). Shows
 * nothing when there is nothing to filter.
 */
@Composable
fun FilterBar(
    snapshot: Snapshot,
    tags: Set<String>,
    tagId: String?,
    onTag: (String?) -> Unit,
    duration: Pair<Int?, (Int?) -> Unit>? = null,
    areas: Set<String>? = null,
    areaId: String? = null,
    onArea: (String?) -> Unit = {},
    byProject: Boolean? = null,
    onByProject: (Boolean) -> Unit = {},
) {
    val account = snapshot.account
    val tagList = OrderKeys.sorted(account.tags.filter { !it.deleted && (it.id in tags || it.id == tagId) }, { it.order }, { it.id })
    val areaList = areas?.let { ids -> snapshot.containers.areas.filter { it.id in ids } } ?: emptyList()
    val showTags = tagList.isNotEmpty()
    val showAreas = areaList.isNotEmpty()
    if (!showTags && duration == null && !showAreas && byProject == null) return
    val all = stringResource(R.string.filter_all)
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Space.rowX).padding(bottom = Space.s2),
        horizontalArrangement = Arrangement.spacedBy(Space.s2),
    ) {
        if (showTags) {
            val current = tagId?.let { account.tagsById[it]?.title }
            ChoiceChip(
                current?.let { "#$it" } ?: stringResource(R.string.field_tags),
                tagId != null,
                "filter-tag",
                listOf(all to { onTag(null) }) + tagList.map { "#" + it.title to { onTag(it.id) } },
            )
        }
        if (duration != null) {
            val (max, set) = duration
            ChoiceChip(
                max?.let { "≤ " + formatDuration(it) } ?: stringResource(R.string.field_duration),
                max != null,
                "filter-duration",
                listOf(stringResource(R.string.filter_off) to { set(null) }) + Durations.FILTERS.map { m -> "≤ " + formatDuration(m) to { set(m) } },
            )
        }
        if (showAreas) {
            val current = areaId?.let { account.areasById[it]?.title }
            ChoiceChip(
                current ?: stringResource(R.string.filter_area),
                areaId != null,
                "filter-area",
                listOf(all to { onArea(null) }) + areaList.map { a -> a.title.ifBlank { "…" } to { onArea(a.id) } },
            )
        }
        if (byProject != null) {
            ChoiceChip(
                stringResource(if (byProject) R.string.today_view_grouped else R.string.today_view_manual),
                false,
                "filter-view",
                listOf(
                    stringResource(R.string.today_view_manual) to { onByProject(false) },
                    stringResource(R.string.today_view_grouped) to { onByProject(true) },
                ),
            )
        }
    }
}
