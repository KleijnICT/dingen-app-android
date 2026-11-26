package app.dingen.android.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.dingen.android.BuildConfig
import app.dingen.android.R
import app.dingen.android.data.Session
import app.dingen.android.data.Snapshot
import app.dingen.android.data.SyncStatus
import app.dingen.android.ui.theme.DingenTheme
import app.dingen.android.ui.theme.Space
import app.dingen.android.ui.theme.Type
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

/** Where the user is. Kept as plain strings so the stack survives the process. */
private object Route {
    fun list(kind: ListKind) = "list:" + kind.key
    fun area(id: String) = "area:$id"
    fun project(id: String) = "project:$id"
    fun task(id: String) = "task:$id"

    val START = list(ListKind.TODAY)
}

@Composable
fun DingenRoot(viewModel: AppViewModel = viewModel()) {
    val repository = viewModel.repository
    val loaded by repository.loaded.collectAsStateWithLifecycle()
    val session by repository.session.collectAsStateWithLifecycle()
    val status by repository.status.collectAsStateWithLifecycle()
    val signIn by viewModel.signIn.collectAsStateWithLifecycle()
    // After a session ended the user chooses when to sign in again.
    var signingInAgain by rememberSaveable { mutableStateOf(false) }

    // Sync when the app comes to the foreground; the lists follow the day.
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        repository.refreshToday()
        repository.sync()
    }
    LaunchedEffect(status) {
        if (status != SyncStatus.SignedOut) signingInAgain = false
    }

    Box(Modifier.fillMaxSize().background(DingenTheme.colors.bg)) {
        when {
            // Nothing is drawn until the stored session has been read, so the sign-in form never flashes.
            !loaded -> Unit
            session == null || signingInAgain -> {
                BackHandler(enabled = signingInAgain && session != null) { signingInAgain = false }
                SignInScreen(
                    state = signIn,
                    defaults = remember(session) { repository.signInDefaults() },
                    sessionEnded = session != null,
                    onSubmitPassword = viewModel::submitPassword,
                    onSubmitCode = viewModel::submitCode,
                    onBackToPassword = viewModel::backToPassword,
                )
            }
            else -> Shell(viewModel, session!!, status, onSignInAgain = { signingInAgain = true })
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Shell(viewModel: AppViewModel, session: Session, status: SyncStatus, onSignInAgain: () -> Unit) {
    val repository = viewModel.repository
    val snapshot by repository.snapshot.collectAsStateWithLifecycle()
    val lastSyncedAt by repository.lastSyncedAt.collectAsStateWithLifecycle()
    val refreshing by viewModel.refreshing.collectAsStateWithLifecycle()
    val recoveryCodesLeft by viewModel.recoveryCodesLeft.collectAsStateWithLifecycle()

    val stack: SnapshotStateList<String> = rememberSaveable(
        session.userId,
        saver = listSaver(save = { it.toList() }, restore = { it.toMutableStateList() }),
    ) { mutableListOf(Route.START).toMutableStateList() }
    val current = stack.lastOrNull() ?: Route.START
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackbars = remember { SnackbarHostState() }
    var confirmSignOut by remember { mutableStateOf(false) }

    fun open(route: String) {
        if (stack.lastOrNull() != route) stack.add(route)
    }

    /** From the menu: a new top-level place, with nothing behind it. */
    fun goTo(route: String) {
        stack.clear()
        stack.add(route)
        scope.launch { drawer.close() }
    }

    BackHandler(enabled = drawer.isOpen) { scope.launch { drawer.close() } }
    BackHandler(enabled = !drawer.isOpen && stack.size > 1) { stack.removeAt(stack.lastIndex) }

    val recoveryNotice = recoveryCodesLeft?.let { stringResource(R.string.recovery_codes_left, it) }
    LaunchedEffect(recoveryNotice) {
        if (recoveryNotice != null) {
            snackbars.showSnackbar(recoveryNotice)
            viewModel.recoveryNoticeShown()
        }
    }

    val actions = remember(stack) {
        PageActions(openTask = { open(Route.task(it)) }, openProject = { open(Route.project(it)) })
    }

    ModalNavigationDrawer(
        drawerState = drawer,
        // The menu opens from the edge only on top-level pages; deeper pages go back.
        gesturesEnabled = drawer.isOpen || stack.size == 1,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = DingenTheme.colors.sidebar,
                drawerShape = RoundedCornerShape(0.dp),
                modifier = Modifier.width(300.dp),
            ) {
                Sidebar(
                    snapshot = snapshot,
                    session = session,
                    status = status,
                    lastSyncedAt = lastSyncedAt,
                    current = current,
                    onOpen = ::goTo,
                    onSync = { repository.sync() },
                    onSignOut = { confirmSignOut = true },
                )
            }
        },
    ) {
        Scaffold(
            containerColor = DingenTheme.colors.bg,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbars) },
            topBar = {
                TopAppBar(
                    title = {},
                    navigationIcon = {
                        if (stack.size > 1) {
                            IconButton(onClick = { stack.removeAt(stack.lastIndex) }, modifier = Modifier.testTag("back")) {
                                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                            }
                        } else {
                            IconButton(onClick = { scope.launch { drawer.open() } }, modifier = Modifier.testTag("menu")) {
                                Icon(Icons.Outlined.Menu, contentDescription = stringResource(R.string.open_menu))
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = DingenTheme.colors.bg,
                        scrolledContainerColor = DingenTheme.colors.bg,
                        navigationIconContentColor = DingenTheme.colors.muted,
                    ),
                )
            },
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
                StatusBanner(status, onSignInAgain)
                PullToRefreshBox(
                    isRefreshing = refreshing,
                    onRefresh = viewModel::refresh,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Page(current, snapshot, session, actions)
                }
            }
        }
    }

    if (confirmSignOut) {
        AlertDialog(
            onDismissRequest = { confirmSignOut = false },
            title = { Text(stringResource(R.string.sign_out_title)) },
            text = { Text(stringResource(R.string.sign_out_text)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmSignOut = false
                    viewModel.signOut()
                }) { Text(stringResource(R.string.sign_out)) }
            },
            dismissButton = { TextButton(onClick = { confirmSignOut = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun Page(route: String, snapshot: Snapshot, session: Session, actions: PageActions) {
    val kind = route.substringBefore(':')
    val id = route.substringAfter(':')
    val account = snapshot.account
    when (kind) {
        "list" -> ListPage(ListKind.of(id) ?: ListKind.TODAY, snapshot, actions)
        "area" -> account.areasById[id]?.takeIf { !it.deleted }?.let { AreaPage(it, snapshot, actions) } ?: NotFound()
        "project" -> account.projectsById[id]?.takeIf { !it.deleted }?.let { ProjectPage(it, snapshot, actions) } ?: NotFound()
        "task" -> account.tasksById[id]?.takeIf { !it.deleted }?.let { task ->
            // A page of its own that scrolls, so pull-to-refresh works here too.
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                TaskDetail(task, snapshot, session.userId)
            }
        } ?: NotFound()
        else -> NotFound()
    }
}

@Composable
private fun NotFound() {
    // A lazy column so the page can still be pulled to refresh.
    LazyColumn(Modifier.fillMaxSize()) {
        item { EmptyState(stringResource(R.string.not_found_title), stringResource(R.string.not_found_hint)) }
    }
}

/** One quiet line above the page when sync needs the user's attention. */
@Composable
private fun StatusBanner(status: SyncStatus, onSignInAgain: () -> Unit) {
    val colors = DingenTheme.colors
    val text = when (status) {
        SyncStatus.Offline -> stringResource(R.string.sync_offline)
        SyncStatus.SignedOut -> stringResource(R.string.sync_signed_out)
        SyncStatus.Outdated -> stringResource(R.string.sync_outdated)
        is SyncStatus.Problem -> stringResource(R.string.sync_problem, status.detail)
        SyncStatus.Idle, SyncStatus.Syncing -> return
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Space.rowX, vertical = Space.s1)
            .clip(RoundedCornerShape(8.dp))
            .background(colors.surface)
            .padding(horizontal = Space.s3, vertical = Space.s2)
            .testTag("status-banner"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = Type.sm, color = if (status == SyncStatus.Offline) colors.muted else colors.fg, modifier = Modifier.weight(1f))
        if (status == SyncStatus.SignedOut) {
            TextButton(onClick = onSignInAgain) { Text(stringResource(R.string.action_sign_in)) }
        }
    }
}

@Composable
private fun NavRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    count: Int? = null,
    indent: Boolean = false,
    icon: @Composable () -> Unit,
) {
    val colors = DingenTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Space.s2, vertical = 1.dp)
            .clip(RoundedCornerShape(8.dp))
            // "You are here": the raised surface.
            .background(if (selected) colors.surface else Color.Transparent)
            .clickable(role = Role.Tab, onClick = onClick)
            .semantics { this.selected = selected }
            .heightIn(min = 44.dp)
            .padding(start = if (indent) Space.s5 else Space.s3, end = Space.s3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) { icon() }
        Spacer(Modifier.width(Space.rowGap))
        Text(label, style = Type.nav, color = colors.fg, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (count != null && count > 0) Text(count.toString(), style = Type.sm, color = colors.muted)
    }
}

/** The menu: the lists, the projects without an area, the areas with their projects, and the account. */
@Composable
private fun Sidebar(
    snapshot: Snapshot,
    session: Session,
    status: SyncStatus,
    lastSyncedAt: Long?,
    current: String,
    onOpen: (String) -> Unit,
    onSync: () -> Unit,
    onSignOut: () -> Unit,
) {
    val colors = DingenTheme.colors
    val containers = snapshot.containers
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Text(
                stringResource(R.string.app_name),
                style = Type.section,
                color = colors.fg,
                modifier = Modifier.padding(horizontal = Space.s5 - Space.s1, vertical = Space.s4),
            )
            for (kind in ListKind.entries) {
                val count = when (kind) {
                    ListKind.INBOX -> snapshot.lists.tasks.inbox.size
                    ListKind.TODAY -> snapshot.lists.tasks.today.size
                    else -> null
                }
                NavRow(
                    label = stringResource(kind.title),
                    selected = current == Route.list(kind),
                    onClick = { onOpen(Route.list(kind)) },
                    count = count,
                    modifier = Modifier.testTag("nav-" + kind.key),
                ) { Icon(kind.icon, contentDescription = null, tint = kind.color(colors), modifier = Modifier.size(20.dp)) }
            }
            if (containers.looseProjects.isNotEmpty()) {
                Spacer(Modifier.height(Space.s4))
                for (project in containers.looseProjects) {
                    NavRow(
                        label = project.title.ifBlank { stringResource(R.string.untitled) },
                        selected = current == Route.project(project.id),
                        onClick = { onOpen(Route.project(project.id)) },
                    ) { ProgressRing(containers.progressByProject[project.id] ?: 0.0, colors.accent, size = 16.dp) }
                }
            }
            for (area in containers.areas) {
                val color = colors.area[area.color] ?: colors.muted
                Spacer(Modifier.height(Space.s4))
                NavRow(
                    label = area.title.ifBlank { stringResource(R.string.untitled) },
                    selected = current == Route.area(area.id),
                    onClick = { onOpen(Route.area(area.id)) },
                ) { AreaMark(area, color, 20.dp) }
                for (project in containers.projectsByArea[area.id] ?: emptyList()) {
                    NavRow(
                        label = project.title.ifBlank { stringResource(R.string.untitled) },
                        selected = current == Route.project(project.id),
                        onClick = { onOpen(Route.project(project.id)) },
                        indent = true,
                    ) { ProgressRing(containers.progressByProject[project.id] ?: 0.0, colors.area[area.color] ?: colors.accent, size = 16.dp) }
                }
            }
            Spacer(Modifier.height(Space.s4))
        }
        HorizontalDivider(color = colors.line)
        Column(Modifier.padding(horizontal = Space.s4, vertical = Space.s3)) {
            Text(session.email, style = Type.sm, color = colors.fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                session.serverUrl.removePrefix("https://").removePrefix("http://"),
                style = Type.xs,
                color = colors.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(Space.s1))
            // As in the web app: the sync state, then the version of the app.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    syncLine(status, lastSyncedAt),
                    style = Type.xs,
                    color = colors.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false).testTag("sync-line"),
                )
                Text(
                    " · " + stringResource(R.string.app_version, BuildConfig.VERSION_NAME),
                    style = Type.xs,
                    color = colors.muted,
                    maxLines = 1,
                    modifier = Modifier.testTag("app-version"),
                )
            }
            Row(Modifier.fillMaxWidth().padding(top = Space.s1)) {
                TextButton(onClick = onSync, enabled = status != SyncStatus.Syncing && status != SyncStatus.Outdated && status != SyncStatus.SignedOut) {
                    Text(stringResource(R.string.sync_now))
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onSignOut) { Text(stringResource(R.string.sign_out), color = colors.muted) }
            }
        }
    }
}

@Composable
private fun syncLine(status: SyncStatus, lastSyncedAt: Long?): String = when {
    status == SyncStatus.Syncing -> stringResource(R.string.sync_syncing)
    status == SyncStatus.SignedOut -> stringResource(R.string.sync_signed_out)
    status == SyncStatus.Outdated -> stringResource(R.string.sync_outdated)
    lastSyncedAt == null -> stringResource(R.string.sync_never)
    System.currentTimeMillis() - lastSyncedAt < 60_000 -> stringResource(R.string.sync_just_now)
    else -> stringResource(
        R.string.sync_at,
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(lastSyncedAt)),
    )
}
