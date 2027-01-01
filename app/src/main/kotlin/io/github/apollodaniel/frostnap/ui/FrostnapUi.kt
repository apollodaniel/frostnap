package io.github.apollodaniel.frostnap.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.apollodaniel.frostnap.R
import io.github.apollodaniel.frostnap.access.Access
import io.github.apollodaniel.frostnap.access.AccessActions
import io.github.apollodaniel.frostnap.access.RootAccess
import io.github.apollodaniel.frostnap.backup.Backups
import io.github.apollodaniel.frostnap.core.access.Ability
import io.github.apollodaniel.frostnap.core.access.AccessKind
import io.github.apollodaniel.frostnap.core.access.AccessState
import io.github.apollodaniel.frostnap.core.access.suggestedAccess
import io.github.apollodaniel.frostnap.core.freeze.FreezeResult
import io.github.apollodaniel.frostnap.core.profiles.Profile
import io.github.apollodaniel.frostnap.core.profiles.duplicate
import io.github.apollodaniel.frostnap.doze.DozeParts
import io.github.apollodaniel.frostnap.freeze.FreezeActions
import io.github.apollodaniel.frostnap.freeze.Freezer
import io.github.apollodaniel.frostnap.freeze.Notice
import io.github.apollodaniel.frostnap.freeze.OpenedService
import io.github.apollodaniel.frostnap.owner.AppsInUse
import io.github.apollodaniel.frostnap.screen.HistoryStore
import io.github.apollodaniel.frostnap.screen.ScreenService
import io.github.apollodaniel.frostnap.settings.SettingsStore
import io.github.apollodaniel.frostnap.triggers.ProfileShortcuts
import io.github.apollodaniel.frostnap.ui.about.AboutScreen
import io.github.apollodaniel.frostnap.ui.apps.AppScreen
import io.github.apollodaniel.frostnap.ui.apps.textOf
import io.github.apollodaniel.frostnap.ui.automation.AllowScreen
import io.github.apollodaniel.frostnap.ui.automation.AutomationScreen
import io.github.apollodaniel.frostnap.ui.backup.BackupScreen
import io.github.apollodaniel.frostnap.ui.doze.DozePage
import io.github.apollodaniel.frostnap.ui.doze.DozePageScreen
import io.github.apollodaniel.frostnap.ui.history.HistoryScreen
import io.github.apollodaniel.frostnap.ui.home.HomeActions
import io.github.apollodaniel.frostnap.ui.home.HomeScreen
import io.github.apollodaniel.frostnap.ui.owner.OwnerPlace
import io.github.apollodaniel.frostnap.ui.profiles.ProfileEditor
import io.github.apollodaniel.frostnap.ui.profiles.ProfileScreen
import io.github.apollodaniel.frostnap.ui.settings.AccessScreen
import io.github.apollodaniel.frostnap.ui.settings.SettingsScreen
import io.github.apollodaniel.frostnap.ui.start.FirstUse
import io.github.apollodaniel.frostnap.ui.start.accessChoices
import io.github.apollodaniel.frostnap.ui.theme.FrostnapTheme
import io.github.apollodaniel.frostnap.updates.Store
import io.github.apollodaniel.frostnap.updates.UpdateActivity
import io.github.apollodaniel.frostnap.updates.UpdateService
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

private enum class Screen { HOME, SETTINGS, ABOUT, APP, PROFILE, EDITOR, COPY, HISTORY, AUTOMATION, ALLOW, BACKUP, ACCESS, OWNER, DOZE }

/** A screen, and the app or the profile it is about. */
private data class Place(val screen: Screen, val about: String? = null)

private val placesSaver = listSaver<List<Place>, String?>(
    save = { places -> places.flatMap { listOf(it.screen.name, it.about) } },
    restore = { saved -> saved.chunked(2) { (screen, about) -> Place(Screen.valueOf(screen!!), about) } }
)

@Composable
fun FrostnapUi(
    access: Access,
    accessActions: AccessActions,
    store: SettingsStore,
    freezer: Freezer,
    actions: FreezeActions,
    history: HistoryStore,
    shortcuts: ProfileShortcuts,
    backups: Backups,
    doze: DozeParts
) {
    // Nothing is drawn until the settings are read, so the screen never flashes in the wrong theme.
    val settings = store.settings.collectAsStateWithLifecycle(null).value ?: return
    val state by access.state.collectAsStateWithLifecycle()
    val canHide = Ability.HIDE in settings.access.abilitiesIn(state)
    val canDisable = Ability.DISABLE in settings.access.abilities
    val apps by freezer.apps.collectAsStateWithLifecycle(null)
    val profiles by freezer.profiles.collectAsStateWithLifecycle(null)
    val problems by freezer.problems.collectAsStateWithLifecycle()
    val busy by actions.busy.collectAsStateWithLifecycle()
    val windowOpen by freezer.windowOpen.collectAsStateWithLifecycle(false)
    val opened by freezer.opened.collectAsStateWithLifecycle(emptySet())
    val own by freezer.own.collectAsStateWithLifecycle(emptySet())
    val context = LocalContext.current
    val canPin = remember(shortcuts) { shortcuts.areSupported }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val lists = rememberSaveableStateHolder()
    // The last one is on the screen, and the others are where the back button leads.
    var places by rememberSaveable(stateSaver = placesSaver) { mutableStateOf(listOf(Place(Screen.HOME))) }
    val place = places.last()
    val open = { screen: Screen, about: String? -> places = places + Place(screen, about) }
    val back = { if (places.size > 1) places = places.dropLast(1) }
    // The end-to-end tests find elements by these tags.
    val root = Modifier.semantics { testTagsAsResourceId = true }

    // Also when Android closed the service and did not let it come back.
    LaunchedEffect(windowOpen) { if (windowOpen) UpdateService.start(context) }
    LaunchedEffect(opened.isNotEmpty()) { if (opened.isNotEmpty()) OpenedService.start(context) }
    AskToNotify(settings.updateReminder)
    RunService(settings.needsService)
    FrostnapTheme(settings) {
        BackHandler(enabled = places.size > 1, onBack = back)
        Notices(
            actions = actions,
            labels = apps.orEmpty().associate { it.name to it.label },
            snackbar = snackbar,
            onOpenApp = { if (place != Place(Screen.APP, it)) open(Screen.APP, it) },
            onOpenProfile = { if (place != Place(Screen.PROFILE, it)) open(Screen.PROFILE, it) }
        )
        if (settings.showsFirstUse) {
            val hasRoot = remember { RootAccess.isVisible() }
            FirstUse(
                access = settings.access,
                state = state,
                choices = accessChoices(settings.access, state, hasRoot, { accessActions.change(it) }, access::requestPermission),
                service = access.service.collectAsStateWithLifecycle().value,
                apps = apps,
                busy = busy,
                onRequestPermission = access::requestPermission,
                onRetry = access::retry,
                onSave = actions::saveProfile,
                onEnd = { scope.launch { store.update { it.copy(firstUse = false) } } },
                modifier = root
            )
            return@FrostnapTheme
        }
        // So that it does not come back when the last profile is deleted.
        LaunchedEffect(settings.firstUse) { if (settings.firstUse) store.update { it.copy(firstUse = false) } }
        when (place.screen) {
            // Keeps the search and the place in the list while another screen is open.
            Screen.HOME -> lists.SaveableStateProvider(Screen.HOME) {
                HomeScreen(
                    access = settings.access,
                    state = state,
                    profiles = profiles,
                    apps = apps,
                    busy = busy,
                    windowOpen = windowOpen,
                    snackbar = snackbar,
                    on = HomeActions(
                        onFreezeApp = { actions.freeze(it) },
                        onUnfreezeApp = { actions.unfreeze(it.name) },
                        onOpenApp = { open(Screen.APP, it.name) },
                        onFreezeProfile = actions::freezeProfile,
                        onUnfreezeProfile = actions::unfreezeProfile,
                        onOpenProfile = { open(Screen.PROFILE, it.id) },
                        onNewProfile = { open(Screen.EDITOR, null) },
                        onRequestPermission = access::requestPermission,
                        onRetry = access::retry,
                        onChooseAccess = { open(Screen.ACCESS, null) },
                        onOpenOwner = { open(Screen.OWNER, null) },
                        onFreezeAgain = { UpdateService.freezeAgain(context) },
                        onOpenSettings = { open(Screen.SETTINGS, null) },
                        onOpenAbout = { open(Screen.ABOUT, null) }
                    ),
                    modifier = root
                )
            }

            Screen.SETTINGS -> SettingsScreen(
                settings = settings,
                stores = remember(own) { Store.installed(context, own) },
                onChange = { change -> scope.launch { store.update(change) } },
                onUpdate = { context.startActivity(UpdateActivity.intent(context, it)) },
                onOpenHistory = { open(Screen.HISTORY, null) },
                onOpenAutomation = { open(Screen.AUTOMATION, null) },
                onOpenBackup = { open(Screen.BACKUP, null) },
                onOpenAccess = { open(Screen.ACCESS, null) },
                onBack = back,
                modifier = root,
                onOpenDoze = { open(Screen.DOZE, it.name) }
            )

            Screen.AUTOMATION -> AutomationScreen(
                settings = settings,
                onChange = { change -> scope.launch { store.update { it.copy(automation = change(it.automation)) } } },
                onAdd = { open(Screen.ALLOW, null) },
                onBack = back,
                modifier = root
            )

            Screen.ALLOW -> AllowScreen(
                onAllow = { app ->
                    scope.launch { store.update { it.copy(automation = it.automation.allow(app)) } }
                    back()
                },
                onBack = back,
                modifier = root
            )

            Screen.DOZE -> {
                val page = DozePage.valueOf(place.about!!)
                Leave(place, page != DozePage.STATS && state !is AccessState.Ready, back)
                DozePageScreen(
                    page = page,
                    settings = settings,
                    apps = apps,
                    exemptions = doze.exemptions,
                    stats = doze.stats,
                    onChange = { change -> scope.launch { store.update(change) } },
                    onBack = back,
                    modifier = root
                )
            }

            Screen.ABOUT -> AboutScreen(onBack = back, modifier = root)

            Screen.ACCESS -> AccessScreen(
                chosen = settings.access,
                suggested = remember { suggestedAccess(hasRoot = RootAccess.isVisible()) },
                held = accessActions.held.collectAsStateWithLifecycle().value,
                onChoose = { accessActions.change(it) },
                onChooseAnyway = { accessActions.change(it, anyway = true) },
                onGiveUp = accessActions::giveUp,
                onOpenOwner = { open(Screen.OWNER, null) },
                onBack = back,
                modifier = root
            )

            Screen.OWNER -> OwnerPlace(
                chosen = settings.access,
                onUse = {
                    accessActions.change(AccessKind.OWNER)
                    back()
                },
                onBack = back,
                modifier = root
            )

            Screen.HISTORY -> HistoryScreen(
                runs = history.history.collectAsStateWithLifecycle(null).value?.runs,
                labels = apps.orEmpty().associate { it.name to it.label },
                onBack = back,
                modifier = root
            )

            Screen.BACKUP -> BackupScreen(backups, onBack = back, modifier = root)

            Screen.APP -> {
                val app = apps?.firstOrNull { it.name == place.about }
                Leave(place, state !is AccessState.Ready || (apps != null && app == null), back)
                if (app != null) {
                    AppScreen(
                        app = app,
                        canHide = canHide,
                        canDisable = canDisable,
                        exempt = problems[app.name] == FreezeResult.EXEMPT,
                        busy = app.name in busy,
                        snackbar = snackbar,
                        onFreeze = { mode -> actions.freeze(app, mode) },
                        onUnfreeze = { actions.unfreeze(app.name) },
                        onOpenForNow = { actions.openForNow(app) },
                        onClearExemption = { actions.clearExemption(app) },
                        onBack = back,
                        modifier = root,
                        opened = app.name in opened,
                        knowsOpenApp = settings.changesSystem || AppsInUse.isAllowed(context),
                        onKeepOpen = { actions.keepOpen(app.name) },
                        onPin = { shortcuts.pin(app) }.takeIf { canPin }
                    )
                }
            }

            Screen.PROFILE -> {
                val item = profiles?.firstOrNull { it.profile.id == place.about }
                Leave(place, state !is AccessState.Ready || (profiles != null && item == null), back)
                if (item != null) {
                    // Keeps the place in the list while one of the apps is open.
                    lists.SaveableStateProvider(place.toString()) {
                        ProfileScreen(
                            item = item,
                            problems = problems,
                            busy = busy,
                            snackbar = snackbar,
                            onFreeze = { if (item.active) actions.freezeRest(item.profile) else actions.freezeProfile(item.profile) },
                            onUnfreeze = { actions.unfreezeProfile(item.profile) },
                            onOpenApp = { open(Screen.APP, it.name) },
                            onOpenForNow = actions::openForNow,
                            onEdit = { open(Screen.EDITOR, item.profile.id) },
                            onDuplicate = { open(Screen.COPY, item.profile.id) },
                            onPin = { shortcuts.pin(item.profile) }.takeIf { canPin },
                            onDelete = { actions.deleteProfile(item.profile) },
                            onBack = back,
                            modifier = root
                        )
                    }
                }
            }

            Screen.EDITOR, Screen.COPY -> ProfileEditor(
                profile = settings.profiles.firstOrNull { it.id == place.about && place.screen == Screen.EDITOR },
                apps = apps,
                canHide = canHide,
                canDisable = canDisable,
                onSave = { profile ->
                    actions.saveProfile(profile)
                    back()
                    // To the list, where the copy is next to the first one.
                    if (place.screen == Screen.COPY) back()
                },
                onBack = back,
                modifier = root,
                changesSystem = settings.changesSystem,
                start = { id ->
                    val source = settings.profiles.firstOrNull { it.id == place.about }
                    source?.duplicate(id, settings.profiles.map { it.name }.toSet()) ?: Profile(id, name = "")
                }
            )
        }
    }
}

/** Starts the service that watches the screen and the power. It stops by itself when nothing needs it. */
@Composable
private fun RunService(needed: Boolean) {
    val context = LocalContext.current
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ScreenService.start(context) }
    var before by rememberSaveable { mutableStateOf(needed) }
    LaunchedEffect(needed) {
        if (needed) ScreenService.start(context)
        // Only when the person has just asked for it. The service works without the permission, but out of sight.
        if (needed && !before &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        ) {
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        before = needed
    }
}

/** Only when the person has just asked for the reminder, which is nothing without the permission. */
@Composable
private fun AskToNotify(needed: Boolean) {
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    var before by rememberSaveable { mutableStateOf(needed) }
    LaunchedEffect(needed) {
        if (needed && !before && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        before = needed
    }
}

/** Without access, or without the app or the profile, nothing can be done in the screen. The home screen says what is missing. */
@Composable
private fun Leave(place: Place, now: Boolean, onBack: () -> Unit) {
    val currentOnBack by rememberUpdatedState(onBack)
    LaunchedEffect(place, now) { if (now) currentOnBack() }
}

/** What to say, and the button that helps. */
private class Message(val text: String, @param:StringRes val button: Int? = null, val onButton: () -> Unit = {})

/** Says how a tap ended, on whatever screen is open, with the way to undo it or to know more. */
@Composable
private fun Notices(
    actions: FreezeActions,
    labels: Map<String, String>,
    snackbar: SnackbarHostState,
    onOpenApp: (String) -> Unit,
    onOpenProfile: (String) -> Unit
) {
    val resources = LocalResources.current
    val currentLabels by rememberUpdatedState(labels)
    val currentOnOpenApp by rememberUpdatedState(onOpenApp)
    val currentOnOpenProfile by rememberUpdatedState(onOpenProfile)

    fun messageOf(notice: Notice.OfApp): Message {
        val text = resources.getString(textOf(notice), currentLabels[notice.name] ?: notice.name)
        return when (notice.result) {
            FreezeResult.DONE -> Message(text, R.string.undo) { actions.unfreeze(notice.name) }
            FreezeResult.EXEMPT -> Message(text, R.string.details) { currentOnOpenApp(notice.name) }
            else -> Message(text)
        }
    }

    fun messageOf(notice: Notice.OfProfile): Message {
        val profile = notice.profile
        val count = notice.failed.size
        if (count == 0) {
            val text = resources.getString(R.string.notice_frozen, profile.name)
            return if (notice.activated) Message(text, R.string.undo) { actions.unfreezeProfile(profile) } else Message(text)
        }
        val text = if (count == 1) {
            val (name, result) = notice.failed.entries.single()
            resources.getString(textOf(Notice.OfApp(name, notice.froze, result)), currentLabels[name] ?: name)
        } else {
            val plural = if (notice.froze) R.plurals.notice_profile_not_frozen else R.plurals.notice_profile_not_unfrozen
            resources.getQuantityString(plural, count, count, profile.name)
        }
        return Message(text, R.string.details) { currentOnOpenProfile(profile.id) }
    }

    LaunchedEffect(actions, snackbar, resources) {
        // A new tap replaces the message of the one before, instead of waiting for it to go away.
        actions.notices.collectLatest { notice ->
            val message = when (notice) {
                is Notice.OfApp -> messageOf(notice)
                is Notice.OfProfile -> messageOf(notice)
                is Notice.NoScreen -> Message(resources.getString(R.string.notice_no_screen, currentLabels[notice.name] ?: notice.name))
            }
            val answer = snackbar.showSnackbar(message.text, message.button?.let(resources::getString), duration = SnackbarDuration.Long)
            if (answer == SnackbarResult.ActionPerformed) message.onButton()
        }
    }
}
