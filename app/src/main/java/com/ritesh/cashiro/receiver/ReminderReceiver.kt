package com.ritesh.cashiro.receiver

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import com.ritesh.cashiro.MainActivity
import com.ritesh.cashiro.R
import com.ritesh.cashiro.data.database.entity.BudgetType
import com.ritesh.cashiro.data.manager.NotificationScheduler
import com.ritesh.cashiro.data.preferences.UserPreferencesRepository
import com.ritesh.cashiro.data.repository.BudgetRepository
import com.ritesh.cashiro.data.repository.SpendingPlanCalculator
import com.ritesh.cashiro.data.repository.SpendingPlanRepository
import com.ritesh.cashiro.data.repository.SpendingPlanStatus
import com.ritesh.cashiro.utils.CurrencyFormatter
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.LocalDate

/**
 * Receiver that handles the alarm for daily reminders.
 */
class ReminderReceiver : BroadcastReceiver() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface ReminderReceiverEntryPoint {
        fun userPreferencesRepository(): UserPreferencesRepository
        fun budgetRepository(): BudgetRepository
        fun spendingPlanRepository(): SpendingPlanRepository
        fun notificationScheduler(): NotificationScheduler
    }

    private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onReceive(context: Context, intent: Intent) {
        Log.d(TAG, "Reminder alarm received")

        val entryPoint = EntryPointAccessors.fromApplication(
            context.applicationContext,
            ReminderReceiverEntryPoint::class.java
        )
        val repository = entryPoint.userPreferencesRepository()
        val budgetRepository = entryPoint.budgetRepository()
        val spendingPlanRepository = entryPoint.spendingPlanRepository()
        val notificationScheduler = entryPoint.notificationScheduler()

        receiverScope.launch {
            try {
                val scanEnabled = repository.scanNewTransactionsEnabled.first()
                val upcomingEnabled = repository.upcomingNotificationsEnabled.first()
                val spendingPlanEnabled = repository.spendingPlanNotificationsEnabled.first()

                val sentSpendingPlan = if (spendingPlanEnabled) {
                    sendSpendingPlanNotification(
                        context = context,
                        budgetRepository = budgetRepository,
                        spendingPlanRepository = spendingPlanRepository
                    )
                } else {
                    false
                }

                if (!sentSpendingPlan && (scanEnabled || upcomingEnabled)) {
                    sendReminderNotification(context)
                } else if (!sentSpendingPlan) {
                    Log.d(TAG, "Notifications are disabled, skipping")
                }
                notificationScheduler.scheduleDailyReminder()
            } catch (e: Exception) {
                Log.e(TAG, "Error processing reminder alarm", e)
            }
        }
    }

    private fun sendReminderNotification(context: Context) {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val channel = NotificationChannel(
            SmsBroadcastReceiver.CHANNEL_ID,
            SmsBroadcastReceiver.CHANNEL_NAME,
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Daily reminders to check transactions"
        }
        notificationManager.createNotificationChannel(channel)

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, SmsBroadcastReceiver.CHANNEL_ID)
            .setSmallIcon(R.drawable.cashiro)
            .setContentTitle("Daily Transaction Update")
            .setContentText("Don't forget to check your latest transactions and upcoming payments!")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        notificationManager.notify(NOTIFICATION_ID, notification)
        Log.d(TAG, "Daily reminder notification sent via AlarmManager")
    }

    private suspend fun sendSpendingPlanNotification(
        context: Context,
        budgetRepository: BudgetRepository,
        spendingPlanRepository: SpendingPlanRepository
    ): Boolean {
        val today = LocalDate.now()
        val plan = budgetRepository.getAllBudgets().first()
            .filter { it.isActive && it.budgetType == BudgetType.SPENDING_PLAN }
            .filter {
                val start = it.startDate.toLocalDate()
                val end = it.endDate.toLocalDate()
                !today.isBefore(start) && !today.isAfter(end)
            }
            .maxByOrNull { it.updatedAt }
            ?: return false

        val transactions = budgetRepository.getTransactionsForBudget(plan).first()
        val snapshot = SpendingPlanCalculator.snapshot(plan, transactions, today)
        spendingPlanRepository.closeDay(plan, transactions, today)

        val title = when (snapshot.status) {
            SpendingPlanStatus.OVER -> "Spending plan over today"
            SpendingPlanStatus.ON_TRACK -> "Spending plan near daily limit"
            SpendingPlanStatus.AHEAD -> "Daily spending plan closed"
        }
        val deltaLabel = if (snapshot.delta >= BigDecimal.ZERO) "Saved" else "Over"
        val text = "Spent ${
            CurrencyFormatter.formatCurrency(snapshot.spent, plan.currency)
        } of ${
            CurrencyFormatter.formatCurrency(snapshot.allowance, plan.currency)
        }. $deltaLabel ${
            CurrencyFormatter.formatCurrency(snapshot.delta.abs(), plan.currency)
        }."

        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            SmsBroadcastReceiver.CHANNEL_ID,
            SmsBroadcastReceiver.CHANNEL_NAME,
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Daily spending plan status"
        }
        notificationManager.createNotificationChannel(channel)

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            SPENDING_PLAN_NOTIFICATION_ID,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, SmsBroadcastReceiver.CHANNEL_ID)
            .setSmallIcon(R.drawable.cashiro)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        notificationManager.notify(SPENDING_PLAN_NOTIFICATION_ID, notification)
        Log.d(TAG, "Spending plan notification sent")
        return true
    }

    companion object {
        private const val TAG = "ReminderReceiver"
        private const val NOTIFICATION_ID = 100
        private const val SPENDING_PLAN_NOTIFICATION_ID = 101
    }
}
