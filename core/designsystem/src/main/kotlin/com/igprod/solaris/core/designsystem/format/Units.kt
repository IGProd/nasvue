package com.igprod.solaris.core.designsystem.format

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.igprod.solaris.core.designsystem.R
import java.util.Locale
import kotlin.math.roundToLong

/** Units of [rateParts]: B/s, KB/s, MB/s, GB/s. */
val RateUnits = intArrayOf(R.string.unit_rate_b, R.string.unit_rate_kb, R.string.unit_rate_mb, R.string.unit_rate_gb)

/** Units of [sizeParts]: B, KB, MB, GB, TB. */
val SizeUnits = intArrayOf(R.string.unit_size_b, R.string.unit_size_kb, R.string.unit_size_mb, R.string.unit_size_gb, R.string.unit_size_tb)

/**
 * A transfer rate as DSM shows it: 1024-based units, at most three digits, one decimal under ten
 * (above bytes). Returns the number and the index of its unit in [RateUnits].
 */
fun rateParts(bytesPerSecond: Long): Pair<String, Int> = parts(bytesPerSecond, RateUnits.lastIndex)

/** A size written the same way: the number and the index of its unit in [SizeUnits]. */
fun sizeParts(bytes: Long): Pair<String, Int> = parts(bytes, SizeUnits.lastIndex)

/** A rate with its unit: "626 KB/s". */
@Composable
fun rateText(bytesPerSecond: Long): String = rateText(rateParts(bytesPerSecond))

/** [rateParts] written with the unit. */
@Composable
fun rateText(parts: Pair<String, Int>): String = stringResource(R.string.unit_value, parts.first, stringResource(RateUnits[parts.second]))

/** A size with its unit: "5.6 GB". */
@Composable
fun sizeText(bytes: Long): String {
    val (number, unit) = sizeParts(bytes)
    return stringResource(R.string.unit_value, number, stringResource(SizeUnits[unit]))
}

private fun parts(amount: Long, lastUnit: Int): Pair<String, Int> {
    var value = amount.coerceAtLeast(0L).toDouble()
    var unit = 0
    while (value >= 1_000 && unit < lastUnit) {
        value /= 1_024
        unit++
    }
    val text = if (unit > 0 && value < 10) String.format(Locale.getDefault(), "%.1f", value) else value.roundToLong().toString()
    return text to unit
}
