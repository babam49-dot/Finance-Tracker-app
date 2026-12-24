package com.example.ethfinance.presentation.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ethfinance.R
import com.example.ethfinance.core.designsystem.LocalExtendedColors
import com.example.ethfinance.presentation.addCash.AddCashScreen
import com.example.ethfinance.presentation.addCash.AddCashViewModel
import com.example.ethfinance.presentation.bills.BillEditorScreen
import com.example.ethfinance.presentation.bills.BillEditorViewModel
import com.example.ethfinance.presentation.bills.ManageBillsScreen
import com.example.ethfinance.presentation.bills.ManageBillsViewModel
import com.example.ethfinance.presentation.budgets.ManageBudgetsScreen
import com.example.ethfinance.presentation.budgets.ManageBudgetsViewModel
import com.example.ethfinance.presentation.goals.GoalEditorScreen
import com.example.ethfinance.presentation.goals.GoalEditorViewModel
import com.example.ethfinance.presentation.goals.ManageGoalsScreen
import com.example.ethfinance.presentation.goals.ManageGoalsViewModel
import com.example.ethfinance.presentation.home.HomeScreen
import com.example.ethfinance.presentation.home.HomeViewModel
import com.example.ethfinance.presentation.reports.ReportsScreen
import com.example.ethfinance.presentation.reports.ReportsViewModel
import com.example.ethfinance.presentation.review.ReviewScreen
import com.example.ethfinance.presentation.review.ReviewViewModel
import com.example.ethfinance.presentation.settings.SettingsScreen
import com.example.ethfinance.presentation.settings.SettingsViewModel
import com.example.ethfinance.presentation.transactionDetail.TransactionDetailScreen
import com.example.ethfinance.presentation.transactionDetail.TransactionDetailViewModel
import com.example.ethfinance.presentation.transactions.TransactionsScreen
import com.example.ethfinance.presentation.transactions.TransactionsViewModel

@Composable
fun AppNavigation(
    navController: NavHostController = rememberNavController(),
    pendingNavigationRoute: String? = null,
    onPendingNavigationConsumed: () -> Unit = {}
) {
    LaunchedEffect(pendingNavigationRoute) {
        if (pendingNavigationRoute != null) {
            val isBottomTab = bottomNavScreens.any { it.route == pendingNavigationRoute }
            if (isBottomTab) {
                navController.navigate(pendingNavigationRoute) {
                    popUpTo(navController.graph.findStartDestination().id) {
                        saveState = true
                    }
                    launchSingleTop = true
                    restoreState = true
                }
            } else {
                navController.navigate(pendingNavigationRoute) {
                    launchSingleTop = true
                }
            }
            onPendingNavigationConsumed()
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    // Check if bottom bar should be visible
    val isBottomBarVisible = bottomNavScreens.any { it.route == currentRoute }

    // Shared review badge count from HomeViewModel
    val homeViewModel: HomeViewModel = hiltViewModel()
    val homeUiState by homeViewModel.uiState.collectAsState()
    val reviewCount = homeUiState.overview.pendingReviewCount

    val extendedColors = LocalExtendedColors.current

    Scaffold(
        bottomBar = {
            if (isBottomBarVisible) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 24.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        color = Color(0xFF15181E),
                        shape = RoundedCornerShape(999.dp),
                        shadowElevation = 12.dp,
                        border = BorderStroke(1.dp, Color(0xFF282E38)),
                        modifier = Modifier.widthIn(max = 400.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .padding(horizontal = 8.dp, vertical = 7.dp)
                                .animateContentSize(animationSpec = tween(240)),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            bottomNavScreens.forEach { screen ->
                                val selected = currentRoute == screen.route
                                val label = when (screen) {
                                    Screen.Home -> stringResource(R.string.nav_home)
                                    Screen.Transactions -> stringResource(R.string.nav_transactions)
                                    Screen.Reports -> stringResource(R.string.nav_reports)
                                    Screen.Review -> stringResource(R.string.nav_review)
                                    Screen.Settings -> stringResource(R.string.nav_settings)
                                    else -> ""
                                }

                                val containerColor by animateColorAsState(
                                    targetValue = if (selected) Color.White else Color(0xFF232832),
                                    animationSpec = tween(220),
                                    label = "nav_pill_bg_${screen.route}"
                                )
                                val contentTint by animateColorAsState(
                                    targetValue = if (selected) Color(0xFF15181E) else Color(0xFFD5DCE6),
                                    animationSpec = tween(220),
                                    label = "nav_pill_tint_${screen.route}"
                                )

                                Surface(
                                    color = containerColor,
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier
                                        .height(42.dp)
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null
                                        ) {
                                            navController.navigate(screen.route) {
                                                popUpTo(navController.graph.findStartDestination().id) {
                                                    saveState = true
                                                }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(
                                            horizontal = if (selected) 14.dp else 11.dp
                                        ),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        if (screen == Screen.Review && reviewCount > 0) {
                                            BadgedBox(
                                                badge = {
                                                    Badge(
                                                        containerColor = extendedColors.reviewOrange,
                                                        contentColor = Color.White
                                                    ) {
                                                        Text("$reviewCount", fontSize = 9.sp)
                                                    }
                                                }
                                            ) {
                                                Icon(
                                                    imageVector = screen.icon,
                                                    contentDescription = label,
                                                    modifier = Modifier.size(20.dp),
                                                    tint = contentTint
                                                )
                                            }
                                        } else {
                                            Icon(
                                                imageVector = screen.icon,
                                                contentDescription = label,
                                                modifier = Modifier.size(20.dp),
                                                tint = contentTint
                                            )
                                        }

                                        AnimatedVisibility(
                                            visible = selected,
                                            enter = fadeIn(tween(180)) + expandHorizontally(tween(220)),
                                            exit = fadeOut(tween(140)) + shrinkHorizontally(tween(180))
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = label,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = contentTint,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Screen.Home.route,
            modifier = Modifier.padding(innerPadding),
            enterTransition = { fadeIn(animationSpec = tween(220)) },
            exitTransition = { fadeOut(animationSpec = tween(180)) },
            popEnterTransition = { fadeIn(animationSpec = tween(220)) },
            popExitTransition = { fadeOut(animationSpec = tween(180)) }
        ) {
            composable(Screen.Home.route) {
                HomeScreen(
                    viewModel = homeViewModel,
                    onNavigateToReview = { navController.navigate(Screen.Review.route) },
                    onNavigateToAddCash = { navController.navigate(Screen.AddCash.route) },
                    onNavigateToAccount = { accountId ->
                        // Navigate to filtered transactions
                        navController.navigate(Screen.Transactions.route)
                    }
                )
            }

            composable(Screen.Transactions.route) {
                val viewModel: TransactionsViewModel = hiltViewModel()
                TransactionsScreen(
                    viewModel = viewModel,
                    onNavigateToDetail = { id ->
                        navController.navigate(Screen.TransactionDetail.createRoute(id))
                    }
                )
            }

            composable(Screen.Reports.route) {
                val viewModel: ReportsViewModel = hiltViewModel()
                ReportsScreen(
                    viewModel = viewModel,
                    onNavigateToCategoryTransactions = {
                        navController.navigate(Screen.Transactions.route) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                        }
                    },
                    onNavigateToManageBudgets = {
                        navController.navigate(Screen.ManageBudgets.route)
                    },
                    onNavigateToManageGoals = {
                        navController.navigate(Screen.ManageGoals.route)
                    },
                    onNavigateToCreateGoal = {
                        navController.navigate(Screen.GoalEditor.createRoute())
                    },
                    onNavigateToManageBills = {
                        navController.navigate(Screen.ManageBills.route)
                    },
                    onNavigateToCreateBill = {
                        navController.navigate(Screen.BillEditor.createRoute())
                    }
                )
            }

            composable(Screen.Review.route) {
                val viewModel: ReviewViewModel = hiltViewModel()
                ReviewScreen(
                    viewModel = viewModel,
                    onNavigateToDetail = { id ->
                        navController.navigate(Screen.TransactionDetail.createRoute(id))
                    }
                )
            }

            composable(Screen.Settings.route) {
                val viewModel: SettingsViewModel = hiltViewModel()
                SettingsScreen(
                    viewModel = viewModel,
                    onNavigateToManageBudgets = {
                        navController.navigate(Screen.ManageBudgets.route)
                    }
                )
            }

            composable(
                route = Screen.ManageBudgets.route,
                enterTransition = {
                    slideIntoContainer(
                        towards = AnimatedContentTransitionScope.SlideDirection.Start,
                        animationSpec = tween(280)
                    ) + fadeIn(animationSpec = tween(240))
                },
                exitTransition = {
                    fadeOut(animationSpec = tween(180))
                },
                popEnterTransition = {
                    fadeIn(animationSpec = tween(220))
                },
                popExitTransition = {
                    slideOutOfContainer(
                        towards = AnimatedContentTransitionScope.SlideDirection.End,
                        animationSpec = tween(260)
                    ) + fadeOut(animationSpec = tween(200))
                }
            ) {
                val viewModel: ManageBudgetsViewModel = hiltViewModel()
                ManageBudgetsScreen(
                    viewModel = viewModel,
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            composable(
                route = Screen.ManageGoals.route,
                enterTransition = {
                    slideIntoContainer(
                        towards = AnimatedContentTransitionScope.SlideDirection.Start,
                        animationSpec = tween(280)
                    ) + fadeIn(animationSpec = tween(240))
                },
                exitTransition = {
                    fadeOut(animationSpec = tween(180))
                },
                popEnterTransition = {
                    fadeIn(animationSpec = tween(220))
                },
                popExitTransition = {
                    slideOutOfContainer(
                        towards = AnimatedContentTransitionScope.SlideDirection.End,
                        animationSpec = tween(260)
                    ) + fadeOut(animationSpec = tween(200))
                }
            ) {
                val viewModel: ManageGoalsViewModel = hiltViewModel()
                ManageGoalsScreen(
                    viewModel = viewModel,
                    onNavigateBack = { navController.popBackStack() },
                    onNavigateToCreateGoal = {
                        navController.navigate(Screen.GoalEditor.createRoute())
                    },
                    onNavigateToEditGoal = { goalId ->
                        navController.navigate(Screen.GoalEditor.createRoute(goalId))
                    }
                )
            }

            composable(
                route = Screen.GoalEditor.route,
                arguments = listOf(
                    navArgument("goalId") {
                        type = NavType.LongType
                        defaultValue = -1L
                    }
                ),
                enterTransition = {
                    slideIntoContainer(
                        towards = AnimatedContentTransitionScope.SlideDirection.Start,
                        animationSpec = tween(280)
                    ) + fadeIn(animationSpec = tween(240))
                },
                popExitTransition = {
                    slideOutOfContainer(
                        towards = AnimatedContentTransitionScope.SlideDirection.End,
                        animationSpec = tween(260)
                    ) + fadeOut(animationSpec = tween(200))
                }
            ) {
                val viewModel: GoalEditorViewModel = hiltViewModel()
                GoalEditorScreen(
                    viewModel = viewModel,
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            composable(
                route = Screen.ManageBills.route,
                enterTransition = {
                    slideIntoContainer(
                        towards = AnimatedContentTransitionScope.SlideDirection.Start,
                        animationSpec = tween(280)
                    ) + fadeIn(animationSpec = tween(240))
                },
                exitTransition = {
                    fadeOut(animationSpec = tween(180))
                },
                popEnterTransition = {
                    fadeIn(animationSpec = tween(220))
                },
                popExitTransition = {
                    slideOutOfContainer(
                        towards = AnimatedContentTransitionScope.SlideDirection.End,
                        animationSpec = tween(260)
                    ) + fadeOut(animationSpec = tween(200))
                }
            ) {
                val viewModel: ManageBillsViewModel = hiltViewModel()
                ManageBillsScreen(
                    viewModel = viewModel,
                    onNavigateBack = { navController.popBackStack() },
                    onNavigateToCreateBill = {
                        navController.navigate(Screen.BillEditor.createRoute())
                    },
                    onNavigateToEditBill = { billId ->
                        navController.navigate(Screen.BillEditor.createRoute(billId))
                    }
                )
            }

            composable(
                route = Screen.BillEditor.route,
                arguments = listOf(
                    navArgument("billId") {
                        type = NavType.LongType
                        defaultValue = -1L
                    }
                ),
                enterTransition = {
                    slideIntoContainer(
                        towards = AnimatedContentTransitionScope.SlideDirection.Start,
                        animationSpec = tween(280)
                    ) + fadeIn(animationSpec = tween(240))
                },
                popExitTransition = {
                    slideOutOfContainer(
                        towards = AnimatedContentTransitionScope.SlideDirection.End,
                        animationSpec = tween(260)
                    ) + fadeOut(animationSpec = tween(200))
                }
            ) {
                val viewModel: BillEditorViewModel = hiltViewModel()
                BillEditorScreen(
                    viewModel = viewModel,
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            composable(
                route = Screen.TransactionDetail.route,
                arguments = listOf(navArgument("transactionId") { type = NavType.LongType }),
                enterTransition = {
                    slideIntoContainer(
                        towards = AnimatedContentTransitionScope.SlideDirection.Start,
                        animationSpec = tween(260)
                    ) + fadeIn(animationSpec = tween(220))
                },
                popExitTransition = {
                    slideOutOfContainer(
                        towards = AnimatedContentTransitionScope.SlideDirection.End,
                        animationSpec = tween(240)
                    ) + fadeOut(animationSpec = tween(180))
                }
            ) {
                val viewModel: TransactionDetailViewModel = hiltViewModel()
                TransactionDetailScreen(
                    viewModel = viewModel,
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            composable(
                route = Screen.AddCash.route,
                enterTransition = {
                    slideIntoContainer(
                        towards = AnimatedContentTransitionScope.SlideDirection.Up,
                        animationSpec = tween(260)
                    ) + fadeIn(animationSpec = tween(220))
                },
                popExitTransition = {
                    slideOutOfContainer(
                        towards = AnimatedContentTransitionScope.SlideDirection.Down,
                        animationSpec = tween(240)
                    ) + fadeOut(animationSpec = tween(180))
                }
            ) {
                val viewModel: AddCashViewModel = hiltViewModel()
                AddCashScreen(
                    viewModel = viewModel,
                    onDismiss = { navController.popBackStack() }
                )
            }
        }
    }
}
