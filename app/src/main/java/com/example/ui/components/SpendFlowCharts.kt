package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.CategoryBreakdown
import com.example.model.DailyBarPoint
import com.example.model.MonthlyTrendPoint
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.StatusSafe
import com.example.ui.theme.StatusWarning
import com.example.util.CategoryCatalog
import com.example.util.CurrencyFormatter
import com.example.util.DateUtils
import kotlin.math.max

@Composable
fun CategoryBadgeIcon(
    iconKey: String,
    colorHex: String,
    size: Dp = 44.dp,
    iconSize: Dp = 22.dp,
    contentDescription: String? = null
) {
    val accent = remember(colorHex) { CategoryCatalog.parseColor(colorHex) }
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(14.dp))
            .background(accent.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = CategoryCatalog.iconFor(iconKey),
            contentDescription = contentDescription,
            tint = accent,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
fun MonthlyTrendBarChart(
    trends: List<MonthlyTrendPoint>,
    monthlyBudgetCents: Long,
    currencyCode: String,
    onMonthClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (trends.isEmpty()) return

    val selectedPoint = trends.firstOrNull { it.isSelected } ?: trends.last()
    val maxData = trends.maxOfOrNull { it.totalCents } ?: 0L
    val chartMax = max(max(maxData, monthlyBudgetCents), 100L)

    val primaryColor = MaterialTheme.colorScheme.primary
    val inactiveColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
    val budgetLineColor = StatusWarning
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)

    Column(modifier = modifier.fillMaxWidth()) {
        // Active Month Inspection Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = DateUtils.formatMonthFull(selectedPoint.yearMonth),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = CurrencyFormatter.format(selectedPoint.totalCents, currencyCode),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold
                )
            }
            if (monthlyBudgetCents > 0L) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = StatusWarning.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = "Limit ${CurrencyFormatter.formatCompact(monthlyBudgetCents, currencyCode)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = StatusWarning,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Interactive Canvas Bars
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(168.dp)
                .pointerInput(trends) {
                    detectTapGestures { offset ->
                        val slotWidth = size.width / trends.size.toFloat()
                        val idx = (offset.x / slotWidth).toInt().coerceIn(0, trends.lastIndex)
                        onMonthClick(trends[idx].yearMonth)
                    }
                }
        ) {
            val w = size.width
            val h = size.height
            val slotW = w / trends.size.toFloat()
            val barW = (slotW * 0.48f).coerceAtMost(42.dp.toPx())
            val topPad = 12.dp.toPx()
            val usableH = (h - topPad).coerceAtLeast(1f)

            // Subtle baseline & mid gridline
            drawLine(
                color = gridColor,
                start = Offset(0f, h),
                end = Offset(w, h),
                strokeWidth = 1.dp.toPx()
            )
            drawLine(
                color = gridColor,
                start = Offset(0f, topPad + usableH * 0.5f),
                end = Offset(w, topPad + usableH * 0.5f),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
            )

            // Bars
            trends.forEachIndexed { idx, point ->
                val frac = (point.totalCents.toFloat() / chartMax.toFloat()).coerceIn(0f, 1f)
                val barH = if (point.totalCents > 0L) max(6.dp.toPx(), usableH * frac) else 3.dp.toPx()
                val left = idx * slotW + (slotW - barW) / 2f
                val top = h - barH

                val isOverBudget = monthlyBudgetCents > 0L && point.totalCents > monthlyBudgetCents
                val barColor = when {
                    point.isSelected && isOverBudget -> StatusDanger
                    point.isSelected -> primaryColor
                    isOverBudget -> StatusDanger.copy(alpha = 0.45f)
                    else -> inactiveColor
                }

                drawRoundRect(
                    color = barColor,
                    topLeft = Offset(left, top),
                    size = Size(barW, barH),
                    cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                )
            }

            // Monthly budget limit dashed line
            if (monthlyBudgetCents > 0L) {
                val limitFrac = (monthlyBudgetCents.toFloat() / chartMax.toFloat()).coerceIn(0f, 1f)
                val limitY = h - (usableH * limitFrac)
                drawLine(
                    color = budgetLineColor,
                    start = Offset(0f, limitY),
                    end = Offset(w, limitY),
                    strokeWidth = 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Month labels row (tappable too)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            trends.forEach { point ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onMonthClick(point.yearMonth) }
                        .padding(vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = point.shortLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (point.isSelected) FontWeight.Bold else FontWeight.Normal,
                        color = if (point.isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun DailyBreakdownBarChart(
    dailyBars: List<DailyBarPoint>,
    dailyAverageCents: Long,
    currencyCode: String,
    modifier: Modifier = Modifier
) {
    if (dailyBars.isEmpty()) return

    var inspectedDay by remember(dailyBars) {
        val peak = dailyBars.maxByOrNull { it.totalCents }
        mutableStateOf(if (peak != null && peak.totalCents > 0L) peak else dailyBars.first())
    }

    val maxVal = max(dailyBars.maxOfOrNull { it.totalCents } ?: 0L, dailyAverageCents).coerceAtLeast(100L)
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val avgLineColor = StatusSafe
    val mutedTrack = MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)

    Column(modifier = modifier.fillMaxWidth()) {
        // Inspected day summary pill
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = DateUtils.formatMediumDate(inspectedDay.epochDay),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = CurrencyFormatter.format(inspectedDay.totalCents, currencyCode),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${inspectedDay.itemCount} ${if (inspectedDay.itemCount == 1) "item" else "items"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 2.dp)
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(50),
                color = StatusSafe.copy(alpha = 0.14f)
            ) {
                Text(
                    text = "Avg ${CurrencyFormatter.formatCompact(dailyAverageCents, currencyCode)}/day",
                    style = MaterialTheme.typography.labelMedium,
                    color = StatusSafe,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(152.dp)
                .pointerInput(dailyBars) {
                    detectTapGestures { offset ->
                        val slot = size.width / dailyBars.size.toFloat()
                        val idx = (offset.x / slot).toInt().coerceIn(0, dailyBars.lastIndex)
                        inspectedDay = dailyBars[idx]
                    }
                }
        ) {
            val w = size.width
            val h = size.height
            val slotW = w / dailyBars.size.toFloat()
            val barW = (slotW * 0.65f).coerceAtLeast(3.dp.toPx())
            val topPad = 8.dp.toPx()
            val usableH = (h - topPad).coerceAtLeast(1f)

            drawLine(
                color = mutedTrack,
                start = Offset(0f, h),
                end = Offset(w, h),
                strokeWidth = 1.dp.toPx()
            )

            dailyBars.forEachIndexed { idx, point ->
                val frac = (point.totalCents.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
                val barH = if (point.totalCents > 0L) max(5.dp.toPx(), usableH * frac) else 2.dp.toPx()
                val left = idx * slotW + (slotW - barW) / 2f
                val top = h - barH

                val isInspected = point.epochDay == inspectedDay.epochDay
                val isAboveAvg = dailyAverageCents > 0L && point.totalCents > dailyAverageCents * 1.35f
                val color = when {
                    isInspected -> primaryColor
                    point.totalCents == 0L -> mutedTrack
                    isAboveAvg -> StatusWarning.copy(alpha = 0.85f)
                    else -> secondaryColor.copy(alpha = 0.55f)
                }

                drawRoundRect(
                    color = color,
                    topLeft = Offset(left, top),
                    size = Size(barW, barH),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
            }

            if (dailyAverageCents > 0L) {
                val avgFrac = (dailyAverageCents.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
                val avgY = h - (usableH * avgFrac)
                drawLine(
                    color = avgLineColor,
                    start = Offset(0f, avgY),
                    end = Offset(w, avgY),
                    strokeWidth = 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f))
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Day axis landmarks (1, 10, 20, last day)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Day 1", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Day 10", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Day 20", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Day ${dailyBars.size}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun CategoryDonutChart(
    breakdowns: List<CategoryBreakdown>,
    totalSpentCents: Long,
    currencyCode: String,
    modifier: Modifier = Modifier
) {
    val activeSlices = remember(breakdowns) {
        breakdowns.filter { it.spentCents > 0L }.sortedByDescending { it.spentCents }
    }
    val sweepAnim by animateFloatAsState(
        targetValue = 1f,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 260f),
        label = "donutSweep"
    )
    val trackColor = MaterialTheme.colorScheme.surfaceVariant

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Box(
            modifier = Modifier.size(144.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokePx = 18.dp.toPx()
                val inset = strokePx / 2f
                val arcSize = Size(size.width - strokePx, size.height - strokePx)

                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokePx)
                )

                if (activeSlices.isNotEmpty()) {
                    var startAngle = -90f
                    activeSlices.forEach { slice ->
                        val rawSweep = (slice.shareFraction * 360f) * sweepAnim
                        val gap = if (activeSlices.size > 1) 3f else 0f
                        val sweep = (rawSweep - gap).coerceAtLeast(1.5f)
                        drawArc(
                            color = CategoryCatalog.parseColor(slice.colorHex),
                            startAngle = startAngle,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arcSize,
                            style = Stroke(width = strokePx, cap = StrokeCap.Butt)
                        )
                        startAngle += rawSweep
                    }
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "Total",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = CurrencyFormatter.formatCompact(totalSpentCents, currencyCode),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (activeSlices.isEmpty()) {
                Text(
                    text = "No expenses logged this month yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                activeSlices.take(5).forEach { slice ->
                    val pct = (slice.shareFraction * 100f).toInt()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(CategoryCatalog.parseColor(slice.colorHex))
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = slice.name,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "$pct%",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}
