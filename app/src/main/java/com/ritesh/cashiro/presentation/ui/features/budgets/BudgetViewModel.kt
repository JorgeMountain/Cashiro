package com.ritesh.cashiro.presentation.ui.features.budgets

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ritesh.cashiro.data.database.entity.BudgetEntity
import com.ritesh.cashiro.data.repository.BudgetRepository
import com.ritesh.cashiro.data.repository.CategoryLimitWithSpending
import com.ritesh.cashiro.data.database.dao.AccountBalanceDao
import com.ritesh.cashiro.data.database.entity.BudgetPeriod
import com.ritesh.cashiro.data.database.entity.BudgetTrackType
import com.ritesh.cashiro.data.database.entity.BudgetType
import com.ritesh.cashiro.data.repository.CurrencyRepository
import com.ritesh.cashiro.data.repository.SpendingPlanRepository
import com.ritesh.cashiro.data.preferences.UserPreferencesRepository
import com.ritesh.cashiro.utils.CurrencyFormatter
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import javax.inject.Inject
import com.ritesh.cashiro.data.currency.CurrencyConversionService
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.collectLatest


@HiltViewModel
class BudgetViewModel @Inject constructor(
    private val budgetRepository: BudgetRepository,
    private val accountBalanceDao: AccountBalanceDao,
    private val currencyRepository: CurrencyRepository,
    private val currencyConversionService: CurrencyConversionService,
    private val spendingPlanRepository: SpendingPlanRepository,
    private val userPreferencesRepository: UserPreferencesRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(BudgetUiState())
    val uiState: StateFlow<BudgetUiState> = _uiState.asStateFlow()

    private val _editBudgetState = MutableStateFlow(EditBudgetState())
    val editBudgetState: StateFlow<EditBudgetState> = _editBudgetState.asStateFlow()

    private var transactionCollectionJob: kotlinx.coroutines.Job? = null
    private var selectedBudgetCollectionJob: kotlinx.coroutines.Job? = null
    private var dailyClosuresCollectionJob: kotlinx.coroutines.Job? = null

    init {
        loadBudgets()
        loadAccounts()
        observeBaseCurrency()
        observeTodayClosures()
        observeHandledRollovers()
    }

    private fun observeBaseCurrency() {
        viewModelScope.launch {
            currencyRepository.baseCurrencyCode.collect { currency ->
                _uiState.update { it.copy(baseCurrency = currency) }
            }
        }
    }

    private fun observeTodayClosures() {
        viewModelScope.launch {
            spendingPlanRepository.getClosedBudgetIdsForDate(LocalDate.now()).collect { budgetIds ->
                _uiState.update { it.copy(closedBudgetIdsToday = budgetIds.toSet()) }
            }
        }
    }

    private fun observeHandledRollovers() {
        viewModelScope.launch {
            userPreferencesRepository.handledSpendingPlanRollovers.collect { budgetIds ->
                _uiState.update { it.copy(handledSpendingPlanRolloverIds = budgetIds) }
            }
        }
    }

    private fun loadAccounts() {
        viewModelScope.launch {
            accountBalanceDao.getAllLatestBalances().collect { accounts ->
                _uiState.update { it.copy(allAccounts = accounts) }
            }
        }
    }

    fun loadBudgets() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            try {
                combine(
                    budgetRepository.getAllBudgetsWithSpending(),
                    currencyRepository.baseCurrencyCode
                ) { budgets, targetCurrency ->
                    // Convert budgets to match the selected main currency for display
                    budgets.map { budgetWithSpending ->
                        if (budgetWithSpending.budget.currency != targetCurrency) {
                            val convertedAmount = currencyConversionService.convertAmount(
                                budgetWithSpending.budget.amount,
                                budgetWithSpending.budget.currency,
                                targetCurrency
                            ) ?: budgetWithSpending.budget.amount

                            val convertedSpending = currencyConversionService.convertAmount(
                                budgetWithSpending.currentSpending,
                                budgetWithSpending.budget.currency,
                                targetCurrency
                            ) ?: budgetWithSpending.currentSpending

                            budgetWithSpending.copy(
                                budget = budgetWithSpending.budget.copy(
                                    amount = convertedAmount,
                                    currency = targetCurrency
                                ),
                                currentSpending = convertedSpending
                            )
                        } else {
                            budgetWithSpending
                        }
                    }
                }.collect { convertedBudgets ->
                    _uiState.update { 
                        it.copy(
                            isLoading = false,
                            budgets = convertedBudgets,
                            error = null
                        )
                    }
                }
            } catch (e: Exception) {
                _uiState.update { 
                    it.copy(
                        isLoading = false,
                        error = e.message ?: "No se pudieron cargar los planes"
                    )
                }
            }
        }
    }

    fun selectBudget(budgetId: Long, startDate: String? = null, endDate: String? = null) {
        selectedBudgetCollectionJob?.cancel()
        selectedBudgetCollectionJob = viewModelScope.launch {
            budgetRepository.getAllBudgetsWithSpending().collect { allBudgets ->
                val found = allBudgets.find { it.budget.id == budgetId }
                if (found != null) {
                    var budgetWithSpending = found
                    
                    // If custom dates provided, recalculate spending for that period
                    if (startDate != null && endDate != null) {
                        try {
                            val start = LocalDateTime.parse(startDate)
                            val end = LocalDateTime.parse(endDate)
                            val customBudget = budgetWithSpending.budget.copy(
                                startDate = start,
                                endDate = end
                            )
                            budgetWithSpending = budgetRepository.getBudgetWithSpending(customBudget)
                        } catch (e: Exception) {
                            // Fallback to normal if parsing fails
                        }
                    }

                    val categoryLimitsWithSpending = budgetWithSpending.categoryLimits.map { limit ->
                        CategoryLimitWithSpending(
                            limit = limit,
                            currentSpending = budgetWithSpending.categorySpending[limit.categoryName] ?: BigDecimal.ZERO
                        )
                    }
                    _uiState.update { 
                        it.copy(
                            selectedBudget = budgetWithSpending,
                            categoryLimitsWithSpending = categoryLimitsWithSpending
                        )
                    }
                }
            }
        }

        // Collect transactions for the selected budget
        transactionCollectionJob?.cancel()
        viewModelScope.launch {
            val budget = budgetRepository.getBudgetById(budgetId) ?: return@launch
            
            // Override dates if provided
            val collectionBudget = if (startDate != null && endDate != null) {
                try {
                    budget.copy(
                        startDate = LocalDateTime.parse(startDate),
                        endDate = LocalDateTime.parse(endDate)
                    )
                } catch (e: Exception) { budget }
            } else budget

            transactionCollectionJob = viewModelScope.launch {
                combine(
                    budgetRepository.getTransactionsForBudget(collectionBudget),
                    currencyRepository.baseCurrencyCode
                ) { transactions, mainCurrency ->
                    val converted = transactions
                        .filter { it.currency != mainCurrency }
                        .associate { tx ->
                            tx.id to (currencyConversionService.convertAmount(tx.amount, tx.currency, mainCurrency) ?: tx.amount)
                        }
                    
                    _uiState.update { it.copy(
                        selectedBudgetTransactions = transactions,
                        convertedAmounts = converted
                    ) }
                }.collectLatest { }
            }
        }

        dailyClosuresCollectionJob?.cancel()
        dailyClosuresCollectionJob = viewModelScope.launch {
            spendingPlanRepository.getClosuresForBudget(budgetId).collect { closures ->
                _uiState.update { it.copy(selectedBudgetClosures = closures) }
            }
        }
    }

    fun clearSelectedBudget() {
        transactionCollectionJob?.cancel()
        transactionCollectionJob = null
        selectedBudgetCollectionJob?.cancel()
        selectedBudgetCollectionJob = null
        dailyClosuresCollectionJob?.cancel()
        dailyClosuresCollectionJob = null
        _uiState.update { 
            it.copy(
                selectedBudget = null,
                categoryLimitsWithSpending = emptyList(),
                selectedBudgetTransactions = emptyList(),
                selectedBudgetClosures = emptyList()
            )
        }
    }

    // Edit budget state management
    fun initNewBudget() {
        val now = LocalDateTime.now()
        viewModelScope.launch {
            val currency = currencyRepository.baseCurrencyCode.first()
            _editBudgetState.value = EditBudgetState(
                year = now.year,
                month = now.monthValue,
                startDate = now,
                endDate = now.plusMonths(1).minusDays(1),
                currency = currency
            )
        }
    }

    fun initNewSpendingPlan(preset: SpendingPlanPreset = SpendingPlanPreset.FIFTEEN_DAYS) {
        val start = LocalDateTime.now().with(LocalTime.MIN)
        val end = initialSpendingPlanEndDate(start, preset).with(LocalTime.MAX)
        viewModelScope.launch {
            val currency = currencyRepository.baseCurrencyCode.first()
            _editBudgetState.value = EditBudgetState(
                name = "Plan de gasto",
                year = start.year,
                month = start.monthValue,
                startDate = start,
                endDate = end,
                periodType = BudgetPeriod.CUSTOM,
                trackType = BudgetTrackType.ALL_TRANSACTIONS,
                budgetType = BudgetType.SPENDING_PLAN,
                color = "#2F80ED",
                currency = currency
            )
        }
    }

    fun initNewSavingsGoal() {
        val start = LocalDateTime.now().with(LocalTime.MIN)
        val end = start.plusMonths(3).minusDays(1).with(LocalTime.MAX)
        viewModelScope.launch {
            val currency = currencyRepository.baseCurrencyCode.first()
            _editBudgetState.value = EditBudgetState(
                name = "Meta de ahorro",
                year = start.year,
                month = start.monthValue,
                startDate = start,
                endDate = end,
                periodType = BudgetPeriod.CUSTOM,
                trackType = BudgetTrackType.ALL_TRANSACTIONS,
                budgetType = BudgetType.SAVINGS,
                color = "#00A676",
                currency = currency
            )
        }
    }

    fun initEditBudget(budget: BudgetEntity) {
        viewModelScope.launch {
            val limits = budgetRepository.getCategoryLimitsForBudgetSync(budget.id)
            _editBudgetState.value = EditBudgetState(
                budgetId = budget.id,
                name = budget.name,
                amount = budget.amount,
                year = budget.year,
                month = budget.month,
                startDate = budget.startDate,
                endDate = budget.endDate,
                periodType = budget.periodType,
                trackType = budget.trackType,
                budgetType = budget.budgetType,
                accountIds = budget.accountIds,
                color = budget.color,
                currency = budget.currency,
                categoryLimits = limits.map { limit ->
                    EditCategoryLimit(
                        id = limit.id,
                        categoryName = limit.categoryName,
                        limitAmount = limit.limitAmount
                    )
                }
            )
        }
    }

    fun updateBudgetAmount(amount: BigDecimal) {
        _editBudgetState.update { it.copy(amount = amount) }
    }

    fun updateBudgetName(name: String) {
        _editBudgetState.update { it.copy(name = name) }
    }

    fun updateBudgetMonth(year: Int, month: Int) {
        val startDate = LocalDateTime.of(year, month, 1, 0, 0)
        val endDate = startDate.plusMonths(1).minusDays(1)
        
        _editBudgetState.update { 
            it.copy(
                year = year, 
                month = month,
                startDate = startDate,
                endDate = endDate
            ) 
        }
    }
    
    fun updateStartDate(date: LocalDateTime) {
        _editBudgetState.update { state -> 
            val newEndDate = calculateEndDate(date, state.periodType)
            state.copy(
                startDate = date,
                endDate = newEndDate,
                year = date.year,
                month = date.monthValue
            )
        }
    }

    fun updateEndDate(date: LocalDateTime) {
         _editBudgetState.update { it.copy(endDate = date) }
    }

    fun updatePeriodType(periodType: BudgetPeriod) {
        _editBudgetState.update { state ->
            val newEndDate = calculateEndDate(state.startDate, periodType)
            state.copy(
                periodType = periodType,
                endDate = newEndDate
            )
        }
    }

    fun updateTrackType(trackType: BudgetTrackType) {
        _editBudgetState.update { it.copy(trackType = trackType) }
    }

    fun updateBudgetType(budgetType: BudgetType) {
        _editBudgetState.update { state ->
            when (budgetType) {
                BudgetType.SAVINGS,
                BudgetType.SPENDING_PLAN -> state.copy(
                    budgetType = budgetType,
                    periodType = BudgetPeriod.CUSTOM,
                    trackType = BudgetTrackType.ALL_TRANSACTIONS
                )
                BudgetType.EXPENSE -> state.copy(budgetType = budgetType)
            }
        }
    }

    fun applySpendingPlanPreset(preset: SpendingPlanPreset) {
        _editBudgetState.update { state ->
            val start = state.startDate.with(LocalTime.MIN)
            val endDate = when (preset) {
                SpendingPlanPreset.UNTIL_PAYDAY,
                SpendingPlanPreset.THIS_WEEK,
                SpendingPlanPreset.FIFTEEN_DAYS,
                SpendingPlanPreset.END_OF_MONTH -> initialSpendingPlanEndDate(start, preset)
                SpendingPlanPreset.CUSTOM -> state.endDate
            }

            state.copy(
                startDate = start,
                endDate = endDate.with(LocalTime.MAX),
                periodType = BudgetPeriod.CUSTOM,
                year = start.year,
                month = start.monthValue
            )
        }
    }

    private fun initialSpendingPlanEndDate(
        startDate: LocalDateTime,
        preset: SpendingPlanPreset
    ): LocalDateTime {
        return when (preset) {
            SpendingPlanPreset.UNTIL_PAYDAY -> nextPayday(startDate)
            SpendingPlanPreset.THIS_WEEK -> startDate.plusDays(6)
            SpendingPlanPreset.FIFTEEN_DAYS,
            SpendingPlanPreset.CUSTOM -> startDate.plusDays(14)
            SpendingPlanPreset.END_OF_MONTH -> YearMonth.from(startDate).atEndOfMonth().atTime(LocalTime.MAX)
        }
    }

    fun updateAccountIds(accountIds: List<String>) {
        viewModelScope.launch {
            val currency = if (accountIds.isEmpty()) {
                currencyRepository.baseCurrencyCode.first()
            } else {
                val accountKey = accountIds.first()
                val matchedAccount = _uiState.value.allAccounts.find { 
                    accountKey.contains(it.bankName) && accountKey.contains(it.accountLast4) 
                }
                matchedAccount?.currency ?: currencyRepository.baseCurrencyCode.first()
            }
            _editBudgetState.update { it.copy(accountIds = accountIds, currency = currency) }
        }
    }
    
    fun updateColor(color: String) {
        _editBudgetState.update { it.copy(color = color) }
    }

    private fun calculateEndDate(startDate: LocalDateTime, periodType: BudgetPeriod): LocalDateTime {
        return when (periodType) {
            BudgetPeriod.DAILY -> startDate
            BudgetPeriod.WEEKLY -> startDate.plusDays(6)
            BudgetPeriod.MONTHLY -> startDate.plusMonths(1).minusDays(1)
            BudgetPeriod.YEARLY -> startDate.plusYears(1).minusDays(1)
            BudgetPeriod.CUSTOM -> startDate // User selects end date manually
        }
    }

    private fun nextPayday(startDate: LocalDateTime): LocalDateTime {
        val yearMonth = YearMonth.from(startDate)
        val day = startDate.dayOfMonth
        val paydayDate = if (day < 15) {
            startDate.withDayOfMonth(15)
        } else {
            yearMonth.atEndOfMonth().atTime(startDate.toLocalTime())
        }
        return paydayDate
    }

    fun addCategoryLimit(categoryName: String, limitAmount: BigDecimal) {
        _editBudgetState.update { state ->
            val existingIndex = state.categoryLimits.indexOfFirst { it.categoryName == categoryName }
            if (existingIndex >= 0) {
                // Update existing
                val updatedLimits = state.categoryLimits.toMutableList()
                updatedLimits[existingIndex] = updatedLimits[existingIndex].copy(limitAmount = limitAmount)
                state.copy(categoryLimits = updatedLimits)
            } else {
                // Add new
                state.copy(
                    categoryLimits = state.categoryLimits + EditCategoryLimit(
                        categoryName = categoryName,
                        limitAmount = limitAmount
                    )
                )
            }
        }
    }

    fun removeCategoryLimit(categoryName: String) {
        _editBudgetState.update { state ->
            state.copy(
                categoryLimits = state.categoryLimits.filter { it.categoryName != categoryName }
            )
        }
    }

    fun saveBudget(onSuccess: () -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            try {
                val state = _editBudgetState.value
                val name = state.name.ifBlank { state.getDefaultName() }
                val availableAmount = calculateAvailableBudgetAmount(state)
                val effectiveAmount = if (state.amount > BigDecimal.ZERO) {
                    state.amount
                } else {
                    availableAmount
                }

                if (effectiveAmount <= BigDecimal.ZERO) {
                    onError("Ingresa un monto para continuar")
                    return@launch
                }

                if (state.amount > BigDecimal.ZERO && state.amount > availableAmount) {
                    val availableText = CurrencyFormatter.formatCurrency(availableAmount, state.currency)
                    val message = if (state.budgetType == BudgetType.SPENDING_PLAN) {
                        "El plan excede lo disponible. Disponible actual: $availableText"
                    } else {
                        "El presupuesto excede lo disponible: $availableText"
                    }
                    onError(message)
                    return@launch
                }
                
                if (state.budgetId != null) {
                    // Update existing budget
                    val existingBudget = budgetRepository.getBudgetById(state.budgetId)
                    if (existingBudget != null) {
                        budgetRepository.updateBudget(
                            existingBudget.copy(
                                name = name,
                                amount = effectiveAmount,
                                year = state.startDate.year,
                                month = state.startDate.monthValue,
                                startDate = state.startDate,
                                endDate = state.endDate,
                                periodType = state.periodType,
                                trackType = state.trackType,
                                budgetType = state.budgetType,
                                accountIds = state.accountIds,
                                color = state.color,
                                currency = state.currency,
                                updatedAt = LocalDateTime.now()
                            )
                        )
                        // Update category limits
                        budgetRepository.deleteCategoryLimitsForBudget(state.budgetId)
                        state.categoryLimits.forEach { limit ->
                            budgetRepository.addCategoryLimit(
                                budgetId = state.budgetId,
                                categoryName = limit.categoryName,
                                limitAmount = limit.limitAmount
                            )
                        }
                    }
                } else {
                    // Create new budget
                    val budget = BudgetEntity(
                        name = name,
                        amount = effectiveAmount,
                        year = state.startDate.year,
                        month = state.startDate.monthValue,
                        startDate = state.startDate,
                        endDate = state.endDate,
                        periodType = state.periodType,
                        trackType = state.trackType,
                        budgetType = state.budgetType,
                        accountIds = state.accountIds,
                        color = state.color,
                        currency = state.currency
                    )
                    
                    val budgetId = budgetRepository.insertBudget(budget)
                    
                    // Add category limits
                    state.categoryLimits.forEach { limit ->
                        budgetRepository.addCategoryLimit(
                            budgetId = budgetId,
                            categoryName = limit.categoryName,
                            limitAmount = limit.limitAmount
                        )
                    }
                }
                
                loadBudgets()
                onSuccess()
            } catch (e: Exception) {
                onError(e.message ?: "No se pudo guardar el plan")
            }
        }
    }

    private suspend fun calculateAvailableBudgetAmount(state: EditBudgetState): BigDecimal {
        val accounts = _uiState.value.allAccounts.filter { account ->
            val accountId = "${account.bankName}:${account.accountLast4}"
            (state.accountIds.isEmpty() || accountId in state.accountIds) &&
                !account.isCreditCard
        }

        val accountAvailable = accounts.fold(BigDecimal.ZERO) { total, account ->
            val convertedBalance = if (account.currency == state.currency) {
                account.balance
            } else {
                currencyConversionService.convertAmount(
                    account.balance,
                    account.currency,
                    state.currency
                ) ?: BigDecimal.ZERO
            }
            total + convertedBalance
        }

        if (state.budgetType != BudgetType.SPENDING_PLAN) {
            return accountAvailable
        }

        val today = LocalDate.now()
        val reservedByOtherPlans = budgetRepository.getAllBudgetsWithSpending().first()
            .map { it.budget }
            .filter { budget ->
                budget.budgetType == BudgetType.SPENDING_PLAN &&
                    budget.id != state.budgetId &&
                    !budget.endDate.toLocalDate().isBefore(today) &&
                    budgetUsesSelectedAccounts(
                        budgetAccountIds = budget.accountIds,
                        selectedAccountIds = state.accountIds
                    )
            }
            .fold(BigDecimal.ZERO) { total, budget ->
                val convertedAmount = if (budget.currency == state.currency) {
                    budget.amount
                } else {
                    currencyConversionService.convertAmount(
                        budget.amount,
                        budget.currency,
                        state.currency
                    ) ?: BigDecimal.ZERO
                }
                total + convertedAmount
            }

        return (accountAvailable - reservedByOtherPlans).coerceAtLeast(BigDecimal.ZERO)
    }

    private fun budgetUsesSelectedAccounts(
        budgetAccountIds: List<String>,
        selectedAccountIds: List<String>
    ): Boolean {
        if (selectedAccountIds.isEmpty() || budgetAccountIds.isEmpty()) return true
        return budgetAccountIds.any { it in selectedAccountIds }
    }

    fun deleteBudget(budgetId: Long, onSuccess: () -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            try {
                budgetRepository.deleteBudget(budgetId)
                loadBudgets()
                onSuccess()
            } catch (e: Exception) {
                onError(e.message ?: "No se pudo eliminar el plan")
            }
        }
    }

    fun clearEditState() {
        _editBudgetState.value = EditBudgetState()
    }

    fun closeSelectedBudgetDay() {
        viewModelScope.launch {
            val selectedBudget = _uiState.value.selectedBudget?.budget ?: return@launch
            val transactions = _uiState.value.selectedBudgetTransactions
            spendingPlanRepository.closeDay(
                budget = selectedBudget,
                transactions = transactions
            )
        }
    }

    fun closeBudgetDay(budgetId: Long) {
        viewModelScope.launch {
            val budget = budgetRepository.getBudgetById(budgetId) ?: return@launch
            val transactions = budgetRepository.getTransactionsForBudget(budget).first()
            spendingPlanRepository.closeDay(
                budget = budget,
                transactions = transactions
            )
        }
    }

    fun moveSelectedPlanLeftoverToSavings(onSuccess: (String) -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            try {
                val plan = _uiState.value.selectedBudget ?: return@launch onError("No hay plan seleccionado")
                val leftover = plan.remaining.coerceAtLeast(BigDecimal.ZERO)
                if (leftover <= BigDecimal.ZERO) {
                    onError("No hay sobrante para ahorrar")
                    return@launch
                }
                val now = LocalDateTime.now()
                budgetRepository.insertBudget(
                    BudgetEntity(
                        name = "Sobrante de ${plan.budget.name}",
                        amount = leftover,
                        year = now.year,
                        month = now.monthValue,
                        startDate = now.with(LocalTime.MIN),
                        endDate = now.plusMonths(3).with(LocalTime.MAX),
                        periodType = BudgetPeriod.CUSTOM,
                        trackType = BudgetTrackType.ALL_TRANSACTIONS,
                        budgetType = BudgetType.SAVINGS,
                        accountIds = plan.budget.accountIds,
                        color = "#00A676",
                        currency = plan.budget.currency
                    )
                )
                userPreferencesRepository.markSpendingPlanRolloverHandled(plan.budget.id)
                loadBudgets()
                onSuccess("Sobrante movido a una meta de ahorro")
            } catch (e: Exception) {
                onError(e.message ?: "No se pudo mover el sobrante")
            }
        }
    }

    fun useSelectedPlanLeftoverInNextPlan(onSuccess: (String) -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            try {
                val plan = _uiState.value.selectedBudget ?: return@launch onError("No hay plan seleccionado")
                val leftover = plan.remaining.coerceAtLeast(BigDecimal.ZERO)
                if (leftover <= BigDecimal.ZERO) {
                    onError("No hay sobrante para mover")
                    return@launch
                }
                val nextPlan = _uiState.value.budgets
                    .map { it.budget }
                    .filter {
                        it.budgetType == BudgetType.SPENDING_PLAN &&
                            it.id != plan.budget.id &&
                            it.currency == plan.budget.currency &&
                            it.startDate.isAfter(plan.budget.endDate)
                    }
                    .minByOrNull { it.startDate }

                if (nextPlan != null) {
                    budgetRepository.updateBudget(
                        nextPlan.copy(amount = nextPlan.amount + leftover)
                    )
                    userPreferencesRepository.markSpendingPlanRolloverHandled(plan.budget.id)
                    loadBudgets()
                    onSuccess("Sobrante agregado al siguiente plan")
                    return@launch
                }

                val durationDays = java.time.temporal.ChronoUnit.DAYS
                    .between(plan.budget.startDate.toLocalDate(), plan.budget.endDate.toLocalDate())
                    .coerceAtLeast(0) + 1
                val start = plan.budget.endDate.plusDays(1).with(LocalTime.MIN)
                val end = start.plusDays(durationDays - 1).with(LocalTime.MAX)
                budgetRepository.insertBudget(
                    BudgetEntity(
                        name = "Siguiente plan",
                        amount = leftover,
                        year = start.year,
                        month = start.monthValue,
                        startDate = start,
                        endDate = end,
                        periodType = BudgetPeriod.CUSTOM,
                        trackType = BudgetTrackType.ALL_TRANSACTIONS,
                        budgetType = BudgetType.SPENDING_PLAN,
                        accountIds = plan.budget.accountIds,
                        color = plan.budget.color,
                        currency = plan.budget.currency
                    )
                )
                userPreferencesRepository.markSpendingPlanRolloverHandled(plan.budget.id)
                loadBudgets()
                onSuccess("Nuevo plan creado con el sobrante")
            } catch (e: Exception) {
                onError(e.message ?: "No se pudo usar el sobrante")
            }
        }
    }

    fun keepSelectedPlanLeftoverAvailable(onSuccess: (String) -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            val plan = _uiState.value.selectedBudget ?: return@launch onError("No hay plan seleccionado")
            userPreferencesRepository.markSpendingPlanRolloverHandled(plan.budget.id)
            onSuccess("Sobrante dejado como disponible")
        }
    }
}
