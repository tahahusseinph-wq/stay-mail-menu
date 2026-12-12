package com.meel.pos.data

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Numbers for the dashboard. Pure functions, so they are easy to test. */
object Analytics {

    enum class Period(val label: String, val days: Int) {
        TODAY("اليوم", 1),
        WEEK("7 أيام", 7),
        MONTH("30 يوم", 30),
        ALL("الكل", 0),
    }

    data class Bar(val label: String, val total: Double, val count: Int)
    data class Named(val name: String, val value: Double)

    private fun startOfDay(ms: Long): Calendar = Calendar.getInstance().apply {
        timeInMillis = ms
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }

    fun since(period: Period, now: Long = System.currentTimeMillis()): Long {
        if (period.days == 0) return 0L
        val cal = startOfDay(now)
        cal.add(Calendar.DAY_OF_YEAR, -(period.days - 1))
        return cal.timeInMillis
    }

    fun inPeriod(sales: List<Sale>, period: Period, now: Long = System.currentTimeMillis()): List<Sale> {
        val from = since(period, now)
        return sales.filter { it.time >= from && it.time <= now }
    }

    /** Sales over time: hours for today, days for 7 and 30 days, months for all. */
    fun trend(sales: List<Sale>, period: Period, now: Long = System.currentTimeMillis()): List<Bar> {
        return when (period) {
            Period.TODAY -> hourlyBars(inPeriod(sales, period, now))
            Period.WEEK, Period.MONTH -> {
                val dayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US)
                val dayLabel = SimpleDateFormat("dd/MM", Locale.US)
                val start = startOfDay(now).apply { add(Calendar.DAY_OF_YEAR, -(period.days - 1)) }
                val buckets = LinkedHashMap<String, Pair<String, Pair<Double, Int>>>()
                for (i in 0 until period.days) {
                    val d = (start.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, i) }.time
                    buckets[dayKey.format(d)] = dayLabel.format(d) to (0.0 to 0)
                }
                for (s in inPeriod(sales, period, now)) {
                    val k = dayKey.format(Date(s.time))
                    val b = buckets[k] ?: continue
                    buckets[k] = b.first to (b.second.first + s.total to b.second.second + 1)
                }
                buckets.values.map { Bar(it.first, it.second.first, it.second.second) }
            }
            Period.ALL -> {
                if (sales.isEmpty()) return emptyList()
                val monthKey = SimpleDateFormat("yyyy-MM", Locale.US)
                val monthLabel = SimpleDateFormat("MM/yy", Locale.US)
                val first = sales.minOf { it.time }
                val cal = startOfDay(first).apply { set(Calendar.DAY_OF_MONTH, 1) }
                val end = startOfDay(now).apply { set(Calendar.DAY_OF_MONTH, 1) }
                val buckets = LinkedHashMap<String, Pair<String, Pair<Double, Int>>>()
                while (!cal.after(end)) {
                    buckets[monthKey.format(cal.time)] = monthLabel.format(cal.time) to (0.0 to 0)
                    cal.add(Calendar.MONTH, 1)
                }
                for (s in sales) {
                    val k = monthKey.format(Date(s.time))
                    val b = buckets[k] ?: continue
                    buckets[k] = b.first to (b.second.first + s.total to b.second.second + 1)
                }
                buckets.values.map { Bar(it.first, it.second.first, it.second.second) }.takeLast(24)
            }
        }
    }

    private fun hourlyBars(list: List<Sale>): List<Bar> {
        val totals = DoubleArray(24)
        val counts = IntArray(24)
        for (s in list) {
            val h = Calendar.getInstance().apply { timeInMillis = s.time }.get(Calendar.HOUR_OF_DAY)
            totals[h] += s.total
            counts[h]++
        }
        return (0..23).map { Bar("%02d".format(it), totals[it], counts[it]) }
    }

    /** Local midnight that starts the day containing [ms]. */
    fun dayStart(ms: Long): Long = startOfDay(ms).timeInMillis

    fun inDay(sales: List<Sale>, dayStart: Long): List<Sale> {
        val end = startOfDay(dayStart).apply { add(Calendar.DAY_OF_YEAR, 1) }.timeInMillis
        return sales.filter { it.time >= dayStart && it.time < end }
    }

    /** Hours of one chosen day. */
    fun dayTrend(sales: List<Sale>, dayStart: Long): List<Bar> = hourlyBars(inDay(sales, dayStart))

    /** The date picker works in UTC midnight; this converts the local date to it. */
    fun utcMidnight(localMs: Long): Long {
        val local = Calendar.getInstance().apply { timeInMillis = localMs }
        return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH))
        }.timeInMillis
    }

    /** Local midnight of the date the picker returned. */
    fun dayFromPicker(utcMs: Long): Long {
        val d = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utcMs }
        return Calendar.getInstance().apply {
            clear()
            set(d.get(Calendar.YEAR), d.get(Calendar.MONTH), d.get(Calendar.DAY_OF_MONTH))
        }.timeInMillis
    }

    fun topItems(sales: List<Sale>, limit: Int = 8): List<Named> =
        sales.flatMap { it.lines }
            .groupBy { it.name }
            .map { (name, lines) -> Named(name, lines.sumOf { it.qty }.toDouble()) }
            .sortedByDescending { it.value }
            .take(limit)

    fun revenueByCategory(sales: List<Sale>, categoryOf: (String) -> String): List<Named> =
        sales.flatMap { it.lines }
            .groupBy { categoryOf(it.itemId) }
            .map { (cat, lines) -> Named(cat, lines.sumOf { it.total }) }
            .sortedByDescending { it.value }

    fun byMethod(sales: List<Sale>): List<Named> =
        sales.groupBy { it.method }
            .map { (m, list) -> Named(Reports.methods[m] ?: m, list.sumOf { it.total }) }
            .sortedByDescending { it.value }
}
