package com.ritesh.cashiro.presentation.ui.features.budgets

import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.background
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
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.ritesh.cashiro.presentation.effects.overScrollVertical
import com.ritesh.cashiro.presentation.effects.rememberOverscrollFlingBehavior
import com.ritesh.cashiro.presentation.ui.components.BudgetCard
import com.ritesh.cashiro.presentation.ui.components.CalendarHeatmapGrid
import com.ritesh.cashiro.presentation.ui.components.CustomTitleTopAppBar
import com.ritesh.cashiro.presentation.ui.components.DashedLine
import com.ritesh.cashiro.presentation.ui.components.ListItemPosition
import com.ritesh.cashiro.presentation.ui.components.LoadingCircle
import com.ritesh.cashiro.presentation.ui.components.SectionHeader
import com.ritesh.cashiro.presentation.ui.components.TransactionItem
import com.ritesh.cashiro.presentation.ui.components.toShape
import com.ritesh.cashiro.presentation.ui.features.analytics.CategoryData
import com.ritesh.cashiro.presentation.ui.features.analytics.CategoryPieChart
import com.ritesh.cashiro.presentation.ui.features.categories.CategoriesViewModel
import com.ritesh.cashiro.presentation.ui.features.categories.NavigationContent
import com.ritesh.cashiro.presentation.ui.icons.Edit2
import com.ritesh.cashiro.presentation.ui.icons.Iconax
import com.ritesh.cashiro.presentation.ui.theme.Spacing
import com.ritesh.cashiro.utils.CurrencyFormatter
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class, ExperimentalSharedTransitionApi::class,
    ExperimentalMaterial3ExpressiveApi::class
)
@Composable
fun SharedTransitionScope.BudgetDetailScreen(
    budgetId: Long,
    startDate: String? = null,
    endDate: String? = null,
    onNavigateBack: () -> Unit,
    onNavigateToHistory: (Long) -> Unit = {},
    onTransactionClick: (Long, String?) -> Unit,
    budgetViewModel: BudgetViewModel = hiltViewModel(),
    categoriesViewModel: CategoriesViewModel = hiltViewModel(),
    animatedContentScope: AnimatedContentScope? = null,
    sharedElementKey: String? = null,
    blurEffects: Boolean
) {
    val uiState by budgetViewModel.uiState.collectAsStateWithLifecycle()
    val editBudgetState by budgetViewModel.editBudgetState.collectAsStateWithLifecycle()
    val categories by categoriesViewModel.categories.collectAsStateWithLifecycle()
    val subcategories by categoriesViewModel.subcategories.collectAsStateWithLifecycle()
    
    val categoriesMap = remember(categories) { categories.associateBy { it.name } }
    val subcategoriesMap = remember(subcategories) { 
        subcategories.values.flatten().associateBy { it.name } 
    }
    val accountsMap = remember(uiState.allAccounts) {
        uiState.allAccounts.associateBy { "${it.bankName}_${it.accountLast4}" }
    }

    var showEditSheet by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    // Load budget data
    LaunchedEffect(budgetId, startDate, endDate) {
        budgetViewModel.selectBudget(budgetId, startDate, endDate)
    }

    // Clean up when leaving the screen
    DisposableEffect(Unit) {
        onDispose {
            budgetViewModel.clearSelectedBudget()
        }
    }

    val budgetWithSpending = uiState.selectedBudget
    val transactions = uiState.selectedBudgetTransactions
    val dailyClosures = uiState.selectedBudgetClosures

    if (showEditSheet) {
        ModalBottomSheet(
            onDismissRequest = { 
                showEditSheet = false
                budgetViewModel.clearEditState()
            },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
            dragHandle = { BottomSheetDefaults.DragHandle() }
        ) {
            EditBudgetSheet(
                budgetState = editBudgetState,
                categories = categories,
                subcategoriesMap = subcategories,
                allAccounts = uiState.allAccounts,
                onAmountChange = budgetViewModel::updateBudgetAmount,
                onNameChange = budgetViewModel::updateBudgetName,
                onStartDateChange = budgetViewModel::updateStartDate,
                onEndDateChange = budgetViewModel::updateEndDate,
                onPeriodTypeChange = budgetViewModel::updatePeriodType,
                onTrackTypeChange = budgetViewModel::updateTrackType,
                onBudgetTypeChange = budgetViewModel::updateBudgetType,
                onSpendingPlanPresetSelected = budgetViewModel::applySpendingPlanPreset,
                onAccountIdsChange = budgetViewModel::updateAccountIds,
                onColorChange = budgetViewModel::updateColor,
                onAddCategoryLimit = budgetViewModel::addCategoryLimit,
                onRemoveCategoryLimit = budgetViewModel::removeCategoryLimit,
                onSave = {
                    budgetViewModel.saveBudget(
                        onSuccess = {
                            showEditSheet = false
                            budgetViewModel.clearEditState()
                        },
                        onError = { /* TODO: Show error */ }
                    )
                },
                onDelete = {
                    val currentId = budgetWithSpending?.budget?.id
                    if (currentId != null) {
                        budgetViewModel.deleteBudget(
                            budgetId = currentId,
                            onSuccess = {
                                showEditSheet = false
                                budgetViewModel.clearEditState()
                                onNavigateBack()
                            },
                            onError = { /* TODO: Show error */ }
                        )
                    }
                },
                onDismiss = {
                    showEditSheet = false
                    budgetViewModel.clearEditState()
                },
                blurEffects = blurEffects
            )
        }
    }

    val hazeState = remember { HazeState() }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val scrollBehaviorSmall = TopAppBarDefaults.pinnedScrollBehavior()
    val lazyListState = rememberLazyListState()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            CustomTitleTopAppBar(
                title = budgetWithSpending?.budget?.name ?: "Detalle del plan",
                hazeState = hazeState,
                scrollBehaviorSmall = scrollBehaviorSmall,
                scrollBehaviorLarge = scrollBehavior,
                hasBackButton = true,
                hasActionButton = true,
                navigationContent = {
                    NavigationContent { onNavigateBack() }
                },
                actionContent = {
                    Row(
                        modifier = Modifier.padding(end = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                    ) {
                        IconButton(
                            onClick = {
                                budgetWithSpending?.budget?.let {
                                    budgetViewModel.initEditBudget(it)
                                    showEditSheet = true
                                }
                            },
                            colors = IconButtonDefaults.iconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                contentColor = MaterialTheme.colorScheme.onBackground
                            ),
                            shapes = IconButtonDefaults.shapes()
                        ) {
                            Icon(
                                imageVector = Iconax.Edit2,
                                contentDescription = "Editar plan",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            )
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(state = hazeState)
        ) {
            if (budgetWithSpending == null) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    LoadingCircle()
                }
            } else {
                LazyColumn(
                    state = lazyListState,
                    flingBehavior = rememberOverscrollFlingBehavior { lazyListState },
                    modifier = Modifier.fillMaxSize().overScrollVertical(),
                    contentPadding = PaddingValues(
                        top = paddingValues.calculateTopPadding() + Spacing.md,
                        bottom = 100.dp
                    )
                ) {
                    // Budget Summary Card
                    item {
                        Box(modifier = Modifier.padding(horizontal = Spacing.md)) {
                            BudgetCard(
                                onHistoryClick = onNavigateToHistory,
                                budgetWithSpending = budgetWithSpending,
                                animatedVisibilityScope = animatedContentScope,
                                sharedElementKey = sharedElementKey
                            )
                        }

                        // Budget Period Text
                        val startDate = budgetWithSpending.budget.startDate
                        val endDate = budgetWithSpending.budget.endDate
                        val periodText = remember(startDate, endDate) {
                            val periodFormatter = DateTimeFormatter.ofPattern("MMM d")
                            if (startDate.year == endDate.year) {
                                "${startDate.format(periodFormatter)} - ${endDate.format(periodFormatter)}, ${startDate.year}"
                            } else {
                                val fullFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy")
                                "${startDate.format(fullFormatter)} - ${endDate.format(fullFormatter)}"
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.xs, vertical = Spacing.sm),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                            verticalAlignment = Alignment.CenterVertically
                        ){
                            DashedLine(
                                modifier = Modifier.weight(1f),
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f)
                            )

                            Text(
                                text = periodText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(0.7f),
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )

                            DashedLine(
                                modifier = Modifier.weight(1f),
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f)
                            )
                        }
                        Spacer(modifier = Modifier.height(Spacing.md))
                    }

                    item {
                        DailyPlanCard(
                            budgetWithSpending = budgetWithSpending,
                            transactions = transactions,
                            closures = dailyClosures,
                            onCloseToday = budgetViewModel::closeSelectedBudgetDay,
                            modifier = Modifier.padding(horizontal = Spacing.md)
                        )
                        Spacer(modifier = Modifier.height(Spacing.lg))
                    }

                    // Category Breakdown (Pie Chart)
                    if (budgetWithSpending.categorySpending.isNotEmpty()) {
                        item {
                            Spacer(modifier = Modifier.height(Spacing.sm))
                            
                            val pieChartData = budgetWithSpending.categorySpending.map { (category, amount) ->
                                val percentage = if (budgetWithSpending.currentSpending > java.math.BigDecimal.ZERO) {
                                    (amount.toFloat() / budgetWithSpending.currentSpending.toFloat()) * 100f
                                } else 0f
                                
                                val count = transactions.count { it.category == category }
                                
                                CategoryData(
                                    name = category,
                                    amount = amount,
                                    percentage = percentage,
                                    transactionCount = count
                                )
                            }.sortedByDescending { it.amount }

                            CategoryPieChart(
                                categories = pieChartData,
                                currency = budgetWithSpending.budget.currency,
                                modifier = Modifier.padding(end = Spacing.sm)
                            )
                            Spacer(modifier = Modifier.height(Spacing.xl))
                        }
                    }

                    // Transactions List
                    item {
                        SectionHeader(
                            title = "Transacciones",
                            modifier = Modifier.padding(horizontal = Spacing.lg)
                        )
                        Spacer(modifier = Modifier.height(Spacing.sm))
                    }

                    if (transactions.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(Spacing.md)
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

                                    ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ReceiptLong,
                                        contentDescription = null,
                                        modifier = Modifier.size(56.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(Spacing.md))
                                    Text(
                                        text = "Sin transacciones todavía",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(0.7f)
                                    )
                                }
                            }
                        }
                    } else {
                        itemsIndexed(
                            items = transactions,
                            key = { _, it -> it.id }
                        ) { index, transaction ->
                            val position = ListItemPosition.from(index, transactions.size)
                            val accountKey = "${transaction.bankName}_${transaction.accountNumber}"
                            val account = accountsMap[accountKey]
                            
                            this@BudgetDetailScreen.TransactionItem(
                                transaction = transaction,
                                categoryEntity = categoriesMap[transaction.category],
                                subcategoryEntity = transaction.subcategory?.let { subcategoriesMap[it] },
                                accountIconResId = account?.iconResId ?: 0,
                                accountIconName = account?.iconName,
                                accountColorHex = account?.color,
                                onClick = { onTransactionClick(transaction.id, "budget_txn_${transaction.id}") },
                                modifier = Modifier.padding(horizontal = Spacing.md),
                                animatedContentScope = animatedContentScope,
                                shape = position.toShape(),
                                sharedElementKey = "budget_txn_${transaction.id}",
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

@Composable
private fun DailyPlanCard(
    budgetWithSpending: BudgetWithSpending,
    transactions: List<TransactionEntity>,
    closures: List<SpendingPlanDailyClosureEntity>,
    onCloseToday: () -> Unit,
    modifier: Modifier = Modifier
) {
    val today = LocalDate.now()
    val budget = budgetWithSpending.budget
    val start = budget.startDate.toLocalDate()
    val end = budget.endDate.toLocalDate()
    val currency = budget.currency

    val totalDays = inclusiveDaysBetween(start, end).coerceAtLeast(1)
    val remainingDays = when {
        today.isBefore(start) -> totalDays
        today.isAfter(end) -> 0
        else -> inclusiveDaysBetween(today, end).coerceAtLeast(1)
    }
    val daysAfterToday = when {
        today.isBefore(start) -> totalDays
        today.isBefore(end) -> inclusiveDaysBetween(today.plusDays(1), end).coerceAtLeast(1)
        else -> 0
    }

    val todaySpent = transactions
        .filter { it.dateTime.toLocalDate() == today }
        .fold(BigDecimal.ZERO) { acc, transaction -> acc + transaction.amount }
    val spentBeforeToday = transactions
        .filter { it.dateTime.toLocalDate().isBefore(today) }
        .fold(BigDecimal.ZERO) { acc, transaction -> acc + transaction.amount }

    val todayAllowance = if (remainingDays > 0) {
        (budget.amount - spentBeforeToday)
            .coerceAtLeast(BigDecimal.ZERO)
            .divide(BigDecimal(remainingDays), 2, RoundingMode.HALF_UP)
    } else {
        BigDecimal.ZERO
    }
    val isSavingsGoal = budget.budgetType == BudgetType.SAVINGS
    val todayDelta = if (isSavingsGoal) {
        todaySpent - todayAllowance
    } else {
        todayAllowance - todaySpent
    }
    val nextDailyAllowance = if (daysAfterToday > 0) {
        budgetWithSpending.remaining
            .coerceAtLeast(BigDecimal.ZERO)
            .divide(BigDecimal(daysAfterToday), 2, RoundingMode.HALF_UP)
    } else {
        budgetWithSpending.remaining.coerceAtLeast(BigDecimal.ZERO)
    }
    val progress = if (todayAllowance > BigDecimal.ZERO) {
        todaySpent.divide(todayAllowance, 4, RoundingMode.HALF_UP).toFloat().coerceIn(0f, 1f)
    } else {
        0f
    }
    val statusColor = if (todayDelta >= BigDecimal.ZERO) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.error
    }
    val statusText = if (todayDelta >= BigDecimal.ZERO) {
        if (isSavingsGoal) "En ritmo" else "Ahorrado hoy"
    } else {
        if (isSavingsGoal) "Atrasado hoy" else "Te pasaste hoy"
    }
    val isSpendingPlan = budget.budgetType == BudgetType.SPENDING_PLAN
    val isClosedToday = closures.any { it.closeDate == today }

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        shape = MaterialTheme.shapes.large
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = if (isSavingsGoal) "Ritmo de ahorro" else "Plan diario",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "$remainingDays días restantes",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = CurrencyFormatter.formatCurrency(todayAllowance, currency),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold
                )
            }

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth(),
                color = statusColor,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.md)
            ) {
                DailyPlanMetric(
                    label = if (isSavingsGoal) "Ahorrado hoy" else "Gastado hoy",
                    value = CurrencyFormatter.formatCurrency(todaySpent, currency),
                    modifier = Modifier.weight(1f)
                )
                DailyPlanMetric(
                    label = statusText,
                    value = CurrencyFormatter.formatCurrency(todayDelta.abs(), currency),
                    valueColor = statusColor,
                    modifier = Modifier.weight(1f)
                )
            }

            DailyPlanMetric(
                label = when {
                    isSavingsGoal && daysAfterToday > 0 -> "Ahorrar desde mañana"
                    isSavingsGoal -> "Falta ahorrar"
                    daysAfterToday > 0 -> "Desde mañana"
                    else -> "Restante"
                },
                value = CurrencyFormatter.formatCurrency(nextDailyAllowance, currency),
                modifier = Modifier.fillMaxWidth()
            )

            if (isSpendingPlan) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isClosedToday) "Día cerrado" else "Cerrar hoy",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (isClosedToday) {
                                "Guardado en el historial diario"
                            } else {
                                "Guarda el cupo, gasto y diferencia de hoy"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(
                        onClick = onCloseToday,
                        enabled = remainingDays > 0
                    ) {
                        Text(if (isClosedToday) "Actualizar" else "Cerrar")
                    }
                }
            }

            DailyPlanCalendar(
                budgetWithSpending = budgetWithSpending,
                transactions = transactions,
                isSavingsGoal = isSavingsGoal
            )

            if (isSpendingPlan) {
                DailyCloseHistory(
                    closures = closures,
                    currency = currency
                )
            }
        }
    }
}

@Composable
private fun DailyCloseHistory(
    closures: List<SpendingPlanDailyClosureEntity>,
    currency: String
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        Text(
            text = "Cierres diarios",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )

        if (closures.isEmpty()) {
            Text(
                text = "Aún no hay días cerrados",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            closures.take(5).forEach { closure ->
                val statusColor = when (closure.status) {
                    "OVER" -> MaterialTheme.colorScheme.error
                    "ON_TRACK" -> MaterialTheme.colorScheme.tertiary
                    else -> MaterialTheme.colorScheme.primary
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.45f),
                            shape = MaterialTheme.shapes.medium
                        )
                        .padding(Spacing.sm),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DailyPlanMetric(
                        label = closure.closeDate.format(DateTimeFormatter.ofPattern("MMM d")),
                        value = CurrencyFormatter.formatCurrency(closure.spent, currency),
                        modifier = Modifier.weight(1f)
                    )
                    DailyPlanMetric(
                        label = if (closure.delta >= BigDecimal.ZERO) "Ahorrado" else "Exceso",
                        value = CurrencyFormatter.formatCurrency(closure.delta.abs(), currency),
                        valueColor = statusColor,
                        modifier = Modifier.weight(1f)
                    )
                    DailyPlanMetric(
                        label = "Queda",
                        value = CurrencyFormatter.formatCurrency(closure.remainingAfterToday, currency),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun DailyPlanCalendar(
    budgetWithSpending: BudgetWithSpending,
    transactions: List<TransactionEntity>,
    isSavingsGoal: Boolean
) {
    val today = LocalDate.now()
    val budget = budgetWithSpending.budget
    val start = budget.startDate.toLocalDate()
    val end = budget.endDate.toLocalDate()
    val scrollState = rememberScrollState()
    val days = remember(budget, transactions) {
        calculateDailyPlanDays(
            amount = budget.amount,
            start = start,
            end = end,
            today = today,
            transactions = transactions,
            isSavingsGoal = isSavingsGoal
        )
    }
    var selectedDate by remember(budget.id, start, end) {
        mutableStateOf(today.coerceInPeriod(start, end))
    }
    val selectedDay = days[selectedDate]

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isSavingsGoal) "Calendario de ahorro" else "Calendario del plan",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Toca un día",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Box(modifier = Modifier.horizontalScroll(scrollState)) {
            CalendarHeatmapGrid(
                startDate = start,
                endDate = end,
                selectedDate = selectedDate,
                onDateClick = { selectedDate = it },
                dayColor = { date ->
                    when (days[date]?.status) {
                        DailyPlanDayStatus.SAVED -> MaterialTheme.colorScheme.primary
                        DailyPlanDayStatus.CLOSE -> MaterialTheme.colorScheme.tertiary
                        DailyPlanDayStatus.OVER -> MaterialTheme.colorScheme.error
                        DailyPlanDayStatus.FUTURE, null -> MaterialTheme.colorScheme.surfaceContainerHighest
                    }
                }
            )
        }

        DailyPlanLegend(isSavingsGoal = isSavingsGoal)

        if (selectedDay != null) {
            DailyPlanSelectedDay(
                day = selectedDay,
                currency = budget.currency,
                isSavingsGoal = isSavingsGoal
            )
        }
    }
}

@Composable
private fun DailyPlanLegend(isSavingsGoal: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        DailyPlanLegendItem(if (isSavingsGoal) "En ritmo" else "Bien", MaterialTheme.colorScheme.primary)
        DailyPlanLegendItem("Cerca", MaterialTheme.colorScheme.tertiary)
        DailyPlanLegendItem(if (isSavingsGoal) "Atrasado" else "Exceso", MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun DailyPlanLegendItem(label: String, color: androidx.compose.ui.graphics.Color) {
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
private fun DailyPlanSelectedDay(
    day: DailyPlanDay,
    currency: String,
    isSavingsGoal: Boolean
) {
    val deltaLabel = when (day.status) {
        DailyPlanDayStatus.OVER -> if (isSavingsGoal) "Atrasado" else "Exceso"
        DailyPlanDayStatus.FUTURE -> "Planeado"
        DailyPlanDayStatus.CLOSE -> "Cerca"
        else -> if (isSavingsGoal) "Adelantado" else "Ahorrado"
    }
    val deltaColor = when (day.status) {
        DailyPlanDayStatus.OVER -> MaterialTheme.colorScheme.error
        DailyPlanDayStatus.CLOSE -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.primary
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.45f),
                shape = MaterialTheme.shapes.medium
            )
            .padding(Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md)
    ) {
        DailyPlanMetric(
            label = if (isSavingsGoal) "Ahorrado" else day.date.format(DateTimeFormatter.ofPattern("MMM d")),
            value = CurrencyFormatter.formatCurrency(day.spent, currency),
            modifier = Modifier.weight(1f)
        )
        DailyPlanMetric(
            label = deltaLabel,
            value = CurrencyFormatter.formatCurrency(day.delta.abs(), currency),
            valueColor = deltaColor,
            modifier = Modifier.weight(1f)
        )
        DailyPlanMetric(
            label = if (isSavingsGoal) "Meta" else "Límite",
            value = CurrencyFormatter.formatCurrency(day.allowance, currency),
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun DailyPlanMetric(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface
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

private fun inclusiveDaysBetween(start: LocalDate, end: LocalDate): Int {
    return (ChronoUnit.DAYS.between(start, end) + 1).toInt()
}

private fun calculateDailyPlanDays(
    amount: BigDecimal,
    start: LocalDate,
    end: LocalDate,
    today: LocalDate,
    transactions: List<TransactionEntity>,
    isSavingsGoal: Boolean
): Map<LocalDate, DailyPlanDay> {
    val spentByDay = transactions
        .groupBy { it.dateTime.toLocalDate() }
        .mapValues { (_, dayTransactions) ->
            dayTransactions.fold(BigDecimal.ZERO) { acc, transaction -> acc + transaction.amount }
        }

    val days = linkedMapOf<LocalDate, DailyPlanDay>()
    var spentBeforeDay = BigDecimal.ZERO
    var current = start

    while (!current.isAfter(end)) {
        val remainingDays = inclusiveDaysBetween(current, end).coerceAtLeast(1)
        val allowance = (amount - spentBeforeDay)
            .coerceAtLeast(BigDecimal.ZERO)
            .divide(BigDecimal(remainingDays), 2, RoundingMode.HALF_UP)
        val spent = spentByDay[current] ?: BigDecimal.ZERO
        val delta = if (isSavingsGoal) spent - allowance else allowance - spent
        val closeThreshold = allowance.multiply(BigDecimal("0.8"))
        val status = when {
            current.isAfter(today) -> DailyPlanDayStatus.FUTURE
            isSavingsGoal && spent >= allowance -> DailyPlanDayStatus.SAVED
            isSavingsGoal && allowance > BigDecimal.ZERO && spent >= closeThreshold -> DailyPlanDayStatus.CLOSE
            isSavingsGoal -> DailyPlanDayStatus.OVER
            spent > allowance -> DailyPlanDayStatus.OVER
            allowance > BigDecimal.ZERO && spent >= closeThreshold -> DailyPlanDayStatus.CLOSE
            else -> DailyPlanDayStatus.SAVED
        }

        days[current] = DailyPlanDay(
            date = current,
            allowance = allowance,
            spent = spent,
            delta = delta,
            status = status
        )

        if (!current.isAfter(today)) {
            spentBeforeDay += spent
        }
        current = current.plusDays(1)
    }

    return days
}

private fun LocalDate.coerceInPeriod(start: LocalDate, end: LocalDate): LocalDate {
    return when {
        isBefore(start) -> start
        isAfter(end) -> end
        else -> this
    }
}

private data class DailyPlanDay(
    val date: LocalDate,
    val allowance: BigDecimal,
    val spent: BigDecimal,
    val delta: BigDecimal,
    val status: DailyPlanDayStatus
)

private enum class DailyPlanDayStatus {
    SAVED,
    CLOSE,
    OVER,
    FUTURE
}
