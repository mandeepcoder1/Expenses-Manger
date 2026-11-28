package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class BudgetSettings(
    @DocumentId val id: String = "budget",
    val userId: String = "",
    val monthlyBudgetCents: Long = 160_000L,
    val alertThresholdPercent: Long = 80L,
    val alertsEnabled: Boolean = true,
    val currencyCode: String = "USD",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BudgetCategory(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val iconKey: String = "shopping",
    val colorHex: String = "#10B981",
    val allocatedBudgetCents: Long = 0L,
    val sortOrder: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ExpenseItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val categoryId: String = "",
    val categoryName: String = "",
    val categoryIconKey: String = "shopping",
    val categoryColorHex: String = "#10B981",
    val amountCents: Long = 0L,
    val note: String = "",
    val expenseDateEpochDay: Long = 0L,
    val yearMonth: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class AlertSeverity {
    WARNING,
    EXCEEDED
}

data class BudgetAlert(
    val id: String,
    val title: String,
    val subtitle: String,
    val spentCents: Long,
    val limitCents: Long,
    val percentUsed: Int,
    val severity: AlertSeverity
)

data class DayExpenseGroup(
    val epochDay: Long,
    val label: String,
    val totalCents: Long,
    val items: List<ExpenseItem>
)

data class DailyBarPoint(
    val dayOfMonth: Int,
    val epochDay: Long,
    val totalCents: Long,
    val itemCount: Int
)

data class MonthlyTrendPoint(
    val yearMonth: String,
    val shortLabel: String,
    val totalCents: Long,
    val isSelected: Boolean
)

data class CategoryBreakdown(
    val categoryId: String,
    val name: String,
    val iconKey: String,
    val colorHex: String,
    val spentCents: Long,
    val allocatedCents: Long,
    val transactionCount: Int,
    val shareFraction: Float
) {
    val percentOfBudget: Int
        get() = if (allocatedCents > 0L) ((spentCents * 100L) / allocatedCents).toInt() else 0
}

enum class ReportPreset(val label: String) {
    TODAY("Today"),
    LAST_7_DAYS("Last 7 Days"),
    THIS_MONTH("This Month"),
    LAST_MONTH("Last Month"),
    CUSTOM("Custom")
}

data class ReportFilterState(
    val preset: ReportPreset = ReportPreset.THIS_MONTH,
    val startEpochDay: Long = 0L,
    val endEpochDay: Long = 0L,
    val selectedCategoryId: String? = null
)

data class ReportSummary(
    val totalSpentCents: Long = 0L,
    val overallRangeSpentCents: Long = 0L,
    val dailyAverageCents: Long = 0L,
    val daySpan: Int = 1,
    val transactionCount: Int = 0,
    val avgPerTransactionCents: Long = 0L,
    val shareOfRangePercent: Int = 100,
    val categoryBreakdowns: List<CategoryBreakdown> = emptyList(),
    val matchingExpenses: List<ExpenseItem> = emptyList()
)
