package com.meel.pos.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meel.pos.AppState
import com.meel.pos.data.Analytics
import com.meel.pos.data.Reports
import com.meel.pos.print.Receipt
import kotlin.math.ceil
import kotlin.math.max

@Composable
fun DashboardScreen(vm: AppState) {
    var period by rememberSaveable { mutableStateOf(Analytics.Period.WEEK) }
    val currency = vm.menu?.currency.orEmpty()
    val sales = Analytics.inPeriod(vm.sales, period)
    val total = sales.sumOf { it.total }
    val count = sales.size
    val average = if (count > 0) total / count else 0.0
    val discounts = sales.sumOf { it.discount }

    val trend = Analytics.trend(vm.sales, period)
    val step = max(1, ceil(trend.size / 8.0).toInt())

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Analytics.Period.values().forEach { p ->
                NeuChip(p.label, selected = period == p, onClick = { period = p })
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            KpiTile("المجموع", Receipt.formatMoney(total, currency), Modifier.weight(1f))
            KpiTile("الفواتير", count.toString(), Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            KpiTile("متوسط الفاتورة", Receipt.formatMoney(average, currency), Modifier.weight(1f))
            KpiTile("الخصومات", Receipt.formatMoney(discounts, currency), Modifier.weight(1f))
        }

        NeuCard {
            Text("المبيعات حسب الوقت", fontFamily = ElMessiri, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            if (trend.isEmpty() || trend.all { it.total == 0.0 }) {
                Text("ما في مبيعات في هذه الفترة", color = Mute, fontFamily = Tajawal)
            } else {
                BarChart(
                    values = trend.map { it.total },
                    labels = trend.mapIndexed { i, b -> if (i % step == 0) b.label else "" },
                )
            }
        }

        NeuCard {
            Text("الأكثر مبيعاً (كمية)", fontFamily = ElMessiri, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            val top = Analytics.topItems(sales)
            if (top.isEmpty()) {
                Text("ما في مبيعات", color = Mute, fontFamily = Tajawal)
            } else {
                HorizontalBars(top, valueText = { "× ${it.toInt()}" })
            }
        }

        NeuCard {
            Text("المبيعات حسب القسم", fontFamily = ElMessiri, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            val byCat = Analytics.revenueByCategory(sales) { vm.categoryOf(it) }
            if (byCat.isEmpty()) {
                Text("ما في مبيعات", color = Mute, fontFamily = Tajawal)
            } else {
                HorizontalBars(byCat, valueText = { Receipt.formatMoney(it, currency) })
            }
        }

        NeuCard {
            Text("طرق الدفع", fontFamily = ElMessiri, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Donut(Analytics.byMethod(sales))
        }

        Text("الإجراءات", fontFamily = ArefRuqaa, fontWeight = FontWeight.Bold, fontSize = 26.sp, color = Gold, modifier = Modifier.padding(top = 6.dp))
        NeuButton("إعادة طباعة آخر فاتورة", onClick = { vm.reprintLast() }, enabled = !vm.busy, modifier = Modifier.fillMaxWidth())
        NeuButton("إغلاق الوردية وطباعة التقرير", onClick = { vm.closeShift() }, enabled = !vm.busy, modifier = Modifier.fillMaxWidth())
        NeuButton("تصدير المبيعات (CSV)", onClick = { vm.exportSales() }, primary = false, modifier = Modifier.fillMaxWidth())
        NeuButton("نسخة احتياطية للمنيو", onClick = { vm.exportMenuBackup() }, primary = false, modifier = Modifier.fillMaxWidth())

        Text("آخر الفواتير", fontFamily = ElMessiri, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.padding(top = 6.dp))
        vm.sales.takeLast(20).reversed().forEach { s ->
            NeuCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("فاتورة ${s.id}", fontWeight = FontWeight.Bold)
                    Text(Receipt.formatMoney(s.total, s.currency), color = Gold, fontWeight = FontWeight.Bold)
                }
                Text(
                    "${Reports.methods[s.method] ?: s.method}" + if (s.staff.isNotBlank()) " • ${s.staff}" else "",
                    color = Mute, fontSize = 12.sp, fontFamily = Tajawal,
                )
            }
        }
        Box(Modifier.height(16.dp))
    }
}

@Composable
private fun KpiTile(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier
            .neu(radius = 18.dp, depth = 6.dp)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(label, color = Mute, fontSize = 12.sp, fontFamily = Tajawal)
        Text(value, fontFamily = ElMessiri, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Wood, maxLines = 1)
    }
}
