package com.ritesh.cashiro.data.preferences

enum class HomeWidget(val displayName: String, val defaultOrder: Int) {
    NETWORTH_SUMMARY("Net Worth", 0),
    REAL_AVAILABLE("Real Available", 1),
    SPENDING_PLAN("Spending Plan", 2),
    ACCOUNT_CAROUSEL("Accounts", 3),
    UPCOMING_SUBSCRIPTIONS("Upcoming Subscriptions", 4),
    RECENT_TRANSACTIONS("Recent Transactions", 5),
    BUDGET_CAROUSEL("Budgets", 6),
    TRANSACTION_HEATMAP("Activity Heatmap", 7);
    
    companion object {
        fun fromName(name: String): HomeWidget? {
            return entries.find { it.name == name }
        }
    }
}
