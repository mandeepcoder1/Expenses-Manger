package com.example.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.SpendFlowRepository
import com.example.model.AlertSeverity
import com.example.model.BudgetAlert
import com.example.model.BudgetCategory
import com.example.model.BudgetSettings
import com.example.model.CategoryBreakdown
import com.example.model.DailyBarPoint
import com.example.model.DayExpenseGroup
import com.example.model.ExpenseItem
import com.example.model.MonthlyTrendPoint
import com.example.model.ReportFilterState
import com.example.model.ReportPreset
import com.example.model.ReportSummary
import com.example.model.UiState
import com.example.util.BudgetNotificationHelper
import com.example.util.CurrencyFormatter
import com.example.util.DateUtils
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max

data class SpendFlowDashboardData(
    val settings: BudgetSettings,
    val categories: List<BudgetCategory>,
    val allExpenses: List<ExpenseItem>,
    val selectedYearMonth: String,
    val monthlySpentCents: Long,
    val monthlyBudgetCents: Long,
    val monthlyRemainingCents: Long,
    val monthlyPercentUsed: Int,
    val todaySpentCents: Long,
    val dailyAverageCents: Long,
    val recommendedDailyCents: Long,
    val activeSpendingDays: Int,
    val elapsedDaysInMonth: Int,
    val totalDaysInMonth: Int,
    val peakDayLabel: String,
    val peakDaySpentCents: Long,
    val totalAllocatedCents: Long,
    val dayGroups: List<DayExpenseGroup>,
    val dailyBars: List<DailyBarPoint>,
    val monthlyTrends: List<MonthlyTrendPoint>,
    val categoryBreakdowns: List<CategoryBreakdown>,
    val activeAlerts: List<BudgetAlert>,
    val reportFilter: ReportFilterState,
    val reportSummary: ReportSummary
)

class SpendFlowViewModel(
    private val repository: SpendFlowRepository,
    private val currentUserId: String
) : ViewModel() {

    private val _selectedYearMonth = MutableStateFlow(DateUtils.currentYearMonth())
    private val _reportFilter = MutableStateFlow(
        ReportFilterState(
            preset = ReportPreset.THIS_MONTH,
            startEpochDay = DateUtils.firstEpochDayOfMonth(DateUtils.currentYearMonth()),
            endEpochDay = DateUtils.lastEpochDayOfMonth(DateUtils.currentYearMonth()),
            selectedCategoryId = null
        )
    )
    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    init {
        viewModelScope.launch {
            repository.ensureDefaultsInitialized(currentUserId)
        }
    }

    val uiState: StateFlow<UiState<SpendFlowDashboardData>> = combine(
        repository.observeBudgetSettings(currentUserId),
        repository.observeCategories(currentUserId),
        repository.observeExpenses(currentUserId),
        _selectedYearMonth,
        _reportFilter
    ) { settingsOrNull, categories, expenses, selectedMonth, reportFilter ->
        val settings = settingsOrNull ?: BudgetSettings(userId = currentUserId)
        buildDashboardData(settings, categories, expenses, selectedMonth, reportFilter)
    }
        .map<SpendFlowDashboardData, UiState<SpendFlowDashboardData>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing SpendFlow data", rootError)
            emit(UiState.Error(rootError.message ?: "Unable to sync your budget data."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    fun clearActionMessage() {
        _actionMessage.value = null
    }

    fun shiftMonth(delta: Int) {
        _selectedYearMonth.value = DateUtils.shiftYearMonth(_selectedYearMonth.value, delta)
    }

    fun selectMonth(yearMonth: String) {
        _selectedYearMonth.value = yearMonth
    }

    fun applyReportPreset(preset: ReportPreset) {
        val today = DateUtils.todayEpochDay()
        val currentMonth = DateUtils.currentYearMonth()
        val (start, end) = when (preset) {
            ReportPreset.TODAY -> today to today
            ReportPreset.LAST_7_DAYS -> (today - 6L) to today
            ReportPreset.THIS_MONTH -> DateUtils.firstEpochDayOfMonth(currentMonth) to DateUtils.lastEpochDayOfMonth(currentMonth)
            ReportPreset.LAST_MONTH -> {
                val prev = DateUtils.shiftYearMonth(currentMonth, -1)
                DateUtils.firstEpochDayOfMonth(prev) to DateUtils.lastEpochDayOfMonth(prev)
            }
            ReportPreset.CUSTOM -> _reportFilter.value.startEpochDay to _reportFilter.value.endEpochDay
        }
        _reportFilter.value = _reportFilter.value.copy(
            preset = preset,
            startEpochDay = start,
            endEpochDay = end
        )
    }

    fun setReportStartDate(epochDay: Long) {
        val currentEnd = _reportFilter.value.endEpochDay
        val adjustedEnd = if (epochDay > currentEnd) epochDay else currentEnd
        _reportFilter.value = _reportFilter.value.copy(
            preset = ReportPreset.CUSTOM,
            startEpochDay = epochDay,
            endEpochDay = adjustedEnd
        )
    }

    fun setReportEndDate(epochDay: Long) {
        val currentStart = _reportFilter.value.startEpochDay
        val adjustedStart = if (epochDay < currentStart) epochDay else currentStart
        _reportFilter.value = _reportFilter.value.copy(
            preset = ReportPreset.CUSTOM,
            startEpochDay = adjustedStart,
            endEpochDay = epochDay
        )
    }

    fun setReportCategoryFilter(categoryId: String?) {
        _reportFilter.value = _reportFilter.value.copy(selectedCategoryId = categoryId)
    }

    fun saveExpense(
        appContext: Context,
        existingExpense: ExpenseItem?,
        category: BudgetCategory,
        amountCents: Long,
        note: String,
        expenseDateEpochDay: Long
    ) {
        val snapshot = (uiState.value as? UiState.Success)?.data
        val targetYearMonth = DateUtils.yearMonthFromEpochDay(expenseDateEpochDay)

        viewModelScope.launch {
            val result = repository.saveExpense(
                userId = currentUserId,
                existingExpenseId = existingExpense?.id?.ifBlank { null },
                category = category,
                amountCents = amountCents,
                note = note,
                expenseDateEpochDay = expenseDateEpochDay
            )
            result.onSuccess {
                _actionMessage.value = if (existingExpense == null) {
                    "Added ${category.name} expense"
                } else {
                    "Updated expense"
                }
                if (snapshot != null) {
                    evaluateAndNotifyLimitCrossings(
                        context = appContext,
                        snapshot = snapshot,
                        existingExpense = existingExpense,
                        category = category,
                        newAmountCents = amountCents,
                        targetYearMonth = targetYearMonth
                    )
                }
            }.onFailure { err ->
                _actionMessage.value = err.message ?: "Failed to save expense"
            }
        }
    }

    fun deleteExpense(expenseId: String) {
        viewModelScope.launch {
            repository.deleteExpense(currentUserId, expenseId)
                .onSuccess { _actionMessage.value = "Expense deleted" }
                .onFailure { _actionMessage.value = it.message ?: "Failed to delete expense" }
        }
    }

    fun saveCategory(
        existingCategory: BudgetCategory?,
        name: String,
        iconKey: String,
        colorHex: String,
        allocatedBudgetCents: Long
    ) {
        val nextOrder = existingCategory?.sortOrder
            ?: (((uiState.value as? UiState.Success)?.data?.categories?.maxOfOrNull { it.sortOrder } ?: -1L) + 1L)
        viewModelScope.launch {
            repository.saveCategory(
                userId = currentUserId,
                existingCategoryId = existingCategory?.id?.ifBlank { null },
                name = name,
                iconKey = iconKey,
                colorHex = colorHex,
                allocatedBudgetCents = allocatedBudgetCents,
                sortOrder = nextOrder
            ).onSuccess {
                _actionMessage.value = if (existingCategory == null) "Category added" else "Category updated"
            }.onFailure {
                _actionMessage.value = it.message ?: "Failed to save category"
            }
        }
    }

    fun deleteCategory(categoryId: String) {
        viewModelScope.launch {
            repository.deleteCategory(currentUserId, categoryId)
                .onSuccess { _actionMessage.value = "Category removed" }
                .onFailure { _actionMessage.value = it.message ?: "Failed to delete category" }
        }
    }

    fun saveBudgetSettings(
        monthlyBudgetCents: Long,
        alertThresholdPercent: Long,
        alertsEnabled: Boolean,
        currencyCode: String
    ) {
        viewModelScope.launch {
            repository.saveBudgetSettings(
                userId = currentUserId,
                monthlyBudgetCents = monthlyBudgetCents,
                alertThresholdPercent = alertThresholdPercent,
                alertsEnabled = alertsEnabled,
                currencyCode = currencyCode
            ).onSuccess {
                _actionMessage.value = "Budget settings saved"
            }.onFailure {
                _actionMessage.value = it.message ?: "Failed to save budget settings"
            }
        }
    }

    private fun evaluateAndNotifyLimitCrossings(
        context: Context,
        snapshot: SpendFlowDashboardData,
        existingExpense: ExpenseItem?,
        category: BudgetCategory,
        newAmountCents: Long,
        targetYearMonth: String
    ) {
        val settings = snapshot.settings
        if (!settings.alertsEnabled) return
        val threshold = settings.alertThresholdPercent.toInt().coerceIn(50, 100)
        val currency = settings.currencyCode

        val monthExpenses = snapshot.allExpenses.filter { it.yearMonth == targetYearMonth }
        val prevMonthlyTotal = monthExpenses.sumOf { it.amountCents }
        val existingInMonth = if (existingExpense != null && existingExpense.yearMonth == targetYearMonth) {
            existingExpense.amountCents
        } else {
            0L
        }
        val newMonthlyTotal = prevMonthlyTotal - existingInMonth + newAmountCents

        // 1. Check category allocation limit
        if (category.allocatedBudgetCents > 0L) {
            val prevCatTotal = monthExpenses
                .filter { it.categoryId == category.id }
                .sumOf { it.amountCents }
            val existingInCat = if (
                existingExpense != null &&
                existingExpense.yearMonth == targetYearMonth &&
                existingExpense.categoryId == category.id
            ) existingExpense.amountCents else 0L
            val newCatTotal = prevCatTotal - existingInCat + newAmountCents

            val prevPct = ((prevCatTotal * 100L) / category.allocatedBudgetCents).toInt()
            val newPct = ((newCatTotal * 100L) / category.allocatedBudgetCents).toInt()

            when {
                newPct >= 100 && prevPct < 100 -> {
                    BudgetNotificationHelper.sendBudgetAlert(
                        context = context,
                        notificationId = abs(("cat_over_${category.id}_$targetYearMonth").hashCode()),
                        title = "${category.name} budget exceeded ($newPct%)",
                        body = "You've spent ${CurrencyFormatter.format(newCatTotal, currency)} of your ${CurrencyFormatter.format(category.allocatedBudgetCents, currency)} ${category.name} limit."
                    )
                }
                newPct >= threshold && prevPct < threshold -> {
                    BudgetNotificationHelper.sendBudgetAlert(
                        context = context,
                        notificationId = abs(("cat_warn_${category.id}_$targetYearMonth").hashCode()),
                        title = "Approaching ${category.name} limit ($newPct%)",
                        body = "${CurrencyFormatter.format(newCatTotal, currency)} spent out of ${CurrencyFormatter.format(category.allocatedBudgetCents, currency)} allocated for ${category.name}."
                    )
                }
            }
        }

        // 2. Check overall monthly budget limit
        if (settings.monthlyBudgetCents > 0L) {
            val prevMonthPct = ((prevMonthlyTotal * 100L) / settings.monthlyBudgetCents).toInt()
            val newMonthPct = ((newMonthlyTotal * 100L) / settings.monthlyBudgetCents).toInt()

            when {
                newMonthPct >= 100 && prevMonthPct < 100 -> {
                    BudgetNotificationHelper.sendBudgetAlert(
                        context = context,
                        notificationId = abs(("month_over_$targetYearMonth").hashCode()),
                        title = "Monthly budget exceeded ($newMonthPct%)",
                        body = "Monthly spending reached ${CurrencyFormatter.format(newMonthlyTotal, currency)} against your ${CurrencyFormatter.format(settings.monthlyBudgetCents, currency)} limit."
                    )
                }
                newMonthPct >= threshold && prevMonthPct < threshold -> {
                    BudgetNotificationHelper.sendBudgetAlert(
                        context = context,
                        notificationId = abs(("month_warn_$targetYearMonth").hashCode()),
                        title = "Close to monthly budget limit ($newMonthPct%)",
                        body = "You've used ${CurrencyFormatter.format(newMonthlyTotal, currency)} of your ${CurrencyFormatter.format(settings.monthlyBudgetCents, currency)} monthly budget."
                    )
                }
            }
        }
    }

    private fun buildDashboardData(
        settings: BudgetSettings,
        categories: List<BudgetCategory>,
        allExpenses: List<ExpenseItem>,
        selectedYearMonth: String,
        reportFilter: ReportFilterState
    ): SpendFlowDashboardData {
        val monthExpenses = allExpenses
            .filter { it.yearMonth == selectedYearMonth }
            .sortedWith(
                compareByDescending<ExpenseItem> { it.expenseDateEpochDay }
                    .thenByDescending { it.createdAt ?: Timestamp(0, 0) }
            )

        val monthlySpentCents = monthExpenses.sumOf { it.amountCents }
        val monthlyBudgetCents = settings.monthlyBudgetCents
        val monthlyRemainingCents = monthlyBudgetCents - monthlySpentCents
        val monthlyPercentUsed = if (monthlyBudgetCents > 0L) {
            ((monthlySpentCents * 100L) / monthlyBudgetCents).toInt()
        } else 0

        val todayEpochDay = DateUtils.todayEpochDay()
        val todaySpentCents = allExpenses
            .filter { it.expenseDateEpochDay == todayEpochDay }
            .sumOf { it.amountCents }

        val elapsedDays = DateUtils.elapsedDaysInMonth(selectedYearMonth)
        val totalDaysInMonth = DateUtils.daysInMonth(selectedYearMonth)
        val remainingDays = DateUtils.remainingDaysInMonth(selectedYearMonth)
        val dailyAverageCents = if (elapsedDays > 0) monthlySpentCents / elapsedDays else 0L
        val recommendedDailyCents = if (remainingDays > 0 && monthlyRemainingCents > 0L) {
            monthlyRemainingCents / remainingDays
        } else 0L

        // Group expenses by day (all days with expenses)
        val groupedByDay = monthExpenses.groupBy { it.expenseDateEpochDay }
        val dayGroups = groupedByDay.entries
            .sortedByDescending { it.key }
            .map { (epochDay, items) ->
                DayExpenseGroup(
                    epochDay = epochDay,
                    label = DateUtils.formatDayHeader(epochDay),
                    totalCents = items.sumOf { it.amountCents },
                    items = items
                )
            }

        // Daily bar points for every single day of the selected month (1..totalDaysInMonth)
        val firstDayOfMonth = DateUtils.firstEpochDayOfMonth(selectedYearMonth)
        val dailyBars = (1..totalDaysInMonth).map { dayNum ->
            val epochDay = firstDayOfMonth + (dayNum - 1)
            val items = groupedByDay[epochDay].orEmpty()
            DailyBarPoint(
                dayOfMonth = dayNum,
                epochDay = epochDay,
                totalCents = items.sumOf { it.amountCents },
                itemCount = items.size
            )
        }

        val activeSpendingDays = dailyBars.count { it.totalCents > 0L }
        val peakDay = dailyBars.maxByOrNull { it.totalCents }
        val peakDaySpentCents = peakDay?.totalCents ?: 0L
        val peakDayLabel = if (peakDay != null && peakDay.totalCents > 0L) {
            DateUtils.formatShortDate(peakDay.epochDay)
        } else "—"

        // 6-Month trend points ending at selectedYearMonth
        val trendMonths = DateUtils.lastNYearMonths(selectedYearMonth, 6)
        val spendByMonth = allExpenses.groupBy { it.yearMonth }
            .mapValues { (_, list) -> list.sumOf { it.amountCents } }
        val monthlyTrends = trendMonths.map { ym ->
            MonthlyTrendPoint(
                yearMonth = ym,
                shortLabel = DateUtils.formatMonthShort(ym),
                totalCents = spendByMonth[ym] ?: 0L,
                isSelected = ym == selectedYearMonth
            )
        }

        // Category breakdowns for selected month (preserving user categories + any deleted category expenses)
        val categoryMap = categories.associateBy { it.id }
        val spendByCat = monthExpenses.groupBy { it.categoryId }
        val breakdownList = mutableListOf<CategoryBreakdown>()

        categories.forEach { cat ->
            val items = spendByCat[cat.id].orEmpty()
            val spent = items.sumOf { it.amountCents }
            breakdownList.add(
                CategoryBreakdown(
                    categoryId = cat.id,
                    name = cat.name,
                    iconKey = cat.iconKey,
                    colorHex = cat.colorHex,
                    spentCents = spent,
                    allocatedCents = cat.allocatedBudgetCents,
                    transactionCount = items.size,
                    shareFraction = if (monthlySpentCents > 0L) spent.toFloat() / monthlySpentCents.toFloat() else 0f
                )
            )
        }
        // Include expenses whose category was later removed
        spendByCat.forEach { (catId, items) ->
            if (!categoryMap.containsKey(catId) && items.isNotEmpty()) {
                val sample = items.first()
                val spent = items.sumOf { it.amountCents }
                breakdownList.add(
                    CategoryBreakdown(
                        categoryId = catId,
                        name = sample.categoryName,
                        iconKey = sample.categoryIconKey,
                        colorHex = sample.categoryColorHex,
                        spentCents = spent,
                        allocatedCents = 0L,
                        transactionCount = items.size,
                        shareFraction = if (monthlySpentCents > 0L) spent.toFloat() / monthlySpentCents.toFloat() else 0f
                    )
                )
            }
        }

        val totalAllocatedCents = categories.sumOf { it.allocatedBudgetCents }

        // Active budget alerts for selected month
        val threshold = settings.alertThresholdPercent.toInt().coerceIn(50, 100)
        val alerts = mutableListOf<BudgetAlert>()
        if (monthlyBudgetCents > 0L && monthlyPercentUsed >= threshold) {
            val exceeded = monthlyPercentUsed >= 100
            alerts.add(
                BudgetAlert(
                    id = "monthly_$selectedYearMonth",
                    title = if (exceeded) "Monthly budget exceeded" else "Approaching monthly budget",
                    subtitle = "${CurrencyFormatter.format(monthlySpentCents, settings.currencyCode)} of ${CurrencyFormatter.format(monthlyBudgetCents, settings.currencyCode)} ($monthlyPercentUsed%)",
                    spentCents = monthlySpentCents,
                    limitCents = monthlyBudgetCents,
                    percentUsed = monthlyPercentUsed,
                    severity = if (exceeded) AlertSeverity.EXCEEDED else AlertSeverity.WARNING
                )
            )
        }
        breakdownList.forEach { cat ->
            if (cat.allocatedCents > 0L && cat.percentOfBudget >= threshold) {
                val exceeded = cat.percentOfBudget >= 100
                alerts.add(
                    BudgetAlert(
                        id = "cat_${cat.categoryId}_$selectedYearMonth",
                        title = if (exceeded) "${cat.name} limit exceeded" else "${cat.name} near limit",
                        subtitle = "${CurrencyFormatter.format(cat.spentCents, settings.currencyCode)} of ${CurrencyFormatter.format(cat.allocatedCents, settings.currencyCode)} (${cat.percentOfBudget}%)",
                        spentCents = cat.spentCents,
                        limitCents = cat.allocatedCents,
                        percentUsed = cat.percentOfBudget,
                        severity = if (exceeded) AlertSeverity.EXCEEDED else AlertSeverity.WARNING
                    )
                )
            }
        }

        // Custom Date-Range Report summary
        val rangeExpensesAll = allExpenses
            .filter { it.expenseDateEpochDay in reportFilter.startEpochDay..reportFilter.endEpochDay }
            .sortedWith(
                compareByDescending<ExpenseItem> { it.expenseDateEpochDay }
                    .thenByDescending { it.createdAt ?: Timestamp(0, 0) }
            )
        val overallRangeSpent = rangeExpensesAll.sumOf { it.amountCents }
        val filteredExpenses = if (reportFilter.selectedCategoryId != null) {
            rangeExpensesAll.filter { it.categoryId == reportFilter.selectedCategoryId }
        } else {
            rangeExpensesAll
        }
        val filteredTotal = filteredExpenses.sumOf { it.amountCents }
        val daySpan = max(1, (reportFilter.endEpochDay - reportFilter.startEpochDay + 1L).toInt())
        val rangeDailyAvg = filteredTotal / daySpan
        val avgPerTx = if (filteredExpenses.isNotEmpty()) filteredTotal / filteredExpenses.size else 0L
        val shareOfRangePercent = if (overallRangeSpent > 0L) {
            ((filteredTotal * 100L) / overallRangeSpent).toInt()
        } else 0

        val reportBreakdowns = filteredExpenses.groupBy { it.categoryId }.map { (catId, items) ->
            val cat = categoryMap[catId]
            val sample = items.first()
            val spent = items.sumOf { it.amountCents }
            CategoryBreakdown(
                categoryId = catId,
                name = cat?.name ?: sample.categoryName,
                iconKey = cat?.iconKey ?: sample.categoryIconKey,
                colorHex = cat?.colorHex ?: sample.categoryColorHex,
                spentCents = spent,
                allocatedCents = cat?.allocatedBudgetCents ?: 0L,
                transactionCount = items.size,
                shareFraction = if (filteredTotal > 0L) spent.toFloat() / filteredTotal.toFloat() else 0f
            )
        }.sortedByDescending { it.spentCents }

        val reportSummary = ReportSummary(
            totalSpentCents = filteredTotal,
            overallRangeSpentCents = overallRangeSpent,
            dailyAverageCents = rangeDailyAvg,
            daySpan = daySpan,
            transactionCount = filteredExpenses.size,
            avgPerTransactionCents = avgPerTx,
            shareOfRangePercent = shareOfRangePercent,
            categoryBreakdowns = reportBreakdowns,
            matchingExpenses = filteredExpenses
        )

        return SpendFlowDashboardData(
            settings = settings,
            categories = categories,
            allExpenses = allExpenses,
            selectedYearMonth = selectedYearMonth,
            monthlySpentCents = monthlySpentCents,
            monthlyBudgetCents = monthlyBudgetCents,
            monthlyRemainingCents = monthlyRemainingCents,
            monthlyPercentUsed = monthlyPercentUsed,
            todaySpentCents = todaySpentCents,
            dailyAverageCents = dailyAverageCents,
            recommendedDailyCents = recommendedDailyCents,
            activeSpendingDays = activeSpendingDays,
            elapsedDaysInMonth = elapsedDays,
            totalDaysInMonth = totalDaysInMonth,
            peakDayLabel = peakDayLabel,
            peakDaySpentCents = peakDaySpentCents,
            totalAllocatedCents = totalAllocatedCents,
            dayGroups = dayGroups,
            dailyBars = dailyBars,
            monthlyTrends = monthlyTrends,
            categoryBreakdowns = breakdownList,
            activeAlerts = alerts,
            reportFilter = reportFilter,
            reportSummary = reportSummary
        )
    }

    private companion object {
        const val TAG = "SpendFlowVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
