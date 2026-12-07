package com.example.ethfinance.presentation.review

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ethfinance.R
import com.example.ethfinance.core.designsystem.LocalExtendedColors
import com.example.ethfinance.core.util.DateUtils
import com.example.ethfinance.core.util.MoneyFormatter
import com.example.ethfinance.domain.model.Transaction

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReviewScreen(
    viewModel: ReviewViewModel,
    onNavigateToDetail: (Long) -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val extendedColors = LocalExtendedColors.current
    val totalPending = state.suggestions.size + state.needsCategory.size
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.feedbackMessage) {
        val msg = state.feedbackMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.onEvent(ReviewUiEvent.ClearFeedback)
    }

    state.pickingForTransaction?.let { targetTx ->
        val isIncome = targetTx.type.name.contains("IN")
        val eligibleCategories = state.categories.filter { cat ->
            if (isIncome) cat.isIncomeCategory else !cat.isIncomeCategory && cat.id != 21L && cat.id != 22L
        }
        val merchantOrNote = targetTx.counterpartyName?.takeIf { it.isNotBlank() }
            ?: targetTx.note?.takeIf { it.isNotBlank() }

        AlertDialog(
            onDismissRequest = { viewModel.onEvent(ReviewUiEvent.DismissCategoryPicker) },
            title = {
                Column {
                    Text(
                        text = targetTx.counterpartyName ?: "Categorize Transaction",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = MoneyFormatter.formatSantim(targetTx.amountMinor, masked = state.areAmountsHidden),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (!targetTx.note.isNullOrBlank()) {
                        Text(
                            text = "Comment: ${targetTx.note}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        eligibleCategories.forEach { cat ->
                            FilterChip(
                                selected = targetTx.categoryId == cat.id,
                                onClick = {
                                    viewModel.onEvent(
                                        ReviewUiEvent.AssignCategory(
                                            transactionId = targetTx.id,
                                            categoryId = cat.id,
                                            saveRule = state.saveRuleForPicker
                                        )
                                    )
                                },
                                label = { Text(cat.nameResKey, fontSize = 12.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            )
                        }
                    }

                    if (merchantOrNote != null && !merchantOrNote.startsWith("Transfer:", ignoreCase = true)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Checkbox(
                                checked = state.saveRuleForPicker,
                                onCheckedChange = { viewModel.onEvent(ReviewUiEvent.ToggleSaveRule(it)) }
                            )
                            Text(
                                text = "Always apply for \"$merchantOrNote\"",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.onEvent(ReviewUiEvent.DismissCategoryPicker)
                    onNavigateToDetail(targetTx.id)
                }) {
                    Text("Edit Details")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.onEvent(ReviewUiEvent.DismissCategoryPicker) }) {
                    Text("Cancel")
                }
            }
        )
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(R.string.review_title),
                            style = MaterialTheme.typography.displayLarge.copy(fontSize = 26.sp),
                            fontWeight = FontWeight.Bold
                        )
                        if (totalPending > 0) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .background(extendedColors.reviewOrange, RoundedCornerShape(999.dp))
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "$totalPending",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                },
                actions = {
                    if (state.suggestions.isNotEmpty()) {
                        TextButton(onClick = { viewModel.onEvent(ReviewUiEvent.ApproveAllHighConfidence) }) {
                            Text(
                                text = stringResource(R.string.action_approve_all),
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            // Tabs: Suggestions vs Needs Category
            TabRow(
                selectedTabIndex = state.selectedTab,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.primary,
                indicator = { tabPositions ->
                    TabRowDefaults.SecondaryIndicator(
                        modifier = Modifier.tabIndicatorOffset(tabPositions[state.selectedTab]),
                        color = MaterialTheme.colorScheme.primary,
                        height = 3.dp
                    )
                }
            ) {
                Tab(
                    selected = state.selectedTab == 0,
                    onClick = { viewModel.onEvent(ReviewUiEvent.SelectTab(0)) },
                    text = {
                        Text(
                            text = "${stringResource(R.string.review_suggestions_tab)} (${state.suggestions.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = if (state.selectedTab == 0) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                )
                Tab(
                    selected = state.selectedTab == 1,
                    onClick = { viewModel.onEvent(ReviewUiEvent.SelectTab(1)) },
                    text = {
                        Text(
                            text = "${stringResource(R.string.review_needs_category_tab)} (${state.needsCategory.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = if (state.selectedTab == 1) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                )
            }

            val currentItems = if (state.selectedTab == 0) state.suggestions else state.needsCategory

            if (currentItems.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.DoneAll,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = stringResource(R.string.review_all_caught_up),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.review_all_caught_up_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(currentItems, key = { it.id }) { tx ->
                        ReviewCard(
                            transaction = tx,
                            isSuggestion = state.selectedTab == 0,
                            masked = state.areAmountsHidden,
                            onApprove = { viewModel.onEvent(ReviewUiEvent.ApproveSuggestion(tx.id)) },
                            onPickCategory = { viewModel.onEvent(ReviewUiEvent.OpenCategoryPicker(tx)) },
                            onChange = { onNavigateToDetail(tx.id) },
                            onIgnore = { viewModel.onEvent(ReviewUiEvent.IgnoreTransaction(tx.id)) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ReviewCard(
    transaction: Transaction,
    isSuggestion: Boolean,
    masked: Boolean,
    onApprove: () -> Unit,
    onPickCategory: () -> Unit,
    onChange: () -> Unit,
    onIgnore: () -> Unit
) {
    val extendedColors = LocalExtendedColors.current
    val isIncome = transaction.type.name.contains("IN")
    val amountColor = if (isIncome) extendedColors.incomeGreen else extendedColors.expenseRed
    val amountSign = if (isIncome) "+" else "-"

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, extendedColors.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = transaction.counterpartyName ?: "Transaction",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${transaction.accountName} • ${DateUtils.formatDateShort(transaction.occurredAt)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!transaction.note.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Comment: ${transaction.note}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Text(
                    text = "$amountSign${MoneyFormatter.formatSantim(transaction.amountMinor, masked = masked)}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = amountColor
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (isSuggestion && transaction.categoryName != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Box(
                        modifier = Modifier
                            .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(999.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "Suggested: ${transaction.categoryName}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }

                    Text(
                        text = "${(transaction.confidence * 100).toInt()}% match",
                        style = MaterialTheme.typography.labelSmall,
                        color = extendedColors.textLabel
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { transaction.confidence },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = extendedColors.divider
                )
            } else {
                Text(
                    text = "Tap Categorize to assign & remember this merchant",
                    style = MaterialTheme.typography.bodySmall,
                    color = extendedColors.reviewOrange
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isSuggestion) {
                    Button(
                        onClick = onApprove,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(imageVector = Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.action_approve), fontSize = 12.sp)
                    }
                } else {
                    Button(
                        onClick = onPickCategory,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier.weight(1.2f)
                    ) {
                        Icon(imageVector = Icons.Default.Category, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Categorize", fontSize = 12.sp)
                    }
                }

                OutlinedButton(
                    onClick = onChange,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, extendedColors.cardBorder),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.action_change), fontSize = 12.sp)
                }

                OutlinedButton(
                    onClick = onIgnore,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, extendedColors.cardBorder),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.action_ignore), fontSize = 12.sp)
                }
            }
        }
    }
}
