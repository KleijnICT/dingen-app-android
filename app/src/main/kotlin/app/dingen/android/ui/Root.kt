package app.dingen.android.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FactCheck
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.lifecycle.repeatOnLifecycle
import java.text.DateFormat
import java.util.Date

/** Where the user is. Kept as plain strings so the stack survives the process. */
private object Route {
    fun list(kind: ListKind) = "list:" + kind.key
    fun area(id: String) = "area:$id"
    fun project(id: String) = "project:$id"
    fun task(id: String) = "task:$id"

    /** A task just made with the New task button, open as entities.md §6.3 says. */
    fun newTask(id: String) = "newtask:$id"
    const val TAGS = "tags:"
    const val SEARCH = "search:"
    const val REMINDERS = "reminders:"
    const val SETTINGS = "settings:"
    const val REVIEW = "review:"
    fun review(id: String) = "review:$id"
    fun settings(section: String) = "settings:$section"

    val START = list(ListKind.TODAY)
}

@Composable
fun DingenRoot(viewModel: AppViewModel = viewModel()) {
    val repository = viewModel.repository
    val loaded by repository.loaded.collectAsStateWithLifecycle()
    val session by repository.session.collectAsStateWithLifecycle()
    val status by repository.status.collectAsStateWithLifecycle()
    val signIn by viewModel.signIn.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    var onboarded by rememberSaveable { mutableStateOf(onboardingDone(context)) }
    // After a session ended the user chooses when to sign in again.
    var signingInAgain by rememberSaveable { mutableStateOf(false) }
    // Linking the local profile to a server (standalone.md §5).
    val linking by repository.linking.collectAsStateWithLifecycle()
    val linkWorking by repository.linkWorking.collectAsStateWithLifecycle()
    val linkQuestion by repository.linkQuestion.collectAsStateWithLifecycle()
    val linkNotice by repository.linkNotice.collectAsStateWithLifecycle()
    val linkScope = rememberCoroutineScope()

    // Sync when the app comes to the foreground; the lists follow the day.
    val calendars = (androidx.compose.ui.platform.LocalContext.current.applicationContext as app.dingen.android.DingenApplication).calendars
    val scope2 = rememberCoroutineScope()
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        repository.refreshToday()
        repository.sync()
        calendars.start()
        // "New in Today" was perhaps dismissed on another device.
        scope2.launch { repository.refreshUser() }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { calendars.stop() }
    // While the app is visible: a round every 15 seconds and one as soon as
    // the device is back online (protocol.md 8.8).
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, repository) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            launch { repository.onlineAgain(context).collect { repository.sync() } }
            while (true) {
                kotlinx.coroutines.delay(app.dingen.android.data.Repository.POLL_MS)
                repository.sync()
            }
        }
    }
    // Signed in, or a new day: the events of the coming days again.
    // Calendars need a server (standalone.md §3).
    LaunchedEffect(session?.userId) { if (session != null && session?.local != true) calendars.start() }
    LaunchedEffect(status) {
        if (status != SyncStatus.SignedOut) signingInAgain = false
    }

    Box(Modifier.fillMaxSize().background(DingenTheme.colors.bg)) {
        when {
            // Nothing is drawn until the stored session has been read, so the sign-in form never flashes.
            !loaded -> Unit
            // While linking the app takes no edits (§5.1, step 4).
            linkWorking || linkQuestion != null -> Column(
                Modifier.fillMaxSize().padding(Space.s6),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                androidx.compose.material3.CircularProgressIndicator(color = DingenTheme.colors.accent)
                Spacer(Modifier.height(Space.s3))
                Text(stringResource(R.string.link_working), style = Type.md, color = DingenTheme.colors.fg, modifier = Modifier.testTag("link-working"))
            }
            session == null || signingInAgain || linking -> {
                val currentLanguage = currentLocale().language
                BackHandler(enabled = (signingInAgain && session != null) || linking) {
                    if (linking) repository.cancelLink() else signingInAgain = false
                }
                SignInScreen(
                    state = signIn,
                    defaults = remember(session) { repository.signInDefaults() },
                    sessionEnded = session != null && !linking,
                    linkMode = linking,
                    onSubmitPassword = viewModel::submitPassword,
                    onSubmitCode = viewModel::submitCode,
                    onBackToPassword = viewModel::backToPassword,
                    onStartRegister = viewModel::startRegister,
                    loadOffer = repository::serverOffer,
                    onStartRequest = viewModel::startRequest,
                    onRequest = viewModel::requestInvitation,
                    onDemo = viewModel::demoSignIn,
                    onStartForgot = viewModel::startForgot,
                    onRegister = viewModel::register,
                    onForgot = { selfHosted, address, email -> viewModel.forgot(selfHosted, address, email, currentLanguage) },
                    // Not while signing in again: that session's replica waits for its user.
                    onUseWithoutServer = if (session == null) viewModel::useWithoutServer else null,
                )
            }
            // The first time on this device: what Dingen needs from Android.
            !onboarded -> OnboardingScreen(onDone = {
                markOnboardingDone(context)
                onboarded = true
            })
            else -> {
                Shell(viewModel, session!!, status, onSignInAgain = { signingInAgain = true })
                // Once for a new local profile, before the Inbox is used (standalone.md §4.3, 12.1).
                val notice by repository.noBackupNotice.collectAsStateWithLifecycle()
                if (session?.local == true && notice) {
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = {},
                        properties = androidx.compose.ui.window.DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
                        title = { Text(stringResource(R.string.standalone_no_backup_title)) },
                        text = { Text(stringResource(R.string.standalone_no_backup_body)) },
                        confirmButton = {
                            androidx.compose.material3.TextButton(onClick = repository::noBackupNoticeSeen, modifier = Modifier.testTag("no-backup-ok")) {
                                Text(stringResource(R.string.ok))
                            }
                        },
                    )
                }
            }
        }
        // An account that already has data (§6, 12.3): Merge preselected.
        linkQuestion?.let { account ->
            AlertDialog(
                onDismissRequest = {},
                properties = androidx.compose.ui.window.DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
                title = { Text(stringResource(R.string.link_has_data_title)) },
                text = { Text(stringResource(R.string.link_has_data_body, account)) },
                confirmButton = {
                    Column(horizontalAlignment = Alignment.End) {
                        androidx.compose.material3.Button(
                            onClick = { linkScope.launch { repository.continueLink(app.dingen.android.data.Repository.LinkChoice.MERGE) } },
                            modifier = Modifier.testTag("link-merge"),
                        ) { Text(stringResource(R.string.link_has_data_merge)) }
                        TextButton(onClick = { linkScope.launch { repository.continueLink(app.dingen.android.data.Repository.LinkChoice.ACCOUNT_ONLY) } }, modifier = Modifier.testTag("link-account-only")) {
                            Text(stringResource(R.string.link_has_data_account_only))
                        }
                        TextButton(onClick = { linkScope.launch { repository.continueLink(app.dingen.android.data.Repository.LinkChoice.CANCEL) } }, modifier = Modifier.testTag("link-cancel")) {
                            Text(stringResource(R.string.link_cancel))
                        }
                    }
                },
            )
        }
        linkNotice?.let { notice ->
            val text = when (notice) {
                is app.dingen.android.data.LinkNotice.Done -> buildList {
                    add(stringResource(R.string.link_done, notice.server.removePrefix("https://").removePrefix("http://"), notice.account))
                    notice.copy?.let { add(stringResource(if (notice.accountOnly) R.string.link_account_only_kept else R.string.link_safety_copy, it)) }
                }.joinToString("\n\n")
                is app.dingen.android.data.LinkNotice.Failed -> stringResource(
                    R.string.link_failed,
                    when (notice.failure) {
                        app.dingen.android.data.LinkFailure.NETWORK -> stringResource(R.string.link_failed_network)
                        app.dingen.android.data.LinkFailure.TOO_LARGE -> stringResource(R.string.link_failed_too_large)
                        app.dingen.android.data.LinkFailure.SIGNED_OUT -> stringResource(R.string.link_failed_signed_out)
                        app.dingen.android.data.LinkFailure.INVALID -> stringResource(R.string.link_failed_invalid, notice.issue ?: "")
                        app.dingen.android.data.LinkFailure.OTHER -> notice.issue ?: ""
                    },
                )
            }
            AlertDialog(
                onDismissRequest = repository::linkNoticeShown,
                title = { Text(stringResource(R.string.link_title)) },
                text = { Text(text, modifier = Modifier.testTag("link-notice")) },
                confirmButton = { TextButton(onClick = repository::linkNoticeShown) { Text(stringResource(R.string.ok)) } },
            )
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
    ) {
        // A new local profile opens on its empty Inbox (standalone.md §2.1).
        val first = if (session.local && repository.noBackupNotice.value) Route.list(ListKind.INBOX) else Route.START
        mutableListOf(first).toMutableStateList()
    }
    val current = stack.lastOrNull() ?: Route.START
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackbars = remember { SnackbarHostState() }
    var confirmSignOut by remember { mutableStateOf(false) }
    var moveQuestion by remember { mutableStateOf<MoveQuestion?>(null) }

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

    val application = androidx.compose.ui.platform.LocalContext.current.applicationContext as app.dingen.android.DingenApplication
    val editor = remember(repository) { Editor(repository, completed = application.completionSound::edited) }
    val selection = remember { Selection() }
    val linger = remember { Lingering(scope) }
    val pageFilter = remember { PageFilter() }
    val prefs = (androidx.compose.ui.platform.LocalContext.current.applicationContext as app.dingen.android.DingenApplication).prefs
    var selectionSheet by remember { mutableStateOf<String?>(null) }
    var capturing by rememberSaveable { mutableStateOf(false) }
    var addingList by remember { mutableStateOf(false) }
    // A selection belongs to one page.
    LaunchedEffect(current) {
        selection.clear()
        pageFilter.tagId = null
    }
    LaunchedEffect(snapshot) {
        selection.keepOnly(snapshot.account.tasks.filter { !it.deleted }.mapTo(HashSet()) { it.id })
    }
    BackHandler(enabled = selection.active) { selection.clear() }

    // A reminder notification opens its task.
    val dingenApp = androidx.compose.ui.platform.LocalContext.current.applicationContext as app.dingen.android.DingenApplication
    val taskToOpen by dingenApp.taskToOpen.collectAsStateWithLifecycle()
    LaunchedEffect(taskToOpen) {
        taskToOpen?.let {
            dingenApp.taskToOpen.value = null
            open(Route.task(it))
        }
    }
    // Text shared from another app: a new task in the Inbox, opened to finish it.
    val shared by dingenApp.shared.first.collectAsStateWithLifecycle()
    LaunchedEffect(shared) {
        val item = shared ?: return@LaunchedEffect
        val (subject, text) = item
        dingenApp.shared.taken(item)
        // A shared link to a task this account has opens that task.
        TaskLinks.idOf(text)?.takeIf { snapshot.account.tasksById[it]?.deleted == false }?.let {
            open(Route.task(it))
            return@LaunchedEffect
        }
        val parts = SharedText.toTask(subject, text)
        editor.newInboxTask(parts.first)?.let { id ->
            if (parts.second.isNotEmpty()) editor.setNotes(id, parts.second)
            open(Route.task(id))
        }
    }
    fun goBack() {
        if (stack.size > 1) stack.removeAt(stack.lastIndex) else stack[0] = Route.START
    }

    /** An empty task where the New task button would put one (with the page's tag filter); its id. */
    fun newTaskHere(): String? {
        val kind = current.substringBefore(':')
        val id = current.substringAfter(':')
        val tags = listOfNotNull(pageFilter.tagId)
        return when (kind) {
            "project" -> editor.newListTask("", projectId = id, areaId = null, tagIds = tags)
            "area" -> editor.newListTask("", projectId = null, areaId = id, tagIds = tags)
            else -> editor.newInboxTask("", tags)
        }
    }

    // A new task closed without a title, notes or checklist is deleted
    // (entities.md §6.3). After its page left: its title is saved by then.
    val shownBefore = remember { arrayOf<List<String>>(emptyList()) }
    LaunchedEffect(stack.toList()) {
        val now = stack.toList()
        for (route in shownBefore[0]) {
            if (route.startsWith("newtask:") && route !in now) editor.deleteIfEmpty(route.substringAfter(':'))
        }
        shownBefore[0] = now
    }

    val actions = remember(stack, editor) {
        PageActions(
            openTask = { open(Route.task(it)) },
            openProject = { open(Route.project(it)) },
            openArea = { open(Route.area(it)) },
            openRoute = { open(it) },
            editor = editor,
            selection = selection,
            goBack = ::goBack,
            linger = linger,
            filter = pageFilter,
            prefs = prefs,
            askMove = { moveQuestion = it },
            nextNewTask = { task ->
                // Enter in the title: the next new task in the same place, in this one's stead.
                val next = editor.newListTask("", projectId = task.projectId, areaId = if (task.projectId == null) task.areaId else null, headingId = task.headingId, tagIds = task.tagIds)
                    .takeIf { task.projectId != null || task.areaId != null }
                    ?: editor.newInboxTask("", task.tagIds)
                if (next != null && stack.isNotEmpty()) stack[stack.lastIndex] = Route.newTask(next)
            },
        )
    }

    val memberList by dingenApp.agents.members.collectAsStateWithLifecycle()
    LaunchedEffect(session.userId) { dingenApp.agents.refresh() }
    androidx.compose.runtime.CompositionLocalProvider(
        LocalMembers provides MemberInfo(memberList, "user:" + session.userId),
        LocalStandalone provides session.local,
    ) {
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
                    collapsed = prefs.collapsedAreas,
                    onMenuDrop = editor::dropInMenu,
                    onFold = prefs::toggleArea,
                    onNewList = {
                        scope.launch { drawer.close() }
                        addingList = true
                    },
                )
            }
        },
    ) {
        Scaffold(
            containerColor = DingenTheme.colors.bg,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = {
                androidx.compose.foundation.layout.Column {
                    // Undo after an action on a selection (entities.md §11).
                    UndoNoticeBar(onUndo = editor::undoLatest)
                    SnackbarHost(snackbars)
                }
            },
            topBar = {
                if (selection.active) {
                    SelectionBar(selection, onSheet = { selectionSheet = it }, onComplete = {
                        // They stay in place for a moment, as a single checked task does (entities.md 11).
                        val open = selection.ids.filter { id -> snapshot.account.tasksById[id]?.status == app.dingen.core.Status.OPEN }
                        open.forEach(linger::hold)
                        editor.completeTasks(open)
                        selection.clear()
                    })
                } else {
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
                        actions = {
                            if (current != Route.SEARCH) {
                                IconButton(onClick = { open(Route.SEARCH) }, modifier = Modifier.testTag("search")) {
                                    Icon(Icons.Outlined.Search, contentDescription = stringResource(R.string.search))
                                }
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = DingenTheme.colors.bg,
                            scrolledContainerColor = DingenTheme.colors.bg,
                            navigationIconContentColor = DingenTheme.colors.muted,
                            actionIconContentColor = DingenTheme.colors.muted,
                        ),
                    )
                }
            },
            floatingActionButton = {
                val kind = current.substringBefore(':')
                if (!selection.active && kind in setOf("list", "area", "project")) {
                    // Tap: quick entry. Long press: a new task on its own page
                    // (entities.md §6.3; Martien, 28 December; SPEC-GAPS.md).
                    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
                    androidx.compose.material3.Surface(
                        shape = androidx.compose.material3.FloatingActionButtonDefaults.shape,
                        color = DingenTheme.colors.accentFill,
                        contentColor = DingenTheme.colors.onAccent,
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(androidx.compose.material3.FloatingActionButtonDefaults.shape)
                            .combinedClickable(
                                role = androidx.compose.ui.semantics.Role.Button,
                                onClickLabel = stringResource(R.string.new_task_quick),
                                onLongClickLabel = stringResource(R.string.new_task_full),
                                onLongClick = {
                                    haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                    newTaskHere()?.let { open(Route.newTask(it)) }
                                },
                                onClick = { capturing = true },
                            )
                            .testTag("new-task"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Outlined.Add, contentDescription = stringResource(R.string.new_task))
                        }
                    }
                }
            },
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
                StatusBanner(status, onSignInAgain)
                PullToRefreshBox(
                    isRefreshing = refreshing,
                    onRefresh = viewModel::refresh,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Page(current, snapshot, session, actions, repository, onSignOut = { confirmSignOut = true })
                }
            }
        }
    }

    }
    if (capturing) {
        val kind = current.substringBefore(':')
        val id = current.substringAfter(':')
        val account = snapshot.account
        val place = when (kind) {
            "project" -> account.projectsById[id]?.title?.ifBlank { null } ?: stringResource(R.string.untitled)
            "area" -> account.areasById[id]?.title?.ifBlank { null } ?: stringResource(R.string.untitled)
            else -> stringResource(R.string.list_inbox)
        }
        var last by remember { mutableStateOf<String?>(null) }
        QuickCaptureSheet(
            placeName = place,
            onAdd = { title ->
                // A task made under a tag filter gets that tag, as in the web app.
                val tags = listOfNotNull(pageFilter.tagId)
                last = when (kind) {
                    "project" -> editor.newListTask(title, projectId = id, areaId = null, tagIds = tags)
                    "area" -> editor.newListTask(title, projectId = null, areaId = id, tagIds = tags)
                    else -> editor.newInboxTask(title, tags)
                }
            },
            onOpenLast = {
                capturing = false
                last?.let { open(Route.newTask(it)) }
            },
            onDismiss = { capturing = false },
        )
    }
    if (addingList) {
        Sheet(stringResource(R.string.new_list), onDismiss = { addingList = false }) {
            SheetRow(stringResource(R.string.new_project), {
                addingList = false
                editor.newProject("", null)?.let { goTo(Route.project(it)) }
            }, icon = Icons.Outlined.CreateNewFolder, detail = null, modifier = Modifier.testTag("new-project"))
            Text(stringResource(R.string.new_project_hint), style = Type.sm, color = DingenTheme.colors.muted, modifier = Modifier.padding(start = Space.s5 + 32.dp, end = Space.s5, bottom = Space.s2))
            SheetRow(stringResource(R.string.new_area), {
                addingList = false
                editor.newArea("")?.let { goTo(Route.area(it)) }
            }, icon = Icons.Outlined.Category, modifier = Modifier.testTag("new-area"))
            Text(stringResource(R.string.new_area_hint), style = Type.sm, color = DingenTheme.colors.muted, modifier = Modifier.padding(start = Space.s5 + 32.dp, end = Space.s5, bottom = Space.s2))
        }
    }
    SelectionSheets(selectionSheet, selection, snapshot, editor, onDone = { selectionSheet = null })

    moveQuestion?.let { question ->
        val account = snapshot.account
        val place = when (val target = question.target) {
            is app.dingen.core.MoveTarget.ToProject -> account.projectsById[target.projectId]?.title?.ifBlank { null } ?: stringResource(R.string.project_untitled)
            is app.dingen.core.MoveTarget.ToArea -> account.areasById[target.areaId]?.title?.ifBlank { null } ?: stringResource(R.string.untitled)
            else -> null
        }
        val one = question.tasks.singleOrNull()
        val oneTitle = one?.title?.ifBlank { null } ?: stringResource(R.string.untitled)
        AlertDialog(
            onDismissRequest = { moveQuestion = null },
            title = {
                Text(
                    when {
                        place == null && one != null -> stringResource(R.string.move_out_one, oneTitle)
                        place == null -> stringResource(R.string.move_out_many, question.tasks.size)
                        one != null -> stringResource(R.string.move_ask_one, oneTitle, place)
                        else -> stringResource(R.string.move_ask_many, question.tasks.size, place)
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    moveQuestion = null
                    question.apply()
                }, modifier = Modifier.testTag("move-confirm")) { Text(stringResource(R.string.move_ask_move)) }
            },
            dismissButton = {
                TextButton(onClick = { moveQuestion = null }, modifier = Modifier.testTag("move-cancel")) { Text(stringResource(R.string.cancel)) }
            },
        )
    }

    // Signing out asks (standalone.md §7, 12.4); nothing is preselected.
    var unsentInCopy by remember { mutableStateOf(false) }
    val signOutScope = rememberCoroutineScope()
    if (confirmSignOut) {
        AlertDialog(
            onDismissRequest = { confirmSignOut = false },
            title = { Text(stringResource(R.string.sign_out_copy_title)) },
            confirmButton = {
                Column(horizontalAlignment = Alignment.End) {
                    TextButton(onClick = {
                        confirmSignOut = false
                        viewModel.signOut()
                    }, modifier = Modifier.testTag("sign-out-remove")) { Text(stringResource(R.string.sign_out_remove)) }
                    TextButton(onClick = {
                        confirmSignOut = false
                        signOutScope.launch { unsentInCopy = repository.signOutKeepingCopy() }
                    }, modifier = Modifier.testTag("sign-out-keep-copy")) { Text(stringResource(R.string.sign_out_keep_copy)) }
                    TextButton(onClick = { confirmSignOut = false }, modifier = Modifier.testTag("sign-out-cancel")) { Text(stringResource(R.string.sign_out_cancel)) }
                }
            },
        )
    }
    if (unsentInCopy) {
        AlertDialog(
            onDismissRequest = { unsentInCopy = false },
            text = { Text(stringResource(R.string.sign_out_unsent)) },
            confirmButton = { TextButton(onClick = { unsentInCopy = false }) { Text(stringResource(R.string.ok)) } },
        )
    }
}

@Composable
private fun Page(route: String, snapshot: Snapshot, session: Session, actions: PageActions, repository: app.dingen.android.data.Repository, onSignOut: () -> Unit) {
    val kind = route.substringBefore(':')
    val id = route.substringAfter(':')
    val account = snapshot.account
    when (kind) {
        "list" -> ListPage(ListKind.of(id) ?: ListKind.TODAY, snapshot, actions)
        "area" -> account.areasById[id]?.takeIf { !it.deleted }?.let { AreaPage(it, snapshot, actions) } ?: NotFound()
        "project" -> account.projectsById[id]?.takeIf { !it.deleted }?.let { ProjectPage(it, snapshot, actions) } ?: NotFound()
        "task", "newtask" -> account.tasksById[id]?.takeIf { !it.deleted }?.let { task ->
            // A page of its own that scrolls, so pull-to-refresh works here too.
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                TaskDetail(
                    task,
                    snapshot,
                    session.userId,
                    actions.editor,
                    onOpenProject = {
                        // The task became this project: show the project in its place.
                        actions.goBack()
                        actions.openProject(it)
                    },
                    onClose = actions.goBack,
                    isNew = kind == "newtask",
                    onNext = { actions.nextNewTask(task) },
                )
            }
        } ?: NotFound()
        "tags" -> TagsPage(snapshot, actions.editor)
        "search" -> SearchPage(snapshot, actions)
        "reminders" -> RemindersPage()
        "onboarding" -> OnboardingScreen(onDone = actions.goBack)
        "review" -> if (id.isEmpty()) {
            ReviewPage(snapshot, onOpen = { actions.openRoute(Route.review(it)) })
        } else {
            val project = account.projectsById[id]?.takeIf { !it.deleted }
            val area = account.areasById[id]?.takeIf { !it.deleted }
            Column(Modifier.fillMaxSize()) {
                if (project != null || area != null) {
                    ReviewBar(snapshot, if (project != null) app.dingen.core.Review.Kind.PROJECT else app.dingen.core.Review.Kind.AREA, id, actions.editor) { next ->
                        // The next item of the review in this one's place, or back to the list.
                        actions.goBack()
                        if (next != null) actions.openRoute(Route.review(next))
                    }
                }
                Box(Modifier.weight(1f)) {
                    when {
                        project != null -> ProjectPage(project, snapshot, actions)
                        area != null -> AreaPage(area, snapshot, actions)
                        else -> NotFound()
                    }
                }
            }
        }
        "settings" -> {
            val section = SettingsSection.of(id)
            if (section == null) {
                SettingsPage(repository, onOpen = { actions.openRoute(Route.settings(it.key)) }, onLink = repository::startLink)
            } else {
                SettingsSectionPage(section, repository, snapshot, actions.editor, onSignOut, onOnboarding = { actions.openRoute("onboarding:") })
            }
        }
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
    trailing: (@Composable () -> Unit)? = null,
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
        trailing?.invoke()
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
    collapsed: Set<String>,
    onFold: (String) -> Unit,
    onNewList: () -> Unit,
    onMenuDrop: (dragged: String, over: String, below: Boolean) -> Unit = { _, _, _ -> },
) {
    val menuDrag = remember { MenuDrag { d, o, b -> onMenuDrop(d, o, b) } }
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    val colors = DingenTheme.colors
    val containers = snapshot.containers
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Row(
                Modifier.padding(horizontal = Space.s5 - Space.s1, vertical = Space.s4),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppMark(20.dp, Modifier.padding(end = Space.s2))
                Text(stringResource(R.string.app_name), style = Type.section, color = colors.fg)
            }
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
            val due = reviewQueue(snapshot).size
            NavRow(
                label = stringResource(R.string.review_title),
                selected = current.startsWith(Route.REVIEW),
                onClick = { onOpen(Route.REVIEW) },
                count = due,
                modifier = Modifier.testTag("nav-review"),
            ) { Icon(Icons.Outlined.FactCheck, contentDescription = null, tint = colors.muted, modifier = Modifier.size(20.dp)) }
            if (containers.looseProjects.isNotEmpty()) {
                Spacer(Modifier.height(Space.s4))
                for (project in containers.looseProjects) {
                    NavRow(
                        label = project.title.ifBlank { stringResource(R.string.untitled) },
                        selected = current == Route.project(project.id),
                        onClick = { if (!menuDrag.swallowClick()) onOpen(Route.project(project.id)) },
                        modifier = Modifier.menuDraggable(menuDrag, "p:" + project.id, haptics),
                    ) { ProgressRing(containers.progressByProject[project.id] ?: 0.0, colors.accent, size = 16.dp, dotted = project.whenValue == app.dingen.core.When.Someday) }
                }
            }
            for (area in containers.areas) {
                val color = colors.area[area.color] ?: colors.muted
                Spacer(Modifier.height(Space.s4))
                NavRow(
                    label = area.title.ifBlank { stringResource(R.string.untitled) },
                    selected = current == Route.area(area.id),
                    onClick = { if (!menuDrag.swallowClick()) onOpen(Route.area(area.id)) },
                    modifier = Modifier.menuDraggable(menuDrag, "a:" + area.id, haptics),
                    trailing = {
                        val folded = area.id in collapsed
                        val projects = containers.projectsByArea[area.id] ?: emptyList()
                        if (projects.isNotEmpty()) {
                            val name = area.title.ifBlank { stringResource(R.string.untitled) }
                            IconButton(onClick = { onFold(area.id) }, modifier = Modifier.size(32.dp).testTag("fold-" + area.id)) {
                                Icon(
                                    if (folded) Icons.Outlined.ExpandMore else Icons.Outlined.ExpandLess,
                                    contentDescription = stringResource(if (folded) R.string.area_unfold else R.string.area_fold, name),
                                    tint = colors.muted,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    },
                ) { AreaMark(area, color, 20.dp) }
                if (area.id !in collapsed) for (project in containers.projectsByArea[area.id] ?: emptyList()) {
                    NavRow(
                        label = project.title.ifBlank { stringResource(R.string.untitled) },
                        selected = current == Route.project(project.id),
                        onClick = { if (!menuDrag.swallowClick()) onOpen(Route.project(project.id)) },
                        modifier = Modifier.menuDraggable(menuDrag, "p:" + project.id, haptics),
                        indent = true,
                    ) { ProgressRing(containers.progressByProject[project.id] ?: 0.0, colors.area[area.color] ?: colors.accent, size = 16.dp, dotted = project.whenValue == app.dingen.core.When.Someday) }
                }
            }
            Spacer(Modifier.height(Space.s4))
            NavRow(
                label = stringResource(R.string.search),
                selected = current == Route.SEARCH,
                onClick = { onOpen(Route.SEARCH) },
                modifier = Modifier.testTag("nav-search"),
            ) { Icon(Icons.Outlined.Search, contentDescription = null, tint = colors.muted, modifier = Modifier.size(20.dp)) }
            NavRow(
                label = stringResource(R.string.settings_title),
                selected = current.startsWith(Route.SETTINGS),
                onClick = { onOpen(Route.SETTINGS) },
                modifier = Modifier.testTag("nav-settings"),
            ) { Icon(Icons.Outlined.Settings, contentDescription = null, tint = colors.muted, modifier = Modifier.size(20.dp)) }
            NavRow(
                label = stringResource(R.string.new_list),
                selected = false,
                onClick = onNewList,
                modifier = Modifier.testTag("nav-new-list"),
            ) { Icon(Icons.Outlined.Add, contentDescription = null, tint = colors.muted, modifier = Modifier.size(20.dp)) }
            Spacer(Modifier.height(Space.s4))
        }
        // No line above the foot (entities.md §10.3): space and the drawer's
        // colour set it apart.
        // The account, compact so it fits the narrowest phones and large text:
        // each line on its own (shortened when it must be), the two actions as
        // icons beside it, so it never wraps and takes little of the list.
        Row(
            Modifier.fillMaxWidth().padding(start = Space.s4, end = Space.s1, top = Space.s2, bottom = Space.s2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                if (session.local) {
                    // Stand-alone: no account, no server, nothing to sync (standalone.md §2.1).
                    Text(stringResource(R.string.standalone_no_server), style = Type.sm, color = colors.fg, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag("no-server"))
                } else {
                Text(session.email, style = Type.sm, color = colors.fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    session.serverUrl.removePrefix("https://").removePrefix("http://"),
                    style = Type.xs,
                    color = colors.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                // As in the web app: the sync state, then the version of the app.
                Text(
                    syncLine(status, lastSyncedAt),
                    style = Type.xs,
                    color = colors.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("sync-line"),
                )
                }
                Text(
                    stringResource(R.string.app_version, BuildConfig.VERSION_NAME),
                    style = Type.xs,
                    color = colors.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("app-version"),
                )
            }
            if (!session.local) IconButton(
                onClick = onSync,
                enabled = status != SyncStatus.Syncing && status != SyncStatus.Outdated && status != SyncStatus.SignedOut,
                modifier = Modifier.testTag("sync-now"),
            ) {
                Icon(Icons.Outlined.Sync, contentDescription = stringResource(R.string.sync_now), tint = colors.accent)
            }
            if (!session.local) IconButton(onClick = onSignOut, modifier = Modifier.testTag("sign-out")) {
                Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = stringResource(R.string.sign_out), tint = colors.muted)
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
