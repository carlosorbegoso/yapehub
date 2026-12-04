package org.sysarp.project.utils

import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToLong

fun Number.toFixed(decimals: Int): String {
    val value = toDouble()
    if (value.isNaN() || value.isInfinite()) return value.toString()
    val factor = 10.0.pow(decimals)
    val scaled = abs(value * factor).roundToLong()
    val sign = if (value < 0 && scaled != 0L) "-" else ""
    if (decimals <= 0) return "$sign$scaled"
    val digits = scaled.toString().padStart(decimals + 1, '0')
    val integerPart = digits.dropLast(decimals)
    val fractionPart = digits.takeLast(decimals)
    return "$sign$integerPart.$fractionPart"
}
