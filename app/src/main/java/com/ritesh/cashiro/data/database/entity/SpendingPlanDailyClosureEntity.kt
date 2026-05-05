package com.ritesh.cashiro.data.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime

@Entity(
    tableName = "spending_plan_daily_closures",
    foreignKeys = [
        ForeignKey(
            entity = BudgetEntity::class,
            parentColumns = ["id"],
            childColumns = ["budget_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["budget_id"]),
        Index(value = ["budget_id", "close_date"], unique = true)
    ]
)
data class SpendingPlanDailyClosureEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0,

    @ColumnInfo(name = "budget_id")
    val budgetId: Long,

    @ColumnInfo(name = "close_date")
    val closeDate: LocalDate,

    @ColumnInfo(name = "allowance")
    val allowance: BigDecimal,

    @ColumnInfo(name = "spent")
    val spent: BigDecimal,

    @ColumnInfo(name = "delta")
    val delta: BigDecimal,

    @ColumnInfo(name = "remaining_after_today")
    val remainingAfterToday: BigDecimal,

    @ColumnInfo(name = "status")
    val status: String,

    @ColumnInfo(name = "closed_at")
    val closedAt: LocalDateTime = LocalDateTime.now()
)
