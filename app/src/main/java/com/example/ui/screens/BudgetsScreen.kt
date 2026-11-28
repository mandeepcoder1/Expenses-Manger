package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.BudgetCategory
import com.example.model.CategoryBreakdown
import com.example.ui.components.CategoryBadgeIcon
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.StatusSafe
import com.example.ui.theme.StatusWarning
import com.example.util.CategoryCatalog
import com.example.util.CurrencyFormatter
import com.example.viewmodel.SpendFlowDashboardData

@Composable
fun BudgetsScreen(
    data: SpendFlowDashboardData,
    hasNotificationPermission: Boolean,
    onRequestNotificationPermission: () -> Unit,
    onEditBudgetSettings: () -> Unit,
    onAddCategory: () -> Unit,
    onEditCategory: (BudgetCategory) -> Unit,
    onQuickAddExpense: (BudgetCategory) -> Unit
) {
    val currency = data.settings.currencyCode
    val threshold = data.settings.alertThresholdPercent.toInt()
    val breakdownMap = data.categoryBreakdowns.associateBy { it.categoryId }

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
            item(key = "budgets_title") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Budget Allocation",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Set monthly limits & alert thresholds per category",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    FilledTonalButton(
                        onClick = onAddCategory,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.testTag("add_category_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Add category",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Category")
                    }
                }
            }

            // Monthly Limit & Allocation Overview Card
            item(key = "monthly_limit_card") {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "Overall Monthly Budget",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = CurrencyFormatter.format(data.monthlyBudgetCents, currency, compactZeroCents = true),
                                    style = MaterialTheme.typography.headlineLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            OutlinedButton(
                                onClick = onEditBudgetSettings,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("edit_monthly_budget_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = "Edit budget settings",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Configure")
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Allocated to categories",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = CurrencyFormatter.format(data.totalAllocatedCents, currency, compactZeroCents = true),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (data.totalAllocatedCents > data.monthlyBudgetCents && data.monthlyBudgetCents > 0L) {
                                    StatusWarning
                                } else {
                                    MaterialTheme.colorScheme.primary
                                }
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        val allocRatio = if (data.monthlyBudgetCents > 0L) {
                            (data.totalAllocatedCents.toFloat() / data.monthlyBudgetCents.toFloat()).coerceIn(0f, 1f)
                        } else 0f
                        LinearProgressIndicator(
                            progress = { allocRatio },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(50)),
                            color = if (data.totalAllocatedCents > data.monthlyBudgetCents && data.monthlyBudgetCents > 0L) {
                                StatusWarning
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            strokeCap = StrokeCap.Round
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        // Alert Threshold Status Strip
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = if (data.settings.alertsEnabled) {
                                            Icons.Rounded.NotificationsActive
                                        } else {
                                            Icons.Rounded.NotificationsOff
                                        },
                                        contentDescription = null,
                                        tint = if (data.settings.alertsEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = if (data.settings.alertsEnabled) {
                                                "Alerts trigger at $threshold% & 100%"
                                            } else {
                                                "Limit notifications paused"
                                            },
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = if (hasNotificationPermission) {
                                                "Push alerts active for monthly & category limits"
                                            } else {
                                                "Allow notification permission for instant alerts"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                if (data.settings.alertsEnabled && !hasNotificationPermission) {
                                    Button(
                                        onClick = onRequestNotificationPermission,
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        modifier = Modifier.testTag("grant_notification_permission_button")
                                    ) {
                                        Text("Allow", style = MaterialTheme.typography.labelLarge)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Category Allocations Section Header
            item(key = "categories_header") {
                Text(
                    text = "Categories (${data.categories.size})",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            items(data.categories, key = { it.id }) { category ->
                val breakdown = breakdownMap[category.id]
                CategoryBudgetCard(
                    category = category,
                    breakdown = breakdown,
                    thresholdPercent = threshold,
                    currency = currency,
                    onEdit = { onEditCategory(category) },
                    onQuickAdd = { onQuickAddExpense(category) }
                )
            }
        }
    }
}

@Composable
private fun CategoryBudgetCard(
    category: BudgetCategory,
    breakdown: CategoryBreakdown?,
    thresholdPercent: Int,
    currency: String,
    onEdit: () -> Unit,
    onQuickAdd: () -> Unit
) {
    val spent = breakdown?.spentCents ?: 0L
    val limit = category.allocatedBudgetCents
    val pct = if (limit > 0L) ((spent * 100L) / limit).toInt() else 0
    val rawProgress = if (limit > 0L) (spent.toFloat() / limit.toFloat()).coerceIn(0f, 1f) else 0f
    val animProgress by animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 240f),
        label = "catBudgetProgress"
    )
    val barColor = when {
        limit == 0L -> CategoryCatalog.parseColor(category.colorHex)
        pct >= 100 -> StatusDanger
        pct >= thresholdPercent -> StatusWarning
        else -> StatusSafe
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(
            width = if (pct >= thresholdPercent && limit > 0L) 1.5.dp else 1.dp,
            color = if (pct >= thresholdPercent && limit > 0L) barColor.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onEdit)
            .testTag("budget_category_card_${category.iconKey}")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CategoryBadgeIcon(
                    iconKey = category.iconKey,
                    colorHex = category.colorHex,
                    size = 44.dp,
                    iconSize = 22.dp,
                    contentDescription = category.name
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = category.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (limit > 0L) {
                            "${CurrencyFormatter.format(spent, currency)} of ${CurrencyFormatter.format(limit, currency, compactZeroCents = true)}"
                        } else {
                            "${CurrencyFormatter.format(spent, currency)} spent · No limit set"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onQuickAdd,
                    modifier = Modifier.testTag("budget_quick_log_${category.iconKey}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Add expense to ${category.name}",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            if (limit > 0L) {
                Spacer(modifier = Modifier.height(12.dp))
                LinearProgressIndicator(
                    progress = { animProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(50)),
                    color = barColor,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    strokeCap = StrokeCap.Round
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val remaining = limit - spent
                    Text(
                        text = if (remaining >= 0L) {
                            "${CurrencyFormatter.format(remaining, currency)} remaining"
                        } else {
                            "Exceeded by ${CurrencyFormatter.format(-remaining, currency)}"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (remaining < 0L) StatusDanger else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "$pct%",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = barColor
                    )
                }
            }
        }
    }
}
