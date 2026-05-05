package com.ritesh.cashiro.presentation.ui.features.budgets

import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ritesh.cashiro.data.database.entity.BudgetType
import com.ritesh.cashiro.data.repository.BudgetWithSpending
import com.ritesh.cashiro.presentation.effects.overScrollVertical
import com.ritesh.cashiro.presentation.effects.rememberOverscrollFlingBehavior
import com.ritesh.cashiro.presentation.ui.components.BudgetCard
import com.ritesh.cashiro.presentation.ui.components.CustomTitleTopAppBar
import com.ritesh.cashiro.presentation.ui.components.LoadingCircle
import com.ritesh.cashiro.presentation.ui.features.categories.CategoriesViewModel
import com.ritesh.cashiro.presentation.ui.features.categories.NavigationContent
import com.ritesh.cashiro.presentation.ui.icons.CalendarEdit
import com.ritesh.cashiro.presentation.ui.icons.Edit2
import com.ritesh.cashiro.presentation.ui.icons.Iconax
import com.ritesh.cashiro.presentation.ui.theme.Spacing
import dev.chrisbanes.haze.ExperimentalHazeApi
import dev.chrisbanes.haze.HazeDefaults
import dev.chrisbanes.haze.HazeEffectScope
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalSharedTransitionApi::class,
    ExperimentalMaterial3ExpressiveApi::class, ExperimentalHazeApi::class
)
@Composable
fun SharedTransitionScope.BudgetsScreen(
    onNavigateBack: () -> Unit,
    onBudgetClick: (Long, String?) -> Unit,
    onSpendingPlanClick: ((Long) -> Unit)? = null,
    onSavingsGoalClick: ((Long, String?) -> Unit)? = null,
    onHistoryClick: (Long) -> Unit = {},
    budgetViewModel: BudgetViewModel = hiltViewModel(),
    categoriesViewModel: CategoriesViewModel = hiltViewModel(),
    animatedContentScope: AnimatedContentScope? = null,
    sharedElementPrefix: Long? = null,
    blurEffects: Boolean,
    title: String = "Presupuestos",
    showBackButton: Boolean = true,
    createButtonText: String = "Nuevo presupuesto",
    emptyTitle: String = "Sin presupuestos todavía",
    emptyMessage: String = "Crea tu primer presupuesto para empezar a organizar tus gastos",
    groupByType: Boolean = false
) {
    val uiState by budgetViewModel.uiState.collectAsStateWithLifecycle()
    val editBudgetState by budgetViewModel.editBudgetState.collectAsStateWithLifecycle()
    val categories by categoriesViewModel.categories.collectAsStateWithLifecycle()
    val subcategories by categoriesViewModel.subcategories.collectAsStateWithLifecycle()
    
    var showEditSheet by remember { mutableStateOf(false) }
    var showTypeWizard by remember { mutableStateOf(false) }
    var showTrackWizard by remember { mutableStateOf(false) }
    var editingBudgetId by remember { mutableStateOf<Long?>(null) }
    
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    
    // Edit budget sheet
    if (showEditSheet) {
        ModalBottomSheet(
            onDismissRequest = { 
                showEditSheet = false
                editingBudgetId = null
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
                existingBudgets = uiState.budgets,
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
                            editingBudgetId = null
                            budgetViewModel.clearEditState()
                        },
                        onError = { message ->
                            scope.launch {
                                snackbarHostState.showSnackbar(message)
                            }
                        }
                    )
                },
                onDelete = if (editingBudgetId != null) {
                    {
                        budgetViewModel.deleteBudget(
                            budgetId = editingBudgetId!!,
                            onSuccess = {
                                showEditSheet = false
                                editingBudgetId = null
                                budgetViewModel.clearEditState()
                            },
                            onError = { /* TODO: Show error */ }
                        )
                    }
                } else null,
                onDismiss = {
                    showEditSheet = false
                    editingBudgetId = null
                    budgetViewModel.clearEditState()
                },
                blurEffects = blurEffects
            )
        }
    }

    // Budget Type Wizard
    if (showTypeWizard) {
        ModalBottomSheet(
            onDismissRequest = { showTypeWizard = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
            dragHandle = { BottomSheetDefaults.DragHandle() }
        ) {
            BudgetTypeSelectionSheet(
                onTypeSelected = { type ->
                    scope.launch {
                        sheetState.hide()
                        showTypeWizard = false
                        when (type) {
                            com.ritesh.cashiro.data.database.entity.BudgetType.SPENDING_PLAN -> {
                                budgetViewModel.initNewSpendingPlan()
                                editingBudgetId = null
                                showEditSheet = true
                            }
                            com.ritesh.cashiro.data.database.entity.BudgetType.SAVINGS -> {
                                budgetViewModel.initNewSavingsGoal()
                                editingBudgetId = null
                                showEditSheet = true
                            }
                            else -> {
                                budgetViewModel.initNewBudget()
                                budgetViewModel.updateBudgetType(type)
                                showTrackWizard = true
                            }
                        }
                    }
                },
                onDismiss = { showTypeWizard = false }
            )
        }
    }

    // Budget Track Type Wizard
    if (showTrackWizard) {
        ModalBottomSheet(
            onDismissRequest = { showTrackWizard = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
            dragHandle = { BottomSheetDefaults.DragHandle() }
        ) {
            BudgetTrackTypeSelectionSheet(
                onTrackTypeSelected = { trackType ->
                    scope.launch {
                        sheetState.hide()
                        budgetViewModel.updateTrackType(trackType)
                        showTrackWizard = false
                        editingBudgetId = null
                        showEditSheet = true
                    }
                },
                onDismiss = { showTrackWizard = false }
            )
        }
    }
    
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val scrollBehaviorSmall = TopAppBarDefaults.pinnedScrollBehavior()
    val lazyListState = rememberLazyListState()
    val hazeState = remember { HazeState() }

    var showFloatingLabel by remember { mutableStateOf(true) }
    LaunchedEffect(lazyListState) {
        snapshotFlow { lazyListState.firstVisibleItemIndex }.collect { firstVisibleItem ->
            // Show the label only when the list is scrolled to the top
            showFloatingLabel = firstVisibleItem == 0
        }
    }


    val sharedModifier = if (animatedContentScope != null && sharedElementPrefix != null) {
        Modifier.sharedBounds(
            rememberSharedContentState(key = "budget_card_$sharedElementPrefix"),
            animatedVisibilityScope = animatedContentScope,
            boundsTransform = { _, _ ->
                spring(
                    stiffness = Spring.StiffnessLow,
                    dampingRatio = Spring.DampingRatioNoBouncy
                )
            },
            resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds(
                contentScale = ContentScale.Inside,
                alignment = Alignment.Center
            ),
        ).skipToLookaheadSize()
    } else {
        Modifier
    }

    Scaffold(
        modifier = Modifier
            .nestedScroll(scrollBehavior.nestedScrollConnection)
            .then(sharedModifier),
        topBar = {
            CustomTitleTopAppBar(
                title = title,
                hazeState = hazeState,
                scrollBehaviorSmall = scrollBehaviorSmall,
                scrollBehaviorLarge = scrollBehavior,
                hasBackButton = showBackButton,
                navigationContent = {
                    NavigationContent { onNavigateBack() }
                }
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        floatingActionButton = {
            if (!groupByType) {
                val fabContainerColor =  MaterialTheme.colorScheme.primaryContainer
                val fabContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ExtendedFloatingActionButton(
                    onClick = {
                        showTypeWizard = true
                    },
                    icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                    text = { Text(createButtonText) },
                    shape = if (showFloatingLabel) MaterialTheme.shapes.extraLargeIncreased else MaterialTheme.shapes.large,
                    modifier = Modifier
                        .then(
                            if (blurEffects) Modifier.clip(if (showFloatingLabel) MaterialTheme.shapes.extraLargeIncreased else MaterialTheme.shapes.large)
                                .hazeEffect(
                                state = hazeState,
                                block = fun HazeEffectScope.() {
                                    style = HazeDefaults.style(
                                        backgroundColor = Color.Transparent,
                                        tint = HazeDefaults.tint(fabContainerColor),
                                        blurRadius = 20.dp,
                                        noiseFactor = -1f,
                                    )
                                    blurredEdgeTreatment = BlurredEdgeTreatment.Unbounded
                                }
                            ) else Modifier
                        ),
                    containerColor = fabContainerColor,
                    contentColor = fabContentColor
                )
            }
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier.fillMaxSize()
                .hazeSource(state = hazeState)
        ) {
            when {
                uiState.isLoading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        LoadingCircle()
                    }
                }
                
                uiState.budgets.isEmpty() -> {
                    EmptyBudgetsContent(
                        title = emptyTitle,
                        message = emptyMessage,
                        createButtonText = createButtonText,
                        showPlansSummary = groupByType,
                        onCreateBudget = {
                            showTypeWizard = true
                        }
                    )
                }
                
                else -> {
                    var lastClickTime by remember { mutableLongStateOf(0L) }
                    val onEditBudget: (Long) -> Unit = { budgetId ->
                            val currentTime = System.currentTimeMillis()
                            if (currentTime - lastClickTime > 500) { // Debounce 500ms
                                lastClickTime = currentTime
                                val budget = uiState.budgets.find { it.budget.id == budgetId }?.budget
                                if (budget != null) {
                                    budgetViewModel.initEditBudget(budget)
                                    editingBudgetId = budgetId
                                    showEditSheet = true
                                }
                            }
                        }

                    if (groupByType) {
                        PlansSectionedList(
                            lazyListState = lazyListState,
                            paddingValues = paddingValues,
                            budgets = uiState.budgets,
                            onEditClick = onEditBudget,
                            onCreatePlan = { showTypeWizard = true },
                            onBudgetClick = onBudgetClick,
                            onSpendingPlanClick = onSpendingPlanClick,
                            onSavingsGoalClick = onSavingsGoalClick,
                            closedBudgetIdsToday = uiState.closedBudgetIdsToday,
                            onCloseSpendingPlanDay = { budgetId ->
                                budgetViewModel.closeBudgetDay(budgetId)
                                scope.launch {
                                    snackbarHostState.showSnackbar("Día cerrado")
                                }
                            },
                            onHistoryClick = onHistoryClick,
                            animatedContentScope = animatedContentScope,
                            sharedElementPrefix = sharedElementPrefix
                        )
                    } else {
                        BudgetsList(
                            lazyListState = lazyListState,
                            paddingValues = paddingValues,
                            budgets = uiState.budgets,
                            onEditClick = onEditBudget,
                            onBudgetClick = onBudgetClick,
                            onSpendingPlanClick = onSpendingPlanClick,
                            onSavingsGoalClick = onSavingsGoalClick,
                            onHistoryClick = onHistoryClick,
                            animatedContentScope = animatedContentScope,
                            sharedElementPrefix = sharedElementPrefix
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun SharedTransitionScope.BudgetsList(
    budgets: List<BudgetWithSpending>,
    onEditClick: (Long) -> Unit,
    onBudgetClick: (Long, String?) -> Unit,
    onSpendingPlanClick: ((Long) -> Unit)? = null,
    onSavingsGoalClick: ((Long, String?) -> Unit)? = null,
    onHistoryClick: (Long) -> Unit = {},
    paddingValues: PaddingValues,
    lazyListState: LazyListState,
    animatedContentScope: AnimatedContentScope? = null,
    sharedElementPrefix: Long? = null
) {
    LazyColumn(
        state = lazyListState,
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .overScrollVertical(),
        flingBehavior = rememberOverscrollFlingBehavior { lazyListState },
        contentPadding = PaddingValues(
            start = Spacing.md,
            end = Spacing.md,
            top = Spacing.md + paddingValues.calculateTopPadding(),
            bottom = 100.dp
        ),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        items(
            items = budgets,
            key = { it.budget.id }
        ) { budgetWithSpending ->
            BudgetCard(
                budgetWithSpending = budgetWithSpending,
                onClick = {
                    when {
                        budgetWithSpending.budget.budgetType == BudgetType.SPENDING_PLAN && onSpendingPlanClick != null ->
                            onSpendingPlanClick(budgetWithSpending.budget.id)
                        budgetWithSpending.budget.budgetType == BudgetType.SAVINGS && onSavingsGoalClick != null ->
                            onSavingsGoalClick(budgetWithSpending.budget.id, "budget_card_${budgetWithSpending.budget.id}")
                        else ->
                            onBudgetClick(budgetWithSpending.budget.id, "budget_card_${budgetWithSpending.budget.id}")
                    }
                },
                onHistoryClick = onHistoryClick,
                animatedVisibilityScope = animatedContentScope,
                sharedElementKey = if (sharedElementPrefix != null) null else "budget_card_${budgetWithSpending.budget.id}"
            )
        }
    }
}

private data class PlansSection(
    val type: BudgetType,
    val title: String,
    val description: String,
    val budgets: List<BudgetWithSpending>
)

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun SharedTransitionScope.PlansSectionedList(
    budgets: List<BudgetWithSpending>,
    onEditClick: (Long) -> Unit,
    onCreatePlan: () -> Unit,
    onBudgetClick: (Long, String?) -> Unit,
    onSpendingPlanClick: ((Long) -> Unit)? = null,
    onSavingsGoalClick: ((Long, String?) -> Unit)? = null,
    closedBudgetIdsToday: Set<Long>,
    onCloseSpendingPlanDay: (Long) -> Unit,
    onHistoryClick: (Long) -> Unit = {},
    paddingValues: PaddingValues,
    lazyListState: LazyListState,
    animatedContentScope: AnimatedContentScope? = null,
    sharedElementPrefix: Long? = null
) {
    val sections = listOf(
        PlansSection(
            type = BudgetType.SPENDING_PLAN,
            title = "Planes de gasto",
            description = "Dinero disponible por día durante un periodo",
            budgets = budgets.filter { it.budget.budgetType == BudgetType.SPENDING_PLAN }
        ),
        PlansSection(
            type = BudgetType.SAVINGS,
            title = "Metas de ahorro",
            description = "Dinero que quieres conservar o acumular",
            budgets = budgets.filter { it.budget.budgetType == BudgetType.SAVINGS }
        ),
        PlansSection(
            type = BudgetType.EXPENSE,
            title = "Presupuestos",
            description = "Límites para categorías, cuentas y gastos",
            budgets = budgets.filter { it.budget.budgetType == BudgetType.EXPENSE }
        )
    ).filter { it.budgets.isNotEmpty() }

    LazyColumn(
        state = lazyListState,
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .overScrollVertical(),
        flingBehavior = rememberOverscrollFlingBehavior { lazyListState },
        contentPadding = PaddingValues(
            start = Spacing.md,
            end = Spacing.md,
            top = Spacing.md + paddingValues.calculateTopPadding(),
            bottom = 100.dp
        ),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        item(key = "plans_summary") {
            PlansSummary(
                createButtonText = "Nuevo plan",
                onCreatePlan = onCreatePlan
            )
        }

        sections.forEach { section ->
            item(key = "plans_section_${section.type}") {
                PlansSectionHeader(
                    title = section.title,
                    description = section.description,
                    count = section.budgets.size
                )
            }

            items(
                items = section.budgets,
                key = { it.budget.id }
            ) { budgetWithSpending ->
                PlanListCard(
                    budgetWithSpending = budgetWithSpending,
                    onClick = {
                        when {
                            budgetWithSpending.budget.budgetType == BudgetType.SPENDING_PLAN && onSpendingPlanClick != null ->
                                onSpendingPlanClick(budgetWithSpending.budget.id)
                            budgetWithSpending.budget.budgetType == BudgetType.SAVINGS && onSavingsGoalClick != null ->
                                onSavingsGoalClick(budgetWithSpending.budget.id, "budget_card_${budgetWithSpending.budget.id}")
                            else ->
                                onBudgetClick(budgetWithSpending.budget.id, "budget_card_${budgetWithSpending.budget.id}")
                        }
                    },
                    onEditClick = { onEditClick(budgetWithSpending.budget.id) },
                    onCloseDayClick = { onCloseSpendingPlanDay(budgetWithSpending.budget.id) },
                    isClosedToday = budgetWithSpending.budget.id in closedBudgetIdsToday,
                    onHistoryClick = onHistoryClick,
                    animatedVisibilityScope = animatedContentScope,
                    sharedElementKey = if (sharedElementPrefix != null) null else "budget_card_${budgetWithSpending.budget.id}"
                )
            }
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun SharedTransitionScope.PlanListCard(
    budgetWithSpending: BudgetWithSpending,
    onClick: () -> Unit,
    onEditClick: () -> Unit,
    onCloseDayClick: () -> Unit,
    isClosedToday: Boolean,
    onHistoryClick: (Long) -> Unit,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    sharedElementKey: String? = null
) {
    val isSpendingPlan = budgetWithSpending.budget.budgetType == BudgetType.SPENDING_PLAN

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        BudgetCard(
            budgetWithSpending = budgetWithSpending,
            onClick = onClick,
            onHistoryClick = onHistoryClick,
            animatedVisibilityScope = animatedVisibilityScope,
            sharedElementKey = sharedElementKey
        )

        if (isSpendingPlan) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                FilledTonalButton(
                    onClick = onEditClick,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Iconax.Edit2,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(Spacing.xs))
                    Text("Editar")
                }

                FilledTonalButton(
                    onClick = onCloseDayClick,
                    enabled = !isClosedToday,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Iconax.CalendarEdit,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(Spacing.xs))
                    Text(if (isClosedToday) "Día cerrado" else "Cerrar día")
                }
            }
        }
    }
}

@Composable
private fun PlansSummary(
    createButtonText: String,
    onCreatePlan: () -> Unit,
    showCreateButton: Boolean = true,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.md)
    ) {
        Text(
            text = "Guía rápida",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Column(modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.xs)) {
                PlanSummaryRow(
                    title = "Plan de gasto",
                    description = "Reparte dinero por día y recalcula si te pasas."
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                PlanSummaryRow(
                    title = "Meta de ahorro",
                    description = "Aparta dinero que no quieres gastar."
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                PlanSummaryRow(
                    title = "Presupuesto",
                    description = "Limita categorías o cuentas; no recalcula diario."
                )
            }
        }
        if (showCreateButton) {
            Button(
                onClick = onCreatePlan,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(createButtonText)
            }
        }
    }
}

@Composable
private fun PlanSummaryRow(
    title: String,
    description: String
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun PlansSectionHeader(
    title: String,
    description: String,
    count: Int
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = Spacing.xs),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = Spacing.md)
        )
    }
}

@Composable
private fun EmptyBudgetsContent(
    title: String,
    message: String,
    createButtonText: String,
    showPlansSummary: Boolean = false,
    onCreateBudget: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(Spacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        if (showPlansSummary) {
            PlansSummary(
                createButtonText = createButtonText,
                onCreatePlan = onCreateBudget,
                showCreateButton = false
            )

            Spacer(modifier = Modifier.height(Spacing.xl))
        }

        Text(
            text = "🎯",
            style = MaterialTheme.typography.displayLarge
        )
        
        Spacer(modifier = Modifier.height(Spacing.md))
        
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
        
        Spacer(modifier = Modifier.height(Spacing.xs))
        
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = Spacing.xl)
        )
        
        Spacer(modifier = Modifier.height(Spacing.lg))
        
        Button(onClick = onCreateBudget) {
            Icon(Icons.Rounded.Add, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(createButtonText)
        }
    }
}
