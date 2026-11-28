package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.components.CategoryBadgeIcon
import com.example.ui.components.CategoryDonutChart
import com.example.ui.components.DailyBreakdownBarChart
import com.example.ui.components.MonthlyTrendBarChart
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.StatusSafe
import com.example.ui.theme.StatusWarning
import com.example.util.CurrencyFormatter
import com.example.viewmodel.SpendFlowDashboardData

@Composable
fun InsightsScreen(
    data: SpendFlowDashboardData,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectMonth: (String) -> Unit
) {
    val currency = data.settings.currencyCode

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
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "insights_title") {
                Column {
                    Text(
                        text = "Visual Insights",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Monthly trends, daily average & all-days breakdown",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item(key = "insights_month") {
                MonthSelectorBar(
                    yearMonth = data.selectedYearMonth,
                    onPrevMonth = onPrevMonth,
                    onNextMonth = onNextMonth
                )
            }

            // 2x2 Daily Analysis KPI Grid
            item(key = "kpi_grid") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        InsightKpiCard(
                            icon = Icons.Rounded.ShowChart,
                            iconTint = MaterialTheme.colorScheme.primary,
                            label = "Daily Average",
                            value = CurrencyFormatter.format(data.dailyAverageCents, currency),
                            sublabel = "Across ${data.elapsedDaysInMonth} elapsed days",
                            modifier = Modifier.weight(1f)
                        )
                        InsightKpiCard(
                            icon = Icons.Rounded.CalendarMonth,
                            iconTint = StatusSafe,
                            label = "Spending Days",
                            value = "${data.activeSpendingDays} / ${data.totalDaysInMonth}",
                            sublabel = "${data.totalDaysInMonth - data.activeSpendingDays} zero-spend days",
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        InsightKpiCard(
                            icon = Icons.Rounded.LocalFireDepartment,
                            iconTint = StatusWarning,
                            label = "Highest Day",
                            value = CurrencyFormatter.format(data.peakDaySpentCents, currency),
                            sublabel = data.peakDayLabel,
                            modifier = Modifier.weight(1f)
                        )
                        InsightKpiCard(
                            icon = Icons.Rounded.Savings,
                            iconTint = if (data.monthlyRemainingCents >= 0L) StatusSafe else StatusDanger,
                            label = "Remaining Pace",
                            value = "${CurrencyFormatter.formatCompact(data.recommendedDailyCents, currency)}/day",
                            sublabel = if (data.monthlyRemainingCents >= 0L) "To stay on budget" else "Limit exceeded",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // 6-Month Spending Trend Chart
            item(key = "monthly_trend_card") {
                InsightSectionCard(
                    title = "6-Month Spending Trend",
                    subtitle = "Tap any month bar to inspect its spending"
                ) {
                    MonthlyTrendBarChart(
                        trends = data.monthlyTrends,
                        monthlyBudgetCents = data.monthlyBudgetCents,
                        currencyCode = currency,
                        onMonthClick = onSelectMonth
                    )
                }
            }

            // All-Days Daily Spending Breakdown Chart
            item(key = "daily_breakdown_card") {
                InsightSectionCard(
                    title = "Daily Spending Breakdown",
                    subtitle = "Every day this month compared to your daily average"
                ) {
                    DailyBreakdownBarChart(
                        dailyBars = data.dailyBars,
                        dailyAverageCents = data.dailyAverageCents,
                        currencyCode = currency
                    )
                }
            }

            // Category Share Donut Chart
            item(key = "category_donut_card") {
                InsightSectionCard(
                    title = "Category Share",
                    subtitle = "Where your monthly budget went"
                ) {
                    CategoryDonutChart(
                        breakdowns = data.categoryBreakdowns,
                        totalSpentCents = data.monthlySpentCents,
                        currencyCode = currency
                    )
                    val topActive = data.categoryBreakdowns
                        .filter { it.spentCents > 0L }
                        .sortedByDescending { it.spentCents }
                    if (topActive.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(16.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            topActive.forEach { cat ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CategoryBadgeIcon(
                                        iconKey = cat.iconKey,
                                        colorHex = cat.colorHex,
                                        size = 38.dp,
                                        iconSize = 18.dp,
                                        contentDescription = cat.name
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = cat.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "${cat.transactionCount} ${if (cat.transactionCount == 1) "expense" else "expenses"}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = CurrencyFormatter.format(cat.spentCents, currency),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "${(cat.shareFraction * 100f).toInt()}% of month",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InsightKpiCard(
    icon: ImageVector,
    iconTint: Color,
    label: String,
    value: String,
    sublabel: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = sublabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun InsightSectionCard(
    title: String,
    subtitle: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(16.dp))
            content()
        }
    }
}
