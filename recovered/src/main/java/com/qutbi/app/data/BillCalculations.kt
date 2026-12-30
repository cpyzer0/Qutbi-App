package com.qutbi.app.data

import java.time.LocalDate
import java.time.YearMonth

/** Bill calculations with no Android code, so they can be tested. */

/** A paid amount on a day. */
data class Payment(val day: Long, val amount: Double, val currency: String, val type: String)

/**
 * The same day of the month, [months] later. [anchor] is the day first chosen, so that a bill
 * due on the 31st goes back to the 31st after a short month.
 */
fun nextDue(due: Long, months: Int, anchor: Int): Long {
    val from = LocalDate.ofEpochDay(due)
    val month = YearMonth.from(from).plusMonths(months.toLong())
    val day = if (anchor in 1..31) anchor else from.dayOfMonth
    return month.atDay(minOf(day, month.lengthOfMonth())).toEpochDay()
}

/** Totals of the last [count] months, oldest first, ending with the month of [today]. */
fun monthlyTotals(payments: List<Payment>, currency: String, today: Long, count: Int = 6): List<Pair<YearMonth, Double>> {
    val last = YearMonth.from(LocalDate.ofEpochDay(today))
    return (count - 1 downTo 0).map { back ->
        val month = last.minusMonths(back.toLong())
        month to payments.filter {
            it.currency == currency && YearMonth.from(LocalDate.ofEpochDay(it.day)) == month
        }.sumOf { it.amount }
    }
}

/** What was paid for each type, largest first. */
fun typeTotals(payments: List<Payment>, currency: String): List<Pair<String, Double>> =
    payments.filter { it.currency == currency }.groupBy { it.type }
        .map { (type, group) -> type to group.sumOf { it.amount } }
        .sortedByDescending { it.second }

/** One CSV cell. A leading formula sign is disarmed so a spreadsheet does not run it. */
fun csvCell(text: String): String {
    val safe = if (text.isNotEmpty() && text[0] in "=+-@\t\r") "'$text" else text
    return "\"" + safe.replace("\"", "\"\"") + "\""
}
