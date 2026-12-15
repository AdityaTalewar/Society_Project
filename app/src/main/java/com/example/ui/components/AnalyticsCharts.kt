package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.LedgerTransaction
import com.example.data.PaymentStatus
import com.example.data.Society
import com.example.data.SocietyCustomer
import com.example.data.TransactionType
import com.example.data.TxStatus
import com.example.ui.theme.EmeraldDeep
import com.example.ui.theme.RobotoMonoFontFamily
import com.example.ui.theme.SaffronGold
import com.example.ui.theme.StatusDue
import com.example.ui.theme.StatusOverdue
import com.example.ui.theme.StatusPaid
import com.example.ui.theme.StatusSubmitted

@Composable
fun CollectionAnalyticsCard(
    society: Society,
    customers: List<SocietyCustomer>,
    transactions: List<LedgerTransaction>,
    modifier: Modifier = Modifier
) {
    val paidCount = customers.count { it.parsedStatus == PaymentStatus.PAID }
    val submittedCount = customers.count { it.parsedStatus == PaymentStatus.SUBMITTED }
    val dueCount = customers.count { it.parsedStatus == PaymentStatus.DUE }
    val overdueCount = customers.count { it.parsedStatus == PaymentStatus.OVERDUE }
    val totalCustomers = customers.size.coerceAtLeast(1)

    val paidRatio by animateFloatAsState(
        targetValue = (paidCount.toFloat() / totalCustomers.toFloat()).coerceIn(0f, 1f),
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "paid_ring"
    )
    val collectionRatePercent = ((paidCount * 100f) / totalCustomers).toInt()

    val totalInflow = transactions
        .filter { it.parsedType == TransactionType.COLLECTION && it.parsedStatus == TxStatus.PAID }
        .sumOf { it.amount }
    val totalOutflow = transactions
        .filter { it.parsedType != TransactionType.COLLECTION && it.parsedStatus == TxStatus.PAID }
        .sumOf { it.amount }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = MaterialTheme.shapes.large,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), MaterialTheme.shapes.large)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Collection Analytics",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${customers.size} registered units • Live status breakdown",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Box(
                    modifier = Modifier.size(112.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val trackColor = MaterialTheme.colorScheme.surfaceVariant
                    Canvas(modifier = Modifier.fillMaxSize().padding(6.dp)) {
                        val strokeWidth = 13.dp.toPx()
                        drawArc(
                            color = trackColor,
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                        )
                        drawArc(
                            color = StatusPaid,
                            startAngle = -90f,
                            sweepAngle = 360f * paidRatio,
                            useCenter = false,
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "$collectionRatePercent%",
                            style = MaterialTheme.typography.titleLarge,
                            fontFamily = RobotoMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Collected",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LegendRow("Paid", paidCount, StatusPaid)
                    LegendRow("Submitted", submittedCount, StatusSubmitted)
                    LegendRow("Due", dueCount, StatusDue)
                    LegendRow("Overdue", overdueCount, StatusOverdue)
                }
            }

            // Cashflow bar chart comparing Inflow vs Outflow vs Monthly Target
            val maxAmount = maxOf(totalInflow, totalOutflow, society.monthlyTarget, 1.0).toFloat()
            val inflowFraction by animateFloatAsState(
                targetValue = (totalInflow.toFloat() / maxAmount).coerceIn(0.05f, 1f),
                animationSpec = spring(stiffness = Spring.StiffnessLow),
                label = "inflow_bar"
            )
            val outflowFraction by animateFloatAsState(
                targetValue = (totalOutflow.toFloat() / maxAmount).coerceIn(0.05f, 1f),
                animationSpec = spring(stiffness = Spring.StiffnessLow),
                label = "outflow_bar"
            )
            val targetFraction by animateFloatAsState(
                targetValue = (society.monthlyTarget.toFloat() / maxAmount).coerceIn(0.05f, 1f),
                animationSpec = spring(stiffness = Spring.StiffnessLow),
                label = "target_bar"
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Cashflow Comparison",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                val gridLineColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(104.dp)
                ) {
                    val barWidth = size.width / 6f
                    val maxBarHeight = size.height - 16.dp.toPx()

                    for (i in 0..2) {
                        val y = 8.dp.toPx() + (maxBarHeight * i / 2f)
                        drawLine(
                            color = gridLineColor,
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1.dp.toPx()
                        )
                    }

                    val bars = listOf(
                        Triple(0.16f, targetFraction, SaffronGold),
                        Triple(0.45f, inflowFraction, EmeraldDeep),
                        Triple(0.74f, outflowFraction, StatusOverdue)
                    )
                    for ((xRatio, frac, color) in bars) {
                        val h = maxBarHeight * frac
                        drawRoundRect(
                            color = color,
                            topLeft = Offset(size.width * xRatio, size.height - h),
                            size = Size(barWidth, h),
                            cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceAround
                ) {
                    BarCaption("Target", formatCurrency(society.currencySymbol, society.monthlyTarget), SaffronGold)
                    BarCaption("Inflow", formatCurrency(society.currencySymbol, totalInflow), EmeraldDeep)
                    BarCaption("Outflow", formatCurrency(society.currencySymbol, totalOutflow), StatusOverdue)
                }
            }
        }
    }
}

@Composable
private fun LegendRow(label: String, count: Int, color: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(color)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.labelLarge,
            fontFamily = RobotoMonoFontFamily,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun BarCaption(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(color)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            fontFamily = RobotoMonoFontFamily,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
