package com.example.ethfinance.presentation.home

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.AssignmentLate
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.ethfinance.R
import com.example.ethfinance.core.designsystem.LocalExtendedColors
import com.example.ethfinance.core.util.DateUtils
import com.example.ethfinance.core.util.MoneyFormatter
import com.example.ethfinance.data.local.db.entity.AccountEntity
import com.example.ethfinance.data.local.db.entity.AccountType
import com.example.ethfinance.domain.model.Account

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onNavigateToReview: () -> Unit,
    onNavigateToAddCash: () -> Unit,
    onNavigateToAccount: (Long) -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val extendedColors = LocalExtendedColors.current
    val overview = state.overview
    val context = LocalContext.current

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val granted = permissions[Manifest.permission.READ_SMS] == true || permissions[Manifest.permission.RECEIVE_SMS] == true
        if (granted) {
            viewModel.onEvent(HomeUiEvent.SyncNow)
        }
    }

    val handleSync = {
        val hasReadSms = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED
        if (hasReadSms) {
            viewModel.onEvent(HomeUiEvent.SyncNow)
        } else {
            permissionLauncher.launch(
                arrayOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS)
            )
        }
    }

    Scaffold(
        topBar = {
            HomeTopBar(
                isLiveMode = !overview.isSampleMode,
                areAmountsHidden = overview.areAmountsHidden,
                isSyncing = state.isSyncing,
                onToggleHideAmounts = { viewModel.onEvent(HomeUiEvent.ToggleHideAmounts) },
                onSyncNow = handleSync
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onNavigateToAddCash,
                shape = RoundedCornerShape(999.dp),
                containerColor = Color(0xFF0F5132),
                contentColor = Color.White,
                modifier = Modifier.padding(bottom = 6.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.AccountBalanceWallet,
                        contentDescription = stringResource(R.string.btn_log_cash),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.btn_log_cash),
                        style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.5.sp),
                        color = Color.White
                    )
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 1. Demo Mode Banner
            if (overview.isSampleMode && !state.isSampleBannerDismissed) {
                item {
                    DemoBanner(onDismiss = { viewModel.onEvent(HomeUiEvent.DismissSampleBanner) })
                }
            }

            // 2. Total Tracked Money Card
            item {
                TotalTrackedMoneyCard(
                    totalTrackedMinor = overview.totalTrackedMinor,
                    digitalBalanceMinor = overview.digitalBalanceMinor,
                    cashBalanceMinor = overview.cashBalanceMinor,
                    masked = overview.areAmountsHidden
                )
            }

            // 3. Review Banner (when pending > 0)
            if (overview.pendingReviewCount > 0) {
                item {
                    ReviewBanner(
                        pendingCount = overview.pendingReviewCount,
                        onClick = onNavigateToReview
                    )
                }
            }

            // 4. This Month's Cash Flow Card
            item {
                CashFlowCard(
                    incomeMinor = overview.cashFlow.incomeMinor,
                    expenseMinor = overview.cashFlow.expenseMinor,
                    netFlowMinor = overview.cashFlow.netFlowMinor,
                    masked = overview.areAmountsHidden
                )
            }

            // 5. Mini Insight Row
            if (!state.isMiniInsightDismissed) {
                item {
                    MiniInsightRow(
                        insightText = "You spent 18% more on Transport than last week.",
                        onDismiss = { viewModel.onEvent(HomeUiEvent.DismissMiniInsight) }
                    )
                }
            }

            // 6. Tracked Accounts Card Deck
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.tracked_accounts_title),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp
                        ),
                        color = extendedColors.textLabel
                    )
                    if (overview.accounts.size > 1) {
                        Text(
                            text = "Tap card to switch",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                            color = extendedColors.textLabel
                        )
                    }
                }
            }

            if (overview.accounts.isEmpty()) {
                item {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, extendedColors.cardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No tracked accounts yet. Switch to Live SMS Mode or log physical cash to add a card.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                item {
                    TrackedAccountsCardDeck(
                        accounts = overview.accounts,
                        masked = overview.areAmountsHidden,
                        onOpenAccount = { id -> onNavigateToAccount(id) },
                        onAddCash = onNavigateToAddCash
                    )
                }
            }

            // Bottom space for FAB and floating pill bar
            item {
                Spacer(modifier = Modifier.height(78.dp))
            }
        }
    }
}

@Composable
fun HomeTopBar(
    isLiveMode: Boolean,
    areAmountsHidden: Boolean,
    isSyncing: Boolean,
    onToggleHideAmounts: () -> Unit,
    onSyncNow: () -> Unit
) {
    val extendedColors = LocalExtendedColors.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.overview_title),
                style = MaterialTheme.typography.titleLarge.copy(fontSize = 23.sp),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = if (isLiveMode) {
                    stringResource(R.string.overview_subtitle_live)
                } else {
                    stringResource(R.string.overview_subtitle_demo)
                },
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (isLiveMode) {
                IconButton(
                    onClick = onSyncNow,
                    modifier = Modifier
                        .size(38.dp)
                        .background(MaterialTheme.colorScheme.surface, CircleShape)
                        .border(1.dp, extendedColors.cardBorder, CircleShape)
                ) {
                    if (isSyncing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Sync,
                            contentDescription = "Sync",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            IconButton(
                onClick = onToggleHideAmounts,
                modifier = Modifier
                    .size(38.dp)
                    .background(MaterialTheme.colorScheme.surface, CircleShape)
                    .border(1.dp, extendedColors.cardBorder, CircleShape)
            ) {
                Icon(
                    imageVector = if (areAmountsHidden) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                    contentDescription = "Toggle amount visibility",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
fun DemoBanner(onDismiss: () -> Unit) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.demo_banner_message),
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onDismiss, modifier = Modifier.size(22.dp)) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Dismiss",
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}

@Composable
fun TotalTrackedMoneyCard(
    totalTrackedMinor: Long,
    digitalBalanceMinor: Long,
    cashBalanceMinor: Long,
    masked: Boolean
) {
    val extendedColors = LocalExtendedColors.current

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, extendedColors.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = stringResource(R.string.total_tracked_money),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp
                ),
                color = extendedColors.textLabel
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = MoneyFormatter.formatSantim(totalTrackedMinor, masked = masked),
                style = MaterialTheme.typography.headlineLarge.copy(fontSize = 25.sp),
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = extendedColors.divider, thickness = 1.dp)
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.digital_balance_label),
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = MoneyFormatter.formatSantim(digitalBalanceMinor, masked = masked),
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = stringResource(R.string.physical_cash_label),
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = MoneyFormatter.formatSantim(cashBalanceMinor, masked = masked),
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                        fontWeight = FontWeight.SemiBold,
                        color = extendedColors.cashGold
                    )
                }
            }
        }
    }
}

@Composable
fun ReviewBanner(
    pendingCount: Int,
    onClick: () -> Unit
) {
    val extendedColors = LocalExtendedColors.current

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = extendedColors.reviewBannerBg),
        border = BorderStroke(1.dp, extendedColors.reviewBannerBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .background(extendedColors.reviewOrange.copy(alpha = 0.15f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.AssignmentLate,
                    contentDescription = null,
                    tint = extendedColors.reviewOrange,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = pluralStringResource(R.plurals.review_banner_title, pendingCount, pendingCount),
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.review_banner_subtitle),
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
fun CashFlowCard(
    incomeMinor: Long,
    expenseMinor: Long,
    netFlowMinor: Long,
    masked: Boolean
) {
    val extendedColors = LocalExtendedColors.current

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, extendedColors.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = stringResource(R.string.cash_flow_title),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp
                ),
                color = extendedColors.textLabel
            )
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Income Column
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .background(extendedColors.incomeGreen, CircleShape)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = stringResource(R.string.cash_flow_income),
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = MoneyFormatter.formatSantim(incomeMinor, includeSign = true, masked = masked),
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.5.sp),
                        fontWeight = FontWeight.Bold,
                        color = extendedColors.incomeGreen
                    )
                }

                // Expenses Column
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .background(extendedColors.expenseRed, CircleShape)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = stringResource(R.string.cash_flow_expense),
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = MoneyFormatter.formatSantim(-expenseMinor, masked = masked),
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.5.sp),
                        fontWeight = FontWeight.Bold,
                        color = extendedColors.expenseRed
                    )
                }

                // Net Flow Column
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = stringResource(R.string.cash_flow_net),
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    val netColor = if (netFlowMinor >= 0) extendedColors.incomeGreen else extendedColors.expenseRed
                    Text(
                        text = MoneyFormatter.formatSantim(netFlowMinor, includeSign = true, masked = masked),
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.5.sp),
                        fontWeight = FontWeight.Bold,
                        color = netColor
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = extendedColors.divider, thickness = 1.dp)
            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = stringResource(R.string.cash_flow_footnote),
                style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic, fontSize = 10.5.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun MiniInsightRow(
    insightText: String,
    onDismiss: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Lightbulb,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = insightText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onDismiss, modifier = Modifier.size(20.dp)) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Dismiss",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
fun AccountCard(
    account: Account,
    masked: Boolean,
    onClick: () -> Unit
) {
    val extendedColors = LocalExtendedColors.current

    val (icon, iconTint, iconBg) = when (account.type) {
        AccountType.BANK_CBE -> Triple(Icons.Default.AccountBalance, extendedColors.cbeAccent, extendedColors.cbeAccentBg)
        AccountType.TELEBIRR -> Triple(Icons.Default.PhoneAndroid, extendedColors.telebirrAccent, extendedColors.telebirrAccentBg)
        AccountType.CASH -> Triple(Icons.Default.Payments, extendedColors.cashGold, Color(0xFFFFF8E7))
        AccountType.BANK_OTHER -> Triple(Icons.Default.AccountBalance, MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.primaryContainer)
    }

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, extendedColors.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .background(iconBg, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = account.displayName,
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                if (account.currentBalanceMinor != null) {
                    Text(
                        text = account.maskedNumber,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (account.balanceUpdatedAt != null) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.updated_ago, DateUtils.formatRelativeTime(account.balanceUpdatedAt)),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                            color = extendedColors.textLabel
                        )
                    }
                } else {
                    Text(
                        text = account.maskedNumber,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.balance_unavailable),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                        color = extendedColors.textLabel
                    )
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                if (account.currentBalanceMinor != null) {
                    Text(
                        text = MoneyFormatter.formatSantim(account.currentBalanceMinor, masked = masked),
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (account.isSample) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.tag_sample),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp
                            ),
                            color = extendedColors.sampleTag
                        )
                    }
                } else {
                    Text(
                        text = "Unavailable",
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun TrackedAccountsCardDeck(
    accounts: List<Account>,
    masked: Boolean,
    onOpenAccount: (Long) -> Unit,
    onAddCash: () -> Unit
) {
    if (accounts.isEmpty()) return

    var frontAccountId by remember(accounts.map { it.id }) {
        mutableStateOf(accounts.first().id)
    }

    val frontAccount = accounts.firstOrNull { it.id == frontAccountId } ?: accounts.first()
    val backAccounts = accounts.filter { it.id != frontAccount.id }
    val headerStripStep = 44.dp
    val frontCardHeight = 186.dp
    val totalHeight = (headerStripStep * backAccounts.size) + frontCardHeight

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(totalHeight)
    ) {
        // Peeking stacked header strips for other tracked accounts (CBE, Telebirr, Cash, Other Banks)
        backAccounts.forEachIndexed { index, account ->
            val palette = accountCardPalette(account, index)
            val topOffset = headerStripStep * index
            Card(
                shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 12.dp, bottomEnd = 12.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .offset(y = topOffset)
                    .height(92.dp)
                    .clickable { frontAccountId = account.id }
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.horizontalGradient(listOf(palette.first, palette.second)))
                        .padding(horizontal = 18.dp, vertical = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = accountCardIcon(account.type),
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = accountShortLabel(account),
                                style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.5.sp),
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = formatCardMaskedSuffix(account.maskedNumber),
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.85f),
                                maxLines = 1
                            )
                            val balText = account.currentBalanceMinor?.let {
                                MoneyFormatter.formatSantim(it, masked = masked)
                            } ?: "Unavailable"
                            Text(
                                text = balText,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // Front active card at bottom of stack
        val frontOffset = headerStripStep * backAccounts.size
        val frontIndex = accounts.indexOfFirst { it.id == frontAccount.id }.coerceAtLeast(0)
        val frontPalette = accountCardPalette(frontAccount, frontIndex)

        AnimatedContent(
            targetState = frontAccount,
            transitionSpec = {
                fadeIn(tween(220)) togetherWith fadeOut(tween(180))
            },
            label = "front_account_card",
            modifier = Modifier
                .fillMaxWidth()
                .offset(y = frontOffset)
                .height(frontCardHeight)
        ) { active ->
            Card(
                shape = RoundedCornerShape(22.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .clickable { onOpenAccount(active.id) }
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(frontPalette.first, frontPalette.second)
                            )
                        )
                        .padding(horizontal = 20.dp, vertical = 16.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Top Row: Institution badge + account mask / Sample
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.2f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = accountCardIcon(active.type),
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = accountShortLabel(active),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (active.isSample) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = Color.Black.copy(alpha = 0.25f)
                                    ) {
                                        Text(
                                            text = "SAMPLE",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = formatCardMaskedSuffix(active.maskedNumber),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White.copy(alpha = 0.9f)
                                )
                            }
                        }

                        // Balance Row
                        Column {
                            Text(
                                text = "Balance",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.78f)
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = if (active.currentBalanceMinor != null) {
                                    MoneyFormatter.formatSantim(active.currentBalanceMinor, masked = masked)
                                } else {
                                    stringResource(R.string.balance_unavailable)
                                },
                                style = MaterialTheme.typography.headlineMedium.copy(fontSize = 24.sp),
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        // Bottom Row: Account name + Updated + "+ Log Cash" dark pill
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = active.displayName,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White.copy(alpha = 0.95f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                active.balanceUpdatedAt?.let { updated ->
                                    Text(
                                        text = stringResource(R.string.updated_ago, DateUtils.formatRelativeTime(updated)),
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = Color.White.copy(alpha = 0.75f),
                                        maxLines = 1
                                    )
                                }
                            }

                            Surface(
                                color = Color(0xFF15181E),
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.clickable { onAddCash() }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = stringResource(R.string.btn_log_cash),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White,
                                        maxLines = 1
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

private fun accountCardIcon(type: AccountType) = when (type) {
    AccountType.BANK_CBE -> Icons.Default.AccountBalance
    AccountType.TELEBIRR -> Icons.Default.PhoneAndroid
    AccountType.CASH -> Icons.Default.Payments
    AccountType.BANK_OTHER -> Icons.Default.AccountBalance
}

private fun accountShortLabel(account: Account): String = when (account.type) {
    AccountType.BANK_CBE -> "CBE"
    AccountType.TELEBIRR -> "Telebirr"
    AccountType.CASH -> "Physical Cash"
    AccountType.BANK_OTHER -> account.institutionName.ifBlank { "Bank" }
}

private fun formatCardMaskedSuffix(maskedNumber: String): String {
    val clean = maskedNumber.trim()
    if (clean.isEmpty()) return "••••"
    val last4 = clean.takeLast(4)
    return if (clean.length > 4) "•••• $last4" else clean
}

private fun accountCardPalette(account: Account, index: Int): Pair<Color, Color> {
    return when (account.type) {
        AccountType.TELEBIRR -> Color(0xFF0B6B3A) to Color(0xFF159454)
        AccountType.CASH -> Color(0xFF9E6B12) to Color(0xFFD1961E)
        AccountType.BANK_CBE -> {
            if (index % 2 == 0) Color(0xFF563DF0) to Color(0xFF7B63FF)
            else Color(0xFF5B1A4D) to Color(0xFF8A2C75)
        }
        AccountType.BANK_OTHER -> Color(0xFF1E4E79) to Color(0xFF2B71B0)
    }
}
