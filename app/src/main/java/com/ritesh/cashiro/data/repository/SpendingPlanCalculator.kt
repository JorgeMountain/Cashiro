package com.ritesh.cashiro.data.repository

import com.ritesh.cashiro.data.database.entity.BudgetEntity
import com.ritesh.cashiro.data.database.entity.TransactionEntity
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.temporal.ChronoUnit

data class SpendingPlanSnapshot(
    val date: LocalDate,
    val remainingDays: Int,
    val allowance: BigDecimal,
    val spent: BigDecimal,
    val delta: BigDecimal,
    val remainingAfterToday: BigDecimal,
    val status: SpendingPlanStatus,
    val progress: Float
)

enum class SpendingPlanStatus {
    AHEAD,
    ON_TRACK,
    OVER
}

object SpendingPlanCalculator {
    fun snapshot(
        budget: BudgetEntity,
        transactions: List<TransactionEntity>,
        date: LocalDate = LocalDate.now()
    ): SpendingPlanSnapshot {
        val start = budget.startDate.toLocalDate()
        val end = budget.endDate.toLocalDate()
        val totalDays = inclusiveDaysBetween(start, end).coerceAtLeast(1)
        val remainingDays = when {
            date.isBefore(start) -> totalDays
            date.isAfter(end) -> 0
            else -> inclusiveDaysBetween(date, end).coerceAtLeast(1)
        }
        val spentBeforeDate = transactions
            .filter { it.dateTime.toLocalDate().isBefore(date) }
            .fold(BigDecimal.ZERO) { total, transaction -> total + transaction.amount }
        val spent = transactions
            .filter { it.dateTime.toLocalDate() == date }
            .fold(BigDecimal.ZERO) { total, transaction -> total + transaction.amount }
        val allowance = if (remainingDays > 0) {
            (budget.amount - spentBeforeDate)
                .coerceAtLeast(BigDecimal.ZERO)
                .divide(BigDecimal(remainingDays), 2, RoundingMode.HALF_UP)
        } else {
            BigDecimal.ZERO
        }
        val delta = allowance - spent
        val remainingAfterToday = budget.amount - spentBeforeDate - spent
        val progress = if (allowance > BigDecimal.ZERO) {
            spent.divide(allowance, 4, RoundingMode.HALF_UP).toFloat().coerceIn(0f, 1f)
        } else {
            0f
        }
        val status = when {
            delta < BigDecimal.ZERO -> SpendingPlanStatus.OVER
            progress >= 0.8f -> SpendingPlanStatus.ON_TRACK
            else -> SpendingPlanStatus.AHEAD
        }

        return SpendingPlanSnapshot(
            date = date,
            remainingDays = remainingDays,
            allowance = allowance,
            spent = spent,
            delta = delta,
            remainingAfterToday = remainingAfterToday,
            status = status,
            progress = progress
        )
    }

    private fun inclusiveDaysBetween(start: LocalDate, end: LocalDate): Int {
        return (ChronoUnit.DAYS.between(start, end) + 1).toInt()
    }
}
