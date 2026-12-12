package com.meel.pos.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meel.pos.data.Analytics.Named

/** Vertical bars. [labels] has the same size as [values]; empty labels are not shown. */
@Composable
fun BarChart(
    values: List<Double>,
    labels: List<String>,
    modifier: Modifier = Modifier,
    barHeight: Dp = 150.dp,
) {
    val max = values.maxOrNull()?.takeIf { it > 0 } ?: 1.0
    Row(
        modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        values.forEachIndexed { i, v ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.fillMaxWidth().height(barHeight), contentAlignment = Alignment.BottomCenter) {
                    if (v > 0) {
                        val h = maxOf(3.dp, barHeight * (v / max).toFloat())
                        Box(
                            Modifier
                                .fillMaxWidth(0.7f)
                                .height(h)
                                .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                                .background(Gold),
                        )
                    } else {
                        Box(Modifier.fillMaxWidth(0.7f).height(2.dp).background(Iv2))
                    }
                }
                Text(
                    labels.getOrElse(i) { "" },
                    fontSize = 9.sp,
                    color = Mute,
                    maxLines = 1,
                    fontFamily = Tajawal,
                )
            }
        }
    }
}

/** Horizontal bars for rankings. */
@Composable
fun HorizontalBars(items: List<Named>, valueText: (Double) -> String, modifier: Modifier = Modifier) {
    val max = items.maxOfOrNull { it.value }?.takeIf { it > 0 } ?: 1.0
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items.forEach { item ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(item.name, fontSize = 13.sp, maxLines = 1, fontFamily = Tajawal, fontWeight = FontWeight.Bold)
                    Text(valueText(item.value), fontSize = 13.sp, fontFamily = Tajawal, color = Wood)
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Iv2),
                ) {
                    val frac = (item.value / max).toFloat().coerceIn(0f, 1f)
                    Box(
                        Modifier
                            .fillMaxWidth(frac)
                            .height(10.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(Gold),
                    )
                }
            }
        }
    }
}

private val slicePalette = listOf(
    Gold,
    Wood,
    Gold2,
    Mute,
    Ink,
    Color(0xFFA89378),
)

/** Donut chart with a legend. */
@Composable
fun Donut(items: List<Named>, modifier: Modifier = Modifier) {
    val total = items.sumOf { it.value }
    if (total <= 0) {
        Text("ما في مبيعات في هذه الفترة", color = Mute, fontFamily = Tajawal)
        return
    }
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        Canvas(Modifier.size(140.dp)) {
            val stroke = 26.dp.toPx()
            val inset = stroke / 2
            var start = -90f
            items.forEachIndexed { i, item ->
                val sweep = (item.value / total * 360).toFloat()
                drawArc(
                    color = slicePalette[i % slicePalette.size],
                    startAngle = start,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = Size(this.size.width - stroke, this.size.height - stroke),
                    style = Stroke(width = stroke),
                )
                start += sweep
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items.forEachIndexed { i, item ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(12.dp).clip(RoundedCornerShape(3.dp)).background(slicePalette[i % slicePalette.size]))
                    Text(
                        "${item.name}  ${Math.round(item.value / total * 100)}%",
                        fontSize = 13.sp,
                        fontFamily = Tajawal,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}
