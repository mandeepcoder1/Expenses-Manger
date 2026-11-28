package com.example

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.SpendFlowRepository
import com.example.data.signOutUser
import com.example.model.BudgetCategory
import com.example.model.ExpenseItem
import com.example.model.UiState
import com.example.ui.AuthScreen
import com.example.ui.components.AddEditCategorySheet
import com.example.ui.components.AddEditExpenseSheet
import com.example.ui.components.BudgetSettingsSheet
import com.example.ui.screens.BudgetsScreen
import com.example.ui.screens.InsightsScreen
import com.example.ui.screens.OverviewScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.theme.SpendFlowTheme
import com.example.util.BudgetNotificationHelper
import com.example.viewmodel.SpendFlowViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        BudgetNotificationHelper.ensureChannel(this)
        setContent {
            SpendFlowTheme {
                SpendFlowRoot()
            }
        }
    }
}

private enum class SpendFlowTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    OVERVIEW(R.string.nav_overview, Icons.Rounded.Home, Icons.Outlined.Home, "nav_overview"),
    INSIGHTS(R.string.nav_insights, Icons.Rounded.PieChart, Icons.Outlined.PieChart, "nav_insights"),
    BUDGETS(R.string.nav_budgets, Icons.Rounded.AccountBalanceWallet, Icons.Outlined.AccountBalanceWallet, "nav_budgets"),
    REPORTS(R.string.nav_reports, Icons.Rounded.Assessment, Icons.Outlined.Assessment, "nav_reports")
}

@Composable
private fun SpendFlowRoot() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            currentUser = firebaseAuth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        key(user.uid) {
            SpendFlowAuthenticatedShell(
                currentUserId = user.uid,
                userDisplayName = user.displayName
            )
        }
    }
}

@Composable
private fun SpendFlowAuthenticatedShell(
    currentUserId: String,
    userDisplayName: String?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    val viewModel: SpendFlowViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                SpendFlowViewModel(SpendFlowRepository(db), currentUserId)
            }
        }
    )

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val actionMessage by viewModel.actionMessage.collectAsStateWithLifecycle()

    LaunchedEffect(actionMessage) {
        actionMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearActionMessage()
        }
    }

    var selectedTab by remember { mutableStateOf(SpendFlowTab.OVERVIEW) }

    // Return to Overview tab on system Back when viewing secondary tabs
    BackHandler(enabled = selectedTab != SpendFlowTab.OVERVIEW) {
        selectedTab = SpendFlowTab.OVERVIEW
    }

    // Notification runtime permission handling (Android 13+)
    var hasNotificationPermission by remember {
        mutableStateOf(BudgetNotificationHelper.hasNotificationPermission(context))
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted || BudgetNotificationHelper.hasNotificationPermission(context)
    }
    val requestNotificationPermission: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            hasNotificationPermission = true
        }
    }

    // Bottom sheets state
    var showExpenseSheet by remember { mutableStateOf(false) }
    var editingExpense by remember { mutableStateOf<ExpenseItem?>(null) }
    var preselectedCategoryId by remember { mutableStateOf<String?>(null) }

    var showCategorySheet by remember { mutableStateOf(false) }
    var editingCategory by remember { mutableStateOf<BudgetCategory?>(null) }

    var showBudgetSettingsSheet by remember { mutableStateOf(false) }

    val onSignOut: () -> Unit = {
        signOutUser(credentialManager = credentialManager, scope = scope)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                    ) {
                        SpendFlowTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { selectedTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            },
            floatingActionButton = {
                if (uiState is UiState.Success) {
                    ExtendedFloatingActionButton(
                        onClick = {
                            editingExpense = null
                            preselectedCategoryId = null
                            showExpenseSheet = true
                        },
                        icon = {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = stringResource(R.string.fab_add_expense)
                            )
                        },
                        text = { Text(stringResource(R.string.fab_add_expense)) },
                        shape = RoundedCornerShape(18.dp),
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.testTag("fab_add_expense")
                    )
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Spacer(modifier = Modifier.height(12.dp))
                        SpendFlowTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { selectedTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (val state = uiState) {
                        is UiState.Loading -> {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    CircularProgressIndicator()
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = "Syncing your budgets…",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        is UiState.Error -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = "Unable to load data",
                                        style = MaterialTheme.typography.headlineSmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = state.message,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        is UiState.Success -> {
                            val data = state.data
                            when (selectedTab) {
                                SpendFlowTab.OVERVIEW -> OverviewScreen(
                                    data = data,
                                    userDisplayName = userDisplayName,
                                    onPrevMonth = { viewModel.shiftMonth(-1) },
                                    onNextMonth = { viewModel.shiftMonth(1) },
                                    onOpenSettings = { showBudgetSettingsSheet = true },
                                    onSignOut = onSignOut,
                                    onQuickAddCategory = { category ->
                                        editingExpense = null
                                        preselectedCategoryId = category.id
                                        showExpenseSheet = true
                                    },
                                    onExpenseClick = { expense ->
                                        editingExpense = expense
                                        preselectedCategoryId = expense.categoryId
                                        showExpenseSheet = true
                                    },
                                    onNavigateToBudgets = { selectedTab = SpendFlowTab.BUDGETS }
                                )

                                SpendFlowTab.INSIGHTS -> InsightsScreen(
                                    data = data,
                                    onPrevMonth = { viewModel.shiftMonth(-1) },
                                    onNextMonth = { viewModel.shiftMonth(1) },
                                    onSelectMonth = { viewModel.selectMonth(it) }
                                )

                                SpendFlowTab.BUDGETS -> BudgetsScreen(
                                    data = data,
                                    hasNotificationPermission = hasNotificationPermission,
                                    onRequestNotificationPermission = requestNotificationPermission,
                                    onEditBudgetSettings = { showBudgetSettingsSheet = true },
                                    onAddCategory = {
                                        editingCategory = null
                                        showCategorySheet = true
                                    },
                                    onEditCategory = { cat ->
                                        editingCategory = cat
                                        showCategorySheet = true
                                    },
                                    onQuickAddExpense = { cat ->
                                        editingExpense = null
                                        preselectedCategoryId = cat.id
                                        showExpenseSheet = true
                                    }
                                )

                                SpendFlowTab.REPORTS -> ReportsScreen(
                                    data = data,
                                    onApplyPreset = { viewModel.applyReportPreset(it) },
                                    onSetStartDate = { viewModel.setReportStartDate(it) },
                                    onSetEndDate = { viewModel.setReportEndDate(it) },
                                    onSelectCategoryFilter = { viewModel.setReportCategoryFilter(it) },
                                    onExpenseClick = { expense ->
                                        editingExpense = expense
                                        preselectedCategoryId = expense.categoryId
                                        showExpenseSheet = true
                                    }
                                )
                            }

                            if (showExpenseSheet) {
                                AddEditExpenseSheet(
                                    categories = data.categories,
                                    currencyCode = data.settings.currencyCode,
                                    initialExpense = editingExpense,
                                    preselectedCategoryId = preselectedCategoryId,
                                    onDismiss = { showExpenseSheet = false },
                                    onSave = { category, amountCents, note, epochDay ->
                                        viewModel.saveExpense(
                                            appContext = context.applicationContext,
                                            existingExpense = editingExpense,
                                            category = category,
                                            amountCents = amountCents,
                                            note = note,
                                            expenseDateEpochDay = epochDay
                                        )
                                    },
                                    onDelete = if (editingExpense != null) { id ->
                                        viewModel.deleteExpense(id)
                                        showExpenseSheet = false
                                    } else null
                                )
                            }

                            if (showCategorySheet) {
                                AddEditCategorySheet(
                                    currencyCode = data.settings.currencyCode,
                                    initialCategory = editingCategory,
                                    onDismiss = { showCategorySheet = false },
                                    onSave = { name, iconKey, colorHex, budgetCents ->
                                        viewModel.saveCategory(
                                            existingCategory = editingCategory,
                                            name = name,
                                            iconKey = iconKey,
                                            colorHex = colorHex,
                                            allocatedBudgetCents = budgetCents
                                        )
                                    },
                                    onDelete = if (editingCategory != null) { id ->
                                        viewModel.deleteCategory(id)
                                        showCategorySheet = false
                                    } else null
                                )
                            }

                            if (showBudgetSettingsSheet) {
                                BudgetSettingsSheet(
                                    settings = data.settings,
                                    totalCategoryAllocatedCents = data.totalAllocatedCents,
                                    hasNotificationPermission = hasNotificationPermission,
                                    onRequestNotificationPermission = requestNotificationPermission,
                                    onDismiss = { showBudgetSettingsSheet = false },
                                    onSave = { monthlyCents, thresholdPct, alertsEnabled, currencyCode ->
                                        viewModel.saveBudgetSettings(
                                            monthlyBudgetCents = monthlyCents,
                                            alertThresholdPercent = thresholdPct,
                                            alertsEnabled = alertsEnabled,
                                            currencyCode = currencyCode
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
