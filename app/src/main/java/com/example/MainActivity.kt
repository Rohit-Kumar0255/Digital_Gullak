package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.auth.AuthScreen
import com.example.auth.attemptAutoSignIn
import com.example.auth.signOut
import com.example.data.firebase.GullakRepository
import com.example.data.model.GullakTransaction
import com.example.data.model.UiState
import com.example.ui.components.NotificationsBottomSheet
import com.example.ui.components.TransactionReceiptSheet
import com.example.ui.screens.AddMoneyScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.GoalsScreen
import com.example.ui.screens.HelpSupportScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.ProfileSettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.WithdrawMoneyScreen
import com.example.ui.theme.DigitalGullakTheme
import com.example.ui.viewmodel.GullakViewModel
import com.example.util.LocalNotificationHelper
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay

object GullakRoutes {
    const val HOME = "home"
    const val HISTORY = "history"
    const val GOALS = "goals"
    const val PROFILE = "profile"
    const val ADD_MONEY = "add_money?goalId={goalId}"
    const val WITHDRAW = "withdraw"
    const val HELP = "help"

    fun addMoneyRoute(goalId: String? = null): String {
        return if (goalId.isNullOrBlank()) "add_money" else "add_money?goalId=$goalId"
    }
}

private data class TopTabItem(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val topTabs = listOf(
    TopTabItem(GullakRoutes.HOME, "Home", Icons.Filled.Home, Icons.Outlined.Home),
    TopTabItem(GullakRoutes.HISTORY, "History", Icons.Filled.History, Icons.Outlined.History),
    TopTabItem(GullakRoutes.GOALS, "Goals", Icons.Filled.Flag, Icons.Outlined.Flag),
    TopTabItem(GullakRoutes.PROFILE, "Profile", Icons.Filled.Person, Icons.Outlined.Person)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        LocalNotificationHelper.ensureChannel(this)
        setContent {
            DigitalGullakTheme {
                AppNavigation()
            }
        }
    }
}

@Composable
fun AppNavigation() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var isCheckingSplash by remember { mutableStateOf(true) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(Unit) {
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = { currentUser = Firebase.auth.currentUser },
            onUnauthenticated = { },
            scope = scope
        )
        delay(850L)
        isCheckingSplash = false
    }

    when {
        isCheckingSplash -> SplashScreen()
        currentUser == null -> AuthScreen(
            onAuthSuccess = { currentUser = Firebase.auth.currentUser }
        )
        else -> {
            val uid = currentUser!!.uid
            key(uid) {
                AuthenticatedGullakApp(
                    currentUserId = uid,
                    onSignOut = {
                        signOut(
                            credentialManager = credentialManager,
                            scope = scope,
                            onSignOutComplete = { currentUser = null }
                        )
                    }
                )
            }
        }
    }
}

@Composable
private fun AuthenticatedGullakApp(
    currentUserId: String,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val viewModel: GullakViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                GullakViewModel(GullakRepository(db), currentUserId)
            }
        }
    )

    val accountState by viewModel.accountState.collectAsStateWithLifecycle()
    val transactionsState by viewModel.transactionsState.collectAsStateWithLifecycle()
    val goalsState by viewModel.goalsState.collectAsStateWithLifecycle()
    val notificationsState by viewModel.notificationsState.collectAsStateWithLifecycle()
    val actionState by viewModel.actionState.collectAsStateWithLifecycle()

    val account = (accountState as? UiState.Success)?.data
    val transactions = (transactionsState as? UiState.Success)?.data.orEmpty()
    val goals = (goalsState as? UiState.Success)?.data.orEmpty()
    val notifications = (notificationsState as? UiState.Success)?.data.orEmpty()

    var selectedTransaction by remember { mutableStateOf<GullakTransaction?>(null) }
    var showNotificationsSheet by remember { mutableStateOf(false) }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showTopChrome = currentRoute in topTabs.map { it.route }

    val navigateToTopTab: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isExpandedWidth = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (showTopChrome && !isExpandedWidth) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        topTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTopTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("nav_tab_${tab.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showTopChrome && isExpandedWidth) {
                    NavigationRail(
                        modifier = Modifier.fillMaxHeight(),
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        Spacer(Modifier.weight(0.2f))
                        topTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTopTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("rail_tab_${tab.route}")
                            )
                        }
                        Spacer(Modifier.weight(1f))
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    NavHost(
                        navController = navController,
                        startDestination = GullakRoutes.HOME
                    ) {
                        composable(GullakRoutes.HOME) {
                            DashboardScreen(
                                accountState = accountState,
                                transactionsState = transactionsState,
                                goalsState = goalsState,
                                notificationsState = notificationsState,
                                onNavigateAddMoney = { goalId ->
                                    navController.navigate(GullakRoutes.addMoneyRoute(goalId))
                                },
                                onNavigateWithdraw = {
                                    navController.navigate(GullakRoutes.WITHDRAW)
                                },
                                onNavigateHistory = { navigateToTopTab(GullakRoutes.HISTORY) },
                                onNavigateGoals = { navigateToTopTab(GullakRoutes.GOALS) },
                                onOpenNotifications = { showNotificationsSheet = true },
                                onSelectTransaction = { selectedTransaction = it }
                            )
                        }

                        composable(GullakRoutes.HISTORY) {
                            HistoryScreen(
                                account = account,
                                transactionsState = transactionsState,
                                onSelectTransaction = { selectedTransaction = it }
                            )
                        }

                        composable(GullakRoutes.GOALS) {
                            GoalsScreen(
                                goalsState = goalsState,
                                onCreateGoal = { title, cadence, targetPaise ->
                                    viewModel.createGoal(title, cadence, targetPaise)
                                },
                                onDeleteGoal = { viewModel.deleteGoal(it) },
                                onDepositToGoal = { goalId ->
                                    navController.navigate(GullakRoutes.addMoneyRoute(goalId))
                                }
                            )
                        }

                        composable(GullakRoutes.PROFILE) {
                            ProfileSettingsScreen(
                                account = account,
                                actionState = actionState,
                                onSaveProfile = { name, phone, upi, bank, goalRem, monthlySum ->
                                    viewModel.updateProfile(name, phone, upi, bank, goalRem, monthlySum)
                                },
                                onTriggerGoalReminder = {
                                    viewModel.triggerGoalReminder { title, msg ->
                                        LocalNotificationHelper.showAlert(context, title, msg)
                                    }
                                },
                                onTriggerMonthlySummary = {
                                    viewModel.generateMonthlySummaryNotification(account, transactions) { title, msg ->
                                        LocalNotificationHelper.showAlert(context, title, msg)
                                    }
                                },
                                onNavigateHelp = { navController.navigate(GullakRoutes.HELP) },
                                onSignOut = onSignOut,
                                onResetAction = { viewModel.resetActionState() }
                            )
                        }

                        composable(
                            route = GullakRoutes.ADD_MONEY,
                            arguments = listOf(
                                navArgument("goalId") {
                                    type = NavType.StringType
                                    nullable = true
                                    defaultValue = null
                                }
                            )
                        ) { entry ->
                            val preselectedGoalId = entry.arguments?.getString("goalId")
                            AddMoneyScreen(
                                account = account,
                                goals = goals,
                                preselectedGoalId = preselectedGoalId,
                                actionState = actionState,
                                onSubmitDeposit = { amountPaise, method, source, note, goalId, simFail ->
                                    viewModel.submitDeposit(
                                        amountPaise = amountPaise,
                                        method = method,
                                        sourceLabel = source,
                                        note = note,
                                        goalId = goalId,
                                        simulateFailure = simFail,
                                        onSystemAlert = { title, msg ->
                                            LocalNotificationHelper.showAlert(context, title, msg)
                                        }
                                    )
                                },
                                onResetAction = { viewModel.resetActionState() },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(GullakRoutes.WITHDRAW) {
                            WithdrawMoneyScreen(
                                account = account,
                                actionState = actionState,
                                onSubmitWithdrawal = { amountPaise, method, dest, note ->
                                    viewModel.submitWithdrawal(
                                        amountPaise = amountPaise,
                                        method = method,
                                        destinationLabel = dest,
                                        note = note,
                                        onSystemAlert = { title, msg ->
                                            LocalNotificationHelper.showAlert(context, title, msg)
                                        }
                                    )
                                },
                                onResetAction = { viewModel.resetActionState() },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(GullakRoutes.HELP) {
                            HelpSupportScreen(
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }
                }
            }
        }
    }

    selectedTransaction?.let { tx ->
        TransactionReceiptSheet(
            transaction = tx,
            onDismiss = { selectedTransaction = null }
        )
    }

    if (showNotificationsSheet) {
        NotificationsBottomSheet(
            notifications = notifications,
            onMarkRead = { viewModel.markNotificationRead(it) },
            onSendTestReminder = {
                viewModel.triggerGoalReminder { title, msg ->
                    LocalNotificationHelper.showAlert(context, title, msg)
                }
            },
            onDismiss = { showNotificationsSheet = false }
        )
    }
}
