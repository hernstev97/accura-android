package app.kiumu.accura.ui

import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import app.kiumu.accura.AppGraph
import app.kiumu.accura.R
import app.kiumu.accura.StevenZone
import app.kiumu.accura.auth.Session
import app.kiumu.accura.data.ConfirmDraftRequest
import app.kiumu.accura.data.EditResult
import app.kiumu.accura.data.ViewState
import app.kiumu.accura.data.kern.CsvParseResult
import app.kiumu.accura.data.kern.CsvTransactionParser
import app.kiumu.accura.data.kern.SpendingKern
import app.kiumu.accura.data.model.EditableRecords
import app.kiumu.accura.data.model.HintItemStatus
import app.kiumu.accura.data.model.TransactionStatus
import app.kiumu.accura.data.model.TransactionView
import app.kiumu.accura.data.todayFlow
import app.kiumu.accura.nextWithData
import app.kiumu.accura.security.AppLockController
import app.kiumu.accura.security.BiometricUnlockLauncher
import app.kiumu.accura.ui.anmeldung.SignInScreen
import app.kiumu.accura.ui.anmeldung.SignInStep
import app.kiumu.accura.ui.anmeldung.SignInViewModel
import app.kiumu.accura.ui.katalog.AccuraNavigationsleiste
import app.kiumu.accura.ui.katalog.Laden
import app.kiumu.accura.ui.katalog.LightbulbIcon
import app.kiumu.accura.ui.katalog.NavigationsZiel
import app.kiumu.accura.ui.katalog.SwapIcon
import app.kiumu.accura.ui.navigation.DebugRoute
import app.kiumu.accura.ui.navigation.Destination
import app.kiumu.accura.ui.navigation.EinstellungenRoute
import app.kiumu.accura.ui.navigation.ErsterfassungRoute
import app.kiumu.accura.ui.navigation.HinweiseRoute
import app.kiumu.accura.ui.navigation.StaendeRoute
import app.kiumu.accura.ui.navigation.VerwaltenRoute
import app.kiumu.accura.ui.screens.AccountEditSheet
import app.kiumu.accura.ui.screens.AusgabenScreen
import app.kiumu.accura.ui.screens.BudgetItemEditSheet
import app.kiumu.accura.ui.screens.BudgetScreen
import app.kiumu.accura.ui.screens.CsvImportSheet
import app.kiumu.accura.ui.screens.DebugScreen
import app.kiumu.accura.ui.screens.DebtBankStandSheet
import app.kiumu.accura.ui.screens.DebtEditSheet
import app.kiumu.accura.ui.screens.DebtsScreen
import app.kiumu.accura.ui.screens.EinstellungenScreen
import app.kiumu.accura.ui.screens.ErsterfassungScreen
import app.kiumu.accura.ui.screens.HinweiseScreen
import app.kiumu.accura.ui.screens.PocketEditSheet
import app.kiumu.accura.ui.screens.OverviewScreen
import app.kiumu.accura.ui.screens.SettingsEditSheet
import app.kiumu.accura.ui.screens.SperrScreen
import app.kiumu.accura.ui.screens.StaendeScreen
import app.kiumu.accura.ui.screens.TransactionEditSheet
import app.kiumu.accura.ui.screens.UpcomingScreen
import app.kiumu.accura.ui.screens.VerwaltenScreen
import app.kiumu.accura.ui.screens.ViewStateViewModel
import app.kiumu.accura.ui.theme.AccuraTheme
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZonedDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private sealed interface QuickSheet {
    data object Settings : QuickSheet
    data class Account(val id: String?) : QuickSheet
    data class Pocket(val id: String?) : QuickSheet
    data class BudgetItem(val id: String?) : QuickSheet
    data class Debt(val id: String?) : QuickSheet
    data class DebtStand(val id: String, val suggestedCents: Long?) : QuickSheet
    data class Transaction(val existing: TransactionView?) : QuickSheet
    data class CsvImport(val result: CsvParseResult) : QuickSheet
}

/**
 * Wurzel der App. Im lokalen Modus ist `graph.auth.session` direkt `Session.SignedIn`,
 * sodass die App ohne Login-Schranke in die lokale Datenbank startet.
 */
@Composable
fun AccuraApp(
    graph: AppGraph,
    modifier: Modifier = Modifier,
    dynamicColor: Boolean = true,
    darkTheme: Boolean = isSystemInDarkTheme(),
) {
    AccuraTheme(darkTheme = darkTheme, dynamicColor = dynamicColor) {
        Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            val appLock = graph.appLock
            val lockState = appLock?.state?.collectAsStateWithLifecycle()?.value
            if (appLock != null && lockState?.locked == true) {
                AppLockGate(appLock = appLock)
            } else {
                val session by graph.auth.session.collectAsStateWithLifecycle()
                when (session) {
                    Session.Loading -> Laden()
                    Session.SignedOut -> SessionScope { SignInRoute(graph) }
                    Session.SignedIn -> SessionScope { MainScaffold(graph) }
                }
            }
        }
    }
}

@Composable
private fun AppLockGate(appLock: AppLockController) {
    val context = LocalContext.current
    val activity = remember(context) { context.findFragmentActivity() }
    val promptTitle = stringResource(R.string.lock_prompt_title)
    val promptSubtitle = stringResource(R.string.lock_prompt_subtitle)
    val cancelledText = stringResource(R.string.lock_error_cancelled)
    val failedText = stringResource(R.string.lock_error_failed)
    var errorMessage by rememberSaveable { mutableStateOf<String?>(null) }

    val triggerUnlock: () -> Unit = {
        errorMessage = null
        if (activity != null) {
            BiometricUnlockLauncher.prompt(
                activity = activity,
                title = promptTitle,
                subtitle = promptSubtitle,
                onSuccess = {
                    errorMessage = null
                    appLock.onUnlockSucceeded()
                },
                onFailure = { cancelled ->
                    errorMessage = if (cancelled) cancelledText else failedText
                },
            )
        } else {
            errorMessage = failedText
        }
    }

    LaunchedEffect(activity) {
        if (activity != null) {
            triggerUnlock()
        }
    }

    SperrScreen(
        onUnlock = triggerUnlock,
        errorMessage = errorMessage,
    )
}

private tailrec fun Context.findFragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findFragmentActivity()
    else -> null
}

@Composable
private fun SignInRoute(graph: AppGraph) {
    var savedStep by rememberSaveable { mutableStateOf(SignInStep.EMAIL.name) }
    var savedEmail by rememberSaveable { mutableStateOf("") }
    val viewModel = viewModel<SignInViewModel>(
        factory = viewModelFactory {
            initializer {
                SignInViewModel(
                    graph.auth,
                    initialStep = runCatching { SignInStep.valueOf(savedStep) }.getOrDefault(SignInStep.EMAIL),
                    initialEmail = savedEmail,
                )
            }
        },
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.step, state.email) {
        savedStep = state.step.name
        savedEmail = state.email
    }
    SignInScreen(
        state = state,
        onEmailChange = viewModel::onEmailChange,
        onCodeChange = viewModel::onCodeChange,
        onSubmit = viewModel::submit,
        onBack = viewModel::back,
        hint = if (graph.debugTools != null) stringResource(R.string.signin_debug_hint) else null,
    )
}

@Composable
private fun SessionScope(content: @Composable () -> Unit) {
    val owner = remember {
        object : ViewModelStoreOwner {
            override val viewModelStore = ViewModelStore()
        }
    }
    DisposableEffect(owner) { onDispose { owner.viewModelStore.clear() } }
    CompositionLocalProvider(LocalViewModelStoreOwner provides owner, content = content)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainScaffold(graph: AppGraph) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val current = Destination.entries.firstOrNull { it.route == route }
    val isSubRoute = route != null && current == null
    var menuOpen by remember { mutableStateOf(false) }
    var quickSheet by remember { mutableStateOf<QuickSheet?>(null) }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val platzhalterText = stringResource(R.string.placeholder_capture)
    val showMessage: (String) -> Unit = { msg ->
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(msg)
        }
    }
    val platzhalter: () -> Unit = { showMessage(platzhalterText) }

    val today by remember(graph.clock) { graph.clock.todayFlow() }
        .collectAsStateWithLifecycle(initialValue = ZonedDateTime.now(graph.clock).toLocalDate())
    val records by graph.finance.records().collectAsStateWithLifecycle(initialValue = EditableRecords())
    val hintsFlow = remember(today, graph.finance) { graph.finance.hints(today) }
    val hintsState by hintsFlow.collectAsStateWithLifecycle(initialValue = ViewState.Loading)
    val openHintsCount = (hintsState as? ViewState.Data)?.model?.hints
        ?.flatMap { it.items }
        ?.filter { it.status != HintItemStatus.WAIVED }
        ?.distinctBy { it.id }
        ?.size ?: 0
    val currentMonth = remember(today) { YearMonth.from(today) }
    val currentSpendingFlow = remember(currentMonth, today, graph.finance) { graph.finance.spending(currentMonth, today) }
    val currentSpendingState by currentSpendingFlow.collectAsStateWithLifecycle(initialValue = ViewState.Loading)
    val currentSpendingModel = (currentSpendingState as? ViewState.Data)?.model
    val pendingDraftsCount = currentSpendingModel?.draftCount ?: 0
    val monthSpentCents = currentSpendingModel?.confirmedExpensesCents ?: 0L

    val canEdit = graph.finance.supportsEdits
    val context = LocalContext.current
    val csvUnrecognizedMsg = stringResource(R.string.csv_import_error_unrecognized)
    val csvReadErrorMsg = stringResource(R.string.csv_import_error_read)
    val csvImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val readResult = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("empty stream")
                }
            }
            readResult.fold(
                onSuccess = { bytes ->
                    val existingInputs = records.transactions.map { tx ->
                        SpendingKern.TransactionInput(
                            id = tx.id,
                            amountCents = tx.amountCents,
                            direction = tx.direction,
                            merchant = tx.merchant,
                            category = tx.category,
                            day = tx.day,
                            timestampMillis = tx.timestampMillis,
                            source = tx.source,
                            status = tx.status,
                            dedupeHash = tx.dedupeHash,
                            accountId = tx.accountId,
                            note = tx.note,
                        )
                    }
                    val ruleInputs = records.merchantRules.map { rule ->
                        SpendingKern.MerchantRuleInput(
                            merchantPattern = rule.merchantPattern,
                            category = rule.category,
                            direction = rule.direction,
                            updatedAtEpochMs = rule.updatedAtEpochMs,
                        )
                    }
                    val parsed = withContext(Dispatchers.Default) {
                        CsvTransactionParser.parseBytes(
                            bytes = bytes,
                            existingTransactions = existingInputs,
                            merchantRules = ruleInputs,
                            zoneId = StevenZone,
                        )
                    }
                    if (!parsed.recognized) {
                        showMessage(csvUnrecognizedMsg)
                    } else {
                        quickSheet = QuickSheet.CsvImport(parsed)
                    }
                },
                onFailure = { showMessage(csvReadErrorMsg) },
            )
        }
    }
    val navigateTo: (String) -> Unit = { dest ->
        navController.navigate(dest) { launchSingleTop = true }
    }
    val navigateToTab: (Destination) -> Unit = { destination ->
        navController.navigate(destination.route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        when {
                            route == DebugRoute -> stringResource(R.string.debug_title)
                            route == HinweiseRoute -> stringResource(R.string.hints_title)
                            route == StaendeRoute -> stringResource(R.string.stands_title)
                            route == VerwaltenRoute -> stringResource(R.string.manage_title)
                            route == ErsterfassungRoute -> stringResource(R.string.setup_title)
                            route == EinstellungenRoute -> stringResource(R.string.settings_title)
                            current != null -> stringResource(current.label)
                            else -> stringResource(R.string.app_name)
                        },
                    )
                },
                navigationIcon = {
                    if (isSubRoute) {
                        IconButton(onClick = { navController.popBackStack() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                        }
                    }
                },
                actions = {
                    val tools = graph.debugTools
                    if (tools != null && tools.supportsScenarios && current != null) {
                        IconButton(onClick = { tools.select(tools.scenario.value.nextWithData()) }) {
                            Icon(SwapIcon, contentDescription = stringResource(R.string.debug_cycle_scenario))
                        }
                    }
                    if (canEdit && current != null) {
                        IconButton(onClick = { navigateTo(HinweiseRoute) }) {
                            Icon(LightbulbIcon, contentDescription = stringResource(R.string.menu_hints))
                        }
                    }
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Default.AccountCircle, contentDescription = stringResource(R.string.menu_account))
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            if (canEdit) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_update_stands)) },
                                    onClick = {
                                        menuOpen = false
                                        navigateTo(StaendeRoute)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.menu_hints)) },
                                    onClick = {
                                        menuOpen = false
                                        navigateTo(HinweiseRoute)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.menu_manage)) },
                                    onClick = {
                                        menuOpen = false
                                        navigateTo(VerwaltenRoute)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.menu_setup)) },
                                    onClick = {
                                        menuOpen = false
                                        navigateTo(ErsterfassungRoute)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.menu_settings)) },
                                    onClick = {
                                        menuOpen = false
                                        navigateTo(EinstellungenRoute)
                                    },
                                )
                            }
                            if (graph.debugTools != null) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.menu_debug)) },
                                    onClick = {
                                        menuOpen = false
                                        navigateTo(DebugRoute)
                                    },
                                )
                            }
                            if (graph.auth.canSignOut) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.menu_sign_out)) },
                                    onClick = {
                                        menuOpen = false
                                        scope.launch { graph.auth.signOut() }
                                    },
                                )
                            }
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (current != null) {
                AccuraNavigationsleiste(
                    ziele = Destination.entries.map { destination ->
                        NavigationsZiel(
                            selected = destination == current,
                            label = stringResource(destination.label),
                            icon = destination.icon,
                            onClick = { navigateToTab(destination) },
                        )
                    },
                )
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Destination.Overview.route,
            modifier = Modifier.padding(padding),
        ) {
            composable(Destination.Overview.route) {
                ViewRoute(graph, graph.finance::overview) { state, retry ->
                    OverviewScreen(
                        state = state,
                        onRetry = retry,
                        onStaendeAktualisieren = if (canEdit) ({ navigateTo(StaendeRoute) }) else platzhalter,
                        onStartErsterfassung = if (canEdit) ({ navigateTo(ErsterfassungRoute) }) else null,
                        openHintsCount = if (canEdit) openHintsCount else 0,
                        onOpenHints = if (canEdit) ({ navigateTo(HinweiseRoute) }) else null,
                        pendingDraftsCount = if (canEdit) pendingDraftsCount else 0,
                        monthSpentCents = if (canEdit) monthSpentCents else 0L,
                        onOpenSpending = if (canEdit) ({ navigateToTab(Destination.Spending) }) else null,
                        onEditAccount = if (canEdit) ({ id -> quickSheet = QuickSheet.Account(id) }) else null,
                        onEditPocket = if (canEdit) ({ id -> quickSheet = QuickSheet.Pocket(id) }) else null,
                        onOpenManage = if (canEdit) ({ navigateTo(VerwaltenRoute) }) else null,
                        onOpenSettings = if (canEdit) ({ navigateTo(EinstellungenRoute) }) else null,
                    )
                }
            }
            composable(Destination.Spending.route) {
                var retryTick by remember { mutableIntStateOf(0) }
                var selectedMonthRaw by rememberSaveable { mutableStateOf(YearMonth.from(today).toString()) }
                val selectedMonth = runCatching { YearMonth.parse(selectedMonthRaw) }.getOrDefault(YearMonth.from(today))
                val spendingFlow = remember(selectedMonth, today, graph.finance, retryTick) {
                    graph.finance.spending(selectedMonth, today)
                }
                val spendingState by spendingFlow.collectAsStateWithLifecycle(initialValue = ViewState.Loading)
                val saveErrorFallback = stringResource(R.string.error_save_failed)
                AusgabenScreen(
                    state = spendingState,
                    onRetry = { retryTick++ },
                    onSelectMonth = { selectedMonthRaw = it.toString() },
                    onAddTransaction = if (canEdit) ({ quickSheet = QuickSheet.Transaction(null) }) else null,
                    onEditTransaction = if (canEdit) ({ tx -> quickSheet = QuickSheet.Transaction(tx) }) else null,
                    onConfirmDraft = if (canEdit) {
                        { id, category, rememberRule ->
                            scope.launch {
                                val res = graph.finance.confirmTransactionDraft(
                                    ConfirmDraftRequest(
                                        transactionId = id,
                                        category = category,
                                        saveMerchantRule = rememberRule,
                                    ),
                                )
                                if (res is EditResult.Failure) {
                                    showMessage(res.message ?: saveErrorFallback)
                                }
                            }
                        }
                    } else {
                        null
                    },
                    onDismissDraft = if (canEdit) {
                        { tx ->
                            scope.launch {
                                val res = graph.finance.setTransactionStatus(tx.id, TransactionStatus.DISMISSED, tx)
                                if (res is EditResult.Failure) {
                                    showMessage(res.message ?: saveErrorFallback)
                                }
                            }
                        }
                    } else {
                        null
                    },
                    onRestoreTransaction = if (canEdit) {
                        { tx ->
                            scope.launch {
                                val res = graph.finance.setTransactionStatus(tx.id, TransactionStatus.CONFIRMED, tx)
                                if (res is EditResult.Failure) {
                                    showMessage(res.message ?: saveErrorFallback)
                                }
                            }
                        }
                    } else {
                        null
                    },
                    onOpenRevolutSettings = if (canEdit) ({ navigateTo(EinstellungenRoute) }) else null,
                    onImportCsv = if (canEdit) {
                        {
                            csvImportLauncher.launch(
                                arrayOf(
                                    "text/csv",
                                    "text/comma-separated-values",
                                    "application/csv",
                                    "text/plain",
                                    "*/*",
                                ),
                            )
                        }
                    } else {
                        null
                    },
                )
            }
            composable(Destination.Upcoming.route) {
                ViewRoute(graph, graph.finance::upcoming) { state, retry ->
                    UpcomingScreen(
                        state = state,
                        onRetry = retry,
                        onGehaltstagEintragen = if (canEdit) ({ quickSheet = QuickSheet.Settings }) else platzhalter,
                    )
                }
            }
            composable(Destination.Budget.route) {
                ViewRoute(graph, graph.finance::budget) { state, retry ->
                    BudgetScreen(
                        state = state,
                        onRetry = retry,
                        onEditIncome = if (canEdit) ({ quickSheet = QuickSheet.Settings }) else null,
                        onEditItem = if (canEdit) ({ id -> quickSheet = QuickSheet.BudgetItem(id) }) else null,
                        onAddItem = if (canEdit) ({ quickSheet = QuickSheet.BudgetItem(null) }) else null,
                        onOpenHints = if (canEdit && openHintsCount > 0) ({ navigateTo(HinweiseRoute) }) else null,
                    )
                }
            }
            composable(Destination.Debts.route) {
                ViewRoute(graph, graph.finance::debts) { state, retry ->
                    DebtsScreen(
                        state = state,
                        onRetry = retry,
                        onAddDebt = if (canEdit) ({ quickSheet = QuickSheet.Debt(null) }) else null,
                        onEditDebt = if (canEdit) ({ id -> quickSheet = QuickSheet.Debt(id) }) else null,
                        onRecordBankStand = if (canEdit) ({ id, suggested -> quickSheet = QuickSheet.DebtStand(id, suggested) }) else null,
                        scheduleSource = if (canEdit) graph.finance::debtSchedule else null,
                    )
                }
            }
            composable(HinweiseRoute) {
                ViewRoute(graph, graph.finance::hints) { state, retry ->
                    HinweiseScreen(
                        state = state,
                        onRetry = retry,
                        onSetWaived = { itemId, waived ->
                            scope.launch { graph.finance.setHintWaived(itemId, waived) }
                        },
                    )
                }
            }
            composable(StaendeRoute) {
                StaendeScreen(
                    records = records,
                    today = today,
                    repository = graph.finance,
                    onStartOnboarding = { navigateTo(ErsterfassungRoute) },
                    onDone = { navController.popBackStack() },
                )
            }
            composable(VerwaltenRoute) {
                VerwaltenScreen(
                    records = records,
                    today = today,
                    repository = graph.finance,
                )
            }
            composable(ErsterfassungRoute) {
                ErsterfassungScreen(
                    records = records,
                    today = today,
                    repository = graph.finance,
                    onExit = { navController.popBackStack() },
                )
            }
            composable(EinstellungenRoute) {
                EinstellungenScreen(
                    today = today,
                    repository = graph.finance,
                    showDebugEntry = graph.debugTools != null,
                    onOpenSetup = { navigateTo(ErsterfassungRoute) },
                    onOpenManage = { navigateTo(VerwaltenRoute) },
                    onOpenDebug = { navigateTo(DebugRoute) },
                    onShowMessage = showMessage,
                    revolutReader = graph.revolutReader,
                    appLock = graph.appLock,
                    dataAgeReminder = graph.dataAgeReminder,
                )
            }
            composable(DebugRoute) {
                graph.debugTools?.let {
                    DebugScreen(
                        tools = it,
                        repository = if (canEdit) graph.finance else null,
                        today = today,
                        nowMillis = graph.clock::millis,
                    )
                }
            }
        }
    }

    when (val sheet = quickSheet) {
        QuickSheet.Settings -> SettingsEditSheet(
            current = records.settings,
            repository = graph.finance,
            onDismiss = { quickSheet = null },
        )
        is QuickSheet.Account -> AccountEditSheet(
            existing = sheet.id?.let { id -> records.accounts.firstOrNull { it.id == id } },
            today = today,
            repository = graph.finance,
            onDismiss = { quickSheet = null },
        )
        is QuickSheet.Pocket -> PocketEditSheet(
            existing = sheet.id?.let { id -> records.pockets.firstOrNull { it.id == id } },
            activeAccounts = records.accounts.filter { it.active },
            today = today,
            repository = graph.finance,
            onDismiss = { quickSheet = null },
        )
        is QuickSheet.BudgetItem -> BudgetItemEditSheet(
            existing = sheet.id?.let { id -> records.budgetItems.firstOrNull { it.id == id } },
            repository = graph.finance,
            onDismiss = { quickSheet = null },
        )
        is QuickSheet.Debt -> DebtEditSheet(
            existing = sheet.id?.let { id -> records.debts.firstOrNull { it.id == id } },
            today = today,
            repository = graph.finance,
            onDismiss = { quickSheet = null },
        )
        is QuickSheet.DebtStand -> records.debts.firstOrNull { it.id == sheet.id }?.let { debt ->
            DebtBankStandSheet(
                debt = debt,
                suggestedBalanceCents = sheet.suggestedCents,
                today = today,
                repository = graph.finance,
                onDismiss = { quickSheet = null },
            )
        }
        is QuickSheet.Transaction -> TransactionEditSheet(
            existing = sheet.existing,
            accounts = records.accounts,
            today = today,
            repository = graph.finance,
            onDismiss = { quickSheet = null },
        )
        is QuickSheet.CsvImport -> {
            val resources = LocalResources.current
            CsvImportSheet(
                parseResult = sheet.result,
                accounts = records.accounts,
                today = today,
                repository = graph.finance,
                onDismiss = { quickSheet = null },
                onImported = { summary ->
                    quickSheet = null
                    val msg = if (summary.skippedDuplicateCount > 0) {
                        resources.getString(R.string.csv_import_success_with_dups, summary.insertedCount, summary.skippedDuplicateCount)
                    } else {
                        resources.getString(R.string.csv_import_success, summary.insertedCount)
                    }
                    showMessage(msg)
                },
            )
        }
        null -> Unit
    }
}

/** Verdrahtet eine Ansicht mit ihrem ViewModel. Die Bildschirme selbst bleiben zustandslos. */
@Composable
private fun <T> ViewRoute(
    graph: AppGraph,
    source: (LocalDate) -> Flow<ViewState<T>>,
    screen: @Composable (ViewState<T>, () -> Unit) -> Unit,
) {
    val viewModel = viewModel<ViewStateViewModel<T>>(
        factory = viewModelFactory { initializer { ViewStateViewModel(graph.clock, source) } },
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    screen(state, viewModel::retry)
}
