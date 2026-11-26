package app.dingen.android.ui

import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import app.dingen.android.R
import app.dingen.android.data.Snapshot
import app.dingen.android.ui.theme.DingenTheme
import app.dingen.android.ui.theme.Space
import app.dingen.android.ui.theme.Type
import app.dingen.core.Search

/** Search the replica: areas, open projects and open tasks (see [Search]). */
@Composable
fun SearchPage(snapshot: Snapshot, actions: PageActions) {
    var query by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val hits = remember(query, snapshot) { Search.search(snapshot.account, query) }
    val colors = DingenTheme.colors
    LazyColumn(Modifier.fillMaxSize()) {
        item(key = "field") {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(stringResource(R.string.search_placeholder)) },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier.fillMaxWidth().padding(horizontal = Space.rowX, vertical = Space.s2).focusRequester(focus).testTag("search-field"),
            )
        }
        if (query.isNotBlank() && hits.isEmpty()) {
            item(key = "none") { EmptyState(stringResource(R.string.search_none), stringResource(R.string.search_none_hint)) }
        }
        items(hits.size, key = { index ->
            when (val hit = hits[index]) {
                is Search.Hit.OfArea -> "a:" + hit.area.id
                is Search.Hit.OfProject -> "p:" + hit.project.id
                is Search.Hit.OfTask -> "t:" + hit.task.id
            }
        }) { index ->
            when (val hit = hits[index]) {
                is Search.Hit.OfArea -> Row(
                    Modifier.fillMaxWidth().clickable { actions.openArea(hit.area.id) }.heightIn(min = 48.dp).padding(horizontal = Space.rowX),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AreaMark(hit.area, colors.area[hit.area.color] ?: colors.muted, 20.dp)
                    Spacer(Modifier.width(Space.rowGap))
                    Text(hit.area.title.ifBlank { stringResource(R.string.untitled) }, style = Type.md, color = colors.fg)
                }
                is Search.Hit.OfProject -> ProjectRow(hit.project, snapshot, showArea = true, onClick = { actions.openProject(hit.project.id) })
                is Search.Hit.OfTask -> TaskRow(hit.task, snapshot, RowOptions(), onClick = { actions.openTask(hit.task.id) }, onToggle = { actions.editor.toggleTask(hit.task.id) })
            }
        }
    }
}
