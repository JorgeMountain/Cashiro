package com.ritesh.cashiro.presentation.ui.features.home

import android.net.Uri
import androidx.compose.ui.graphics.Color
import com.ritesh.cashiro.data.database.entity.AccountBalanceEntity
import com.ritesh.cashiro.data.database.entity.SubscriptionEntity
import com.ritesh.cashiro.data.database.entity.TransactionEntity
import com.ritesh.cashiro.data.repository.BudgetWithSpending
import com.ritesh.cashiro.presentation.ui.components.BalancePoint
import java.math.BigDecimal

data class HomeUiState(
    val currentMonthTotal: BigDecimal = BigDecimal.ZERO,
    val currentYearTotal: BigDecimal = BigDecimal.ZERO,
    val currentMonthIncome: BigDecimal = BigDecimal.ZERO,
    val currentMonthExpenses: BigDecimal = BigDecimal.ZERO,
    val currentYearExpenses: BigDecimal = BigDecimal.ZERO,
    val currentMonthCreditCard: BigDecimal = BigDecimal.ZERO,
    val currentMonthTransfer: BigDecimal = BigDecimal.ZERO,
    val currentMonthInvestment: BigDecimal = BigDecimal.ZERO,
    val lastMonthTotal: BigDecimal = BigDecimal.ZERO,
    val lastMonthIncome: BigDecimal = BigDecimal.ZERO,
    val lastMonthExpenses: BigDecimal = BigDecimal.ZERO,
    val monthlyChange: BigDecimal = BigDecimal.ZERO,
    val monthlyChangePercent: Int = 0,
    val recentTransactions: List<TransactionEntity> = emptyList(),
    val upcomingSubscriptions: List<SubscriptionEntity> = emptyList(),
    val upcomingSubscriptionsTotal: BigDecimal = BigDecimal.ZERO,
    val upcomingSubscriptionsCurrency: String = "COP",
    val accountBalances: List<AccountBalanceEntity> = emptyList(),
    val creditCards: List<AccountBalanceEntity> = emptyList(),
    val totalBalance: BigDecimal = BigDecimal.ZERO,
    val totalAvailableCredit: BigDecimal = BigDecimal.ZERO,
    val realAvailableMoney: BigDecimal = BigDecimal.ZERO,
    val realAvailableBalance: BigDecimal = BigDecimal.ZERO,
    val realAvailableReservedPlans: BigDecimal = BigDecimal.ZERO,
    val realAvailableReservedSavingsGoals: BigDecimal = BigDecimal.ZERO,
    val realAvailableUpcomingSubscriptions: BigDecimal = BigDecimal.ZERO,
    val realAvailableSpendingPlanCount: Int = 0,
    val realAvailableSavingsGoalCount: Int = 0,
    val realAvailableSubscriptionCount: Int = 0,
    val selectedCurrency: String = "COP",
    val availableCurrencies: List<String> = emptyList(),
    val isLoading: Boolean = true,
    val isScanning: Boolean = false,
    val showBreakdownDialog: Boolean = false,
    val userName: String = "User",
    val profileImageUri: Uri? = null,
    val profileBackgroundColor: Color = Color.Transparent,
    val unreadUpdatesCount: Int = 0,
    val bannerImageUri: Uri? = null,
    val showBannerImage: Boolean = false,
    val activeBudgets: List<BudgetWithSpending> = emptyList(),
    val activeSpendingPlan: BudgetWithSpending? = null,
    val activeSpendingPlanTransactions: List<TransactionEntity> = emptyList(),
    val balanceHistory: List<BalancePoint> = emptyList(),
    val transactionHeatmap: Map<java.time.LocalDate, Int> = emptyMap(),
    val convertedAmounts: Map<Long, BigDecimal> = emptyMap(),
    val baseCurrency: String = "COP",
)
