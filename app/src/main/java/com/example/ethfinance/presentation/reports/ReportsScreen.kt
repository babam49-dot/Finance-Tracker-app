package com.example.ethfinance.presentation.reports

import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.EventRepeat
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.example.ethfinance.R
import com.example.ethfinance.core.designsystem.LocalExtendedColors
import com.example.ethfinance.core.util.DateUtils
import com.example.ethfinance.core.util.MoneyFormatter
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportsScreen(
    viewModel: ReportsViewModel,
    onNavigateToCategoryTransactions: () -> Unit = {},
    onNavigateToManageBudgets: () -> Unit = {},
    onNavigateToManageGoals: () -> Unit = {},
    onNavigateToCreateGoal: () -> Unit = {},
    onNavigateToManageBills: () -> Unit = {},
    onNavigateToCreateBill: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsState()
    val extendedColors = LocalExtendedColors.current
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    if (state.showCustomDatePicker) {
        val pickerState = rememberDateRangePickerState(
            initialSelectedStartDateMillis = state.rangeStartMillis.takeIf { it > 0L },
            initialSelectedEndDateMillis = state.rangeEndMillis.takeIf { it > 0L }
        )
        DatePickerDialog(
            onDismissRequest = { viewModel.dismissCustomDatePicker() },
            confirmButton = {
                TextButton(
                    onClick = {
                        val s = pickerState.selectedStartDateMillis
                        val e = pickerState.selectedEndDateMillis ?: s
                        if (s != null && e != null) {
                            viewModel.applyCustomRange(s, e)
                        }
                    },
                    enabled = pickerState.selectedStartDateMillis != null
                ) {
                    Text("Apply")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissCustomDatePicker() }) {
                    Text("Cancel")
                }
            }
        ) {
            DateRangePicker(
                state = pickerState,
                modifier = Modifier.height(420.dp)
            )
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.reports_title),
                        style = MaterialTheme.typography.displayLarge.copy(fontSize = 26.sp),
                        fontWeight = FontWeight.Bold
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { paddingValues ->
        when {
            state.isLoading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }

            state.errorMessage != null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = state.errorMessage ?: "Failed to load reports",
                            style = MaterialTheme.typography.bodyMedium,
                            color = extendedColors.expenseRed
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(onClick = { viewModel.retry() }) {
                            Text("Retry")
                        }
                    }
                }
            }

            else -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 0. Period Selector Chips + Date Range Bar
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(DateUtils.ReportPeriod.entries) { period ->
                                    val selected = state.selectedPeriod == period
                                    FilterChip(
                                        selected = selected,
                                        onClick = { viewModel.selectPeriod(period) },
                                        label = {
                                            Text(
                                                text = period.label,
                                                fontSize = 12.5.sp,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                            )
                                        },
                                        shape = RoundedCornerShape(999.dp),
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                                            selectedLabelColor = Color.White,
                                            containerColor = MaterialTheme.colorScheme.surface
                                        ),
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = true,
                                            selected = selected,
                                            borderColor = extendedColors.cardBorder,
                                            selectedBorderColor = MaterialTheme.colorScheme.primary
                                        )
                                    )
                                }
                            }

                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, extendedColors.cardBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp, vertical = 2.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(onClick = { viewModel.shiftPeriod(-1) }) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                            contentDescription = "Previous period"
                                        )
                                    }

                                    Text(
                                        text = state.dateRangeLabel,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        textAlign = TextAlign.Center,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(horizontal = 4.dp)
                                    )

                                    IconButton(
                                        onClick = { viewModel.shiftPeriod(1) },
                                        enabled = state.periodOffset < 0
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                            contentDescription = "Next period"
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 1. Dynamic Summary Card
                    item {
                        Card(
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, extendedColors.cardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(18.dp)) {
                                Text(
                                    text = state.summaryTitle,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = extendedColors.textLabel
                                )
                                Spacer(modifier = Modifier.height(12.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Total Spent",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = MoneyFormatter.formatSantim(state.totalExpenseMinor, masked = state.areAmountsHidden),
                                            style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp),
                                            fontWeight = FontWeight.Bold,
                                            color = extendedColors.expenseRed,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (state.compareWithPrevious) {
                                            Spacer(modifier = Modifier.height(4.dp))
                                            ComparisonLabel(
                                                comparison = state.expenseComparison,
                                                periodSuffix = state.comparePeriodSuffix,
                                                isExpenseMetric = true
                                            )
                                        }
                                    }

                                    Column(
                                        horizontalAlignment = Alignment.End,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = "Net Saved",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.End
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = MoneyFormatter.formatSantim(state.netSavedMinor, includeSign = true, masked = state.areAmountsHidden),
                                            style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp),
                                            fontWeight = FontWeight.Bold,
                                            color = if (state.netSavedMinor >= 0) extendedColors.incomeGreen else extendedColors.expenseRed,
                                            textAlign = TextAlign.End,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (state.compareWithPrevious) {
                                            Spacer(modifier = Modifier.height(4.dp))
                                            ComparisonLabel(
                                                comparison = state.savingsComparison,
                                                periodSuffix = state.comparePeriodSuffix,
                                                isExpenseMetric = false,
                                                textAlign = TextAlign.End
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(12.dp))
                                HorizontalDivider(color = extendedColors.divider)
                                Spacer(modifier = Modifier.height(10.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = stringResource(R.string.toggle_compare),
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 8.dp)
                                    )
                                    Switch(
                                        checked = state.compareWithPrevious,
                                        onCheckedChange = { viewModel.toggleCompare() }
                                    )
                                }
                            }
                        }
                    }

                    // 2. Spending by Category Donut Chart
                    item {
                        Card(
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, extendedColors.cardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(18.dp)) {
                                Text(
                                    text = stringResource(R.string.report_spending_by_category),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(16.dp))

                                if (state.categorySlices.isEmpty() || state.totalExpenseMinor <= 0L) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(140.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "No spending in this period",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(200.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        DonutChart(
                                            slices = state.categorySlices,
                                            onSliceClick = { slice ->
                                                viewModel.openCategoryTransactions(slice)
                                                onNavigateToCategoryTransactions()
                                            }
                                        )

                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            modifier = Modifier.widthIn(max = 112.dp)
                                        ) {
                                            Text(
                                                text = "Total Spent",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = extendedColors.textLabel,
                                                maxLines = 1
                                            )
                                            Text(
                                                text = MoneyFormatter.formatSantim(state.totalExpenseMinor, masked = state.areAmountsHidden),
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                textAlign = TextAlign.Center,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(16.dp))

                                    // Legend (sorted highest amount first, clickable)
                                    state.categorySlices.forEach { slice ->
                                        val sliceColor = parseColorSafe(slice.colorHex)

                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    viewModel.openCategoryTransactions(slice)
                                                    onNavigateToCategoryTransactions()
                                                }
                                                .padding(vertical = 6.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .padding(end = 8.dp)
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(10.dp)
                                                            .background(sliceColor, CircleShape)
                                                    )
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Text(
                                                        text = slice.categoryName,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }

                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Text(
                                                        text = "%.1f%%".format(Locale.US, slice.percentage),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = extendedColors.textLabel
                                                    )
                                                    Spacer(modifier = Modifier.width(10.dp))
                                                    Text(
                                                        text = MoneyFormatter.formatSantim(slice.amountMinor, masked = state.areAmountsHidden),
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                }
                                            }

                                            if (state.compareWithPrevious) {
                                                val comp = slice.comparison
                                                if (comp != null && comp.hasPreviousData) {
                                                    val arrow = if (comp.isIncrease) "▲" else "▼"
                                                    val color = if (comp.isIncrease) extendedColors.expenseRed else extendedColors.incomeGreen
                                                    Text(
                                                        text = "$arrow ${"%.1f".format(Locale.US, comp.percentChange)}% ${state.comparePeriodSuffix}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = color,
                                                        modifier = Modifier.padding(start = 18.dp, top = 2.dp)
                                                    )
                                                } else {
                                                    Text(
                                                        text = if (state.hasPreviousPeriodData) "No prior spend" else "No data to compare",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = extendedColors.textLabel,
                                                        modifier = Modifier.padding(start = 18.dp, top = 2.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 3. Spending Trend Area Chart
                    item {
                        Card(
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, extendedColors.cardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(18.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = stringResource(R.string.report_spending_trend),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (state.compareWithPrevious && state.previousTrendPoints.isNotEmpty()) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            Text(
                                                text = "— Current",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Text(
                                                text = "-- Previous",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = extendedColors.textLabel
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(14.dp))

                                if (state.currentTrendPoints.all { it.amountMinor == 0L } && state.previousTrendPoints.all { it.amountMinor == 0L }) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(140.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Icon(
                                                imageVector = Icons.Default.ShowChart,
                                                contentDescription = null,
                                                tint = extendedColors.textLabel,
                                                modifier = Modifier.size(32.dp)
                                            )
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(
                                                text = "No spending trend in this period",
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = "Expenses will plot here once recorded.",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = extendedColors.textLabel
                                            )
                                        }
                                    }
                                } else {
                                    TrendAreaChart(
                                        currentPoints = state.currentTrendPoints,
                                        previousPoints = if (state.compareWithPrevious) state.previousTrendPoints else emptyList(),
                                        primaryColor = MaterialTheme.colorScheme.primary,
                                        previousColor = extendedColors.textLabel.copy(alpha = 0.65f),
                                        areAmountsHidden = state.areAmountsHidden,
                                        modifier = Modifier.fillMaxWidth()
                                    )

                                    Spacer(modifier = Modifier.height(8.dp))
                                    state.peakTrendLabel?.let { peak ->
                                        Text(
                                            text = peak,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    if (state.compareWithPrevious && state.previousTrendPoints.isEmpty()) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = "Previous period: No data to compare",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = extendedColors.textLabel
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 4. Budgets (this calendar month)
                    item {
                        BudgetsReportCard(
                            budgets = state.budgetProgressList,
                            areAmountsHidden = state.areAmountsHidden,
                            onManageClick = onNavigateToManageBudgets
                        )
                    }

                    // 5. Savings Goals (under Budgets)
                    item {
                        GoalsReportCard(
                            goals = state.goalProgressList,
                            areAmountsHidden = state.areAmountsHidden,
                            onManageClick = onNavigateToManageGoals,
                            onCreateGoalClick = onNavigateToCreateGoal
                        )
                    }

                    item {
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, extendedColors.cardBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onNavigateToManageBills)
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .background(
                                                MaterialTheme.colorScheme.primaryContainer,
                                                CircleShape
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.EventRepeat,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Bill Reminders",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Track monthly, yearly, and recurring bills",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(12.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = onNavigateToManageBills,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Manage Bills")
                                    }
                                    Button(
                                        onClick = onNavigateToCreateBill,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Add Bill")
                                    }
                                }
                            }
                        }
                    }

                    // 6. Smart Insights
                    item {
                        Card(
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.Lightbulb,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(R.string.report_insights),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                if (state.insights.isEmpty()) {
                                    Text(
                                        text = "No spending insights for this period yet.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    state.insights.forEach { insight ->
                                        Text(
                                            text = "• $insight",
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 5. Export Actions
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val error = exportCsv(context, state)
                                    if (error != null) {
                                        coroutineScope.launch { snackbarHostState.showSnackbar(error) }
                                    }
                                },
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, extendedColors.cardBorder),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(imageVector = Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.action_export_csv),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Button(
                                onClick = {
                                    val error = exportPdf(context, state)
                                    if (error != null) {
                                        coroutineScope.launch { snackbarHostState.showSnackbar(error) }
                                    }
                                },
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(imageVector = Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.action_export_pdf),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    item {
                        Spacer(modifier = Modifier.height(24.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun ComparisonLabel(
    comparison: MetricComparison?,
    periodSuffix: String,
    isExpenseMetric: Boolean,
    textAlign: TextAlign = TextAlign.Start
) {
    val extendedColors = LocalExtendedColors.current
    if (comparison == null || !comparison.hasPreviousData) {
        Text(
            text = "No data to compare",
            style = MaterialTheme.typography.labelSmall,
            color = extendedColors.textLabel,
            textAlign = textAlign
        )
        return
    }

    val arrow = if (comparison.isIncrease) "▲" else "▼"
    val color = if (isExpenseMetric) {
        if (comparison.isIncrease) extendedColors.expenseRed else extendedColors.incomeGreen
    } else {
        if (comparison.isIncrease) extendedColors.incomeGreen else extendedColors.expenseRed
    }

    Text(
        text = "$arrow ${"%.1f".format(Locale.US, comparison.percentChange)}% $periodSuffix",
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        color = color,
        textAlign = textAlign
    )
}

@Composable
fun DonutChart(
    slices: List<CategorySlice>,
    onSliceClick: (CategorySlice) -> Unit = {}
) {
    Canvas(
        modifier = Modifier
            .size(180.dp)
            .pointerInput(slices) {
                detectTapGestures { offset ->
                    if (slices.isEmpty()) return@detectTapGestures
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val dx = offset.x - cx
                    val dy = offset.y - cy
                    val dist = hypot(dx, dy)
                    val outerRadius = minOf(size.width, size.height) / 2f
                    val innerRadius = (outerRadius - 40.dp.toPx()).coerceAtLeast(0f)
                    if (dist < innerRadius || dist > outerRadius) return@detectTapGestures

                    // Angle in degrees starting from -90 deg (top) clockwise [0..360)
                    var angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat() + 90f
                    if (angle < 0f) angle += 360f

                    var accum = 0f
                    for (slice in slices) {
                        val sweep = (slice.percentage / 100f) * 360f
                        if (angle >= accum && angle <= accum + sweep) {
                            onSliceClick(slice)
                            break
                        }
                        accum += sweep
                    }
                }
            }
    ) {
        val strokeWidth = 26.dp.toPx()
        val radius = (size.minDimension - strokeWidth) / 2
        val centerOffset = Offset(size.width / 2, size.height / 2)

        var startAngle = -90f

        slices.forEach { slice ->
            val sweep = (slice.percentage / 100f) * 360f
            val sliceColor = parseColorSafe(slice.colorHex)

            drawArc(
                color = sliceColor,
                startAngle = startAngle,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = Offset(centerOffset.x - radius, centerOffset.y - radius),
                size = Size(radius * 2, radius * 2),
                style = Stroke(width = strokeWidth)
            )

            startAngle += sweep
        }
    }
}

@Composable
fun TrendAreaChart(
    currentPoints: List<TrendPoint>,
    previousPoints: List<TrendPoint>,
    primaryColor: Color,
    previousColor: Color,
    areAmountsHidden: Boolean = false,
    modifier: Modifier = Modifier
) {
    val extendedColors = LocalExtendedColors.current
    if (currentPoints.isEmpty()) return

    var selectedIndex by remember(currentPoints) { mutableStateOf<Int?>(null) }
    val maxVal = maxOf(
        currentPoints.maxOfOrNull { it.amountMinor } ?: 0L,
        previousPoints.maxOfOrNull { it.amountMinor } ?: 0L
    ).coerceAtLeast(1L)
    val midVal = maxVal / 2L

    val peakIdx = currentPoints.indices.maxByOrNull { currentPoints[it].amountMinor } ?: 0
    val xLabelIndices = remember(currentPoints) {
        val last = currentPoints.lastIndex
        if (last <= 0) listOf(0)
        else if (currentPoints.size <= 7) currentPoints.indices.toList()
        else listOf(0, last / 4, last / 2, (last * 3) / 4, last).distinct()
    }

    Column(modifier = modifier) {
        // Tooltip bar shown on tap or drag
        val activeIdx = selectedIndex
        if (activeIdx != null && activeIdx in currentPoints.indices) {
            val pt = currentPoints[activeIdx]
            val prevPt = previousPoints.getOrNull(activeIdx)
            Card(
                shape = RoundedCornerShape(10.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                border = BorderStroke(1.dp, primaryColor.copy(alpha = 0.4f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = pt.label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = MoneyFormatter.formatSantim(pt.amountMinor, masked = areAmountsHidden),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = primaryColor
                        )
                        if (prevPt != null) {
                            Text(
                                text = "Prev: ${MoneyFormatter.formatSantim(prevPt.amountMinor, masked = areAmountsHidden)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        } else {
            Text(
                text = "Tap or drag on chart for daily details",
                style = MaterialTheme.typography.labelSmall,
                color = extendedColors.textLabel,
                modifier = Modifier.padding(bottom = 6.dp)
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Y-axis labels (Max, Mid, 0)
            Column(
                modifier = Modifier
                    .width(86.dp)
                    .fillMaxHeight()
                    .padding(end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End
            ) {
                Text(
                    text = MoneyFormatter.formatSantim(maxVal, masked = areAmountsHidden),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                    color = extendedColors.textLabel,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = MoneyFormatter.formatSantim(midVal, masked = areAmountsHidden),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                    color = extendedColors.textLabel,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = MoneyFormatter.formatSantim(0L, masked = areAmountsHidden),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                    color = extendedColors.textLabel,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Chart Canvas with tap + horizontal drag interaction
            val gridColor = extendedColors.divider
            val surfaceColor = MaterialTheme.colorScheme.surface
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                val density = LocalDensity.current
                val canvasWidthPx = with(density) { maxWidth.toPx() }

                fun updateSelectionForX(xPx: Float) {
                    val denom = (currentPoints.size - 1).coerceAtLeast(1)
                    val ratio = (xPx / canvasWidthPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
                    selectedIndex = (ratio * denom).roundToInt().coerceIn(0, currentPoints.lastIndex)
                }

                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(currentPoints) {
                            detectTapGestures { offset ->
                                val denom = (currentPoints.size - 1).coerceAtLeast(1)
                                val ratio = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                                val tappedIdx = (ratio * denom).roundToInt().coerceIn(0, currentPoints.lastIndex)
                                selectedIndex = if (selectedIndex == tappedIdx) null else tappedIdx
                            }
                        }
                        .pointerInput(currentPoints) {
                            detectHorizontalDragGestures(
                                onDragStart = { offset -> updateSelectionForX(offset.x) },
                                onHorizontalDrag = { change, _ ->
                                    change.consume()
                                    updateSelectionForX(change.position.x)
                                }
                            )
                        }
                ) {
                    val w = size.width
                    val h = size.height
                    val maxFloat = maxVal.toFloat()
                    val topPad = 12.dp.toPx()
                    val bottomPad = 8.dp.toPx()
                    val usableH = (h - topPad - bottomPad).coerceAtLeast(1f)

                    // Horizontal Y-axis reference gridlines (top, middle, bottom)
                    listOf(topPad, topPad + usableH / 2f, topPad + usableH).forEach { gridY ->
                        drawLine(
                            color = gridColor,
                            start = Offset(0f, gridY),
                            end = Offset(w, gridY),
                            strokeWidth = 1.dp.toPx()
                        )
                    }

                    fun mapOffsets(points: List<TrendPoint>): List<Offset> {
                        val denom = (points.size - 1).coerceAtLeast(1)
                        return points.mapIndexed { idx, pt ->
                            val x = (idx.toFloat() / denom.toFloat()) * w
                            val y = topPad + usableH * (1f - (pt.amountMinor.toFloat() / maxFloat))
                            Offset(x, y)
                        }
                    }

                    // Previous period dashed line
                    val prevOffsets = if (previousPoints.size >= 2) {
                        val mapped = mapOffsets(previousPoints)
                        val prevPath = Path().apply {
                            moveTo(mapped.first().x, mapped.first().y)
                            for (p in mapped) lineTo(p.x, p.y)
                        }
                        drawPath(
                            path = prevPath,
                            color = previousColor,
                            style = Stroke(
                                width = 2.dp.toPx(),
                                cap = StrokeCap.Round,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f)
                            )
                        )
                        mapped
                    } else emptyList()

                    val currentOffsets = mapOffsets(currentPoints)
                    val path = Path().apply {
                        moveTo(currentOffsets.first().x, currentOffsets.first().y)
                        for (p in currentOffsets) lineTo(p.x, p.y)
                    }

                    val fillPath = Path().apply {
                        moveTo(currentOffsets.first().x, currentOffsets.first().y)
                        for (p in currentOffsets) lineTo(p.x, p.y)
                        lineTo(w, topPad + usableH)
                        lineTo(0f, topPad + usableH)
                        close()
                    }

                    drawPath(
                        path = fillPath,
                        color = primaryColor.copy(alpha = 0.15f)
                    )

                    drawPath(
                        path = path,
                        color = primaryColor,
                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                    )

                    // Highlight Peak point with halo + ring
                    if (currentPoints[peakIdx].amountMinor > 0L) {
                        val peakCenter = currentOffsets[peakIdx]
                        drawCircle(
                            color = primaryColor.copy(alpha = 0.22f),
                            radius = 9.dp.toPx(),
                            center = peakCenter
                        )
                        drawCircle(
                            color = primaryColor,
                            radius = 5.dp.toPx(),
                            center = peakCenter
                        )
                        drawCircle(
                            color = surfaceColor,
                            radius = 2.dp.toPx(),
                            center = peakCenter
                        )
                    }

                    // Active tap/drag selection indicator
                    val selIdx = selectedIndex
                    if (selIdx != null && selIdx in currentOffsets.indices) {
                        val selOffset = currentOffsets[selIdx]
                        drawLine(
                            color = primaryColor.copy(alpha = 0.55f),
                            start = Offset(selOffset.x, topPad),
                            end = Offset(selOffset.x, topPad + usableH),
                            strokeWidth = 1.5.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                        )
                        drawCircle(
                            color = primaryColor,
                            radius = 6.dp.toPx(),
                            center = selOffset
                        )
                        drawCircle(
                            color = surfaceColor,
                            radius = 2.5.dp.toPx(),
                            center = selOffset
                        )
                        if (selIdx in prevOffsets.indices) {
                            drawCircle(
                                color = previousColor,
                                radius = 4.dp.toPx(),
                                center = prevOffsets[selIdx]
                            )
                        }
                    }
                }
            }
        }

        // X-axis date/month labels aligned under the plot area
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 86.dp, top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            xLabelIndices.forEach { idx ->
                Text(
                    text = currentPoints[idx].axisLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = if (idx == selectedIndex) primaryColor else extendedColors.textLabel,
                    fontWeight = if (idx == selectedIndex) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1
                )
            }
        }
    }
}

private fun parseColorSafe(hex: String): Color {
    return try {
        Color(android.graphics.Color.parseColor(hex))
    } catch (_: Exception) {
        Color.Gray
    }
}

private fun exportCsv(context: Context, state: ReportsUiState): String? {
    if (state.periodTransactions.isEmpty()) {
        return "No transactions in ${state.dateRangeLabel} to export."
    }
    return try {
        val file = File(context.cacheDir, "eth_finance_report.csv")
        val csvContent = ReportsExportFormatter.buildCsv(state.periodTransactions)
        file.writeText(csvContent, Charsets.UTF_8)
        shareFile(context, file, "text/csv")
        null
    } catch (e: Exception) {
        e.printStackTrace()
        "Failed to export CSV: ${e.message ?: "Unknown error"}"
    }
}

private fun exportPdf(context: Context, state: ReportsUiState): String? {
    if (state.periodTransactions.isEmpty() && state.budgetProgressList.isEmpty()) {
        return "No report data in ${state.dateRangeLabel} to export."
    }
    val document = PdfDocument()
    return try {
        val pageWidth = 595
        val pageHeight = 842
        val margin = 40f
        val maxY = 795f

        var pageNumber = 1
        var page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
        var canvas = page.canvas
        var y = 54f

        val titlePaint = Paint().apply {
            textSize = 18f
            isFakeBoldText = true
            color = android.graphics.Color.parseColor("#0B6B3A")
        }
        val sectionPaint = Paint().apply {
            textSize = 13f
            isFakeBoldText = true
            color = android.graphics.Color.BLACK
        }
        val headerPaint = Paint().apply {
            textSize = 10.5f
            isFakeBoldText = true
            color = android.graphics.Color.DKGRAY
        }
        val bodyPaint = Paint().apply {
            textSize = 10.5f
            isFakeBoldText = false
            color = android.graphics.Color.BLACK
        }
        val linePaint = Paint().apply {
            strokeWidth = 1f
            color = android.graphics.Color.LTGRAY
        }

        fun ensureSpace(neededHeight: Float) {
            if (y + neededHeight > maxY) {
                document.finishPage(page)
                pageNumber++
                page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
                canvas = page.canvas
                y = 50f
            }
        }

        fun drawSectionHeader(title: String) {
            ensureSpace(36f)
            canvas.drawText(title, margin, y, sectionPaint)
            y += 6f
            canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
            y += 16f
        }

        fun truncateText(text: String, maxChars: Int): String {
            return if (text.length <= maxChars) text else text.take(maxChars - 1) + "…"
        }

        // Title & Period
        canvas.drawText("Ethiopian Finance Tracker — Financial Report", margin, y, titlePaint)
        y += 22f
        canvas.drawText("Period: ${state.dateRangeLabel}", margin, y, headerPaint)
        y += 26f

        // 1. Summary Section
        drawSectionHeader(state.summaryTitle)
        canvas.drawText("Total Income: ${MoneyFormatter.formatSantim(state.totalIncomeMinor)}", margin, y, bodyPaint)
        y += 16f
        canvas.drawText("Total Spent: ${MoneyFormatter.formatSantim(state.totalExpenseMinor)}", margin, y, bodyPaint)
        y += 16f
        canvas.drawText("Net Saved: ${MoneyFormatter.formatSantim(state.netSavedMinor, includeSign = true)}", margin, y, bodyPaint)
        y += 26f

        // 2. Category Breakdown Table
        drawSectionHeader("Category Breakdown")
        if (state.categorySlices.isEmpty()) {
            canvas.drawText("No expenses recorded in this period.", margin, y, bodyPaint)
            y += 22f
        } else {
            ensureSpace(24f)
            canvas.drawText("Category", margin, y, headerPaint)
            canvas.drawText("Amount", 320f, y, headerPaint)
            canvas.drawText("Share", 490f, y, headerPaint)
            y += 14f
            for (slice in state.categorySlices) {
                ensureSpace(18f)
                canvas.drawText(truncateText(slice.categoryName, 36), margin, y, bodyPaint)
                canvas.drawText(MoneyFormatter.formatSantim(slice.amountMinor), 320f, y, bodyPaint)
                canvas.drawText("${"%.1f".format(Locale.US, slice.percentage)}%", 490f, y, bodyPaint)
                y += 16f
            }
            y += 12f
        }

        // 3. Budget Status Table
        drawSectionHeader("Budget Status (This Calendar Month)")
        if (state.budgetProgressList.isEmpty()) {
            canvas.drawText("No monthly budgets configured.", margin, y, bodyPaint)
            y += 22f
        } else {
            ensureSpace(24f)
            canvas.drawText("Budget", margin, y, headerPaint)
            canvas.drawText("Spent / Limit", 240f, y, headerPaint)
            canvas.drawText("Status", 470f, y, headerPaint)
            y += 14f
            for (budget in state.budgetProgressList) {
                ensureSpace(18f)
                val statusLabel = if (budget.overByMinor > 0L) {
                    "${budget.percentUsed.roundToInt()}% (Over)"
                } else {
                    "${budget.percentUsed.roundToInt()}%"
                }
                val spentLimitText = "${MoneyFormatter.formatAmountOnly(budget.spentMinor)} / ${MoneyFormatter.formatSantim(budget.limitMinor)}"
                canvas.drawText(truncateText(budget.categoryName, 26), margin, y, bodyPaint)
                canvas.drawText(truncateText(spentLimitText, 30), 240f, y, bodyPaint)
                canvas.drawText(statusLabel, 470f, y, bodyPaint)
                y += 16f
            }
            y += 12f
        }

        // 4. Top 10 Expenses Table
        drawSectionHeader("Top 10 Expenses")
        if (state.top10Expenses.isEmpty()) {
            canvas.drawText("No expenses recorded in this period.", margin, y, bodyPaint)
            y += 18f
        } else {
            ensureSpace(24f)
            val dateFmt = SimpleDateFormat("d MMM", Locale.US).apply {
                timeZone = DateUtils.ADDIS_TIME_ZONE
            }
            canvas.drawText("#", margin, y, headerPaint)
            canvas.drawText("Date", 65f, y, headerPaint)
            canvas.drawText("Description / Category", 130f, y, headerPaint)
            canvas.drawText("Amount", 435f, y, headerPaint)
            y += 14f
            state.top10Expenses.forEachIndexed { idx, tx ->
                ensureSpace(18f)
                val desc = tx.note?.takeIf { it.isNotBlank() }
                    ?: tx.counterpartyName?.takeIf { it.isNotBlank() }
                    ?: (tx.categoryName ?: "Expense")
                val catSuffix = tx.categoryName?.takeIf { it != desc }?.let { " ($it)" } ?: ""
                canvas.drawText("${idx + 1}.", margin, y, bodyPaint)
                canvas.drawText(dateFmt.format(Date(tx.occurredAt)), 65f, y, bodyPaint)
                canvas.drawText(truncateText("$desc$catSuffix", 42), 130f, y, bodyPaint)
                canvas.drawText(MoneyFormatter.formatSantim(tx.amountMinor), 435f, y, bodyPaint)
                y += 16f
            }
        }

        document.finishPage(page)

        val file = File(context.cacheDir, "eth_finance_report.pdf")
        FileOutputStream(file).use { output ->
            document.writeTo(output)
        }

        shareFile(context, file, "application/pdf")
        null
    } catch (e: Exception) {
        e.printStackTrace()
        "Failed to export PDF: ${e.message ?: "Unknown error"}"
    } finally {
        document.close()
    }
}

private fun shareFile(context: Context, file: File, mimeType: String) {
    val uri = FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        file
    )
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Share Report"))
}

@Composable
private fun BudgetsReportCard(
    budgets: List<BudgetProgressUiModel>,
    areAmountsHidden: Boolean,
    onManageClick: () -> Unit
) {
    val extendedColors = LocalExtendedColors.current

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, extendedColors.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Budgets",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "This calendar month",
                        style = MaterialTheme.typography.labelSmall,
                        color = extendedColors.textLabel
                    )
                }
                TextButton(onClick = onManageClick) {
                    Text(
                        text = "Manage",
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (budgets.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AccountBalanceWallet,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Text(
                        text = "Set your first budget",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = onManageClick,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Text("Set Budget", color = Color.White)
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    budgets.forEachIndexed { index, budget ->
                        BudgetProgressItem(
                            budget = budget,
                            areAmountsHidden = areAmountsHidden
                        )
                        if (index < budgets.lastIndex) {
                            HorizontalDivider(color = extendedColors.divider)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BudgetProgressItem(
    budget: BudgetProgressUiModel,
    areAmountsHidden: Boolean
) {
    val extendedColors = LocalExtendedColors.current
    val targetBarColor = when (budget.statusLevel) {
        BudgetStatusLevel.SAFE -> extendedColors.incomeGreen
        BudgetStatusLevel.WARNING -> extendedColors.reviewOrange
        BudgetStatusLevel.EXCEEDED -> extendedColors.expenseRed
    }
    val barColor by animateColorAsState(
        targetValue = targetBarColor,
        animationSpec = tween(durationMillis = 350),
        label = "budget_bar_color_${budget.id}"
    )
    val animatedProgress by animateFloatAsState(
        targetValue = budget.progressFraction,
        animationSpec = tween(durationMillis = 500),
        label = "budget_progress_${budget.id}"
    )

    val percentText = when {
        budget.spentMinor >= budget.limitMinor -> "${budget.percentUsed.roundToInt().coerceAtLeast(100)}%"
        budget.spentMinor > 0L -> "${budget.percentUsed.roundToInt().coerceIn(1, 99)}%"
        else -> "0%"
    }

    val dotColor = remember(budget.categoryColorHex, budget.isOverall, targetBarColor) {
        if (budget.isOverall) {
            targetBarColor
        } else {
            budget.categoryColorHex?.let { parseColorSafe(it) } ?: targetBarColor
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = budget.categoryName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (budget.isOverall) FontWeight.Bold else FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = percentText,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = barColor
            )
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            val spentLimitLabel = if (areAmountsHidden) {
                "••••"
            } else {
                val spentStr = MoneyFormatter.formatAmountOnly(budget.spentMinor)
                val limitStr = MoneyFormatter.formatSantim(budget.limitMinor)
                "$spentStr / $limitStr"
            }
            Text(
                text = spentLimitLabel,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (budget.overByMinor > 0L) {
                Text(
                    text = "Over by ${MoneyFormatter.formatSantim(budget.overByMinor, masked = areAmountsHidden)}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = extendedColors.expenseRed
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(9.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(extendedColors.divider)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animatedProgress)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(999.dp))
                    .background(barColor)
            )
        }

        val dailyAllowanceText = MoneyFormatter.formatSantim(budget.dailyAllowanceMinor, masked = areAmountsHidden)
        val dayWord = if (budget.remainingDays == 1) "day" else "days"
        Text(
            text = "You can spend about $dailyAllowanceText/day for the remaining ${budget.remainingDays} $dayWord",
            style = MaterialTheme.typography.labelSmall,
            color = extendedColors.textLabel
        )
    }
}

@Composable
private fun GoalsReportCard(
    goals: List<GoalProgressReportUiModel>,
    areAmountsHidden: Boolean,
    onManageClick: () -> Unit,
    onCreateGoalClick: () -> Unit
) {
    val extendedColors = LocalExtendedColors.current

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, extendedColors.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Goals",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                TextButton(onClick = onManageClick) {
                    Text(
                        text = "Manage",
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (goals.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Savings,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Text(
                        text = "Create your first goal",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = onCreateGoalClick,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Text("Create Goal", color = Color.White)
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    goals.forEachIndexed { index, goal ->
                        GoalReportProgressItem(
                            goal = goal,
                            areAmountsHidden = areAmountsHidden,
                            onClick = onManageClick
                        )
                        if (index < goals.lastIndex) {
                            HorizontalDivider(color = extendedColors.divider)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GoalReportProgressItem(
    goal: GoalProgressReportUiModel,
    areAmountsHidden: Boolean,
    onClick: () -> Unit
) {
    val extendedColors = LocalExtendedColors.current
    val animatedProgress by animateFloatAsState(
        targetValue = goal.progressFraction,
        animationSpec = tween(durationMillis = 500),
        label = "report_goal_progress_${goal.id}"
    )

    val percentText = if (goal.isCompleted) {
        "100%"
    } else {
        "${goal.percentUsed.roundToInt().coerceIn(0, 99)}%"
    }

    val daysLabel = when {
        goal.isCompleted -> "Completed!"
        goal.isOverdue -> "Overdue"
        goal.daysLeft == 0 -> "Due today"
        else -> "${goal.daysLeft} day${if (goal.daysLeft == 1) "" else "s"} left"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            ) {
                Text(
                    text = goal.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (goal.isCompleted) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "Completed",
                        tint = extendedColors.incomeGreen,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Text(
                text = "$percentText • $daysLabel",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = if (goal.isCompleted) extendedColors.incomeGreen else MaterialTheme.colorScheme.primary
            )
        }

        val savedTargetLabel = if (areAmountsHidden) {
            "••••"
        } else {
            "${MoneyFormatter.formatAmountOnly(goal.savedAmountMinor)} / ${MoneyFormatter.formatSantim(goal.targetAmountMinor)}"
        }
        Text(
            text = savedTargetLabel,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(9.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(extendedColors.divider)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animatedProgress)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(999.dp))
                    .background(MaterialTheme.colorScheme.primary)
            )
        }

        if (goal.isCompleted) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Celebration,
                    contentDescription = null,
                    tint = extendedColors.incomeGreen,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = "Goal reached! Congratulations on hitting your target.",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = extendedColors.incomeGreen
                )
            }
        } else {
            val monthlyStr = MoneyFormatter.formatSantim(goal.monthlyNeededMinor, masked = areAmountsHidden)
            Text(
                text = "Save $monthlyStr/month to reach this goal",
                style = MaterialTheme.typography.labelSmall,
                color = extendedColors.textLabel
            )
        }
    }
}
