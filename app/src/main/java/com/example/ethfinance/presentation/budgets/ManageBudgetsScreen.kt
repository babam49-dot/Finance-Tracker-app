package com.example.ethfinance.presentation.budgets

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.ethfinance.core.designsystem.LocalExtendedColors
import com.example.ethfinance.core.designsystem.PrimaryGreen
import com.example.ethfinance.core.util.MoneyFormatter
import com.example.ethfinance.data.local.db.entity.CategoryEntity
import com.example.ethfinance.domain.model.Budget

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManageBudgetsScreen(
    viewModel: ManageBudgetsViewModel,
    onNavigateBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val extendedColors = LocalExtendedColors.current
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    var hasNotifPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        )
    }
    var showNotifRationaleDialog by remember { mutableStateOf(false) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted
    }

    if (showNotifRationaleDialog) {
        AlertDialog(
            onDismissRequest = { showNotifRationaleDialog = false },
            title = { Text("Enable Budget Alert Notifications?") },
            text = {
                Text(
                    "Allow notifications so Ethiopian Finance Tracker can alert you when spending reaches your warning percent (e.g., 80%) or exceeds your monthly limit. Each alert triggers at most once per month."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showNotifRationaleDialog = false
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Text("Allow Notifications")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNotifRationaleDialog = false }) {
                    Text("Not Now")
                }
            }
        )
    }

    LaunchedEffect(state.errorMessage) {
        val message = state.errorMessage
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            viewModel.onEvent(ManageBudgetsUiEvent.ClearError)
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Manage Budgets",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Monthly spending limits in ETB",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        floatingActionButton = {
            if (!state.isLoading && state.budgets.isNotEmpty()) {
                FloatingActionButton(
                    onClick = { viewModel.onEvent(ManageBudgetsUiEvent.OpenAddBudget) },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = Color.White
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add Budget")
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when {
                state.isLoading -> {
                    CircularProgressIndicator(
                        modifier = Modifier.align(Alignment.Center),
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                state.budgets.isEmpty() -> {
                    EmptyBudgetsState(
                        onAddClick = { viewModel.onEvent(ManageBudgetsUiEvent.OpenAddBudget) },
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(24.dp)
                    )
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 12.dp,
                            bottom = 88.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPermission) {
                            item {
                                Card(
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = extendedColors.reviewBannerBg),
                                    border = BorderStroke(1.dp, extendedColors.reviewBannerBorder),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.NotificationsActive,
                                            contentDescription = null,
                                            tint = extendedColors.reviewOrange
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Turn on budget alerts",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "Get notified when spending crosses 80% or 100%.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        TextButton(onClick = { showNotifRationaleDialog = true }) {
                                            Text("Enable")
                                        }
                                    }
                                }
                            }
                        }

                        items(state.budgets, key = { it.id }) { budget ->
                            BudgetConfigCard(
                                budget = budget,
                                onEdit = { viewModel.onEvent(ManageBudgetsUiEvent.OpenEditBudget(budget)) },
                                onDelete = { viewModel.onEvent(ManageBudgetsUiEvent.RequestDeleteBudget(budget)) },
                                borderColor = extendedColors.cardBorder,
                                expenseRed = extendedColors.expenseRed
                            )
                        }
                    }
                }
            }
        }
    }

    val editorState = state.editorState
    if (editorState != null) {
        BudgetEditorDialog(
            editorState = editorState,
            expenseCategories = state.expenseCategories,
            usedCategoryIds = state.usedCategoryIds,
            onSelectCategory = { viewModel.onEvent(ManageBudgetsUiEvent.SelectCategory(it)) },
            onLimitChange = { viewModel.onEvent(ManageBudgetsUiEvent.UpdateLimitInput(it)) },
            onThresholdChange = { viewModel.onEvent(ManageBudgetsUiEvent.UpdateThresholdInput(it)) },
            onDismiss = { viewModel.onEvent(ManageBudgetsUiEvent.DismissEditor) },
            onSave = { viewModel.onEvent(ManageBudgetsUiEvent.SaveBudget) }
        )
    }

    val deleteTarget = state.deleteConfirmBudget
    if (deleteTarget != null) {
        AlertDialog(
            onDismissRequest = { viewModel.onEvent(ManageBudgetsUiEvent.DismissDeleteConfirm) },
            title = { Text("Delete Budget?") },
            text = {
                Text(
                    "Remove the monthly budget of ${MoneyFormatter.formatSantim(deleteTarget.limitAmountMinor)} for ${deleteTarget.categoryName}?"
                )
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.onEvent(ManageBudgetsUiEvent.ConfirmDeleteBudget) },
                    colors = ButtonDefaults.buttonColors(containerColor = extendedColors.expenseRed)
                ) {
                    Text("Delete", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.onEvent(ManageBudgetsUiEvent.DismissDeleteConfirm) }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun EmptyBudgetsState(
    onAddClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extendedColors = LocalExtendedColors.current
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, extendedColors.cardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.AccountBalanceWallet,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
            }
            Text(
                text = "No monthly budgets yet",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Set an Overall monthly spending limit or pick specific categories like Food & Dining and Transport.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = onAddClick,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Add Monthly Budget")
            }
        }
    }
}

@Composable
private fun BudgetConfigCard(
    budget: Budget,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    borderColor: Color,
    expenseRed: Color
) {
    val dotColor = remember(budget.categoryColorHex) {
        runCatching {
            budget.categoryColorHex?.let { Color(android.graphics.Color.parseColor(it)) }
        }.getOrNull() ?: PrimaryGreen
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, borderColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = budget.categoryName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = MoneyFormatter.formatSantim(budget.limitAmountMinor),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Monthly • Alert at ${budget.alertThresholdPercent}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onEdit) {
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = "Edit Budget",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "Delete Budget",
                    tint = expenseRed
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BudgetEditorDialog(
    editorState: BudgetEditorState,
    expenseCategories: List<CategoryEntity>,
    usedCategoryIds: Set<Long?>,
    onSelectCategory: (Long?) -> Unit,
    onLimitChange: (String) -> Unit,
    onThresholdChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (editorState.isEditing) "Edit Monthly Budget" else "New Monthly Budget",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Scope",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val overallInUse = usedCategoryIds.contains(null) &&
                        !(editorState.isEditing && editorState.selectedCategoryId == null)
                    FilterChip(
                        selected = editorState.selectedCategoryId == null,
                        onClick = { onSelectCategory(null) },
                        enabled = !overallInUse,
                        label = { Text("Overall") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                            selectedLabelColor = MaterialTheme.colorScheme.primary
                        )
                    )
                    expenseCategories.forEach { category ->
                        val categoryInUse = usedCategoryIds.contains(category.id) &&
                            !(editorState.isEditing && editorState.selectedCategoryId == category.id)
                        FilterChip(
                            selected = editorState.selectedCategoryId == category.id,
                            onClick = { onSelectCategory(category.id) },
                            enabled = !categoryInUse,
                            label = { Text(category.nameResKey) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                selectedLabelColor = MaterialTheme.colorScheme.primary
                            )
                        )
                    }
                }

                OutlinedTextField(
                    value = editorState.limitInput,
                    onValueChange = onLimitChange,
                    label = { Text("Monthly Limit (ETB)") },
                    placeholder = { Text("e.g. 5000") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = editorState.alertThresholdInput,
                    onValueChange = onThresholdChange,
                    label = { Text("Alert Threshold (%)") },
                    placeholder = { Text("80") },
                    supportingText = { Text("Default is 80%. Alerts trigger between 1% and 100%.") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )

                if (editorState.validationError != null) {
                    Text(
                        text = editorState.validationError,
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalExtendedColors.current.expenseRed
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onSave,
                enabled = !editorState.isSaving
            ) {
                Text(if (editorState.isEditing) "Update" else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
