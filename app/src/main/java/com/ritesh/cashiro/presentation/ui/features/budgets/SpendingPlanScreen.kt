package com.ritesh.cashiro.presentation.ui.features.budgets

import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ritesh.cashiro.data.database.entity.BudgetType
import com.ritesh.cashiro.data.database.entity.SpendingPlanDailyClosureEntity
import com.ritesh.cashiro.data.database.entity.TransactionEntity
import com.ritesh.cashiro.data.repository.BudgetWithSpending
import com.ritesh.cashiro.data.repository.SpendingPlanCalculator
import com.ritesh.cashiro.data.repository.SpendingPlanSnapshot
import com.ritesh.cashiro.presentation.effects.overScrollVertical
import com.ritesh.cashiro.presentation.effects.rememberOverscrollFlingBehavior
import com.ritesh.cashiro.presentation.ui.components.CalendarHeatmapGrid
import com.ritesh.cashiro.presentation.ui.components.CustomTitleTopAppBar
import com.ritesh.cashiro.presentation.ui.components.ListItemPosition
import com.ritesh.cashiro.presentation.ui.components.LoadingCircle
import com.ritesh.cashiro.presentation.ui.components.SectionHeader
import com.ritesh.cashiro.presentation.ui.components.TransactionItem
import com.ritesh.cashiro.presentation.ui.components.toShape
import com.ritesh.cashiro.presentation.ui.features.categories.CategoriesViewModel
import com.ritesh.cashiro.presentation.ui.features.categories.NavigationContent
import com.ritesh.cashiro.presentation.ui.icons.Edit2
import com.ritesh.cashiro.presentation.ui.icons.Iconax
import com.ritesh.cashiro.presentation.ui.theme.Dimensions
import com.ritesh.cashiro.presentation.ui.theme.Spacing
import com.ritesh.cashiro.utils.CurrencyFormatter
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalSharedTransitionApi::class)
@Composable
fun SharedTransitionScope.SpendingPlanScreen(
    selectedPlanId: Long? = null,
    onNavigateBack: () -> Unit,
    onNavigateToBudgets: () -> Unit,
    onNavigateToBudgetDetail: (Long) -> Unit,
    onTransactionClick: (Long, String?) -> Unit,
    budgetViewModel: BudgetViewModel = hiltViewModel(),
    categoriesViewModel: CategoriesViewModel = hiltViewModel(),
    animatedContentScope: AnimatedContentScope? = null,
    blurEffects: Boolean
) {
    val uiState by budgetViewModel.uiState.collectAsStateWithLifecycle()
    val categories by categoriesViewModel.categories.collectAsStateWithLifecycle()
    val subcategories by categoriesViewModel.subcategories.collectAsStateWithLifecycle()

    val categoriesMap = remember(categories) { categories.associateBy { it.name } }
    val subcategoriesMap = remember(subcategories) {
        subcategories.values.flatten().associateBy { it.name }
    }
    val accountsMap = remember(uiState.allAccounts) {
        uiState.allAccounts.associateBy { "${it.bankName}_${it.accountLast4}" }
    }

    val plans = remember(uiState.budgets) {
        uiState.budgets
            .filter { it.budget.budgetType == BudgetType.SPENDING_PLAN }
            .sortedWith(
                compareByDescending<BudgetWithSpending> { it.budget.isActiveToday() }
                    .thenByDescending { it.budget.updatedAt }
            )
    }
    var selectedOverrideId by remember { mutableStateOf<Long?>(null) }
    var lastSelectedId by remember { mutableLongStateOf(-1L) }
    val today = LocalDate.now()
    val defaultPlanId = remember(plans, today) {
        plans.firstOrNull { it.budget.isActiveToday(today) }?.budget?.id
            ?: plans.firstOrNull()?.budget?.id
    }
    val targetPlanId = selectedOverrideId ?: selectedPlanId ?: defaultPlanId

    LaunchedEffect(targetPlanId) {
        if (targetPlanId != null && targetPlanId != lastSelectedId) {
            lastSelectedId = targetPlanId
            budgetViewModel.selectBudget(targetPlanId)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            budgetViewModel.clearSelectedBudget()
        }
    }

    val selectedPlan = uiState.selectedBudget
    val transactions = uiState.selectedBudgetTransactions
    val closures = uiState.selectedBudgetClosures
    val hazeState = remember { HazeState() }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val scrollBehaviorSmall = TopAppBarDefaults.pinnedScrollBehavior()
    val lazyListState = rememberLazyListState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            CustomTitleTopAppBar(
                title = "Plan de gasto",
                hazeState = hazeState,
                scrollBehaviorSmall = scrollBehaviorSmall,
                scrollBehaviorLarge = scrollBehavior,
                hasBackButton = true,
                hasActionButton = true,
                navigationContent = {
                    NavigationContent { onNavigateBack() }
                },
                actionContent = {
                    IconButton(
                        onClick = {
                            selectedPlan?.budget?.id?.let(onNavigateToBudgetDetail)
                        },
                        enabled = selectedPlan != null,
                        colors = IconButtonDefaults.iconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            contentColor = MaterialTheme.colorScheme.onBackground
                        ),
                        modifier = Modifier.padding(end = Dimensions.Padding.content)
                    ) {
                        Icon(
                            imageVector = Iconax.Edit2,
                            contentDescription = "Editar plan",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                },
                blurEffects = blurEffects
            )
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(hazeState)
        ) {
            when {
                uiState.isLoading && plans.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        LoadingCircle()
                    }
                }
                plans.isEmpty() -> {
                    EmptySpendingPlanState(
                        onNavigateToBudgets = onNavigateToBudgets,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(paddingValues)
                            .padding(Dimensions.Padding.content)
                    )
                }
                selectedPlan == null -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        LoadingCircle()
                    }
                }
                else -> {
                    val periodEnd = selectedPlan.budget.endDate.toLocalDate()
                    val isFinalDayClosed = closures.any { it.closeDate == periodEnd }
                    val leftover = selectedPlan.remaining.coerceAtLeast(BigDecimal.ZERO)
                    val showRolloverCard = leftover > BigDecimal.ZERO &&
                        selectedPlan.budget.id !in uiState.handledSpendingPlanRolloverIds &&
                        (today.isAfter(periodEnd) || isFinalDayClosed)

                    LazyColumn(
                        state = lazyListState,
                        flingBehavior = rememberOverscrollFlingBehavior { lazyListState },
                        modifier = Modifier
                            .fillMaxSize()
                            .overScrollVertical(),
                        contentPadding = PaddingValues(
                            top = paddingValues.calculateTopPadding() + Spacing.md,
                            bottom = 100.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(Spacing.lg)
                    ) {
                        item {
                            SpendingPlanSelector(
                                plans = plans,
                                selectedPlanId = selectedPlan.budget.id,
                                onPlanSelected = { selectedOverrideId = it },
                                modifier = Modifier.padding(horizontal = Dimensions.Padding.content)
                            )
                        }

                        item {
                            SpendingPlanTodayCard(
                                plan = selectedPlan,
                                transactions = transactions,
                                closures = closures,
                                onCloseToday = budgetViewModel::closeSelectedBudgetDay,
                                modifier = Modifier.padding(horizontal = Dimensions.Padding.content)
                            )
                        }

                        if (showRolloverCard) {
                            item {
                                SpendingPlanRolloverCard(
                                    leftover = leftover,
                                    currency = selectedPlan.budget.currency,
                                    onMoveToSavings = {
                                        budgetViewModel.moveSelectedPlanLeftoverToSavings(
                                            onSuccess = { message ->
                                                scope.launch { snackbarHostState.showSnackbar(message) }
                                            },
                                            onError = { message ->
                                                scope.launch { snackbarHostState.showSnackbar(message) }
                                            }
                                        )
                                    },
                                    onUseInNextPlan = {
                                        budgetViewModel.useSelectedPlanLeftoverInNextPlan(
                                            onSuccess = { message ->
                                                scope.launch { snackbarHostState.showSnackbar(message) }
                                            },
                                            onError = { message ->
                                                scope.launch { snackbarHostState.showSnackbar(message) }
                                            }
                                        )
                                    },
                                    onKeepAvailable = {
                                        budgetViewModel.keepSelectedPlanLeftoverAvailable(
                                            onSuccess = { message ->
                                                scope.launch { snackbarHostState.showSnackbar(message) }
                                            },
                                            onError = { message ->
                                                scope.launch { snackbarHostState.showSnackbar(message) }
                                            }
                                        )
                                    },
                                    modifier = Modifier.padding(horizontal = Dimensions.Padding.content)
                                )
                            }
                        }

                        item {
                            SpendingPlanPeriodCard(
                                plan = selectedPlan,
                                transactions = transactions,
                                modifier = Modifier.padding(horizontal = Dimensions.Padding.content)
                            )
                        }

                        item {
                            SmallExpensesCard(
                                plan = selectedPlan,
                                transactions = transactions,
                                modifier = Modifier.padding(horizontal = Dimensions.Padding.content)
                            )
                        }

                        item {
                            SpendingPlanCalendarCard(
                                plan = selectedPlan,
                                transactions = transactions,
                                modifier = Modifier.padding(horizontal = Dimensions.Padding.content)
                            )
                        }

                        item {
                            DailyClosuresCard(
                                closures = closures,
                                currency = selectedPlan.budget.currency,
                                modifier = Modifier.padding(horizontal = Dimensions.Padding.content)
                            )
                        }

                        item {
                            SectionHeader(
                                title = "Transacciones del plan",
                                modifier = Modifier.padding(horizontal = Spacing.lg)
                            )
                        }

                        if (transactions.isEmpty()) {
                            item {
                                EmptyTransactionsCard(
                                    modifier = Modifier.padding(horizontal = Dimensions.Padding.content)
                                )
                            }
                        } else {
                            itemsIndexed(
                                items = transactions,
                                key = { _, transaction -> transaction.id }
                            ) { index, transaction ->
                                val position = ListItemPosition.from(index, transactions.size)
                                val accountKey = "${transaction.bankName}_${transaction.accountNumber}"
                                val account = accountsMap[accountKey]
                                this@SpendingPlanScreen.TransactionItem(
                                    transaction = transaction,
                                    categoryEntity = categoriesMap[transaction.category],
                                    subcategoryEntity = transaction.subcategory?.let { subcategoriesMap[it] },
                                    accountIconResId = account?.iconResId ?: 0,
                                    accountIconName = account?.iconName,
                                    accountColorHex = account?.color,
                                    onClick = {
                                        onTransactionClick(
                                            transaction.id,
                                            "spending_plan_txn_${transaction.id}"
                                        )
                                    },
                                    modifier = Modifier.padding(horizontal = Spacing.md),
                                    animatedContentScope = animatedContentScope,
                                    shape = position.toShape(),
                                    sharedElementKey = "spending_plan_txn_${transaction.id}",
                                    convertedAmount = uiState.convertedAmounts[transaction.id],
                                    mainCurrency = uiState.baseCurrency
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SpendingPlanRolloverCard(
    leftover: BigDecimal,
    currency: String,
    onMoveToSavings: () -> Unit,
    onUseInNextPlan: () -> Unit,
    onKeepAvailable: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(Dimensions.Radius.xxl),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Dimensions.Padding.card),
            verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text(
                    text = "Plan terminado con sobrante",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    text = "Te sobraron ${CurrencyFormatter.formatCurrency(leftover, currency)}. Elige qué hacer con ese dinero.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                )
            }

            Button(
                onClick = onUseInNextPlan,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Usar en siguiente plan")
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                OutlinedButton(
                    onClick = onMoveToSavings,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Ahorrar")
                }
                OutlinedButton(
                    onClick = onKeepAvailable,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Disponible")
                }
            }
        }
    }
}

@Composable
private fun SpendingPlanSelector(
    plans: List<BudgetWithSpending>,
    selectedPlanId: Long,
    onPlanSelected: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        plans.forEach { plan ->
            val selected = plan.budget.id == selectedPlanId
            Surface(
                modifier = Modifier.clickable { onPlanSelected(plan.budget.id) },
                shape = RoundedCornerShape(Dimensions.Radius.xxl),
                color = if (selected) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                },
                contentColor = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = plan.budget.name,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (plan.budget.isActiveToday()) "Activo ahora" else plan.budget.periodLabel(),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) {
                            MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.74f)
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun SpendingPlanTodayCard(
    plan: BudgetWithSpending,
    transactions: List<TransactionEntity>,
    closures: List<SpendingPlanDailyClosureEntity>,
    onCloseToday: () -> Unit,
    modifier: Modifier = Modifier
) {
    val today = LocalDate.now()
    val budget = plan.budget
    val snapshot = remember(budget, transactions, today) {
        SpendingPlanCalculator.snapshot(budget, transactions, today)
    }
    val statusColor = when {
        snapshot.delta < BigDecimal.ZERO -> MaterialTheme.colorScheme.error
        snapshot.progress >= 0.8f -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.primary
    }
    val statusText = when {
        snapshot.delta < BigDecimal.ZERO -> "Te pasaste hoy"
        snapshot.progress >= 0.8f -> "Cerca del límite"
        else -> "Vas bien hoy"
    }
    val isClosedToday = closures.any { it.closeDate == today }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(Dimensions.Radius.xxl),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Dimensions.Padding.card),
            verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Puedes gastar hoy",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = CurrencyFormatter.formatCurrency(snapshot.allowance, budget.currency),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                StatusPill(text = statusText, color = statusColor)
            }

            LinearProgressIndicator(
                progress = { snapshot.progress },
                modifier = Modifier.fillMaxWidth(),
                color = statusColor,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.md)
            ) {
                PlanMetric(
                    label = "Gastado hoy",
                    value = CurrencyFormatter.formatCurrency(snapshot.spent, budget.currency),
                    modifier = Modifier.weight(1f)
                )
                PlanMetric(
                    label = if (snapshot.delta >= BigDecimal.ZERO) "Ahorrado" else "Exceso",
                    value = CurrencyFormatter.formatCurrency(snapshot.delta.abs(), budget.currency),
                    valueColor = statusColor,
                    modifier = Modifier.weight(1f)
                )
            }

            val nextAllowance = snapshot.nextDailyAllowance()
            if (nextAllowance != null) {
                PlanMetric(
                    label = "Desde mañana",
                    value = CurrencyFormatter.formatCurrency(nextAllowance, budget.currency),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onCloseToday,
                    enabled = snapshot.remainingDays > 0,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (isClosedToday) "Actualizar cierre" else "Cerrar hoy")
                }
                Text(
                    text = "${snapshot.remainingDays} días restantes",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.End
                )
            }
        }
    }
}

@Composable
private fun SpendingPlanPeriodCard(
    plan: BudgetWithSpending,
    transactions: List<TransactionEntity>,
    modifier: Modifier = Modifier
) {
    val budget = plan.budget
    val today = LocalDate.now()
    val start = budget.startDate.toLocalDate()
    val end = budget.endDate.toLocalDate()
    val totalDays = inclusiveDaysBetween(start, end).coerceAtLeast(1)
    val elapsedDays = when {
        today.isBefore(start) -> 0
        today.isAfter(end) -> totalDays
        else -> inclusiveDaysBetween(start, today).coerceAtLeast(1)
    }
    val spentToDate = transactions
        .filter { !it.dateTime.toLocalDate().isAfter(today) }
        .fold(BigDecimal.ZERO) { total, transaction -> total + transaction.amount }
    val averageDaily = if (elapsedDays > 0) {
        spentToDate.divide(BigDecimal(elapsedDays), 2, RoundingMode.HALF_UP)
    } else {
        BigDecimal.ZERO
    }
    val projectedTotal = averageDaily.multiply(BigDecimal(totalDays))
    val projectedDelta = budget.amount - projectedTotal

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(Dimensions.Radius.xxl),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Dimensions.Padding.card),
            verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            Text(
                text = "Resumen del periodo",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = budget.periodLabel(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.md)
            ) {
                PlanMetric(
                    label = "Total",
                    value = CurrencyFormatter.formatCurrency(budget.amount, budget.currency),
                    modifier = Modifier.weight(1f)
                )
                PlanMetric(
                    label = "Gastado",
                    value = CurrencyFormatter.formatCurrency(plan.currentSpending, budget.currency),
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.md)
            ) {
                PlanMetric(
                    label = "Restante",
                    value = CurrencyFormatter.formatCurrency(plan.remaining.coerceAtLeast(BigDecimal.ZERO), budget.currency),
                    valueColor = if (plan.remaining >= BigDecimal.ZERO) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                    modifier = Modifier.weight(1f)
                )
                PlanMetric(
                    label = "Promedio/día",
                    value = CurrencyFormatter.formatCurrency(averageDaily, budget.currency),
                    modifier = Modifier.weight(1f)
                )
            }

            ProjectionBanner(
                projectedDelta = projectedDelta,
                currency = budget.currency
            )
        }
    }
}

@Composable
private fun ProjectionBanner(
    projectedDelta: BigDecimal,
    currency: String
) {
    val isPositive = projectedDelta >= BigDecimal.ZERO
    val color = if (isPositive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = color.copy(alpha = 0.12f),
        contentColor = color
    ) {
        Text(
            text = if (isPositive) {
                "Proyección: terminarías con ${CurrencyFormatter.formatCurrency(projectedDelta, currency)}"
            } else {
                "Proyección: te faltarían ${CurrencyFormatter.formatCurrency(projectedDelta.abs(), currency)}"
            },
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(Spacing.md)
        )
    }
}

@Composable
private fun SmallExpensesCard(
    plan: BudgetWithSpending,
    transactions: List<TransactionEntity>,
    modifier: Modifier = Modifier
) {
    val analysis = remember(plan, transactions) {
        calculateSmallExpenses(plan, transactions)
    }
    val budget = plan.budget
    val hasSmallExpenses = analysis.count > 0
    val impactColor = when {
        analysis.spentSharePercent >= 30 -> MaterialTheme.colorScheme.error
        analysis.spentSharePercent >= 15 -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.primary
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(Dimensions.Radius.xxl),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Dimensions.Padding.card),
            verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Gastos hormiga",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Transacciones hasta ${
                            CurrencyFormatter.formatCurrency(analysis.threshold, budget.currency)
                        }",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(
                    text = "${analysis.count} movimientos",
                    color = if (hasSmallExpenses) impactColor else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (!hasSmallExpenses) {
                Text(
                    text = "Aún no hay patrón de gastos pequeños en este plan",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md)
                ) {
                    PlanMetric(
                        label = "Total",
                        value = CurrencyFormatter.formatCurrency(analysis.total, budget.currency),
                        valueColor = impactColor,
                        modifier = Modifier.weight(1f)
                    )
                    PlanMetric(
                        label = "Parte del gasto",
                        value = "${analysis.spentSharePercent}%",
                        valueColor = impactColor,
                        modifier = Modifier.weight(1f)
                    )
                }

                PlanMetric(
                    label = "Promedio",
                    value = CurrencyFormatter.formatCurrency(analysis.average, budget.currency),
                    modifier = Modifier.fillMaxWidth()
                )

                Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    analysis.topGroups.forEach { group ->
                        SmallExpenseGroupRow(
                            group = group,
                            currency = budget.currency,
                            total = analysis.total,
                            color = impactColor
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SmallExpenseGroupRow(
    group: SmallExpenseGroup,
    currency: String,
    total: BigDecimal,
    color: Color
) {
    val progress = if (total > BigDecimal.ZERO) {
        group.total
            .divide(total, 4, RoundingMode.HALF_UP)
            .toFloat()
            .coerceIn(0f, 1f)
    } else {
        0f
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.45f)
    ) {
        Column(
            modifier = Modifier.padding(Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = group.name,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${group.count} transacciones",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = CurrencyFormatter.formatCurrency(group.total, currency),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth(),
                color = color,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
            )
        }
    }
}

@Composable
private fun SpendingPlanCalendarCard(
    plan: BudgetWithSpending,
    transactions: List<TransactionEntity>,
    modifier: Modifier = Modifier
) {
    val today = LocalDate.now()
    val budget = plan.budget
    val start = budget.startDate.toLocalDate()
    val end = budget.endDate.toLocalDate()
    val scrollState = rememberScrollState()
    val days = remember(budget, transactions, today) {
        calculateSpendingPlanDays(budgetWithSpending = plan, transactions = transactions, today = today)
    }
    var selectedDate by remember(budget.id, start, end) {
        mutableStateOf(today.coerceInPeriod(start, end))
    }
    val selectedDay = days[selectedDate]

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(Dimensions.Radius.xxl),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Dimensions.Padding.card),
            verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            Text(
                text = "Calendario",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )

            Box(modifier = Modifier.horizontalScroll(scrollState)) {
                CalendarHeatmapGrid(
                    startDate = start,
                    endDate = end,
                    selectedDate = selectedDate,
                    onDateClick = { selectedDate = it },
                    dayColor = { date ->
                        when (days[date]?.status) {
                            SpendingPlanDayStatus.AHEAD -> MaterialTheme.colorScheme.primary
                            SpendingPlanDayStatus.CLOSE -> MaterialTheme.colorScheme.tertiary
                            SpendingPlanDayStatus.OVER -> MaterialTheme.colorScheme.error
                            SpendingPlanDayStatus.FUTURE, null -> MaterialTheme.colorScheme.surfaceContainerHighest
                        }
                    }
                )
            }

            DailyPlanLegend()

            selectedDay?.let {
                SelectedDayCard(day = it, currency = budget.currency)
            }
        }
    }
}

@Composable
private fun DailyPlanLegend() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        LegendItem("Bien", MaterialTheme.colorScheme.primary)
        LegendItem("Cerca", MaterialTheme.colorScheme.tertiary)
        LegendItem("Exceso", MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun LegendItem(label: String, color: Color) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .background(color, RoundedCornerShape(3.dp))
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SelectedDayCard(
    day: SpendingPlanDay,
    currency: String
) {
    val deltaLabel = when (day.status) {
        SpendingPlanDayStatus.OVER -> "Exceso"
        SpendingPlanDayStatus.FUTURE -> "Planeado"
        else -> "Ahorrado"
    }
    val deltaColor = when (day.status) {
        SpendingPlanDayStatus.OVER -> MaterialTheme.colorScheme.error
        SpendingPlanDayStatus.CLOSE -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.primary
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.45f)
    ) {
        Row(
            modifier = Modifier.padding(Spacing.sm),
            horizontalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            PlanMetric(
                label = day.date.format(DateTimeFormatter.ofPattern("MMM d")),
                value = CurrencyFormatter.formatCurrency(day.spent, currency),
                modifier = Modifier.weight(1f)
            )
            PlanMetric(
                label = deltaLabel,
                value = CurrencyFormatter.formatCurrency(day.delta.abs(), currency),
                valueColor = deltaColor,
                modifier = Modifier.weight(1f)
            )
            PlanMetric(
                label = "Límite",
                value = CurrencyFormatter.formatCurrency(day.allowance, currency),
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun DailyClosuresCard(
    closures: List<SpendingPlanDailyClosureEntity>,
    currency: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(Dimensions.Radius.xxl),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Dimensions.Padding.card),
            verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            Text(
                text = "Cierres diarios",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )

            if (closures.isEmpty()) {
                Text(
                    text = "Aún no hay días cerrados",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                closures.take(7).forEach { closure ->
                    val statusColor = when (closure.status) {
                        "OVER" -> MaterialTheme.colorScheme.error
                        "ON_TRACK" -> MaterialTheme.colorScheme.tertiary
                        else -> MaterialTheme.colorScheme.primary
                    }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.45f)
                    ) {
                        Row(
                            modifier = Modifier.padding(Spacing.sm),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PlanMetric(
                                label = closure.closeDate.format(DateTimeFormatter.ofPattern("MMM d")),
                                value = CurrencyFormatter.formatCurrency(closure.spent, currency),
                                modifier = Modifier.weight(1f)
                            )
                            PlanMetric(
                                label = if (closure.delta >= BigDecimal.ZERO) "Ahorrado" else "Exceso",
                                value = CurrencyFormatter.formatCurrency(closure.delta.abs(), currency),
                                valueColor = statusColor,
                                modifier = Modifier.weight(1f)
                            )
                            PlanMetric(
                                label = "Queda",
                                value = CurrencyFormatter.formatCurrency(closure.remainingAfterToday, currency),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptySpendingPlanState(
    onNavigateToBudgets: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(Dimensions.Radius.xxl),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(Dimensions.Padding.empty),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Spacing.md)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ReceiptLong,
                    contentDescription = null,
                    modifier = Modifier.size(56.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Sin plan de gasto todavía",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Button(onClick = onNavigateToBudgets) {
                    Text("Abrir planes")
                }
            }
        }
    }
}

@Composable
private fun EmptyTransactionsCard(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = MaterialTheme.shapes.large
            )
            .padding(vertical = Spacing.lg),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ReceiptLong,
                contentDescription = null,
                modifier = Modifier.size(56.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Sin transacciones todavía",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
            )
        }
    }
}

@Composable
private fun StatusPill(
    text: String,
    color: Color
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = color.copy(alpha = 0.14f),
        contentColor = color
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun PlanMetric(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = valueColor,
            fontWeight = FontWeight.SemiBold
        )
    }
}

private fun calculateSpendingPlanDays(
    budgetWithSpending: BudgetWithSpending,
    transactions: List<TransactionEntity>,
    today: LocalDate
): Map<LocalDate, SpendingPlanDay> {
    val budget = budgetWithSpending.budget
    val start = budget.startDate.toLocalDate()
    val end = budget.endDate.toLocalDate()
    val days = linkedMapOf<LocalDate, SpendingPlanDay>()
    var current = start

    while (!current.isAfter(end)) {
        val snapshot = SpendingPlanCalculator.snapshot(budget, transactions, current)
        val closeThreshold = snapshot.allowance.multiply(BigDecimal("0.8"))
        val status = when {
            current.isAfter(today) -> SpendingPlanDayStatus.FUTURE
            snapshot.spent > snapshot.allowance -> SpendingPlanDayStatus.OVER
            snapshot.allowance > BigDecimal.ZERO && snapshot.spent >= closeThreshold -> SpendingPlanDayStatus.CLOSE
            else -> SpendingPlanDayStatus.AHEAD
        }
        days[current] = SpendingPlanDay(
            date = current,
            allowance = snapshot.allowance,
            spent = snapshot.spent,
            delta = snapshot.delta,
            status = status
        )
        current = current.plusDays(1)
    }

    return days
}

private fun calculateSmallExpenses(
    plan: BudgetWithSpending,
    transactions: List<TransactionEntity>
): SmallExpensesAnalysis {
    val budget = plan.budget
    val totalDays = inclusiveDaysBetween(
        budget.startDate.toLocalDate(),
        budget.endDate.toLocalDate()
    ).coerceAtLeast(1)
    val baseDailyAllowance = budget.amount
        .coerceAtLeast(BigDecimal.ZERO)
        .divide(BigDecimal(totalDays), 2, RoundingMode.HALF_UP)
    val threshold = baseDailyAllowance
        .multiply(SMALL_EXPENSE_DAILY_ALLOWANCE_RATIO)
        .setScale(2, RoundingMode.HALF_UP)
    val smallTransactions = if (threshold > BigDecimal.ZERO) {
        transactions.filter { it.amount > BigDecimal.ZERO && it.amount <= threshold }
    } else {
        emptyList()
    }
    val total = smallTransactions.fold(BigDecimal.ZERO) { acc, transaction ->
        acc + transaction.amount
    }
    val count = smallTransactions.size
    val average = if (count > 0) {
        total.divide(BigDecimal(count), 2, RoundingMode.HALF_UP)
    } else {
        BigDecimal.ZERO
    }
    val spentSharePercent = if (plan.currentSpending > BigDecimal.ZERO) {
        total
            .multiply(BigDecimal(100))
            .divide(plan.currentSpending, 0, RoundingMode.HALF_UP)
            .toInt()
    } else {
        0
    }
    val topGroups = smallTransactions
        .groupBy { transaction ->
            transaction.merchantName.ifBlank { transaction.category.ifBlank { "Uncategorized" } }
        }
        .map { (name, groupedTransactions) ->
            SmallExpenseGroup(
                name = name,
                count = groupedTransactions.size,
                total = groupedTransactions.fold(BigDecimal.ZERO) { acc, transaction ->
                    acc + transaction.amount
                }
            )
        }
        .sortedWith(
            compareByDescending<SmallExpenseGroup> { it.total }
                .thenByDescending { it.count }
        )
        .take(3)

    return SmallExpensesAnalysis(
        threshold = threshold,
        count = count,
        total = total,
        average = average,
        spentSharePercent = spentSharePercent,
        topGroups = topGroups
    )
}

private fun SpendingPlanSnapshot.nextDailyAllowance(): BigDecimal? {
    val nextDays = remainingDays - 1
    if (nextDays <= 0) return null
    return remainingAfterToday
        .coerceAtLeast(BigDecimal.ZERO)
        .divide(BigDecimal(nextDays), 2, RoundingMode.HALF_UP)
}

private fun com.ritesh.cashiro.data.database.entity.BudgetEntity.isActiveToday(
    today: LocalDate = LocalDate.now()
): Boolean {
    val start = startDate.toLocalDate()
    val end = endDate.toLocalDate()
    return !today.isBefore(start) && !today.isAfter(end)
}

private fun com.ritesh.cashiro.data.database.entity.BudgetEntity.periodLabel(): String {
    val start = startDate.toLocalDate()
    val end = endDate.toLocalDate()
    val shortFormatter = DateTimeFormatter.ofPattern("MMM d")
    val fullFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy")
    return if (start.year == end.year) {
        "${start.format(shortFormatter)} - ${end.format(shortFormatter)}, ${start.year}"
    } else {
        "${start.format(fullFormatter)} - ${end.format(fullFormatter)}"
    }
}

private fun inclusiveDaysBetween(start: LocalDate, end: LocalDate): Int {
    return (ChronoUnit.DAYS.between(start, end) + 1).toInt()
}

private fun LocalDate.coerceInPeriod(start: LocalDate, end: LocalDate): LocalDate {
    return when {
        isBefore(start) -> start
        isAfter(end) -> end
        else -> this
    }
}

private data class SpendingPlanDay(
    val date: LocalDate,
    val allowance: BigDecimal,
    val spent: BigDecimal,
    val delta: BigDecimal,
    val status: SpendingPlanDayStatus
)

private enum class SpendingPlanDayStatus {
    AHEAD,
    CLOSE,
    OVER,
    FUTURE
}

private data class SmallExpensesAnalysis(
    val threshold: BigDecimal,
    val count: Int,
    val total: BigDecimal,
    val average: BigDecimal,
    val spentSharePercent: Int,
    val topGroups: List<SmallExpenseGroup>
)

private data class SmallExpenseGroup(
    val name: String,
    val count: Int,
    val total: BigDecimal
)

private val SMALL_EXPENSE_DAILY_ALLOWANCE_RATIO = BigDecimal("0.35")
