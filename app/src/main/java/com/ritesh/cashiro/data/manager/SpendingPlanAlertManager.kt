package com.ritesh.cashiro.data.manager

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import com.ritesh.cashiro.MainActivity
import com.ritesh.cashiro.R
import com.ritesh.cashiro.data.database.entity.BudgetEntity
import com.ritesh.cashiro.data.database.entity.BudgetType
import com.ritesh.cashiro.data.database.entity.TransactionEntity
import com.ritesh.cashiro.data.database.entity.TransactionType
import com.ritesh.cashiro.data.preferences.UserPreferencesRepository
import com.ritesh.cashiro.data.repository.BudgetRepository
import com.ritesh.cashiro.data.repository.SpendingPlanCalculator
import com.ritesh.cashiro.data.repository.SpendingPlanSnapshot
import com.ritesh.cashiro.receiver.SmsBroadcastReceiver
import com.ritesh.cashiro.utils.CurrencyFormatter
import dagger.hilt.android.qualifiers.ApplicationContext
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first

@Singleton
class SpendingPlanAlertManager
@Inject
constructor(
    @ApplicationContext private val context: Context,
    private val budgetRepository: BudgetRepository,
    private val userPreferencesRepository: UserPreferencesRepository
) {
    suspend fun onTransactionInserted(transaction: TransactionEntity) {
        if (!shouldEvaluate(transaction)) return

        try {
            val today = LocalDate.now()
            val plan = findMatchingPlan(transaction, today) ?: return
            val transactions = budgetRepository.getTransactionsForBudget(plan).first()
            if (!transactions.includes(transaction)) return

            val snapshot = SpendingPlanCalculator.snapshot(plan, transactions, today)
            val dateKey = today.toString()
            val currentMarkers = userPreferencesRepository.getSpendingPlanAlertMarkers(dateKey)
            val alert = buildAlert(plan, snapshot, currentMarkers, dateKey) ?: return

            userPreferencesRepository.markSpendingPlanAlerts(dateKey, alert.markersToRecord)
            sendNotification(alert.title, alert.message, plan.id)
        } catch (e: Exception) {
            Log.e(TAG, "Error evaluating spending plan alert", e)
        }
    }

    private suspend fun shouldEvaluate(transaction: TransactionEntity): Boolean {
        if (!userPreferencesRepository.spendingPlanNotificationsEnabled.first()) return false
        if (transaction.isDeleted || transaction.isSample) return false
        if (transaction.dateTime.toLocalDate() != LocalDate.now()) return false
        return transaction.transactionType == TransactionType.EXPENSE ||
            transaction.transactionType == TransactionType.CREDIT
    }

    private suspend fun findMatchingPlan(
        transaction: TransactionEntity,
        today: LocalDate
    ): BudgetEntity? {
        return budgetRepository.getAllBudgets().first()
            .asSequence()
            .filter { it.isActive && it.budgetType == BudgetType.SPENDING_PLAN }
            .filter {
                val start = it.startDate.toLocalDate()
                val end = it.endDate.toLocalDate()
                !today.isBefore(start) && !today.isAfter(end)
            }
            .sortedByDescending { it.updatedAt }
            .firstOrNull { plan ->
                budgetRepository.getTransactionsForBudget(plan).first().includes(transaction)
            }
    }

    private fun buildAlert(
        plan: BudgetEntity,
        snapshot: SpendingPlanSnapshot,
        currentMarkers: Set<String>,
        dateKey: String
    ): SpendingPlanAlert? {
        val progressPercent = snapshot.progressPercent()
        val reachedThresholds = DAILY_LIMIT_THRESHOLDS.filter { progressPercent >= it }
        val threshold = reachedThresholds.lastOrNull()
        val thresholdMarkers = reachedThresholds
            .map { marker(plan.id, dateKey, it.toString()) }
            .toSet()
        val thresholdMarker = threshold?.let { marker(plan.id, dateKey, it.toString()) }
        val lowAllowanceMarker = marker(plan.id, dateKey, LOW_ALLOWANCE_MARKER)
        val nextAllowance = snapshot.nextDailyAllowance()
        val allowanceDropped = nextAllowance != null &&
            nextAllowance < snapshot.allowance.multiply(LOW_ALLOWANCE_RATIO)
        val shouldSendThreshold = threshold != null && thresholdMarker !in currentMarkers
        val shouldSendLowAllowance = allowanceDropped && lowAllowanceMarker !in currentMarkers
        val lowNextAllowance = if (allowanceDropped) nextAllowance else null

        if (!shouldSendThreshold && !shouldSendLowAllowance) return null

        val title = when {
            threshold == 100 -> "Daily limit reached"
            threshold == 80 -> "Spending plan near daily limit"
            threshold == 50 -> "Spending plan halfway today"
            else -> "Daily allowance recalculated"
        }

        val limitText = "Spent ${
            CurrencyFormatter.formatCurrency(snapshot.spent, plan.currency)
        } of ${
            CurrencyFormatter.formatCurrency(snapshot.allowance, plan.currency)
        } today."
        val nextText = if (lowNextAllowance != null) {
            " Tomorrow drops to ${
                CurrencyFormatter.formatCurrency(lowNextAllowance, plan.currency)
            } per day."
        } else {
            ""
        }

        val markersToRecord = buildSet {
            addAll(thresholdMarkers)
            if (allowanceDropped) add(lowAllowanceMarker)
        }

        return SpendingPlanAlert(
            title = title,
            message = limitText + nextText,
            markersToRecord = markersToRecord
        )
    }

    private fun sendNotification(title: String, message: String, planId: Long) {
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            SmsBroadcastReceiver.CHANNEL_ID,
            SmsBroadcastReceiver.CHANNEL_NAME,
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Spending plan alerts"
        }
        notificationManager.createNotificationChannel(channel)

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            SPENDING_PLAN_ALERT_NOTIFICATION_ID,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, SmsBroadcastReceiver.CHANNEL_ID)
            .setSmallIcon(R.drawable.cashiro)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        notificationManager.notify(SPENDING_PLAN_ALERT_NOTIFICATION_ID + planId.toInt(), notification)
    }

    private fun marker(planId: Long, dateKey: String, marker: String): String {
        return "$planId:$dateKey:$marker"
    }

    private fun List<TransactionEntity>.includes(transaction: TransactionEntity): Boolean {
        return any {
            if (transaction.transactionHash.isNotBlank()) {
                it.transactionHash == transaction.transactionHash
            } else {
                it.dateTime == transaction.dateTime &&
                    it.amount.compareTo(transaction.amount) == 0 &&
                    it.merchantName == transaction.merchantName
            }
        }
    }

    private fun SpendingPlanSnapshot.progressPercent(): Int {
        if (allowance <= BigDecimal.ZERO) return if (spent > BigDecimal.ZERO) 100 else 0
        return spent
            .multiply(BigDecimal(100))
            .divide(allowance, 0, RoundingMode.DOWN)
            .toInt()
            .coerceAtMost(100)
    }

    private fun SpendingPlanSnapshot.nextDailyAllowance(): BigDecimal? {
        val nextDays = remainingDays - 1
        if (nextDays <= 0) return null
        return remainingAfterToday
            .coerceAtLeast(BigDecimal.ZERO)
            .divide(BigDecimal(nextDays), 2, RoundingMode.HALF_UP)
    }

    private data class SpendingPlanAlert(
        val title: String,
        val message: String,
        val markersToRecord: Set<String>
    )

    companion object {
        private const val TAG = "SpendingPlanAlertManager"
        private const val SPENDING_PLAN_ALERT_NOTIFICATION_ID = 2200
        private const val LOW_ALLOWANCE_MARKER = "LOW_ALLOWANCE"
        private val DAILY_LIMIT_THRESHOLDS = listOf(50, 80, 100)
        private val LOW_ALLOWANCE_RATIO = BigDecimal("0.75")
    }
}
