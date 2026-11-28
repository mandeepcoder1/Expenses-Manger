package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.ExpenseItem
import com.example.model.ReportPreset
import com.example.ui.components.CategoryBadgeIcon
import com.example.util.CategoryCatalog
import com.example.util.CurrencyFormatter
import com.example.util.DateUtils
import com.example.viewmodel.SpendFlowDashboardData

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportsScreen(
    data: SpendFlowDashboardData,
    onApplyPreset: (ReportPreset) -> Unit,
    onSetStartDate: (Long) -> Unit,
    onSetEndDate: (Long) -> Unit,
    onSelectCategoryFilter: (String?) -> Unit,
    onExpenseClick: (ExpenseItem) -> Unit
) {
    val context = LocalContext.current
    val currency = data.settings.currencyCode
    val filter = data.reportFilter
    val summary = data.reportSummary

    var pickingStartDate by remember { mutableStateOf(false) }
    var pickingEndDate by remember { mutableStateOf(false) }

    val selectedCategory = data.categories.firstOrNull { it.id == filter.selectedCategoryId }
    val dateRangeLabel = if (filter.startEpochDay == filter.endEpochDay) {
        DateUtils.formatMediumDate(filter.startEpochDay)
    } else {
        "${DateUtils.formatShortDate(filter.startEpochDay)} – ${DateUtils.formatMediumDate(filter.endEpochDay)}"
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 12.dp,
                bottom = 96.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "reports_header") {
                Column {
                    Text(
                        text = "Custom Date Reports",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Pick any date range & category (e.g., Petrol) for an instant report",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Date Range Presets + Custom Start/End Pickers
            item(key = "date_selector_card") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Date Range",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(ReportPreset.entries.filter { it != ReportPreset.CUSTOM }) { preset ->
                                FilterChip(
                                    selected = filter.preset == preset,
                                    onClick = { onApplyPreset(preset) },
                                    label = { Text(preset.label) }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            DateFieldCard(
                                label = "From",
                                dateText = DateUtils.formatMediumDate(filter.startEpochDay),
                                onClick = { pickingStartDate = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("report_start_date_button")
                            )
                            DateFieldCard(
                                label = "To",
                                dateText = DateUtils.formatMediumDate(filter.endEpochDay),
                                onClick = { pickingEndDate = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("report_end_date_button")
                            )
                        }
                    }
                }
            }

            // Category Filter Strip (All + Each Category with Icon)
            item(key = "category_filter_row") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Filter by Category",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item(key = "filter_all") {
                            FilterChip(
                                selected = filter.selectedCategoryId == null,
                                onClick = { onSelectCategoryFilter(null) },
                                label = { Text("All Categories") },
                                modifier = Modifier.testTag("report_filter_all")
                            )
                        }
                        items(data.categories, key = { it.id }) { cat ->
                            val accent = CategoryCatalog.parseColor(cat.colorHex)
                            FilterChip(
                                selected = filter.selectedCategoryId == cat.id,
                                onClick = {
                                    onSelectCategoryFilter(
                                        if (filter.selectedCategoryId == cat.id) null else cat.id
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = CategoryCatalog.iconFor(cat.iconKey),
                                        contentDescription = null,
                                        tint = accent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                label = { Text(cat.name) },
                                modifier = Modifier.testTag("report_filter_${cat.iconKey}")
                            )
                        }
                    }
                }
            }

            // Live Report Summary Card
            item(key = "report_summary_card") {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = selectedCategory?.name ?: "All Expenses Report",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = "$dateRangeLabel (${summary.daySpan} ${if (summary.daySpan == 1) "day" else "days"})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    val reportText = buildShareableReportText(
                                        title = selectedCategory?.name ?: "All Categories",
                                        dateRange = dateRangeLabel,
                                        summary = summary,
                                        currency = currency
                                    )
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_SUBJECT, "SpendFlow Expense Report")
                                        putExtra(Intent.EXTRA_TEXT, reportText)
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "Share Report"))
                                },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("share_report_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Share,
                                    contentDescription = "Share report",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Share", style = MaterialTheme.typography.labelLarge)
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Text(
                            text = CurrencyFormatter.format(summary.totalSpentCents, currency),
                            style = MaterialTheme.typography.displayMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ReportStatTile(
                                label = "Daily Avg",
                                value = CurrencyFormatter.formatCompact(summary.dailyAverageCents, currency),
                                modifier = Modifier.weight(1f)
                            )
                            ReportStatTile(
                                label = "Entries",
                                value = summary.transactionCount.toString(),
                                modifier = Modifier.weight(1f)
                            )
                            ReportStatTile(
                                label = if (selectedCategory != null) "Share" else "Avg / Entry",
                                value = if (selectedCategory != null) {
                                    "${summary.shareOfRangePercent}%"
                                } else {
                                    CurrencyFormatter.formatCompact(summary.avgPerTransactionCents, currency)
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Category Breakdown inside Date Range (when All Categories selected)
            if (filter.selectedCategoryId == null && summary.categoryBreakdowns.isNotEmpty()) {
                item(key = "report_cat_breakdown") {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Breakdown by Category",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            summary.categoryBreakdowns.forEach { cat ->
                                val accent = CategoryCatalog.parseColor(cat.colorHex)
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        CategoryBadgeIcon(
                                            iconKey = cat.iconKey,
                                            colorHex = cat.colorHex,
                                            size = 34.dp,
                                            iconSize = 17.dp,
                                            contentDescription = cat.name
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(
                                            text = cat.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            modifier = Modifier.weight(1f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${CurrencyFormatter.format(cat.spentCents, currency)} (${(cat.shareFraction * 100f).toInt()}%)",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { cat.shareFraction.coerceIn(0f, 1f) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(50)),
                                        color = accent,
                                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                        strokeCap = StrokeCap.Round
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Matching Expenses List
            item(key = "matching_expenses_header") {
                Text(
                    text = "Matching Transactions (${summary.matchingExpenses.size})",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            if (summary.matchingExpenses.isEmpty()) {
                item(key = "empty_report") {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "No matching expenses found",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Try widening your date range or selecting a different category.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                item(key = "matching_expenses_card") {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(vertical = 6.dp)) {
                            summary.matchingExpenses.forEachIndexed { idx, expense ->
                                if (idx > 0) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.18f)
                                    )
                                }
                                ExpenseRowItem(
                                    expense = expense,
                                    currency = currency,
                                    onClick = { onExpenseClick(expense) },
                                    showDate = true
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (pickingStartDate) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = DateUtils.epochDayToUtcMillis(filter.startEpochDay)
        )
        DatePickerDialog(
            onDismissRequest = { pickingStartDate = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let { onSetStartDate(DateUtils.utcMillisToEpochDay(it)) }
                        pickingStartDate = false
                    }
                ) { Text("Confirm") }
            },
            dismissButton = {
                TextButton(onClick = { pickingStartDate = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = state)
        }
    }

    if (pickingEndDate) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = DateUtils.epochDayToUtcMillis(filter.endEpochDay)
        )
        DatePickerDialog(
            onDismissRequest = { pickingEndDate = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let { onSetEndDate(DateUtils.utcMillisToEpochDay(it)) }
                        pickingEndDate = false
                    }
                ) { Text("Confirm") }
            },
            dismissButton = {
                TextButton(onClick = { pickingEndDate = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = state)
        }
    }
}

@Composable
private fun DateFieldCard(
    label: String,
    dateText: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.CalendarToday,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = dateText,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ReportStatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.85f),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun buildShareableReportText(
    title: String,
    dateRange: String,
    summary: com.example.model.ReportSummary,
    currency: String
): String = buildString {
    appendLine("SpendFlow Expense Report")
    appendLine("Category: $title")
    appendLine("Date Range: $dateRange (${summary.daySpan} days)")
    appendLine("Total Spent: ${CurrencyFormatter.format(summary.totalSpentCents, currency)}")
    appendLine("Daily Average: ${CurrencyFormatter.format(summary.dailyAverageCents, currency)}")
    appendLine("Transactions: ${summary.transactionCount}")
    if (summary.categoryBreakdowns.size > 1) {
        appendLine()
        appendLine("By Category:")
        summary.categoryBreakdowns.forEach { cat ->
            appendLine("- ${cat.name}: ${CurrencyFormatter.format(cat.spentCents, currency)} (${(cat.shareFraction * 100f).toInt()}%)")
        }
    }
}
