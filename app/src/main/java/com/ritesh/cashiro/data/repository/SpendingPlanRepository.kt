package com.ritesh.cashiro.data.repository

import com.ritesh.cashiro.data.database.dao.SpendingPlanDailyClosureDao
import com.ritesh.cashiro.data.database.entity.BudgetEntity
import com.ritesh.cashiro.data.database.entity.SpendingPlanDailyClosureEntity
import com.ritesh.cashiro.data.database.entity.TransactionEntity
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.LocalDateTime
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SpendingPlanRepository @Inject constructor(
    private val spendingPlanDailyClosureDao: SpendingPlanDailyClosureDao
) {
    fun getClosuresForBudget(budgetId: Long): Flow<List<SpendingPlanDailyClosureEntity>> {
        return spendingPlanDailyClosureDao.getClosuresForBudget(budgetId)
    }

    fun getClosedBudgetIdsForDate(date: LocalDate = LocalDate.now()): Flow<List<Long>> {
        return spendingPlanDailyClosureDao.getClosedBudgetIdsForDate(date)
    }

    suspend fun closeDay(
        budget: BudgetEntity,
        transactions: List<TransactionEntity>,
        date: LocalDate = LocalDate.now()
    ): SpendingPlanDailyClosureEntity {
        val existing = spendingPlanDailyClosureDao.getClosureForDate(budget.id, date)
        val snapshot = SpendingPlanCalculator.snapshot(
            budget = budget,
            transactions = transactions,
            date = date
        )
        val closure = SpendingPlanDailyClosureEntity(
            id = existing?.id ?: 0,
            budgetId = budget.id,
            closeDate = date,
            allowance = snapshot.allowance,
            spent = snapshot.spent,
            delta = snapshot.delta,
            remainingAfterToday = snapshot.remainingAfterToday,
            status = snapshot.status.name,
            closedAt = LocalDateTime.now()
        )
        spendingPlanDailyClosureDao.upsertClosure(closure)
        return closure
    }
}
