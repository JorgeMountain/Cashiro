package com.ritesh.cashiro.data.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.ritesh.cashiro.data.database.entity.SpendingPlanDailyClosureEntity
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

@Dao
interface SpendingPlanDailyClosureDao {
    @Query("SELECT * FROM spending_plan_daily_closures WHERE budget_id = :budgetId ORDER BY close_date DESC")
    fun getClosuresForBudget(budgetId: Long): Flow<List<SpendingPlanDailyClosureEntity>>

    @Query("SELECT budget_id FROM spending_plan_daily_closures WHERE close_date = :date")
    fun getClosedBudgetIdsForDate(date: LocalDate): Flow<List<Long>>

    @Query("SELECT * FROM spending_plan_daily_closures WHERE budget_id = :budgetId AND close_date = :date LIMIT 1")
    suspend fun getClosureForDate(budgetId: Long, date: LocalDate): SpendingPlanDailyClosureEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertClosure(closure: SpendingPlanDailyClosureEntity): Long
}
